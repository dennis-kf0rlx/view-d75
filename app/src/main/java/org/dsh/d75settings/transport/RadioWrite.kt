package org.dsh.d75settings.transport

import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.offsetInt

/**
 * M4 write path over a [RadioTransport] (Bluetooth SPP): read the affected pages,
 * patch them with [PageImage.applyValue], write back only the changed pages, then
 * re-read and verify each changed field. Mirrors the safety shape of the web
 * console (changed-pages-only, read-back verify, `E` exit in finally).
 */
object RadioWrite {

    suspend fun apply(
        transport: RadioTransport,
        settings: List<CatalogSetting>,
        changes: Map<String, Value>,
    ): Int {
        val byId = settings.associateBy { it.id }
        val targets = changes.keys.mapNotNull { byId[it] }
        if (targets.isEmpty()) return 0
        val pages = targets.map { it.offsetInt() / PageImage.PAGE_SIZE }.toSortedSet()

        val image = ByteArray(RadioRead.IMAGE_SIZE)
        val before = HashMap<Int, ByteArray>()
        transport.enter()
        try {
            for (page in pages) {
                val data = transport.readPage(page)
                before[page] = data
                PageImage.writePage(image, page, data)
            }
            for (t in targets) PageImage.applyValue(image, t, changes.getValue(t.id))
            var written = 0
            for (page in pages) {
                val patched = PageImage.readPage(image, page)
                if (!patched.contentEquals(before[page])) {
                    transport.writePage(page, patched)
                    written++
                }
            }
            // Verify: re-read the written pages and compare each changed field.
            val verifyImage = ByteArray(RadioRead.IMAGE_SIZE)
            for (page in pages) PageImage.writePage(verifyImage, page, transport.readPage(page))
            for (t in targets) {
                val expected = changes.getValue(t.id)
                val actual = PageImage.readValue(verifyImage, t)
                if (!valuesEqual(expected, actual)) {
                    error("verify failed for ${t.id}: expected $expected, got $actual")
                }
            }
            return written
        } finally {
            transport.exit()
        }
    }

    private fun valuesEqual(a: Value, b: Value): Boolean = when {
        a is Value.Num && b is Value.Num -> a.v == b.v
        a is Value.Flag && b is Value.Flag -> a.v == b.v
        a is Value.Text && b is Value.Text -> a.v == b.v
        else -> false
    }
}
