package org.dsh.d75settings.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Profile import (JSON). Accepts the canonical `thd75-profile` shape plus the
 * web-console shapes (list form, `values.json` wrapper, flat backup map); CSV
 * arrives through [ProfileCsv] and funnels into the same coercion table.
 *
 * Data-only by design: parsing is kotlinx-serialization + explicit coercion.
 * No eval, no scripts, no reflection. Errors are reported per row, never guessed;
 * unknown ids / ambiguous menu numbers / duplicates all become error rows.
 *
 * Coercion mirrors the web console `validate_value` / `_to_bool` / `int(str)`
 * parity rules (docs/PLAN-profile-import.md §3):
 *  - toggle: true/false, 1/0, strings on/off/yes/no/true/false/1/0 (trim, case-insensitive)
 *  - select: int equal to an option raw, or an exact option-label string
 *    (labels are unique per setting today; a future dup-label catalog would make
 *    label import first-match-wins — noted here, not silently guessed)
 *  - number: int in range (+ allowed_values), integer strings accepted, floats rejected
 *  - text: JSON string only, byte length under meta.encoding (ValueValidator parity)
 *  - null / arrays / objects: always rejected
 */

/** One parsed profile entry: resolved setting (if any), coerced value, and/or error. */
data class ProfileRow(
    /** Raw key as written in the file (catalog id or menu number). */
    val key: String,
    /** Resolved catalog setting; null when the key could not be resolved. */
    val setting: CatalogSetting?,
    /** Coerced value; null for error rows. */
    val value: Value?,
    /** Human-readable reason; null for valid rows. */
    val error: String?,
    /** Optional note, e.g. `menu 901 → radio.BacklightTimer`. */
    val note: String? = null,
)

/** Successfully parsed profile: rows + optional metadata. */
data class ProfileParseResult(
    val rows: List<ProfileRow>,
    val description: String? = null,
    /** `radio.catalogSchema` when present; informational only (ids are the contract). */
    val catalogSchema: Int? = null,
    val radioModel: String? = null,
)

sealed interface ProfileParseOutcome {
    data class Success(val result: ProfileParseResult) : ProfileParseOutcome
    data class Failure(val message: String) : ProfileParseOutcome
}

object ProfileImport {

    const val FORMAT_ID = "thd75-profile"
    const val SUPPORTED_VERSION = 1

    /** Catalog has 255 settings; 512 leaves headroom without inviting abuse. */
    const val MAX_ENTRIES = 512

    /** Strict parser: untrusted input must be well-formed JSON (no lenient quirks). */
    private val json = Json

    /** Parse a JSON profile document (any accepted shape) against [settings]. */
    fun parseJson(text: String, settings: List<CatalogSetting>): ProfileParseOutcome {
        val root = try {
            json.parseToJsonElement(text)
        } catch (e: Exception) {
            return ProfileParseOutcome.Failure("File is not valid JSON — it may be truncated or not a profile.")
        }
        return when (root) {
            is JsonArray -> entriesFromList(root, settings)
            is JsonObject -> entriesFromObject(root, settings)
            else -> ProfileParseOutcome.Failure("Unrecognized profile format.")
        }
    }

    // --- shape detection -------------------------------------------------

