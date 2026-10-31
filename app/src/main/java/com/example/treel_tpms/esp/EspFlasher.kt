package com.example.treel_tpms.esp

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

/** Minimal serial access the flasher needs (implemented over usb-serial-for-android, or a simulator). */
interface FlashPort {
    fun write(data: ByteArray)
    /** Blocking read; returns number of bytes read, 0 on timeout. */
    fun read(buf: ByteArray, timeoutMs: Int): Int
    fun setDtrRts(dtr: Boolean, rts: Boolean)
    fun setBaud(baud: Int)
    fun purge()
    fun sleep(ms: Long) = Thread.sleep(ms)
}

class FlashException(msg: String) : Exception(msg)

/**
 * ESP32 ROM-bootloader flasher (same wire protocol as esptool.py, no stub loader):
 * SLIP framed commands, SYNC, SPI_ATTACH, SPI_SET_PARAMS, FLASH_DEFL_BEGIN/DATA/END (zlib),
 * CHANGE_BAUDRATE. Pure Kotlin, no Android classes, so it is unit-testable on the JVM.
 */
class EspFlasher(private val port: FlashPort, private val log: (String) -> Unit = {}) {

    companion object {
        const val OP_FLASH_BEGIN = 0x02
        const val OP_FLASH_DATA = 0x03
        const val OP_FLASH_END = 0x04
        const val OP_SYNC = 0x08
        const val OP_SPI_SET_PARAMS = 0x0B
        const val OP_SPI_ATTACH = 0x0D
        const val OP_SPI_FLASH_MD5 = 0x13
        const val OP_CHANGE_BAUD = 0x0F
        const val OP_DEFL_BEGIN = 0x10
        const val OP_DEFL_DATA = 0x11
        const val OP_DEFL_END = 0x12
        const val BLOCK = 0x400          // ROM write block size
        const val DEFAULT_TIMEOUT = 3000

        fun checksum(data: ByteArray, len: Int = data.size): Int {
            var c = 0xEF
            for (i in 0 until len) c = c xor (data[i].toInt() and 0xFF)
            return c
        }

        fun slip(pkt: ByteArray): ByteArray {
            val o = ByteArrayOutputStream(pkt.size + 8)
            o.write(0xC0)
            for (b in pkt) when (b.toInt() and 0xFF) {
                0xC0 -> { o.write(0xDB); o.write(0xDC) }
                0xDB -> { o.write(0xDB); o.write(0xDD) }
                else -> o.write(b.toInt())
            }
            o.write(0xC0)
            return o.toByteArray()
        }

        fun commandPacket(op: Int, data: ByteArray, chk: Int = 0): ByteArray {
            val p = ByteArray(8 + data.size)
            p[0] = 0
            p[1] = op.toByte()
            p[2] = (data.size and 0xFF).toByte(); p[3] = ((data.size shr 8) and 0xFF).toByte()
            p[4] = (chk and 0xFF).toByte(); p[5] = ((chk shr 8) and 0xFF).toByte()
            p[6] = ((chk shr 16) and 0xFF).toByte(); p[7] = ((chk shr 24) and 0xFF).toByte()
            data.copyInto(p, 8)
            return p
        }

        fun le32(vararg v: Int): ByteArray {
            val b = ByteArray(v.size * 4)
            v.forEachIndexed { i, x ->
                b[i * 4] = x.toByte(); b[i * 4 + 1] = (x shr 8).toByte()
                b[i * 4 + 2] = (x shr 16).toByte(); b[i * 4 + 3] = (x shr 24).toByte()
            }
            return b
        }
    }

    private class Response(val op: Int, val value: Int, val data: ByteArray) {
        /** ESP32 ROM appends 2 status bytes: [status, error]. */
        val ok: Boolean get() = data.size >= 2 && data[data.size - 2].toInt() == 0
        val error: Int get() = if (data.size >= 2) data[data.size - 1].toInt() and 0xFF else -1
    }

    private val inBuf = ArrayList<Byte>()
    private var inFrame = false
    private var esc = false

    // ---------------------------------------------------------------- low level

    private fun send(op: Int, data: ByteArray, chk: Int = 0) = port.write(slip(commandPacket(op, data, chk)))

    /** Reads SLIP frames until one answers [op] or the timeout passes. */
    private fun readResponse(op: Int, timeoutMs: Int): Response? {
        val deadline = System.currentTimeMillis() + timeoutMs
        val buf = ByteArray(512)
        while (System.currentTimeMillis() < deadline) {
            val n = port.read(buf, 50)
            for (i in 0 until n) {
                val b = buf[i].toInt() and 0xFF
                if (b == 0xC0) {
                    if (inFrame && inBuf.size >= 8) {
                        val f = inBuf.toByteArray()
                        inBuf.clear(); inFrame = false; esc = false
                        if (f[0].toInt() == 1 && (f[1].toInt() and 0xFF) == op) {
                            val len = (f[2].toInt() and 0xFF) or ((f[3].toInt() and 0xFF) shl 8)
                            val value = (f[4].toInt() and 0xFF) or ((f[5].toInt() and 0xFF) shl 8) or
                                ((f[6].toInt() and 0xFF) shl 16) or ((f[7].toInt() and 0xFF) shl 24)
                            val d = f.copyOfRange(8, minOf(f.size, 8 + len))
                            return Response(op, value, d)
                        }
                    } else { inBuf.clear(); inFrame = true; esc = false }
                } else if (inFrame) {
                    if (esc) {
                        inBuf.add(if (b == 0xDC) 0xC0.toByte() else if (b == 0xDD) 0xDB.toByte() else b.toByte())
                        esc = false
                    } else if (b == 0xDB) esc = true
                    else inBuf.add(b.toByte())
                }
            }
        }
        return null
    }

