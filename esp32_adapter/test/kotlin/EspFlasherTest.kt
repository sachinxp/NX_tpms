import com.example.treel_tpms.esp.*
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

/** Simulated ESP32 ROM loader: decodes SLIP commands, answers like the real ROM, rebuilds the flash image. */
class SimRom(var syncAfterResets: Int = 2) : FlashPort {
    val rxFrom = ArrayList<Int>()          // bytes queued for the host
    var resets = 0; var lastDtr = false; var lastRts = false
    var inLoader = false
    var curBaud = 115200
    val flash = ByteArrayOutputStream()
    var flashOffset = -1; var expectBlocks = 0; var gotBlocks = 0
    val inf = Inflater()
    var badChecksum = false
    var baudChanged = 0
    private val acc = ArrayList<Byte>(); private var inF = false; private var esc = false
    val ops = ArrayList<Int>()

    override fun write(data: ByteArray) {
        for (x in data) {
            val b = x.toInt() and 0xFF
            if (b == 0xC0) {
                if (inF && acc.size >= 8) { handle(acc.toByteArray()); acc.clear(); inF = false } else { acc.clear(); inF = true }
            } else if (inF) {
                if (esc) { acc.add(if (b == 0xDC) 0xC0.toByte() else 0xDB.toByte()); esc = false }
                else if (b == 0xDB) esc = true else acc.add(x)
            }
        }
    }
    private fun reply(op: Int, value: Int = 0, status: Int = 0, err: Int = 0) {
        val body = byteArrayOf(status.toByte(), err.toByte())
        val pkt = ByteArray(8 + body.size)
        pkt[0] = 1; pkt[1] = op.toByte(); pkt[2] = body.size.toByte(); pkt[3] = 0
        pkt[4] = value.toByte(); pkt[5] = (value shr 8).toByte(); pkt[6] = (value shr 16).toByte(); pkt[7] = (value shr 24).toByte()
        body.copyInto(pkt, 8)
        for (b in EspFlasher.slip(pkt)) rxFrom.add(b.toInt() and 0xFF)
    }
    private fun u32(d: ByteArray, o: Int) = (d[o].toInt() and 0xFF) or ((d[o+1].toInt() and 0xFF) shl 8) or ((d[o+2].toInt() and 0xFF) shl 16) or ((d[o+3].toInt() and 0xFF) shl 24)
    private fun handle(f: ByteArray) {
        if (!inLoader) return
        val op = f[1].toInt() and 0xFF
        val len = (f[2].toInt() and 0xFF) or ((f[3].toInt() and 0xFF) shl 8)
        val chk = u32(f, 4)
        val d = f.copyOfRange(8, 8 + len)
        ops.add(op)
        when (op) {
            EspFlasher.OP_SYNC -> { check(len == 36 && d[0].toInt() == 7 && d[4].toInt() == 0x55); repeat(3) { reply(op) } }
            EspFlasher.OP_SPI_ATTACH, EspFlasher.OP_SPI_SET_PARAMS -> reply(op)
            EspFlasher.OP_CHANGE_BAUD -> { reply(op); baudChanged = u32(d, 0) }
            EspFlasher.OP_DEFL_BEGIN -> { flashOffset = u32(d, 12); expectBlocks = u32(d, 4); check(u32(d, 8) == 0x400); reply(op) }
            EspFlasher.OP_DEFL_DATA -> {
                val dl = u32(d, 0); val chunk = d.copyOfRange(16, 16 + dl)
                if (EspFlasher.checksum(chunk) != chk) { badChecksum = true; reply(op, status = 1, err = 7); return }
                check(u32(d, 4) == gotBlocks)
                inf.setInput(chunk); val buf = ByteArray(8192)
                while (!inf.needsInput() && !inf.finished()) { val n = inf.inflate(buf); if (n == 0) break; flash.write(buf, 0, n) }
                gotBlocks++; reply(op)
            }
            EspFlasher.OP_DEFL_END -> reply(op)
            else -> reply(op, status = 1, err = 5)
        }
    }
    override fun read(buf: ByteArray, timeoutMs: Int): Int {
        var n = 0
        while (n < buf.size && rxFrom.isNotEmpty()) buf[n++] = rxFrom.removeAt(0).toByte()
        return n
    }
    override fun setDtrRts(dtr: Boolean, rts: Boolean) {
        // EN low (rts) then released with IO0 low (dtr) = download mode
        if (lastRts && !rts && dtr) { resets++; if (resets >= syncAfterResets) inLoader = true }
        lastDtr = dtr; lastRts = rts
    }
    override fun setBaud(baud: Int) { curBaud = baud }
    override fun purge() { rxFrom.clear() }
    override fun sleep(ms: Long) {}
}

fun main() {
    val rnd = java.util.Random(7)
    // image with FF padding, runs, 0xC0/0xDB bytes (SLIP escapes) and random data
    val img = ByteArray(300_000) { 0xFF.toByte() }
    for (i in 0x1000 until 0x9000) img[i] = rnd.nextInt(256).toByte()
    for (i in 0x10000 until 0x30000) img[i] = (if (i % 7 == 0) 0xC0 else if (i % 11 == 0) 0xDB else rnd.nextInt(256)).toByte()

    val rom = SimRom(syncAfterResets = 3)
    val fl = EspFlasher(rom) { println("log: $it") }
    check(fl.enterBootloader()) { "sync failed" }
    check(rom.resets == 3) { "resets=${rom.resets}" }
    fl.changeBaud(460800); check(rom.curBaud == 460800 && rom.baudChanged == 460800)
    var last = 0
    fl.flash(img, 0x0) { last = it }
    check(last == 100)
    val got = rom.flash.toByteArray()
    check(got.size == img.size) { "size ${got.size} != ${img.size}" }
    check(got.contentEquals(img)) { "image mismatch" }
    check(!rom.badChecksum)
    println("ops: " + rom.ops.distinct().map { "0x%02X".format(it) })

    // odd-length image gets padded with 0xFF
    val rom2 = SimRom(1); val f2 = EspFlasher(rom2)
    check(f2.enterBootloader()); f2.flash(byteArrayOf(1, 2, 3, 4, 5), 0x10000)
    check(rom2.flash.toByteArray().contentEquals(byteArrayOf(1, 2, 3, 4, 5, -1, -1, -1))) { "pad" }
    check(rom2.flashOffset == 0x10000)

    // never enters loader -> sync fails cleanly
    val rom3 = SimRom(99); check(!EspFlasher(rom3).enterBootloader(attempts = 3))
    println("EspFlasher tests OK")
}
