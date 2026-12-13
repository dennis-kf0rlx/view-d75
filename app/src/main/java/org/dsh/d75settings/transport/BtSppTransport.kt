package org.dsh.d75settings.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * M4 transport: Bluetooth Classic SPP (RFCOMM channel 2) carrying the same MCP
 * byte stream as the USB transport. Mirrors settings-ui/server.py McpSession:
 * entry `0M PROGRAM\r` (no leading CR), 5-byte page read + 261-byte response +
 * 0x06 handshake, 261-byte page write + 0x06 ack, `E` exit.
 *
 * Must be used off the main thread (callers use Dispatchers.IO).
 */
@SuppressLint("MissingPermission")
class BtSppTransport(
    private val adapter: BluetoothAdapter,
    private val deviceName: String = "TH-D75",
) : RadioTransport {

    override val name: String = "Bluetooth SPP"

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    private val spp: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    /** Bonded radio, by advertised name (fallback: first bonded BR/EDR device). */
    fun bondedRadio(): BluetoothDevice? {
        val bonded = adapter.bondedDevices ?: return null
        return bonded.firstOrNull { it.name == deviceName }
            ?: bonded.firstOrNull { it.type == BluetoothDevice.DEVICE_TYPE_CLASSIC }
    }

    override suspend fun enter(): Session {
        val dev = bondedRadio() ?: error("TH-D75 is not paired — pair it in Android Bluetooth settings")
        val sock = dev.createRfcommSocketToServiceRecord(spp).also { it.connect() }
        socket = sock
        input = sock.inputStream
        output = sock.outputStream
        // Entry: no leading CR (a leading CR makes the firmware answer '?\r' first).
        output!!.write("0M PROGRAM\r".toByteArray())
        output!!.flush()
        val deadline = System.currentTimeMillis() + 4_000
        val buf = StringBuilder()
        while (System.currentTimeMillis() < deadline) {
            val b = input!!.read()
            if (b < 0) break
            buf.append(b.toChar())
            if (buf.contains("0M\r")) return Session(dev.address.hashCode().toLong(), name)
        }
        error("MCP entry failed (got ${buf.toString().take(40)})")
    }

    override suspend fun readPage(page: Int): ByteArray {
        val out = output ?: error("not connected")
        val inp = input ?: error("not connected")
        out.write(byteArrayOf('R'.code.toByte(), (page shr 8).toByte(), page.toByte(), 0, 0))
        out.flush()
        val frame = ByteArray(261)
        var got = 0
        val deadline = System.currentTimeMillis() + 3_000
        while (got < frame.size) {
            val n = inp.read(frame, got, frame.size - got)
            if (n <= 0) {
                if (System.currentTimeMillis() > deadline) error("short read page $page ($got/261)")
                continue
            }
            got += n
        }
        if (frame[0] != 'W'.code.toByte() || frame[1] != (page shr 8).toByte() || frame[2] != page.toByte()) {
            error("bad page header for $page")
        }
        out.write(byteArrayOf(0x06)); out.flush()
        val ack = inp.read()
        if (ack != 0x06) error("bad read ack (0x${Integer.toHexString(ack)})")
        return frame.copyOfRange(5, 261)
    }

    override suspend fun writePage(page: Int, data: ByteArray) {
        require(data.size == 256) { "page write must be 256 bytes" }
        val out = output ?: error("not connected")
        val inp = input ?: error("not connected")
        val frame = ByteArray(261)
        frame[0] = 'W'.code.toByte()
        frame[1] = (page shr 8).toByte()
        frame[2] = page.toByte()
        data.copyInto(frame, 5)
        out.write(frame); out.flush()
        val deadline = System.currentTimeMillis() + 2_000
        while (System.currentTimeMillis() < deadline) {
            val b = inp.read()
            if (b == 0x06) return
            if (b < 0) break
        }
        error("no write ack for page $page")
    }

    override suspend fun exit() {
        runCatching { output?.write("E".toByteArray()); output?.flush() }
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        socket = null; input = null; output = null
    }
}
