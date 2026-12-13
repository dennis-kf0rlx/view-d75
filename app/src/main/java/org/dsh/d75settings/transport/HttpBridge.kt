package org.dsh.d75settings.transport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.Value
import java.net.HttpURLConnection
import java.net.URL

/**
 * M2 read-only transport: read the current settings over HTTP from the existing
 * `settings-ui` server (which owns the USB/BT session to the radio).
 *
 * Endpoint contract (settings-ui/server.py):
 *   GET /api/read -> {model, firmware, values: {id: value}, readAt, settingsMode}
 *
 * Values are converted to the domain [Value] type using the catalog's setting type.
 * Write support (POST /api/apply) lands in M3.
 */
data class ApplyResult(
    val written: Int,
    val verified: Int,
    val settingsMode: Boolean,
    val values: Map<String, JsonElement>,
)

data class BridgeRead(
    val model: String,
    val firmware: String,
    val readAt: String,
    val values: Map<String, Value>,
)

object HttpBridge {

    /** M3: apply staged changes through the bridge (server does backup + read-back verify). */
    fun apply(baseUrl: String, changes: Map<String, Value>, confirmHighRisk: Boolean): ApplyResult {
        val url = URL(baseUrl.trimEnd('/') + "/api/apply")
        val arr = JsonArray(changes.map { (id, v) ->
            JsonObject(
                linkedMapOf(
                    "id" to JsonPrimitive(id),
                    "value" to when (v) {
                        is Value.Num -> JsonPrimitive(v.v)
                        is Value.Flag -> JsonPrimitive(v.v)
                        is Value.Text -> JsonPrimitive(v.v)
                    },
                )
            )
        })
        val body = JsonObject(
            linkedMapOf(
                "changes" to arr,
                "confirmHighRisk" to JsonPrimitive(confirmHighRisk),
            )
        ).toString().toByteArray(Charsets.UTF_8)
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 120_000
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        try {
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                .bufferedReader().use { it.readText() }
            if (code != 200) throw IllegalStateException("HTTP ${'$'}code: ${'$'}text")
            val root = Json.parseToJsonElement(text).jsonObject
            val vals = root["values"]?.jsonObject ?: JsonObject(emptyMap())
            return ApplyResult(
                written = root["written"]?.jsonPrimitive?.intOrNull ?: 0,
                verified = root["verified"]?.jsonPrimitive?.intOrNull ?: 0,
                settingsMode = root["settingsMode"]?.jsonPrimitive?.booleanOrNull ?: false,
                values = vals,
            )
        } finally {
            conn.disconnect()
        }
    }

    fun readAll(baseUrl: String, settings: List<CatalogSetting>): BridgeRead {
        val url = URL(baseUrl.trimEnd('/') + "/api/read")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 60_000
        conn.requestMethod = "GET"
        try {
            val code = conn.responseCode
            if (code != 200) throw IllegalStateException("HTTP $code from bridge")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = Json.parseToJsonElement(body).jsonObject
            val vals = root["values"]?.jsonObject ?: error("bridge response has no values object")
            val out = LinkedHashMap<String, Value>(settings.size)
            for (s in settings) {
                val el = vals[s.id] ?: continue
                out[s.id] = when (s.type) {
                    "toggle" -> Value.Flag(el.jsonPrimitive.booleanOrNull ?: false)
                    "select", "number" -> Value.Num(el.jsonPrimitive.intOrNull ?: 0)
                    else -> Value.Text(el.jsonPrimitive.contentOrNull ?: "")
                }
            }
            return BridgeRead(
                model = root["model"]?.jsonPrimitive?.contentOrNull ?: "",
                firmware = root["firmware"]?.jsonPrimitive?.contentOrNull ?: "",
                readAt = root["readAt"]?.jsonPrimitive?.contentOrNull ?: "",
                values = out,
            )
        } finally {
            conn.disconnect()
        }
    }
}
