package org.dsh.d75settings.domain

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Client-side validation parity tests (server `validate_value` mirror).
 * Pure JVM — no Android, no radio.
 */
class ValidationTest {

    // --- fixtures ---

    private fun numSetting(
        min: Int? = null,
        max: Int? = null,
        allowed: List<Int>? = null,
        kind: String = "byte",
    ) = CatalogSetting(
        id = "t.Num",
        label = "Test number",
        category = "radio",
        type = "number",
        value = JsonPrimitive(0),
        meta = Meta(kind = kind, min = min, max = max),
        min = min,
        max = max,
        allowed_values = allowed,
    )

    private fun textSetting(limit: Int = 8, encoding: String? = null) = CatalogSetting(
        id = "t.Text",
        label = "Test text",
        category = "aprs",
        type = "text",
        value = JsonPrimitive(""),
        meta = Meta(kind = "fixed_string", length = limit, encoding = encoding),
        maxlength = limit,
    )

    private fun selectSetting() = CatalogSetting(
        id = "t.Select",
        label = "Test select",
        category = "radio",
        type = "select",
        value = JsonPrimitive(1),
        meta = Meta(kind = "byte"),
        options = listOf(
            buildJsonArray { add(JsonPrimitive(1)); add(JsonPrimitive("One")) },
            buildJsonArray { add(JsonPrimitive(2)); add(JsonPrimitive("Two")) },
        ),
    )

    private fun toggleSetting() = CatalogSetting(
        id = "t.Toggle",
        label = "Test toggle",
        category = "radio",
        type = "toggle",
        value = JsonPrimitive(false),
        meta = Meta(kind = "bool"),
    )

    // --- number range ---

    @Test
    fun numberWithinRangeAccepted() {
        val r = ValueValidator.validateNumberInt(numSetting(min = 0, max = 10), 5)
        assertIs<ValidateResult.Ok>(r)
        assertEquals(Value.Num(5), r.value)
    }

    @Test
    fun numberBelowMinRejected() {
        val r = ValueValidator.validateNumberInt(numSetting(min = 0, max = 10), -1)
        assertIs<ValidateResult.Err>(r)
        assertTrue(r.message.contains("0..10"), "message should carry the range: ${r.message}")
    }

    @Test
    fun numberAboveMaxRejected() {
        val r = ValueValidator.validateNumberInt(numSetting(min = 0, max = 10), 11)
        assertIs<ValidateResult.Err>(r)
        assertTrue(r.message.contains("0..10"))
    }

    @Test
    fun metaBoundsUsedWhenSettingHasNone() {
        val s = numSetting().copy(min = null, max = null, meta = Meta(kind = "unsigned_le", min = 1, max = 100))
        assertIs<ValidateResult.Ok>(ValueValidator.validateNumberInt(s, 1))
        assertIs<ValidateResult.Ok>(ValueValidator.validateNumberInt(s, 100))
        assertIs<ValidateResult.Err>(ValueValidator.validateNumberInt(s, 0))
        assertIs<ValidateResult.Err>(ValueValidator.validateNumberInt(s, 101))
    }

    @Test
    fun unsignedLeDefaultRangeIs0To65535() {
        val s = numSetting(kind = "unsigned_le") // no explicit bounds
        assertIs<ValidateResult.Ok>(ValueValidator.validateNumberInt(s, 65535))
        assertIs<ValidateResult.Err>(ValueValidator.validateNumberInt(s, 65536))
    }

    @Test
    fun byteDefaultMaxIs255() {
        assertIs<ValidateResult.Ok>(ValueValidator.validateNumberInt(numSetting(), 255))
        assertIs<ValidateResult.Err>(ValueValidator.validateNumberInt(numSetting(), 256))
    }

    @Test
    fun allowedValueSetEnforced() {
        val s = numSetting(min = 0, max = 10, allowed = listOf(1, 3, 5))
        assertIs<ValidateResult.Ok>(ValueValidator.validateNumberInt(s, 3))
        val r = ValueValidator.validateNumberInt(s, 4)
        assertIs<ValidateResult.Err>(r)
        assertTrue(r.message.contains("allowed"))
    }

