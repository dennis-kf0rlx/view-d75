package org.dsh.d75settings.domain

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/**
 * Canonical profile export: all current values as `thd75-profile` v1 JSON.
 * Complete backup (every catalog setting, canonical raw values), not just
 * staged/changed ones. The output re-imports cleanly through [ProfileImport].
 *
 * `radio.firmware` is null: firmware version is not obtainable over the app's
 * SPP path today (documented limitation, docs/PLAN-profile-import.md §8).
 */
@OptIn(ExperimentalSerializationApi::class)
object ProfileExport {

    private val pretty = Json { prettyPrint = true; prettyPrintIndent = "  " }

    /**
     * Build the canonical profile JSON.
     *
     * @param values committed current values (id → value); settings missing from
     *   the map are omitted (defensive; normally all catalog ids are present).
     * @param settings catalog in export order.
     * @param appVersion app versionName, embedded in `description`.
     * @param catalogSchema catalog schema version shown in `radio`.
     * @param now ISO-8601 timestamp for `generated` (injectable for tests).
     */
    fun build(
        values: Map<String, Value>,
        settings: List<CatalogSetting>,
        appVersion: String,
        catalogSchema: Int,
        now: String = Instant.now().toString(),
    ): String {
        val root: JsonObject = buildJsonObject {
            put("format", ProfileImport.FORMAT_ID)
            put("version", ProfileImport.SUPPORTED_VERSION)
            put("generated", now)
            put("description", "Exported from TH-D75 Settings $appVersion")
            put(
                "radio",
                buildJsonObject {
                    put("model", "TH-D75")
                    put("firmware", JsonPrimitive(null))
                    put("catalogSchema", catalogSchema)
                },
            )
            put(
                "settings",
                buildJsonObject {
                    for (s in settings) {
                        val v = values[s.id] ?: continue
                        put(
                            s.id,
                            when (v) {
                                is Value.Num -> JsonPrimitive(v.v)
                                is Value.Flag -> JsonPrimitive(v.v)
                                is Value.Text -> JsonPrimitive(v.v)
                            },
                        )
                    }
                },
            )
        }
        return pretty.encodeToString(JsonObject.serializer(), root)
    }
}