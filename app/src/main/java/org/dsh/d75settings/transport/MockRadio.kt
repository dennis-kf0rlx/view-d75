package org.dsh.d75settings.transport

import org.dsh.d75settings.domain.CatalogFile
import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.defaultValue
import org.dsh.d75settings.domain.fieldSize
import org.dsh.d75settings.domain.offsetInt

/**
 * MOCK transport (PLAN §3.3) — M1 has no radio, so this is an in-memory page image
 * seeded from the catalog defaults. It implements [RadioTransport] so M2/M3 can drop
 * in real transports without touching callers, and it carries failure-injection knobs
 * for exercising error paths. M1 does not call it for real reads/writes; the ViewModel
 * keeps its own in-memory committed values. It is seeded + unit-tested so the seam is
 * real, not decorative.
 */
class MockRadio(
    imageSize: Int = DefaultImageSize,
) : RadioTransport {

    override val name: String = "MOCK"

    /** The in-memory radio image. Grown by [seed] if the catalog needs more room. */
    var image: ByteArray = ByteArray(maxOf(imageSize, 1))
        private set

    /** Whether we are currently "in" settings mode. */
    var entered: Boolean = false
        private set

    private var sessionSeq: Long = 0

    /** Debug/fault injection: the next simulated verify (read-back) fails. */
    @Volatile
    var failNextVerify: Boolean = false

    /** Fault injection: the next [writePage] throws (bad-ACK / disconnect analog). */
    @Volatile
    var failNextWrite: Boolean = false

    /** Fault injection: short reads on the next [readPage] (truncated frame analog). */
    @Volatile
    var shortReadNext: Boolean = false

    /** Operation log for debugging/tests. Values are never logged — only op names. */
    private val _operations = mutableListOf<String>()
    val operations: List<String> get() = _operations.toList()

    /** (Re)seed the image from catalog defaults. Idempotent. */
    fun seed(catalog: CatalogFile) {
        val needed = catalog.settings.maxOfOrNull { requiredSizeFor(it) } ?: 0
        val size = maxOf(image.size, needed, MinImageSize)
        if (size != image.size) image = ByteArray(size)
        for (s in catalog.settings) {
            PageImage.applyValue(image, s, s.defaultValue())
        }
        _operations += "seed(${catalog.settings.size})"
    }

    override suspend fun enter(): Session {
        _operations += "enter"
        entered = true
        sessionSeq += 1
        return Session(sessionSeq, name)
    }

    override suspend fun readPage(page: Int): ByteArray {
        _operations += "readPage($page)"
        check(entered) { "readPage outside a settings session" }
        val full = PageImage.readPage(image, page)
        if (shortReadNext) {
            shortReadNext = false
            return full.copyOf(full.size / 2) // truncated frame
        }
        return full
    }

    override suspend fun writePage(page: Int, data: ByteArray) {
        _operations += "writePage($page)"
        check(entered) { "writePage outside a settings session" }
        if (failNextWrite) {
            failNextWrite = false
            error("MOCK write failure (injected)")
        }
        PageImage.writePage(image, page, data)
    }

    override suspend fun exit() {
        _operations += "exit"
        entered = false
    }

    private fun requiredSizeFor(s: CatalogSetting): Int {
        val off = s.offsetInt()
        return PageImage.pageOf(off + s.fieldSize()) * PageImage.PAGE_SIZE
    }

    companion object {
        const val MinImageSize = 0x2000 // 8 KiB
        const val DefaultImageSize = 0x20000 // 128 KiB — comfortably above catalog max offset
    }
}
