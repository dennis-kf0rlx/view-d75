package org.dsh.d75settings.domain

import kotlinx.serialization.json.JsonPrimitive
import org.dsh.d75settings.ui.SettingsViewModel
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Profile import tests: shape detection, the coercion table, error reporting
 * (unknown/duplicate/ambiguous — never guessed), file-level caps, and the
 * export→import round-trip over the real 255-setting catalog.
 */
class ProfileImportTest {

    private val settings: List<CatalogSetting> = run {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream("catalog.json")) {
            "catalog.json missing from test resources"
        }
        CatalogParser.parse(stream.bufferedReader().use { it.readText() }).settings
    }

    private fun setting(id: String): CatalogSetting = settings.first { it.id == id }

    private fun success(outcome: ProfileParseOutcome): ProfileParseResult {
        assertIs<ProfileParseOutcome.Success>(outcome)
        return outcome.result
    }

    private fun failureMessage(outcome: ProfileParseOutcome): String {
        assertIs<ProfileParseOutcome.Failure>(outcome)
        return outcome.message
    }

    /** Parse a flat single-entry map {"id": value} and return its only row. */
    private fun flatRow(id: String, valueJson: String): ProfileRow {
        val result = success(ProfileImport.parseJson("""{"$id": $valueJson}""", settings))
        assertEquals(1, result.rows.size)
        return result.rows[0]
    }

    private fun flatValue(id: String, valueJson: String): Value? {
        val row = flatRow(id, valueJson)
        assertNull(row.error, "expected no error, got: ${row.error}")
        return row.value
    }

    // --- shape detection ---------------------------------------------------

    @Test
    fun `canonical shape parses all value types`() {
        val doc = """
            {
              "format": "thd75-profile",
              "version": 1,
              "generated": "2026-12-20T10:00:00Z",
              "description": "Portable GPS + TNC setup",
              "radio": { "model": "TH-D75", "firmware": null, "catalogSchema": 4 },
              "settings": {
                "aprs.MyCallsign": "KF0RLX",
                "aprs.TncDataSpeed": 1,
                "gps.OperatingMode": "Normal",
                "radio.BluetoothOnOff": false,
                "radio.GroupLink0": 255
              }
            }
        """.trimIndent()
        val result = success(ProfileImport.parseJson(doc, settings))
        assertEquals("Portable GPS + TNC setup", result.description)
        assertEquals(4, result.catalogSchema)
        assertEquals(5, result.rows.size)
        assertTrue(result.rows.all { it.error == null }, "unexpected errors: ${result.rows.filter { it.error != null }}")
        val byId = result.rows.associateBy { it.setting?.id }
        assertEquals(Value.Text("KF0RLX"), byId["aprs.MyCallsign"]?.value)
        assertEquals(Value.Num(1), byId["aprs.TncDataSpeed"]?.value)
        assertEquals(Value.Num(0), byId["gps.OperatingMode"]?.value) // label "Normal" → raw 0
        assertEquals(Value.Flag(false), byId["radio.BluetoothOnOff"]?.value)
        assertEquals(Value.Num(255), byId["radio.GroupLink0"]?.value)
    }

    @Test
    fun `list shape parses apply-style entries`() {
        val doc = """
            [
              { "id": "aprs.TncDataSpeed", "value": 1 },
              { "id": "gps.OperatingMode", "value": "GPS Receiver" }
            ]
        """.trimIndent()
        val result = success(ProfileImport.parseJson(doc, settings))
        val byId = result.rows.associateBy { it.setting?.id }
        assertEquals(Value.Num(1), byId["aprs.TncDataSpeed"]?.value)
        assertEquals(Value.Num(1), byId["gps.OperatingMode"]?.value) // "GPS Receiver" → raw 1
    }

    @Test
    fun `list shape rejects malformed entries with error rows`() {
        val doc = """
            [
              { "id": "aprs.TncDataSpeed", "value": 1 },
              "not-an-object",
              { "value": 3 },
              { "id": 42, "value": 1 }
            ]
        """.trimIndent()
        val result = success(ProfileImport.parseJson(doc, settings))
        assertEquals(4, result.rows.size)
        assertEquals(1, result.rows.count { it.error == null })
        assertEquals(3, result.rows.count { it.error != null })
    }

    @Test
    fun `values-wrapper shape ignores model and firmware siblings`() {
        val doc = """
            { "model": "TH-D75", "firmware": "1.03", "values": { "aprs.MyCallsign": "KF0RLX" } }
        """.trimIndent()
        val result = success(ProfileImport.parseJson(doc, settings))
        assertEquals(1, result.rows.size)
        assertEquals(Value.Text("KF0RLX"), result.rows[0].value)
    }

    @Test
    fun `flat backup shape parses scalar maps`() {
        val doc = """{ "aprs.MyCallsign": "KF0RLX", "gps.BatterySaver": 5 }"""
        val result = success(ProfileImport.parseJson(doc, settings))
        val byId = result.rows.associateBy { it.setting?.id }
        assertEquals(Value.Text("KF0RLX"), byId["aprs.MyCallsign"]?.value)
        assertEquals(Value.Num(5), byId["gps.BatterySaver"]?.value)
    }

    @Test
    fun `object with nested value is unrecognized`() {
        val outcome = ProfileImport.parseJson("""{ "foo": { "bar": 1 } }""", settings)
        assertIs<ProfileParseOutcome.Failure>(outcome)
        assertTrue(outcome.message.contains("nrecognized"))
    }

    @Test
    fun `settings key is never treated as flat map`() {
        // Ambiguity guard: "settings" makes this canonical, not a flat id map.
        val doc = """{ "settings": { "aprs.MyCallsign": "KF0RLX" } }"""
        val result = success(ProfileImport.parseJson(doc, settings))
        assertEquals(1, result.rows.size)
        assertEquals("aprs.MyCallsign", result.rows[0].setting?.id)
    }

    // --- format / version checks ------------------------------------------

    @Test
    fun `wrong format id is a hard failure`() {
        val outcome = ProfileImport.parseJson(
            """{ "format": "some-other-profile", "settings": {} }""",
            settings,
        )
        assertIs<ProfileParseOutcome.Failure>(outcome)
        assertTrue(outcome.message.contains("Unsupported profile format"))
    }

    @Test
    fun `future version is rejected`() {
        val outcome = ProfileImport.parseJson(
            """{ "format": "thd75-profile", "version": 2, "settings": {} }""",
            settings,
        )
        assertIs<ProfileParseOutcome.Failure>(outcome)
        assertTrue(outcome.message.contains("newer app version"))
    }

    @Test
    fun `missing or v1 version is fine`() {
        assertIs<ProfileParseOutcome.Success>(
            ProfileImport.parseJson("""{ "settings": {} }""", settings),
        )
        assertIs<ProfileParseOutcome.Success>(
            ProfileImport.parseJson("""{ "version": 1, "settings": {} }""", settings),
        )
    }

    @Test
    fun `non-integer version is a hard failure`() {
        val outcome = ProfileImport.parseJson(
            """{ "version": "one", "settings": {} }""",
            settings,
        )
        assertIs<ProfileParseOutcome.Failure>(outcome)
    }

    @Test
    fun `catalog schema mismatch does not reject`() {
        val doc = """
            { "radio": { "catalogSchema": 99 }, "settings": { "aprs.TncDataSpeed": 0 } }
        """.trimIndent()
        val result = success(ProfileImport.parseJson(doc, settings))
        assertEquals(99, result.catalogSchema)
        assertEquals(1, result.rows.size)
        assertNull(result.rows[0].error)
    }

    @Test
    fun `malformed json is a single hard failure`() {
        val outcome = ProfileImport.parseJson("{ this is not json", settings)
        assertIs<ProfileParseOutcome.Failure>(outcome)
        assertTrue(outcome.message.contains("not valid JSON"))
    }

    // --- coercion: toggle ---------------------------------------------------

    @Test
    fun `toggle accepts bools ints and on-off-yes-no strings`() {
        val id = "radio.BluetoothOnOff"
        assertEquals(Value.Flag(true), flatValue(id, "true"))
        assertEquals(Value.Flag(false), flatValue(id, "false"))
        assertEquals(Value.Flag(true), flatValue(id, "1"))
        assertEquals(Value.Flag(false), flatValue(id, "0"))
        assertEquals(Value.Flag(true), flatValue(id, "\"on\""))
        assertEquals(Value.Flag(false), flatValue(id, "\"off\""))
        assertEquals(Value.Flag(true), flatValue(id, "\"YES\""))
        assertEquals(Value.Flag(false), flatValue(id, "\"No\""))
        assertEquals(Value.Flag(true), flatValue(id, "\" true \""))
    }

    @Test
    fun `toggle rejects nonsense strings and floats`() {
        assertNotNull(flatRow("radio.BluetoothOnOff", "\"maybe\"").error)
        assertNotNull(flatRow("radio.BluetoothOnOff", "2").error)
        assertNotNull(flatRow("radio.BluetoothOnOff", "1.5").error)
    }

    // --- coercion: select ---------------------------------------------------

    @Test
    fun `select accepts raw ints and exact labels`() {
        assertEquals(Value.Num(0), flatValue("gps.OperatingMode", "0"))
        assertEquals(Value.Num(1), flatValue("gps.OperatingMode", "\"GPS Receiver\""))
        assertEquals(Value.Num(5), flatValue("gps.BatterySaver", "5"))
    }

    @Test
    fun `select rejects unknown raw labels case-mismatch bools and floats`() {
        assertNotNull(flatRow("gps.OperatingMode", "\"normal\"").error) // exact match only
        assertNotNull(flatRow("gps.OperatingMode", "\"Turbo\"").error)
        assertNotNull(flatRow("gps.OperatingMode", "9").error) // not an option raw
        assertNotNull(flatRow("gps.OperatingMode", "true").error)
        assertNotNull(flatRow("gps.OperatingMode", "0.5").error)
    }

    // --- coercion: number ---------------------------------------------------

    @Test
    fun `number accepts ints and integer strings within range`() {
        assertEquals(Value.Num(29), flatValue("radio.GroupLink0", "29"))
        assertEquals(Value.Num(255), flatValue("radio.GroupLink0", "255"))
        assertEquals(Value.Num(29), flatValue("radio.GroupLink0", "\"29\""))
    }

    @Test
    fun `number rejects allowed-set misses floats and bools`() {
        // 30 is within 0..255 but not in radio.GroupLink0's allowed_values.
        assertNotNull(flatRow("radio.GroupLink0", "30").error)
        assertNotNull(flatRow("radio.GroupLink0", "\"30\"").error)
        assertNotNull(flatRow("radio.GroupLink0", "30.5").error)
        assertNotNull(flatRow("radio.GroupLink0", "\"30.5\"").error)
        assertNotNull(flatRow("radio.GroupLink0", "true").error)
        assertNotNull(flatRow("radio.GroupLink0", "300").error) // out of range
    }

    // --- coercion: text -------------------------------------------------------

    @Test
    fun `text accepts strings within byte limit`() {
        assertEquals(Value.Text("KF0RLX"), flatValue("aprs.MyCallsign", "\"KF0RLX\""))
        assertEquals(Value.Text(""), flatValue("aprs.MyCallsign", "\"\""))
    }

    @Test
    fun `text rejects over-length non-strings`() {
        assertNotNull(flatRow("aprs.MyCallsign", "\"0123456789\"").error) // 10 bytes > 9
        assertNotNull(flatRow("aprs.MyCallsign", "123").error)
        assertNotNull(flatRow("aprs.MyCallsign", "true").error)
    }

    @Test
    fun `text length uses shift_jis encoding parity`() {
        val sjis = CatalogSetting(
            id = "t.Sjis",
            label = "Test SJIS",
            category = "radio",
            type = "text",
            value = JsonPrimitive(""),
            meta = Meta(kind = "fixed_string", length = 4, encoding = "shift_jis"),
        )
        val ok = ProfileImport.coerceValue(sjis, kotlinx.serialization.json.JsonPrimitive("あい")) // 4 bytes
        assertIs<ValidateResult.Ok>(ok)
        val tooLong = ProfileImport.coerceValue(sjis, kotlinx.serialization.json.JsonPrimitive("あいう")) // 6 bytes
        assertIs<ValidateResult.Err>(tooLong)
    }

    // --- coercion: null / array / object ------------------------------------

    @Test
    fun `null array and object values are always rejected`() {
        // null is a JSON primitive → flat map, error row.
        assertNotNull(flatRow("aprs.MyCallsign", "null").error)
        assertNotNull(flatRow("radio.BluetoothOnOff", "null").error)
        // Arrays/objects inside a canonical settings map → per-row errors.
        val doc = """
            { "settings": {
                "aprs.MyCallsign": [],
                "gps.OperatingMode": { "x": 1 },
                "radio.BluetoothOnOff": null
            } }
        """.trimIndent()
        val result = success(ProfileImport.parseJson(doc, settings))
        assertEquals(3, result.rows.size)
        assertTrue(result.rows.all { it.error != null })
        // A flat map with non-scalar values is not a flat shape at all (ambiguity guard).
        assertIs<ProfileParseOutcome.Failure>(
            ProfileImport.parseJson("""{ "aprs.MyCallsign": [] }""", settings),
        )
    }

    // --- key resolution errors ------------------------------------------------

    @Test
    fun `unknown ids become error rows`() {
        val row = flatRow("aprs.NotASetting", "1")
        assertNull(row.setting)
        assertNotNull(row.error)
        assertTrue(row.error!!.contains("Unknown"))
    }

    @Test
    fun `duplicate ids make every occurrence an error row`() {
        val doc = """
            [
              { "id": "aprs.MyCallsign", "value": "KF0RLX" },
              { "id": "aprs.MyCallsign", "value": "NOCALL" }
            ]
        """.trimIndent()
        val result = success(ProfileImport.parseJson(doc, settings))
        assertEquals(2, result.rows.size)
        assertTrue(result.rows.all { it.error != null && it.error.contains("Duplicate") })
        assertTrue(result.rows.all { it.value == null })
    }

    @Test
    fun `unambiguous menu number resolves with a note`() {
        // menu 901 is unique → radio.BacklightTimer (select, raw 5 valid).
        val row = flatRow("901", "5")
        assertEquals("radio.BacklightTimer", row.setting?.id)
        assertEquals(Value.Num(5), row.value)
        assertNotNull(row.note)
        assertTrue(row.note!!.contains("radio.BacklightTimer"))
    }

    @Test
    fun `ambiguous menu number is an error row`() {
        // menu 591 → aprs.AltnetAddress + aprs.NetworkType.
        val row = flatRow("591", "0")
        assertNull(row.setting)
        assertNotNull(row.error)
        assertTrue(row.error!!.contains("ambiguous"))
    }

    @Test
    fun `unknown menu number is an error row`() {
        val row = flatRow("999999", "0")
        assertNull(row.setting)
        assertNotNull(row.error)
        assertTrue(row.error!!.contains("menu number"))
    }

    // --- file-level caps -------------------------------------------------------

    @Test
    fun `entry cap of 512 is enforced`() {
        val entries = (1..(ProfileImport.MAX_ENTRIES + 1))
            .joinToString(",") { """{ "id": "aprs.TncDataSpeed", "value": $it }""" }
        val outcome = ProfileImport.parseJson("[$entries]", settings)
        assertIs<ProfileParseOutcome.Failure>(outcome)
        assertTrue(outcome.message.contains("Too many entries"))
    }

    @Test
    fun `exactly 512 entries is accepted`() {
        val entries = (1..ProfileImport.MAX_ENTRIES)
            .joinToString(",") { """{ "id": "aprs.TncDataSpeed", "value": 0 }""" }
        val result = success(ProfileImport.parseJson("[$entries]", settings))
        assertEquals(ProfileImport.MAX_ENTRIES, result.rows.size)
    }

    // --- export round-trip ------------------------------------------------------

    @Test
    fun `export then import round-trips all 255 defaults`() {
        val defaults = settings.associate { it.id to it.defaultValue() }
        val json = ProfileExport.build(defaults, settings, "0.1.2-test", 4, now = "2026-12-20T10:00:00Z")
        assertTrue(json.contains("\"format\": \"thd75-profile\""))
        val result = success(ProfileImport.parseJson(json, settings))
        assertEquals(settings.size, result.rows.size)
        assertTrue(result.rows.all { it.error == null }, "round-trip errors: ${result.rows.filter { it.error != null }.map { it.error }}")
        for (row in result.rows) {
            val id = row.setting?.id ?: error("row without setting: ${row.key}")
            assertEquals(defaults[id], row.value, "round-trip mismatch for $id")
        }
    }

    @Test
    fun `export omits values missing from the map`() {
        val json = ProfileExport.build(
            values = mapOf("aprs.TncDataSpeed" to Value.Num(1)),
            settings = settings,
            appVersion = "test",
            catalogSchema = 4,
        )
        val result = success(ProfileImport.parseJson(json, settings))
        assertEquals(1, result.rows.size)
        assertEquals(Value.Num(1), result.rows[0].value)
    }

    // --- guard parity (VM-level rule, pure function) -----------------------------

    @Test
    fun `bt-off-over-bt guard parity`() {
        val off = mapOf("radio.BluetoothOnOff" to Value.Flag(false))
        val on = mapOf("radio.BluetoothOnOff" to Value.Flag(true))
        assertTrue(SettingsViewModel.isBtOffGuardBlocked("BT", off))
        assertTrue(!SettingsViewModel.isBtOffGuardBlocked("NONE", off)) // disconnected: no guard needed
        assertTrue(!SettingsViewModel.isBtOffGuardBlocked("BT", on))
        assertTrue(!SettingsViewModel.isBtOffGuardBlocked("BT", emptyMap()))
    }

    // --- direct coercion API sanity ------------------------------------------

    @Test
    fun `coerceValue rejects unsupported meta kind`() {
        val weird = CatalogSetting(
            id = "t.Weird",
            label = "Weird",
            category = "radio",
            type = "number",
            value = JsonPrimitive(0),
            meta = Meta(kind = "quantum"),
        )
        val res = ProfileImport.coerceValue(weird, kotlinx.serialization.json.JsonPrimitive(1))
        assertIs<ValidateResult.Err>(res)
    }

    @Test
    fun `buildJsonArray fixture options parse through optionList`() {
        // Guards the fixture style used by ValidationTest against regressions.
        val s = setting("gps.OperatingMode")
        assertEquals(listOf(0 to "Normal", 1 to "GPS Receiver"), s.optionList().map { it.raw to it.label })
    }
}