package org.dsh.d75settings.domain

import kotlinx.serialization.json.Json

/**
 * Catalog JSON parser. Lenient + ignore-unknown so a regenerated upstream catalog
 * with extra fields still loads; schema_version is checked by the caller (About).
 */
object CatalogParser {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(text: String): CatalogFile = json.decodeFromString<CatalogFile>(text)
}