    @Test
    fun numberRequiresWholeNumber() {
        val r = ValueValidator.validate(numSetting(), Value.Num(1))
        assertIs<ValidateResult.Ok>(r) // Num is fine for a byte field
        val wrongType = ValueValidator.validate(numSetting(), Value.Text("x"))
        assertIs<ValidateResult.Err>(wrongType)
    }

    // --- string length ---

    @Test
    fun textWithinLimitAccepted() {
        val r = ValueValidator.validateTextString(textSetting(limit = 8), "abc123")
        assertIs<ValidateResult.Ok>(r)
        assertEquals(Value.Text("abc123"), r.value)
    }

    @Test
    fun textOverLimitRejected() {
        val r = ValueValidator.validateTextString(textSetting(limit = 8), "abc123456") // 9 chars
        assertIs<ValidateResult.Err>(r)
        assertTrue(r.message.contains("limited to 8"), r.message)
    }

    @Test
    fun textLimitIsByteCountUnderEncoding() {
        // "こ" is 2 bytes in Shift_JIS but 3 bytes in UTF-8.
        val sjis = textSetting(limit = 2, encoding = "shift_jis")
        assertIs<ValidateResult.Ok>(ValueValidator.validateTextString(sjis, "こ"))
        assertIs<ValidateResult.Err>(ValueValidator.validateTextString(sjis, "こんにちは"))

        val utf8 = textSetting(limit = 2) // default utf8
        assertIs<ValidateResult.Err>(ValueValidator.validateTextString(utf8, "こ"))
        assertIs<ValidateResult.Ok>(ValueValidator.validateTextString(utf8, "ab"))
    }

    @Test
    fun textRequiresTextValue() {
        val r = ValueValidator.validateText(textSetting(), Value.Num(3))
        assertIs<ValidateResult.Err>(r)
    }

    // --- select options ---

    @Test
    fun selectValidOptionAccepted() {
        val r = ValueValidator.validateSelect(selectSetting(), Value.Num(2))
        assertIs<ValidateResult.Ok>(r)
        assertEquals(Value.Num(2), r.value)
    }

    @Test
    fun selectUnknownOptionRejected() {
        val r = ValueValidator.validateSelect(selectSetting(), Value.Num(3))
        assertIs<ValidateResult.Err>(r)
        assertTrue(r.message.contains("not a valid option"), r.message)
    }

    @Test
    fun selectRejectsNonNumericCandidate() {
        val r = ValueValidator.validateSelect(selectSetting(), Value.Flag(true))
        assertIs<ValidateResult.Err>(r)
    }

    // --- toggle ---

    @Test
    fun toggleAcceptsFlagOnly() {
        assertIs<ValidateResult.Ok>(ValueValidator.validate(toggleSetting(), Value.Flag(true)))
        assertIs<ValidateResult.Ok>(ValueValidator.validate(toggleSetting(), Value.Flag(false)))
        assertIs<ValidateResult.Err>(ValueValidator.validate(toggleSetting(), Value.Num(1)))
    }

    // --- parse-then-validate helpers ---

    @Test
    fun numberStringParsing() {
        val s = numSetting(min = 0, max = 10)
        assertIs<ValidateResult.Ok>(ValueValidator.validateNumberString(s, " 7 "))
        assertIs<ValidateResult.Err>(ValueValidator.validateNumberString(s, ""))
        assertIs<ValidateResult.Err>(ValueValidator.validateNumberString(s, "abc"))
        assertIs<ValidateResult.Err>(ValueValidator.validateNumberString(s, "11"))
    }

    // --- unsupported kinds ---

    @Test
    fun unsupportedKindRejected() {
        val s = numSetting().copy(meta = Meta(kind = "quantum"))
        val r = ValueValidator.validate(s, Value.Num(1))
        assertIs<ValidateResult.Err>(r)
        assertTrue(r.message.contains("Unsupported"))
    }
}