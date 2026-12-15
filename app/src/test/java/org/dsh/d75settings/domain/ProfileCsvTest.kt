package org.dsh.d75settings.domain

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CSV profile import: header enforcement, RFC 4180 quoting (commas, escaped
 * quotes, embedded newlines), CRLF/blank-line tolerance, BOM stripping, and
 * string-value coercion through the same table as JSON.
 */
class ProfileCsvTest {

    private val settings: List<CatalogSetting> = run {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream("catalog.json")) {
            "catalog.json missing from test resources"
        }
        CatalogParser.parse(stream.bufferedReader().use { it.readText() }).settings
    }

    private fun success(outcome: ProfileParseOutcome): ProfileParseResult {
        assertIs<ProfileParseOutcome.Success>(outcome)
        return outcome.result
    }

    private fun failureMessage(outcome: ProfileParseOutcome): String {
        assertIs<ProfileParseOutcome.Failure>(outcome)
        return outcome.message
    }

    @Test
    fun `basic parse with header`() {
        val csv = """
            id,value
            aprs.MyCallsign,KF0RLX
            aprs.TncDataSpeed,9600
            gps.OperatingMode,Normal
        """.trimIndent()
        val result = success(ProfileCsv.parse(csv, settings))
        val byId = result.rows.associateBy { it.setting?.id }
        assertEquals(3, result.rows.size)
        assertEquals(Value.Text("KF0RLX"), byId["aprs.MyCallsign"]?.value)
        assertEquals(Value.Num(1), byId["aprs.TncDataSpeed"]?.value)
        assertEquals(Value.Num(0), byId["gps.OperatingMode"]?.value)
    }

    @Test
    fun `header is case-insensitive and space-tolerant`() {
        val result = success(ProfileCsv.parse(" ID , VALUE \naprs.MyCallsign,KF0RLX", settings))
        assertEquals(1, result.rows.size)
        assertEquals(Value.Text("KF0RLX"), result.rows[0].value)
    }

    @Test
    fun `missing header is a hard failure`() {
        val outcome = ProfileCsv.parse("aprs.MyCallsign,KF0RLX", settings)
        assertIs<ProfileParseOutcome.Failure>(outcome)
        assertTrue(failureMessage(outcome).contains("header"))
    }

    @Test
    fun `empty csv is a hard failure`() {
        assertIs<ProfileParseOutcome.Failure>(ProfileCsv.parse("", settings))
        assertIs<ProfileParseOutcome.Failure>(ProfileCsv.parse("\n\n  \n", settings))
    }

    @Test
    fun `quoted fields keep commas verbatim`() {
        val csv = "id,value\naprs.AutoReplyMessage,\"73 de KF0RLX, portable operation\""
        val result = success(ProfileCsv.parse(csv, settings))
        assertEquals(1, result.rows.size)
        assertEquals(Value.Text("73 de KF0RLX, portable operation"), result.rows[0].value)
    }

    @Test
    fun `doubled quotes inside quoted fields unescape`() {
        val csv = "id,value\naprs.AutoReplyMessage,\"He said \"\"hi\"\" to everyone\""
        val result = success(ProfileCsv.parse(csv, settings))
        assertEquals(Value.Text("He said \"hi\" to everyone"), result.rows[0].value)
    }

    @Test
    fun `quoted fields may contain newlines`() {
        val csv = "id,value\naprs.AutoReplyMessage,\"line1\nline2\""
        val result = success(ProfileCsv.parse(csv, settings))
        assertEquals(Value.Text("line1\nline2"), result.rows[0].value)
    }

    @Test
    fun `crlf line endings and blank lines are tolerated`() {
        val csv = "id,value\r\n\r\naprs.MyCallsign,KF0RLX\r\n\r\naprs.TncDataSpeed,9600\r\n"
        val result = success(ProfileCsv.parse(csv, settings))
        assertEquals(2, result.rows.size)
        assertEquals(Value.Text("KF0RLX"), result.rows[0].value)
        assertEquals(Value.Num(1), result.rows[1].value)
    }

    @Test
    fun `unquoted fields are trimmed quoted fields are not`() {
        val csv = "id,value\n  aprs.MyCallsign  ,   KF0RLX  \naprs.AutoReplyMessage,\"  spaced  \""
        val result = success(ProfileCsv.parse(csv, settings))
        assertEquals(Value.Text("KF0RLX"), result.rows[0].value)
        assertEquals(Value.Text("  spaced  "), result.rows[1].value)
    }

    @Test
    fun `final line without newline is parsed`() {
        val result = success(ProfileCsv.parse("id,value\naprs.TncDataSpeed,9600", settings))
        assertEquals(1, result.rows.size)
        assertEquals(Value.Num(1), result.rows[0].value)
    }

    @Test
    fun `utf-8 bom is stripped`() {
        val result = success(ProfileCsv.parse("\uFEFFid,value\naprs.MyCallsign,KF0RLX", settings))
        assertEquals(1, result.rows.size)
        assertEquals(Value.Text("KF0RLX"), result.rows[0].value)
    }

    @Test
    fun `values are coerced as strings through the shared table`() {
        val csv = """
            id,value
            radio.BluetoothOnOff,true
            gps.OperatingMode,Normal
            radio.GroupLink0,29
            aprs.MyCallsign,0123456789
        """.trimIndent()
        val result = success(ProfileCsv.parse(csv, settings))
        val rows = result.rows
        assertEquals(Value.Flag(true), rows[0].value) // "true" string → Flag
        assertNull(rows[0].error)
        assertEquals(Value.Num(0), rows[1].value) // select label
        assertEquals(Value.Num(29), rows[2].value) // integer string
        assertNotNull(rows[3].error) // over-length text
    }

    @Test
    fun `allowed-set miss is reported per row`() {
        val result = success(ProfileCsv.parse("id,value\nradio.GroupLink0,30", settings))
        assertEquals(1, result.rows.size)
        assertNotNull(result.rows[0].error)
        assertTrue(result.rows[0].error!!.contains("allowed"))
    }

    @Test
    fun `unknown ids and comment lines become error rows`() {
        val csv = """
            id,value
            aprs.NotASetting,1
            # not a comment — just an unknown id
        """.trimIndent()
        val result = success(ProfileCsv.parse(csv, settings))
        assertEquals(2, result.rows.size)
        assertTrue(result.rows.all { it.error != null })
    }

    @Test
    fun `wrong column count becomes an error row`() {
        val csv = "id,value\naprs.MyCallsign,KF0RLX,extra"
        val result = success(ProfileCsv.parse(csv, settings))
        assertEquals(1, result.rows.size)
        assertNotNull(result.rows[0].error)
        assertTrue(result.rows[0].error!!.contains("2 columns"))
    }

    @Test
    fun `duplicate ids make every occurrence an error row`() {
        val csv = """
            id,value
            aprs.MyCallsign,KF0RLX
            aprs.MyCallsign,NOCALL
        """.trimIndent()
        val result = success(ProfileCsv.parse(csv, settings))
        assertEquals(2, result.rows.size)
        assertTrue(result.rows.all { it.error != null && it.error.contains("Duplicate") })
    }

    @Test
    fun `entry cap is enforced`() {
        val body = (1..(ProfileImport.MAX_ENTRIES + 1)).joinToString("\n") { "aprs.TncDataSpeed,0" }
        val outcome = ProfileCsv.parse("id,value\n$body", settings)
        assertIs<ProfileParseOutcome.Failure>(outcome)
        assertTrue(failureMessage(outcome).contains("Too many entries"))
    }

    @Test
    fun `menu number keys work in csv too`() {
        // menu 901 is unique → radio.BacklightTimer.
        val result = success(ProfileCsv.parse("id,value\n901,5", settings))
        assertEquals(1, result.rows.size)
        assertEquals("radio.BacklightTimer", result.rows[0].setting?.id)
        assertEquals(Value.Num(5), result.rows[0].value)
    }

    @Test
    fun `rfc4180 reader unit checks`() {
        val recs = ProfileCsv.readRfc4180("a,b\r\nc,\"d,e\"\n\n\"f\"\"g\",h")
        assertEquals(3, recs.size)
        assertEquals(listOf("a", "b"), recs[0])
        assertEquals(listOf("c", "d,e"), recs[1])
        assertEquals(listOf("f\"g", "h"), recs[2])
    }
}