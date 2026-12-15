package org.dsh.d75settings.domain

import kotlinx.serialization.json.JsonPrimitive

/**
 * Profile import (CSV) — phase 2. Strict `id,value` header, RFC 4180 quoting,
 * UTF-8 BOM tolerated, CRLF tolerated, blank lines skipped, no comment syntax
 * (a `#` line is just an unknown-id error row — explicit, never guessed).
 *
 * Values arrive as strings and go through the exact same coercion table as
 * JSON strings ([ProfileImport.coerceValue]), so behaviour is identical.
 */
object ProfileCsv {

    /** Parse CSV profile text against [settings]. */
    fun parse(text: String, settings: List<CatalogSetting>): ProfileParseOutcome {
        // Strip a leading UTF-8 BOM defensively (the VM strips it too).
        val body = if (text.startsWith("\uFEFF")) text.substring(1) else text
        val records = readRfc4180(body)
        if (records.isEmpty()) {
            return ProfileParseOutcome.Failure("CSV is empty — expected an `id,value` header.")
        }
        val header = records.first()
        val ok = header.size == 2 &&
            header[0].trim().equals("id", ignoreCase = true) &&
            header[1].trim().equals("value", ignoreCase = true)
        if (!ok) {
            return ProfileParseOutcome.Failure("Missing header `id,value` as the first line.")
        }
        val rows = records.drop(1)
        if (rows.size > ProfileImport.MAX_ENTRIES) {
            return ProfileParseOutcome.Failure(
                "Too many entries (${rows.size}); limit is ${ProfileImport.MAX_ENTRIES}.",
            )
        }
        val resultRows = mutableListOf<ProfileRow>()
        val entries = mutableListOf<Pair<String, String>>()
        for ((i, rec) in rows.withIndex()) {
            if (rec.size != 2) {
                resultRows += ProfileRow("#${i + 2}", null, null, "Line ${i + 2}: expected 2 columns (id,value).")
                continue
            }
            entries += rec[0] to rec[1]
        }
        // Values are strings: reuse the JSON string coercion path verbatim.
        val coerced = ProfileImport.buildRows(
            entries.map { (k, v) -> k to JsonPrimitive(v) },
            settings,
        )
        resultRows += coerced
        return ProfileParseOutcome.Success(ProfileParseResult(rows = resultRows))
    }

    /**
     * Minimal RFC 4180 reader: double-quoted fields (with `""` escapes) may
     * contain commas and newlines; unquoted fields are trimmed. Fully blank
     * lines are skipped; CRLF and LF both end a record.
     */
    internal fun readRfc4180(text: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        var field = StringBuilder()
        var fieldQuoted = false // a field opened with a quote keeps its content verbatim
        var record = mutableListOf<String>()
        var inQuotes = false
        var i = 0

        fun flushField() {
            record += if (fieldQuoted) field.toString() else field.toString().trim()
            field = StringBuilder()
            fieldQuoted = false
        }
        fun flushRecord() {
            flushField()
            if (record.any { it.isNotBlank() }) records += record
            record = mutableListOf()
        }

        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes -> when {
                    c == '"' -> {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            field.append('"')
                            i++ // escaped quote
                        } else {
                            inQuotes = false
                        }
                    }
                    else -> field.append(c)
                }
                c == '"' && field.isEmpty() -> {
                    inQuotes = true
                    fieldQuoted = true
                }
                c == ',' -> flushField()
                c == '\r' -> { /* CRLF: the \n ends the record; lone \r ignored */ }
                c == '\n' -> flushRecord()
                else -> field.append(c)
            }
            i++
        }
        // Flush a trailing record without a final newline.
        if (field.isNotEmpty() || record.isNotEmpty() || fieldQuoted) flushRecord()
        return records
    }
}