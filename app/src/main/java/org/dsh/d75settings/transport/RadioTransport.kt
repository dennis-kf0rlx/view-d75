package org.dsh.d75settings.transport

/**
 * Transport-agnostic radio access seam (PLAN-D75-ANDROID.md §3–§4).
 *
 * M1 ships only [MockRadio]; M2 adds an HTTP-bridge transport and M4 a Bluetooth
 * SPP transport against this same interface. Keepalive is intentionally owned by a
 * session supervisor (not the UI) in later milestones, so it is not part of this seam.
 */
interface RadioTransport {

    /** Human-readable transport name for status displays / logs. */
    val name: String

    /** Enter settings (MCP) mode; returns a session handle. Single-attempt, no retry-loop. */
    suspend fun enter(): Session

    /** Read one 256-byte page (page index, not byte offset). */
    suspend fun readPage(page: Int): ByteArray

    /** Write one 256-byte page. */
    suspend fun writePage(page: Int, data: ByteArray)

    /** Release settings mode and close any underlying session. */
    suspend fun exit()
}

/** A handle on an established settings session. */
data class Session(val id: Long, val transportName: String)
