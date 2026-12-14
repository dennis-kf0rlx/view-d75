package org.dsh.d75settings.transport

import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.offsetInt

/**
 * Read the whole catalog over a [RadioTransport] into the 500,480-byte radio image
 * (1955 MCP pages), then decode each setting with the same field logic the writer uses.
 * Only pages that actually contain catalog fields are read.
 */
object RadioRead {

    const val IMAGE_SIZE = 500_480

    /** Read just the page holding one setting (single-item "Re-read from radio"). */
    suspend fun readOne(transport: RadioTransport, setting: CatalogSetting): Value {
        val page = setting.offsetInt() / PageImage.PAGE_SIZE
        val image = ByteArray(IMAGE_SIZE)
        transport.enter()
        try {
            PageImage.writePage(image, page, transport.readPage(page))
        } finally {
            transport.exit()
        }
        return PageImage.readValue(image, setting)
    }

    suspend fun readAll(transport: RadioTransport, settings: List<CatalogSetting>): Map<String, Value> {
        val pages = settings.map { it.offsetInt() / PageImage.PAGE_SIZE }.toSortedSet()
        val image = ByteArray(IMAGE_SIZE)
        transport.enter()
        try {
            for (page in pages) {
                PageImage.writePage(image, page, transport.readPage(page))
            }
        } finally {
            transport.exit()
        }
        return settings.associate { it.id to PageImage.readValue(image, it) }
    }
}
