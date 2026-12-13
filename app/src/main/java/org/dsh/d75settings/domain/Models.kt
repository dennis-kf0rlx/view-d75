package org.dsh.d75settings.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pure-Kotlin catalog model (kotlinx.serialization). Shared by the app (asset parse)
 * and the JVM unit tests (test-resource parse). No Android dependencies.
 */

@Serializable
data class CatalogFile(
    val generated: String = "",
    val schema_version: Int = 0,
    val settings: List<CatalogSetting> = emptyList(),
)

@Serializable
data class CatalogSetting(
    val id: String,
    val label: String,
    val category: String = "",
    val description: String = "",
    /** select | toggle | number | text */
    val type: String = "",
    /** Heterogeneous default: int (select/number), bool (toggle), string (text). */
    val value: JsonElement,
    val menu: String = "",
    val offset: String = "0x0",
    val keywords: String = "",
    /** normal | high */
    val risk: String = "normal",
    val meta: Meta = Meta(),
    /** select options as [raw, label] pairs. */
    val options: List<JsonArray> = emptyList(),
    val min: Int? = null,
    val max: Int? = null,
    val step: Int? = null,
    val allowed_values: List<Int>? = null,
    val maxlength: Int? = null,
)

@Serializable
data class Meta(
    /** byte | bool | bit | fixed_string | unsigned_le */
    val kind: String = "",
    val type: String = "",
    val length: Int? = null,
    val encoding: String? = null,
    val min: Int? = null,
    val max: Int? = null,
    val step: Int? = null,
    val width: Int? = null,
    val bit: Int? = null,
    val enum_type: String? = null,
)

/** A select option: raw firmware value + human label. */
data class SettingOption(val raw: Int, val label: String)

/** Typed radio value used for committed + staged state. */
sealed interface Value {
    data class Num(val v: Int) : Value
    data class Flag(val v: Boolean) : Value
    data class Text(val v: String) : Value
}

/** Default value for a setting, parsed from its catalog `value` by UI type. */
fun CatalogSetting.defaultValue(): Value = when (type) {
    "select", "number" -> Value.Num(value.asIntOrNull() ?: 0)
    "toggle" -> Value.Flag(value.asBoolOrNull() ?: false)
    else -> Value.Text(value.asStringOrNull() ?: "")
}

fun CatalogSetting.isHighRisk(): Boolean = risk.equals("high", ignoreCase = true)

fun CatalogSetting.offsetInt(): Int = offset.removePrefix("0x").removePrefix("0X").toIntOrNull(16) ?: 0

/** Field width in bytes for image patching (mirrors server.apply_value sizing). */
fun CatalogSetting.fieldSize(): Int = when (meta.kind) {
    "fixed_string" -> meta.length ?: 16
    "unsigned_le" -> meta.width ?: 2
    else -> 1
}

/** Select options as (raw, label) pairs, defensively parsed. */
fun CatalogSetting.optionList(): List<SettingOption> =
    options.mapNotNull { arr ->
        val raw = arr.getOrNull(0)?.jsonPrimitiveOrNull()?.intOrNull
        val label = arr.getOrNull(1)?.jsonPrimitiveOrNull()?.contentOrNull
        if (raw != null && label != null) SettingOption(raw, label) else null
    }

fun optionLabel(setting: CatalogSetting, raw: Int): String? =
    setting.optionList().firstOrNull { it.raw == raw }?.label

private fun JsonElement.jsonPrimitiveOrNull(): JsonPrimitive? = this as? JsonPrimitive

fun JsonElement.asIntOrNull(): Int? = (this as? JsonPrimitive)?.intOrNull
fun JsonElement.asBoolOrNull(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
fun JsonElement.asStringOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
