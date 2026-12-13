package org.dsh.d75settings.transport

import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.fieldSize
import org.dsh.d75settings.domain.offsetInt
import org.dsh.d75settings.domain.optionList

/**
 * In-memory radio page image helpers. Pure byte-level logic mirroring the web
 * console's `apply_value` (and its decode inverse), so the MOCK image — and later
 * the real BT/HTTP transports — patch and read fields identically.
 */
object PageImage {

    const val PAGE_SIZE = 256

    fun pageCount(imageSize: Int): Int = (imageSize + PAGE_SIZE - 1) / PAGE_SIZE

    fun pageOf(byteOffset: Int): Int = byteOffset / PAGE_SIZE

    fun readPage(image: ByteArray, page: Int): ByteArray {
        val start = page * PAGE_SIZE
        require(start + PAGE_SIZE <= image.size) { "page $page beyond image" }
        return image.copyOfRange(start, start + PAGE_SIZE)
    }

    fun writePage(image: ByteArray, page: Int, data: ByteArray) {
        require(data.size == PAGE_SIZE) { "page write must be $PAGE_SIZE bytes" }
        val start = page * PAGE_SIZE
        require(start + PAGE_SIZE <= image.size) { "page $page beyond image" }
        data.copyInto(image, start)
    }

    /** Write [value] for [setting] into [image] at its offset (server.apply_value parity). */
    fun applyValue(image: ByteArray, setting: CatalogSetting, value: Value) {
        val off = setting.offsetInt()
        require(off + setting.fieldSize() <= image.size) { "setting ${setting.id} beyond image" }
        when (setting.meta.kind) {
            "bit" -> {
                val bit = setting.meta.bit ?: 0
                val b = image[off].toInt() and 0xFF
                val on = value is Value.Flag && value.v
                image[off] = (if (on) b or (1 shl bit) else b and (1 shl bit).inv()).toByte()
            }
            "bool" -> {
                image[off] = (if (value is Value.Flag && value.v) 1 else 0).toByte()
            }
            "byte" -> {
                val n = (value as? Value.Num)?.v ?: 0
                image[off] = (n and 0xFF).toByte()
            }
            "unsigned_le" -> {
                val n = (value as? Value.Num)?.v ?: 0
                val width = setting.meta.width ?: 2
                for (i in 0 until width) image[off + i] = ((n ushr (8 * i)) and 0xFF).toByte()
            }
            "fixed_string" -> {
                val length = setting.meta.length ?: setting.maxlength ?: 16
                val enc = setting.meta.encoding ?: "utf8"
                val bytes = encodeString((value as? Value.Text)?.v ?: "", enc)
                for (i in 0 until length) image[off + i] = if (i < bytes.size) bytes[i] else 0
            }
            else -> error("unsupported kind ${setting.meta.kind}")
        }
    }

    /** Decode [setting]'s value from [image] (inverse of [applyValue]). */
    fun readValue(image: ByteArray, setting: CatalogSetting): Value {
        val off = setting.offsetInt()
        return when (setting.meta.kind) {
            "bit" -> Value.Flag(((image[off].toInt() and 0xFF) shr (setting.meta.bit ?: 0)) and 1 == 1)
            "bool" -> Value.Flag(image[off].toInt() != 0)
            "byte" -> Value.Num(image[off].toInt() and 0xFF)
            "unsigned_le" -> {
                val width = setting.meta.width ?: 2
                var n = 0
                for (i in 0 until width) n = n or ((image[off + i].toInt() and 0xFF) shl (8 * i))
                Value.Num(n)
            }
            "fixed_string" -> {
                val length = setting.meta.length ?: setting.maxlength ?: 16
                val enc = setting.meta.encoding ?: "utf8"
                val buf = ByteArray(length)
                var end = length
                for (i in 0 until length) {
                    val b = image[off + i]
                    if (b == 0.toByte()) { end = i; break }
                    buf[i] = b
                }
                Value.Text(decodeString(buf.copyOf(end), enc))
            }
            else -> error("unsupported kind ${setting.meta.kind}")
        }
    }

    /** Select-option raw values present for a byte field (for label lookup). */
    fun optionRawValues(setting: CatalogSetting): List<Int> = setting.optionList().map { it.raw }

    private fun encodeString(text: String, encoding: String?): ByteArray {
        val cs = when (encoding?.lowercase()) {
            "memory_map", "utf8", "utf-8", "ascii", null, "" -> "UTF-8"
            "shift_jis", "shift-jis", "sjis" -> "Shift_JIS"
            else -> "UTF-8"
        }
        return runCatching { text.toByteArray(charset(cs)) }.getOrDefault(text.toByteArray())
    }

    private fun decodeString(bytes: ByteArray, encoding: String?): String {
        val cs = when (encoding?.lowercase()) {
            "memory_map", "utf8", "utf-8", "ascii", null, "" -> "UTF-8"
            "shift_jis", "shift-jis", "sjis" -> "Shift_JIS"
            else -> "UTF-8"
        }
        return runCatching { String(bytes, charset(cs)) }.getOrDefault(String(bytes))
    }
}