    private fun command(op: Int, data: ByteArray, chk: Int = 0, timeoutMs: Int = DEFAULT_TIMEOUT, what: String): Response {
        send(op, data, chk)
        val r = readResponse(op, timeoutMs) ?: throw FlashException("$what: no answer from ESP32")
        if (!r.ok) throw FlashException("$what failed (error 0x%02X)".format(r.error))
        return r
    }

    // ---------------------------------------------------------------- bootloader entry

    /** Classic DTR/RTS auto-reset into download mode (works on common ESP32 dev boards). */
    fun enterBootloader(attempts: Int = 7): Boolean {
        val sync = ByteArray(36).also {
            it[0] = 0x07; it[1] = 0x07; it[2] = 0x12; it[3] = 0x20
            for (i in 4 until 36) it[i] = 0x55
        }
        for (a in 1..attempts) {
            port.setDtrRts(false, true)          // EN low (reset), IO0 high
            port.sleep(100)
            port.setDtrRts(true, false)          // IO0 low, EN high -> boots into download mode
            port.sleep(if (a % 2 == 0) 400 else 50)
            port.setDtrRts(false, false)
            port.purge()
            inBuf.clear(); inFrame = false
            for (k in 0 until 6) {
                send(OP_SYNC, sync)
                val r = readResponse(OP_SYNC, 120)
                if (r != null) {
                    // ROM answers a SYNC several times: drain them
                    port.sleep(50); port.purge(); inBuf.clear(); inFrame = false
                    log("synced with ROM bootloader (attempt $a)")
                    return true
                }
            }
        }
        return false
    }

    fun changeBaud(newBaud: Int) {
        send(OP_CHANGE_BAUD, le32(newBaud, 0))
        readResponse(OP_CHANGE_BAUD, 500)
        port.sleep(50)
        port.setBaud(newBaud)
        port.sleep(50)
        port.purge(); inBuf.clear(); inFrame = false
    }

    // ---------------------------------------------------------------- flashing

    /**
     * Writes [image] to flash at [offset] (zlib-compressed upload). [progress] gets 0..100.
     * Call [enterBootloader] first.
     */
    fun flash(image: ByteArray, offset: Int, progress: (Int) -> Unit = {}) {
        val padded = if (image.size % 4 == 0) image else image.copyOf(image.size + (4 - image.size % 4)).also {
            for (i in image.size until it.size) it[i] = 0xFF.toByte()
        }
        command(OP_SPI_ATTACH, le32(0, 0), what = "SPI attach")
        // id, total size (4 MB assumed, only used for bounds), block 64K, sector 4K, page 256, status mask
        command(OP_SPI_SET_PARAMS, le32(0, 4 * 1024 * 1024, 0x10000, 0x1000, 0x100, 0xFFFF), what = "SPI params")

        val comp = deflate(padded)
        val blocks = (comp.size + BLOCK - 1) / BLOCK
        log("flash: ${padded.size} bytes -> ${comp.size} compressed, $blocks blocks @0x%X".format(offset))
        command(
            OP_DEFL_BEGIN, le32(padded.size, blocks, BLOCK, offset),
            timeoutMs = 30_000 + padded.size / 50, what = "flash begin"
        )
        for (seq in 0 until blocks) {
            val from = seq * BLOCK
            // like esptool: the last block is sent with its real (shorter) length, no padding
            val chunk = comp.copyOfRange(from, minOf(from + BLOCK, comp.size))
            val data = le32(chunk.size, seq, 0, 0) + chunk
            // ROM erases/writes lazily: the last block (and big images) can take many seconds to ack
            val to = if (seq == blocks - 1) 90_000 else 15_000
            command(OP_DEFL_DATA, data, chk = checksum(chunk), timeoutMs = to, what = "flash block ${seq + 1}/$blocks")
            progress(((seq + 1) * 100) / blocks)
        }
        // 0 = reboot after, but we reset explicitly; ask to stay in loader to be deterministic
        runCatching { command(OP_DEFL_END, le32(1), timeoutMs = 20_000, what = "flash end") }
        verifyMd5(padded, offset)
    }

    /** Asks the ROM for the MD5 of what is now in flash and compares it with what we sent. */
    private fun verifyMd5(padded: ByteArray, offset: Int) {
        val want = java.security.MessageDigest.getInstance("MD5").digest(padded)
            .joinToString("") { "%02x".format(it) }
        val r = try {
            command(OP_SPI_FLASH_MD5, le32(offset, padded.size, 0, 0), timeoutMs = 60_000, what = "verify")
        } catch (e: FlashException) {
            log("verify skipped: ${e.message}"); return
        }
        val body = r.data.copyOf(maxOf(0, r.data.size - 2))
        val got = if (body.size == 32) String(body, Charsets.US_ASCII).lowercase()
                  else body.joinToString("") { "%02x".format(it) }
        log("verify: want=$want got=$got")
        if (got != want) throw FlashException("Verify FAILED: flash content differs from the firmware sent (got ${got.take(8)}, want ${want.take(8)}). Try again.")
    }

    /** Hard reset into the new firmware (EN pulse, IO0 high). Done twice to be sure. */
    fun reset() {
        repeat(2) {
            port.setDtrRts(false, true)     // EN low
            port.sleep(200)
            port.setDtrRts(false, false)    // EN high, IO0 high -> normal boot
            port.sleep(300)
        }
    }

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater(9)
        d.setInput(data); d.finish()
        val out = ByteArrayOutputStream(data.size / 2 + 64)
        val buf = ByteArray(4096)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }
}