    /** Web-console `/api/apply` style: top-level array of {"id":…, "value":…}. */
    private fun entriesFromList(
        arr: JsonArray,
        settings: List<CatalogSetting>,
    ): ProfileParseOutcome {
        if (arr.size > MAX_ENTRIES) {
            return ProfileParseOutcome.Failure("Too many entries (${arr.size}); limit is $MAX_ENTRIES.")
        }
        val rows = mutableListOf<ProfileRow>()
        val good = mutableListOf<Pair<String, JsonElement>>()
        for ((i, el) in arr.withIndex()) {
            val obj = el as? JsonObject
            val id = (obj?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (obj == null || id == null) {
                rows += ProfileRow("#$i", null, null, "Entry must be an object with \"id\" and \"value\".")
                continue
            }
            val value = obj["value"] ?: JsonPrimitive("null")
            good += id to value
        }
        rows += buildRows(good, settings)
        return ProfileParseOutcome.Success(ProfileParseResult(rows = rows))
    }

    /** Canonical / values-wrapper / flat-object shapes. */
    private fun entriesFromObject(
        obj: JsonObject,
        settings: List<CatalogSetting>,
    ): ProfileParseOutcome {
        // format / version metadata (hard errors — whole file, not per row).
        val format = (obj["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format != null && format != FORMAT_ID) {
            return ProfileParseOutcome.Failure("Unsupported profile format \"$format\" (expected $FORMAT_ID).")
        }
        obj["version"]?.let { vEl ->
            val v = (vEl as? JsonPrimitive)?.intOrNull
                ?: return ProfileParseOutcome.Failure("Invalid \"version\" field — expected the integer 1.")
            if (v > SUPPORTED_VERSION) {
                return ProfileParseOutcome.Failure(
                    "Profile from a newer app version (v$v; this app supports v$SUPPORTED_VERSION).",
                )
            }
        }

        val description = (obj["description"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val radio = obj["radio"] as? JsonObject
        val catalogSchema = (radio?.get("catalogSchema") as? JsonPrimitive)?.intOrNull
        val radioModel = (radio?.get("model") as? JsonPrimitive)?.takeIf { it.isString }?.content

        // Ambiguity guard: an object with a `settings` or `values` key is never a flat map.
        val container = obj["settings"] as? JsonObject ?: obj["values"] as? JsonObject
        val entries: List<Pair<String, JsonElement>>? = when {
            container != null -> container.entries.map { it.key to it.value }
            // Flat backup shape (web console backups/*-values.json): every value scalar.
            obj.values.all { it is JsonPrimitive } -> obj.entries.map { it.key to it.value }
            else -> null
        }
        if (entries == null) {
            return ProfileParseOutcome.Failure("Unrecognized profile format.")
        }
        if (entries.size > MAX_ENTRIES) {
            return ProfileParseOutcome.Failure("Too many entries (${entries.size}); limit is $MAX_ENTRIES.")
        }
        return ProfileParseOutcome.Success(
            ProfileParseResult(
                rows = buildRows(entries, settings),
                description = description,
                catalogSchema = catalogSchema,
                radioModel = radioModel,
            ),
        )
    }

    // --- row building: resolution + duplicates + coercion -----------------

    /**
     * Resolve every key (catalog id, or unambiguous menu number), flag duplicates
     * (all occurrences become error rows), and coerce each value.
     */
    internal fun buildRows(
        entries: List<Pair<String, JsonElement>>,
        settings: List<CatalogSetting>,
    ): List<ProfileRow> {
        val byId = settings.associateBy { it.id }
        val byMenu = settings.groupBy { it.menu }

        // Resolve keys first so duplicates are detected on the resolved id.
        data class Resolved(val setting: CatalogSetting?, val value: JsonElement, val key: String, val viaMenu: Boolean)
        val resolved = entries.map { (key, value) ->
            val trimmedKey = key.trim()
            val direct = byId[trimmedKey]
            val setting = direct ?: resolveMenu(trimmedKey, byMenu)
            Resolved(setting, value, trimmedKey, direct == null && setting != null)
        }
        val idCounts = resolved.mapNotNull { it.setting?.id }.groupingBy { it }.eachCount()

        return resolved.map { r ->
            val note = if (r.viaMenu && r.setting != null) "menu ${r.key} → ${r.setting.id}" else null
            when {
                r.setting == null -> {
                    val err = if (r.key.isNotEmpty() && r.key.all { c -> c.isDigit() }) {
                        val matches = byMenu[r.key].orEmpty()
                        if (matches.size > 1) {
                            "menu ${r.key} is ambiguous (${matches.joinToString { it.id }})."
                        } else {
                            "Unknown setting id or menu number \"${r.key}\"."
                        }
                    } else {
                        "Unknown setting id \"${r.key}\"."
                    }
                    ProfileRow(r.key, null, null, err)
                }

                (idCounts[r.setting.id] ?: 0) > 1 -> {
                    ProfileRow(r.key, r.setting, null, "Duplicate entry for ${r.setting.id} — skipped (all occurrences).")
                }

                else -> when (val res = coerceValue(r.setting, r.value)) {
                    is ValidateResult.Ok -> ProfileRow(r.key, r.setting, res.value, null, note)
                    is ValidateResult.Err -> ProfileRow(r.key, r.setting, null, res.message)
                }
            }
        }
    }

    /** Menu-number convenience: accepted only when exactly one setting has that menu. */
    private fun resolveMenu(key: String, byMenu: Map<String, List<CatalogSetting>>): CatalogSetting? {
        if (key.isEmpty() || !key.all { c -> c.isDigit() }) return null
        val matches = byMenu[key].orEmpty()
        // Ambiguous (>1) or unknown (0) both resolve to null → error row with reason.
        return if (matches.size == 1) matches[0] else null
    }

    // --- coercion table ---------------------------------------------------

    /** Coerce one JSON element to a typed [Value] for [setting] (server parity). */
    fun coerceValue(setting: CatalogSetting, el: JsonElement): ValidateResult {
        if (el !is JsonPrimitive) {
            return ValidateResult.Err("Arrays and objects are not valid values.")
        }
        if (!el.isString && el.content == "null") {
            return ValidateResult.Err("null is not a valid value.")
        }
        return when (setting.meta.kind) {
            "bool", "bit" -> coerceBool(el)
            "byte" -> if (setting.type == "select") coerceSelect(setting, el) else coerceNumber(el, setting)
            "unsigned_le" -> coerceNumber(el, setting)
            "fixed_string" -> {
                if (el.isString) {
                    ValueValidator.validateText(setting, Value.Text(el.content))
                } else {
                    ValidateResult.Err("${setting.label} needs a text (string) value.")
                }
            }
            else -> ValidateResult.Err("Unsupported field type: ${setting.meta.kind}")
        }
    }

    /** toggle: true/false, 1/0, on/off/yes/no/true/false/1/0 (trim, case-insensitive). */
    private fun coerceBool(el: JsonPrimitive): ValidateResult {
        // JSON booleans and the strings "true"/"false" both parse here.
        el.booleanOrNull?.let { return ValidateResult.Ok(Value.Flag(it)) }
        if (!el.isString) {
            return when (el.intOrNull) {
                1 -> ValidateResult.Ok(Value.Flag(true))
                0 -> ValidateResult.Ok(Value.Flag(false))
                else -> ValidateResult.Err("Expected an on/off value (true/false, 1/0).")
            }
        }
        return when (el.content.trim().lowercase()) {
            "on", "yes", "true", "1" -> ValidateResult.Ok(Value.Flag(true))
            "off", "no", "false", "0" -> ValidateResult.Ok(Value.Flag(false))
            else -> ValidateResult.Err("\"${el.content.trim()}\" is not an on/off value.")
        }
    }

    /** select: int equal to an option raw, or an exact option-label string. */
    private fun coerceSelect(setting: CatalogSetting, el: JsonPrimitive): ValidateResult {
        if (el.isString) {
            val label = el.content
            val match = setting.optionList().firstOrNull { it.label == label }
            return if (match != null) ValidateResult.Ok(Value.Num(match.raw))
            else ValidateResult.Err("No option of ${setting.label} matches \"$label\".")
        }
        if (el.booleanOrNull != null) {
            return ValidateResult.Err("Select value required (not a boolean).")
        }
        val raw = el.intOrNull
            ?: return ValidateResult.Err("${setting.label} needs a whole number or an exact option label.")
        return ValueValidator.validateSelect(setting, Value.Num(raw))
    }

    /** number: int in range (+ allowed_values); integer strings accepted; floats rejected. */
    private fun coerceNumber(el: JsonPrimitive, setting: CatalogSetting): ValidateResult {
        if (el.booleanOrNull != null) {
            return ValidateResult.Err("A whole number is required (not a boolean).")
        }
        if (el.isString) {
            return ValueValidator.validateNumberString(setting, el.content)
        }
        val n = el.intOrNull
            ?: return ValidateResult.Err("${setting.label} needs a whole number (floats are not accepted).")
        return ValueValidator.validateNumberInt(setting, n)
    }
}