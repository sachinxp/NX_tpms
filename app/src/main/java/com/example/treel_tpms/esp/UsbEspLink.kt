package com.example.treel_tpms.esp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.app.PendingIntent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Link to the ESP32 BLE adapter over USB-serial (CP210x / CH340 / CH9102 / FTDI / CDC).
 *
 * - While [start]ed it looks for a USB-serial device every few seconds, asks for USB permission,
 *   opens it and sends HELLO until the ESP32 answers with its NXTPMS-ESP32 ID (handshake).
 * - After the handshake it sends the configuration (sensor MAC list, or discovery settings).
 * - The ESP32 sends a heartbeat every 2 s. No frame for [LINK_TIMEOUT_MS] => link is closed and the
 *   search starts again. A heartbeat saying "configured=0" (ESP32 rebooted) re-sends the config.
 * - Everything except the serial IO thread runs on the main thread.
 */
@Singleton
class UsbEspLink @Inject constructor(
    @ApplicationContext private val appContext: Context
) {
    enum class State { STOPPED, SEARCHING, HANDSHAKING, CONNECTED }

    private val _state = MutableStateFlow(State.STOPPED)
    val state: StateFlow<State> = _state.asStateFlow()

    /** e.g. "NXTPMS-ESP32 fw 1.0.0" while connected, else null. */
    private val _info = MutableStateFlow<String?>(null)
    val info: StateFlow<String?> = _info.asStateFlow()

    /** Devices seen while discovery is active (scan screen). */
    private val _discovered = MutableStateFlow<List<EspDevice>>(emptyList())
    val discovered: StateFlow<List<EspDevice>> = _discovered.asStateFlow()

    /** Firmware flashing progress for the Settings dialog. */
    data class FlashUi(val running: Boolean = false, val percent: Int = 0, val message: String = "")
    private val _flash = MutableStateFlow(FlashUi())
    val flashState: StateFlow<FlashUi> = _flash.asStateFlow()
    @Volatile private var flashing = false

    /** Last bytes received from the adapter (printable), for diagnostics in the Settings dialog. */
    private val _raw = MutableStateFlow("")
    val rawTail: StateFlow<String> = _raw.asStateFlow()
    private val _crash = MutableStateFlow("")
    val crashInfo: StateFlow<String> = _crash.asStateFlow()
    private var allRx = ""
    private val _diag = MutableStateFlow("")
    /** Plain-text diagnostics: USB devices, open/close counts, RX statistics. */
    val diagInfo: StateFlow<String> = _diag.asStateFlow()
    private var rxBytes = 0L
    private var rxChunks = 0
    private var rxBoots = 0
    private var rxFrames = 0
    private var openCount = 0
    private var lastClose = "-"
    private var lastHex = ""

    /** Called on the main thread for every advertisement the ESP32 forwards. */
    @Volatile var onAdvertisement: ((EspAdv) -> Unit)? = null

    val isConnected: Boolean get() = _state.value == State.CONNECTED

    private val main = Handler(Looper.getMainLooper())
    private val usb = appContext.getSystemService(Context.USB_SERVICE) as UsbManager

    private var started = false
    private var port: UsbSerialPort? = null
    private var io: SerialInputOutputManager? = null
    private var device: UsbDevice? = null
    private val rx = StringBuilder()

    private var monitorMacs: List<String> = emptyList()
    private var monitorThrottleMs = 800
    private var discoveryMinLen: Int? = null
    private val found = LinkedHashMap<String, EspDevice>()

    private var lastProbeMs = 0L
    private var handshakeStartMs = 0L
    private var lastHelloMs = 0L
    private var lastRxMs = 0L
    private val permissionAskedMs = HashMap<String, Long>()

    // ------------------------------------------------------------------ public API

    fun start() {
        if (started) return
        started = true
        _state.value = State.SEARCHING
        val f = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
        }
        ContextCompat.registerReceiver(appContext, receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        lastProbeMs = 0
        main.post(tick)
    }

    fun stop() {
        if (!started) return
        started = false
        main.removeCallbacks(tick)
        runCatching { appContext.unregisterReceiver(receiver) }
        closeLink("stopped")
        _state.value = State.STOPPED
    }

    /** Sensors the ESP32 should forward (monitoring mode). Sent immediately if connected. */
    fun setMonitorConfig(macs: List<String>, throttleMs: Int = 800) {
        monitorMacs = macs.map { it.uppercase() }.distinct().take(16)
        monitorThrottleMs = throttleMs
        if (isConnected) sendConfig()
    }

    /** Scan-screen helper: ESP32 forwards every device with >= [minLen] bytes of manufacturer data
     *  (-1 = every device). Results appear in [discovered]. Monitoring keeps working (all devices
     *  are forwarded, the service filters them). */
    fun startDiscovery(minLen: Int = 1) {
        discoveryMinLen = minLen
        found.clear()
        _discovered.value = emptyList()
        if (isConnected) sendConfig()
    }

    fun stopDiscovery() {
        if (discoveryMinLen == null) return
        discoveryMinLen = null
        if (isConnected) sendConfig()
    }

    // ------------------------------------------------------------------ firmware flashing

    /**
     * Flash [image] to the ESP32 over the same USB cable (ROM bootloader, auto-reset via DTR/RTS).
     * [offset] 0x0 for a ".merged.bin", 0x10000 for an app-only ".ino.bin". Progress in [flashState].
     * Works even when the chip holds no/blank firmware (no handshake needed).
     */
    fun flashFirmware(image: ByteArray, offset: Int) {
        if (flashing) return
        flashing = true
        _flash.value = FlashUi(true, 0, "Preparing...")
        main.post { closeLink("flashing") }
        Thread {
            var p: UsbSerialPort? = null
            var fl: EspFlasher? = null
            try {
                Thread.sleep(400)                      // let the main thread release the port
                val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usb)
                val d = drivers.firstOrNull() ?: throw IllegalStateException("No USB-serial adapter found. Plug in the ESP32.")
                if (!usb.hasPermission(d.device)) {
                    main.post { requestPermission(d.device) }
                    throw IllegalStateException("USB permission needed: allow it in the popup, then try again.")
                }
                val conn = usb.openDevice(d.device) ?: throw IllegalStateException("Cannot open USB device.")
                val port = d.ports.first()
                port.open(conn)
                port.setParameters(115200, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                p = port
                val fp = object : FlashPort {
                    override fun write(data: ByteArray) {
                        var o = 0
                        while (o < data.size) {
                            val n = minOf(512, data.size - o)
                            port.write(data.copyOfRange(o, o + n), 3000); o += n
                        }
                    }
                    override fun read(buf: ByteArray, timeoutMs: Int) = port.read(buf, timeoutMs)
                    override fun setDtrRts(dtr: Boolean, rts: Boolean) {
                        runCatching { port.setDTR(dtr) }; runCatching { port.setRTS(rts) }
                    }
                    override fun setBaud(baud: Int) {
                        port.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                    }
                    override fun purge() { runCatching { port.purgeHwBuffers(true, true) } }
                }
                val flasher = EspFlasher(fp) { Log.i(TAG, it) }
                fl = flasher
                _flash.value = FlashUi(true, 0, "Entering bootloader...")
                if (!flasher.enterBootloader()) throw IllegalStateException(
                    "ESP32 did not enter download mode. Hold the BOOT button, press EN/RESET, release EN, then try again."
                )
                runCatching { flasher.changeBaud(460800) }
                _flash.value = FlashUi(true, 0, "Writing firmware...")
                flasher.flash(image, offset) { pct -> _flash.value = FlashUi(true, pct, "Writing firmware... $pct%") }
                flasher.reset()
                _flash.value = FlashUi(false, 100, "Written and verified OK. If the adapter does not restart by itself, tap the EN button once.")
            } catch (e: Exception) {
                Log.w(TAG, "flash failed: ${e.message}")
                _flash.value = FlashUi(false, 0, "Failed: ${e.message}")
            } finally {
                runCatching { fl?.reset() }          // always leave download mode (runs the flashed firmware)
                runCatching { p?.close() }
                flashing = false
                main.post { lastProbeMs = 0 }
            }
        }.also { it.name = "esp-flash" }.start()
    }

    /** Pulse EN (reset) on the ESP32 through DTR/RTS so it boots its firmware. */
    fun resetAdapter() {
        if (flashing) return
        flashing = true
        _flash.value = FlashUi(true, 0, "Resetting adapter...")
        main.post { closeLink("manual reset") }
        Thread {
            var p: UsbSerialPort? = null
            try {
                Thread.sleep(400)
                val d = UsbSerialProber.getDefaultProber().findAllDrivers(usb).firstOrNull()
                    ?: throw IllegalStateException("No USB-serial adapter found.")
                if (!usb.hasPermission(d.device)) throw IllegalStateException("USB permission needed.")
                val conn = usb.openDevice(d.device) ?: throw IllegalStateException("Cannot open USB device.")
                val port = d.ports.first()
                port.open(conn)
                port.setParameters(115200, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                p = port
                repeat(2) {
                    port.setDTR(false); port.setRTS(true); Thread.sleep(200)
                    port.setRTS(false); Thread.sleep(300)
                }
                _flash.value = FlashUi(false, 0, "Reset sent. Waiting for the adapter...")
            } catch (e: Exception) {
                _flash.value = FlashUi(false, 0, "Reset failed: ${e.message}")
            } finally {
                runCatching { p?.close() }
                flashing = false
                main.post { lastProbeMs = 0 }
            }
        }.also { it.name = "esp-reset" }.start()
    }

    // ------------------------------------------------------------------ periodic work

    private val tick = object : Runnable {
        override fun run() {
            if (!started) return
            if (flashing) { main.postDelayed(this, TICK_MS); return }   // port is busy being flashed
            val now = SystemClock.elapsedRealtime()
            if (now - lastDiagMs >= 2000) { lastDiagMs = now; updateDiag() }
            when (_state.value) {
                State.SEARCHING -> if (now - lastProbeMs >= PROBE_INTERVAL_MS) {
                    lastProbeMs = now
                    tryOpen()
                }
                State.HANDSHAKING -> {
                    if (now - handshakeStartMs > HANDSHAKE_TIMEOUT_MS) closeLink("no handshake answer")
                    else if (now - lastHelloMs >= HELLO_INTERVAL_MS) sendHello()
                }
                State.CONNECTED -> if (now - lastRxMs > LINK_TIMEOUT_MS) closeLink("heartbeat lost")
                State.STOPPED -> return
            }
            main.postDelayed(this, TICK_MS)
        }
    }

    private fun tryOpen() {
        val drivers = runCatching { UsbSerialProber.getDefaultProber().findAllDrivers(usb) }.getOrDefault(emptyList())
        for (d in drivers) {
            val dev = d.device
            if (!usb.hasPermission(dev)) {
                requestPermission(dev)
                continue
            }
            if (openDriver(d)) return
        }
    }

    private fun requestPermission(dev: UsbDevice) {
        val now = SystemClock.elapsedRealtime()
        val last = permissionAskedMs[dev.deviceName] ?: 0L
        if (last != 0L && now - last < PERMISSION_RETRY_MS) return
        permissionAskedMs[dev.deviceName] = now
        val pi = PendingIntent.getBroadcast(
            appContext, 0,
            Intent(ACTION_USB_PERMISSION).setPackage(appContext.packageName),
            PendingIntent.FLAG_MUTABLE
        )
        runCatching { usb.requestPermission(dev, pi) }
            .onFailure { Log.w(TAG, "USB permission request failed: ${it.message}") }
    }

    private fun openDriver(d: UsbSerialDriver): Boolean {
        val dev = d.device
        val conn = usb.openDevice(dev) ?: return false
        val p = d.ports.firstOrNull() ?: return false
        return try {
            p.open(conn)
            p.setParameters(BAUD, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            // keep the ESP32 out of reset / bootloader mode (auto-reset circuit uses DTR/RTS)
            runCatching { p.setDTR(false) }
            runCatching { p.setRTS(false) }
            val manager = SerialInputOutputManager(p, ioListener)
            manager.start()
            port = p
            io = manager
            device = dev
            rx.setLength(0)
            val now = SystemClock.elapsedRealtime()
            handshakeStartMs = now
            lastRxMs = now
            openCount++
            _state.value = State.HANDSHAKING
            Log.i(TAG, "opened ${dev.deviceName} (${"%04X:%04X".format(dev.vendorId, dev.productId)}), waiting for handshake")
            sendHello()
            true
        } catch (e: Exception) {
            Log.w(TAG, "open failed: ${e.message}")
            runCatching { p.close() }
            false
        }
    }

    private fun closeLink(reason: String) {
        if (port != null || io != null) Log.i(TAG, "closing link: $reason")
        lastClose = reason
        runCatching { io?.stop() }
        runCatching { port?.close() }
        io = null
        port = null
        device = null
        rx.setLength(0)
        _info.value = null
        if (started) {
            _state.value = State.SEARCHING
            lastProbeMs = SystemClock.elapsedRealtime()
        }
    }

    // ------------------------------------------------------------------ IO

    // Serial data is collected on the IO thread and handed to the main thread at most every 100 ms,
    // capped at 8 KB, so a noisy/garbage line can never flood the UI thread.
    private val pending = StringBuilder()
    private var drainScheduled = false
    private val drain = Runnable {
        val s: String
        synchronized(pending) { s = pending.toString(); pending.setLength(0); drainScheduled = false }
        if (s.isNotEmpty()) feed(s)
    }

    private val ioListener = object : SerialInputOutputManager.Listener {
        override fun onNewData(data: ByteArray) {
            val s = String(data, Charsets.ISO_8859_1)
            synchronized(pending) {
                pending.append(s)
                if (pending.length > 8192) pending.delete(0, pending.length - 8192)
                if (!drainScheduled) { drainScheduled = true; main.postDelayed(drain, 100) }
            }
        }

        override fun onRunError(e: Exception) {
            main.post { closeLink("io error: ${e.message}") }
        }
    }

    private fun write(frame: String) {
        runCatching { io?.writeAsync(frame.toByteArray(Charsets.US_ASCII)) }
    }

    private fun sendHello() {
        lastHelloMs = SystemClock.elapsedRealtime()
        write(NxProtocol.hello())
    }

    private fun sendConfig() {
        val cfg = discoveryMinLen?.let { EspConfig('D', DISCOVERY_THROTTLE_MS, it, emptyList()) }
            ?: EspConfig('F', monitorThrottleMs, 0, monitorMacs)
        write(NxProtocol.config(cfg))
    }

    private fun updateDiag() {
        val devs = runCatching {
            usb.deviceList.values.joinToString(" ; ") {
                "%04X:%04X %s".format(it.vendorId, it.productId, if (usb.hasPermission(it)) "perm-ok" else "NO-PERM")
            }
        }.getOrDefault("?").ifEmpty { "none" }
        val drv = runCatching { UsbSerialProber.getDefaultProber().findAllDrivers(usb).size }.getOrDefault(-1)
        _diag.value = "USB: $devs | drivers=$drv | opens=$openCount | lastClose=$lastClose | " +
            "rx=${rxBytes}B in $rxChunks chunks, boots=$rxBoots, frames=$rxFrames | hex: $lastHex"
    }

    private var lastPubMs = 0L
    private var lastDiagMs = 0L

    private fun feed(chunk: String) {
        if (io == null) return
        rxBytes += chunk.length; rxChunks++
        // cheap bookkeeping only; the (rarely read) diagnostics strings are throttled below
        if (chunk.contains("rst:0x")) rxBoots++
        val tail = chunk.takeLast(160)
        val printable = tail.map { if (it == '\n') '\u21B5' else if (it.code in 32..126) it else '.' }.joinToString("")
        allRx = (allRx + printable).takeLast(1200)
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastPubMs >= 400) {
            lastPubMs = nowMs
            lastHex = chunk.takeLast(12).map { "%02X".format(it.code and 0xFF) }.joinToString(" ")
            _raw.value = allRx.takeLast(160)
            if (_crash.value.length < 200) {
                val m = CRASH_RE.find(allRx)
                if (m != null) _crash.value = allRx.substring(maxOf(0, m.range.first - 10)).take(400)
            }
        }
        rx.append(chunk)
        while (true) {
            val i = rx.indexOf("\n")
            if (i < 0) break
            val line = rx.substring(0, i)
            rx.delete(0, i + 1)
            handleLine(line)
        }
        if (rx.length > 2048) rx.setLength(0)       // garbage without newline
    }

    private fun handleLine(line: String) {
        val f = NxProtocol.unframe(line) ?: return   // boot logs / corrupt frames are ignored
        rxFrames++
        lastRxMs = SystemClock.elapsedRealtime()
        // Any valid NX frame (HB / ADV / ID / ACK / PONG) proves this is our adapter: do not insist on
        // having seen the ID reply to HELLO (it may have been missed while the chip was booting).
        if (f.getOrNull(0) == "NX" && f.getOrNull(1) in setOf("ID", "HB", "ADV", "ACK", "PONG") &&
            _state.value != State.CONNECTED && _state.value != State.STOPPED) {
            if (_info.value == null) _info.value = "NXTPMS-ESP32"
            _state.value = State.CONNECTED
            Log.i(TAG, "ESP32 adapter connected (valid ${f[1]} frame, no ID handshake needed)")
            sendConfig()
        }
        when (f.getOrNull(1)) {
            "ID" -> if (f.size >= 5 && f[2] == NxProtocol.DEVICE_ID) {
                _info.value = "${f[2]} fw ${f[3]}"
                if (_state.value != State.CONNECTED) {
                    _state.value = State.CONNECTED
                    Log.i(TAG, "ESP32 adapter connected: ${f[2]} fw ${f[3]} proto ${f[4]}")
                    sendConfig()
                }
            }
            "HB" -> if (f.size >= 5 && f[4] == "0" && _state.value == State.CONNECTED) sendConfig()
            "ADV" -> NxProtocol.parseAdv(f)?.let { onAdv(it) }
            "ERR" -> Log.w(TAG, "ESP32 error: ${f.drop(2).joinToString(",")}")
        }
    }

    private fun onAdv(adv: EspAdv) {
        if (discoveryMinLen != null) {
            val old = found[adv.mac]
            found[adv.mac] = EspDevice(
                adv.mac,
                adv.name.ifEmpty { old?.name ?: "" },
                adv.rssi, adv.companyId, adv.payload, System.currentTimeMillis()
            )
            _discovered.value = found.values.toList()
        }
        onAdvertisement?.invoke(adv)
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION, UsbManager.ACTION_USB_DEVICE_ATTACHED -> main.post { lastProbeMs = 0 }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    @Suppress("DEPRECATION")
                    val d = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                    if (d != null && d == device) main.post { closeLink("USB device detached") }
                }
            }
        }
    }

    companion object {
        private const val TAG = "UsbEspLink"
        private val CRASH_RE = Regex("assert failed|Guru Meditation")
        const val ACTION_USB_PERMISSION = "com.example.treel_tpms.USB_PERMISSION"
        private const val BAUD = 115200
        private const val TICK_MS = 500L
        private const val PROBE_INTERVAL_MS = 3_000L
        private const val HELLO_INTERVAL_MS = 700L
        private const val HANDSHAKE_TIMEOUT_MS = 8_000L
        private const val LINK_TIMEOUT_MS = 6_500L
        private const val PERMISSION_RETRY_MS = 30_000L
        private const val DISCOVERY_THROTTLE_MS = 1_500
    }
}
