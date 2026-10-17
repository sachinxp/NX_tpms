import com.example.treel_tpms.esp.*
import java.io.File

fun check(c: Boolean, m: String) { if (!c) { System.err.println("FAIL: $m"); kotlin.system.exitProcess(1) } }

fun main(args: Array<String>) {
    var n = 0
    File(args[0]).forEachLine { l ->
        if (l.isNotBlank() && !l.startsWith("#")) {
            val i = l.lastIndexOf('|'); val body = l.substring(0, i); val cs = l.substring(i + 1)
            check(NxProtocol.frame(body) == "\$$body*$cs\n", "frame $body")
            check(NxProtocol.unframe(NxProtocol.frame(body)) == body.split(','), "unframe $body")
            n++
        }
    }
    println("kotlin golden vectors ok: $n")
    check(NxProtocol.unframe("\$NX,PING*00") == null, "bad checksum")
    check(NxProtocol.unframe("ets Jun  8 2016 00:22:57") == null, "boot noise")
    check(NxProtocol.hello() == "\$NX,HELLO,1*65\n", "hello")
    check(NxProtocol.config(EspConfig('F', 1000, 0, listOf("aa:bb:cc:dd:ee:01", "AA:BB:CC:DD:EE:02"))) ==
        "\$NX,CFG,F,1000,0,AA:BB:CC:DD:EE:01;AA:BB:CC:DD:EE:02*37\n", "cfg")
    check(NxProtocol.config(EspConfig('D', 1500, -1, emptyList())) == "\$NX,CFG,D,1500,-1,*24\n", "cfg discover")
    val adv = NxProtocol.parseAdv(NxProtocol.unframe(
        "\$NX,ADV,AA:BB:CC:DD:EE:01,-67,004C,TPMS_1,0102030405060708090A0B0C0D0E0F101112131415161718*5E")!!)!!
    check(adv.mac == "AA:BB:CC:DD:EE:01" && adv.rssi == -67 && adv.companyId == 0x4C && adv.name == "TPMS_1", "adv fields")
    check(adv.payload.size == 24 && adv.payload[0].toInt() == 1 && adv.payload[23].toInt() == 0x18, "adv payload")
    val empty = NxProtocol.parseAdv(listOf("NX", "ADV", "AA:BB:CC:DD:EE:02", "-90", "0000", "", ""))!!
    check(empty.payload.isEmpty() && empty.name.isEmpty(), "empty adv")
    check(NxProtocol.parseAdv(listOf("NX", "ADV", "AA", "x", "0000", "", "")) == null, "bad rssi")
    check(NxProtocol.parseAdv(listOf("NX", "ADV", "AA", "-1", "0000", "", "ABC")) == null, "odd hex")
    println("kotlin protocol tests ok")
}
