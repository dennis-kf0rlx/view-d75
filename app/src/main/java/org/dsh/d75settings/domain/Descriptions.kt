package org.dsh.d75settings.domain

import kotlinx.serialization.Serializable

/**
 * Per-setting manual description (what it does / how to set it), shipped as the
 * `descriptions.json` asset generated from docs/manual-descriptions-v2.json by
 * tools/make_descriptions_asset.py. `ref` pointers are deliberately not shipped.
 */
@Serializable
data class SettingDescription(
    val what: String = "",
    val input: String = "",
)

/** Parser for the bare `{settingId: {what, input}}` asset map. */
object DescriptionsParser {

    fun parse(text: String): Map<String, SettingDescription> =
        CatalogParser.json.decodeFromString(text)
}
