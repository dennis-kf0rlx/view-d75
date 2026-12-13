package org.dsh.d75settings.domain

/**
 * Client-side value validation, mirroring `validate_value` in the web console's
 * settings-ui/server.py so the app rejects the same inputs the server would.
 * Pure Kotlin — unit-tested without Android.
 */
sealed interface ValidateResult {
    data class Ok(val value: Value) : ValidateResult
    data class Err(val message: String) : ValidateResult
}

object ValueValidator {

    /** Validate a typed candidate against the setting's catalog meta. */
    fun validate(setting: CatalogSetting, candidate: Value): ValidateResult = when (setting.meta.kind) {
        "bool", "bit" ->
            if (candidate is Value.Flag) ValidateResult.Ok(candidate)
            else ValidateResult.Err("Expected an on/off value.")

        "byte" ->
            if (setting.type == "select") validateSelect(setting, candidate)
            else validateNumber(setting, candidate)

        "unsigned_le" -> validateNumber(setting, candidate)

        "fixed_string" -> validateText(setting, candidate)

        else -> ValidateResult.Err("Unsupported field type: ${setting.meta.kind}")
    }

    /** select → raw value must be one of the catalog options. */
    fun validateSelect(setting: CatalogSetting, candidate: Value): ValidateResult {
        val raw = (candidate as? Value.Num)?.v
            ?: return ValidateResult.Err("Select value required.")
        val ok = setting.optionList().any { it.raw == raw }
        return if (ok) ValidateResult.Ok(Value.Num(raw))
        else ValidateResult.Err("$raw is not a valid option for ${setting.label}.")
    }

    /** number/byte/unsigned_le → integer within [min,max] and optional allowed_values. */
    fun validateNumber(setting: CatalogSetting, candidate: Value): ValidateResult {
        val n = (candidate as? Value.Num)?.v
            ?: return ValidateResult.Err("A whole number is required.")
        return validateNumberInt(setting, n)
    }

    fun validateNumberInt(setting: CatalogSetting, n: Int): ValidateResult {
        setting.allowed_values?.let { allowed ->
            if (allowed.isNotEmpty() && n !in allowed) {
                return ValidateResult.Err("$n is not in the allowed value set for ${setting.id}.")
            }
        }
        val lo = setting.min ?: setting.meta.min ?: defaultMin(setting)
        val hi = setting.max ?: setting.meta.max ?: defaultMax(setting)
        if (n < lo || n > hi) {
            return ValidateResult.Err("${setting.label} must be $lo..$hi.")
        }
        return ValidateResult.Ok(Value.Num(n))
    }

    /** text/fixed_string → within the byte-length limit for the catalog encoding. */
    fun validateText(setting: CatalogSetting, candidate: Value): ValidateResult {
        val text = (candidate as? Value.Text)?.v
            ?: return ValidateResult.Err("Text value required.")
        val limit = setting.meta.length ?: setting.maxlength ?: 16
        val bytes = encodedLength(text, setting.meta.encoding)
        return if (bytes > limit) {
            ValidateResult.Err("${setting.label} is limited to $limit bytes (entered $bytes).")
        } else {
            ValidateResult.Ok(Value.Text(text))
        }
    }

    // --- UI string-input helpers (parse-then-validate) ---

    fun validateNumberString(setting: CatalogSetting, raw: String): ValidateResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ValidateResult.Err("Value required.")
        val n = trimmed.toIntOrNull() ?: return ValidateResult.Err("Not a whole number.")
        return validateNumberInt(setting, n)
    }

    fun validateTextString(setting: CatalogSetting, raw: String): ValidateResult =
        validateText(setting, Value.Text(raw))

    // --- internals ---

    private fun defaultMin(setting: CatalogSetting): Int = 0

    private fun defaultMax(setting: CatalogSetting): Int =
        if (setting.meta.kind == "unsigned_le") 65535 else 255

    /** Byte length of [text] under the catalog's declared encoding (server parity). */
    fun encodedLength(text: String, encoding: String?): Int {
        val charset = when (encoding?.lowercase()) {
            "memory_map", "utf8", "utf-8", "ascii", null, "" -> "UTF-8"
            "shift_jis", "shift-jis", "sjis" -> "Shift_JIS"
            else -> "UTF-8"
        }
        return runCatching { text.toByteArray(charset(charset)).size }
            .getOrDefault(text.toByteArray().size)
    }
}
