package com.example.treel_tpms.service

import android.app.*
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.treel_tpms.MainActivity
import com.example.treel_tpms.alarm.AlarmEngine
import com.example.treel_tpms.alarm.AlarmState
import com.example.treel_tpms.alarm.SnoozeManager
import com.example.treel_tpms.alarm.SoundPlayer
import com.example.treel_tpms.alarm.SpeechAnnouncer
import com.example.treel_tpms.ble.PacketParser
import com.example.treel_tpms.ble.SensorReading
import com.example.treel_tpms.data.datastore.AlarmConfigStore
import com.example.treel_tpms.data.datastore.PacketConfigStore
import com.example.treel_tpms.data.datastore.SettingsDataStore
import com.example.treel_tpms.data.db.entities.SensorConfigEntity
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.esp.UsbEspLink
import com.example.treel_tpms.repository.SensorConfigRepository
import com.example.treel_tpms.repository.SensorRepository
import com.example.treel_tpms.trip.TripDetector
import com.example.treel_tpms.ui.overlay.TpmsOverlayManager
import com.example.treel_tpms.ui.widget.car.TpmsCarWidgetUpdater
import com.example.treel_tpms.ui.widget.car.TpmsWidgetState
import com.example.treel_tpms.ui.widget.car.TyreSlot
import com.example.treel_tpms.ui.widget.car.TyreStatus
import com.example.treel_tpms.watchdog.SensorState
import com.example.treel_tpms.watchdog.SensorTimeoutWatchdog
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BleMonitorService : Service() {

    @Inject lateinit var packetParser: PacketParser
    @Inject lateinit var sensorRepository: SensorRepository
    @Inject lateinit var configRepository: SensorConfigRepository
    @Inject lateinit var packetConfigStore: PacketConfigStore
    @Inject lateinit var alarmConfigStore: AlarmConfigStore
    @Inject lateinit var settingsDataStore: SettingsDataStore
    @Inject lateinit var watchdog: SensorTimeoutWatchdog
    @Inject lateinit var alarmEngine: AlarmEngine
    @Inject lateinit var snoozeManager: SnoozeManager
    @Inject lateinit var soundPlayer: SoundPlayer
    @Inject lateinit var tripDetector: TripDetector
    @Inject lateinit var speechAnnouncer: SpeechAnnouncer
    @Inject lateinit var espLink: UsbEspLink

    private var bluetoothAdapter: BluetoothAdapter? = null
    private val CHANNEL_ID = "TPMS_MONITOR_CHANNEL"
    private val NOTIFICATION_ID = 101
    private var isServiceRunning = false
    private var lastNotificationText = ""
    private var nativeScanning = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    private var sensorConfigs = listOf<SensorConfigEntity>()
    private var mutedSensors = emptySet<String>()
    private var configsInitialized = false
    private var announcedStartup = false
    private var monitorStartMs = 0L
    private val startupGraceMs = 12_000L
    private val handler = Handler(Looper.getMainLooper())

    /** True for a short window after monitoring (re)starts — suppresses spurious alarms. */
    private fun inStartupGrace() = System.currentTimeMillis() - monitorStartMs < startupGraceMs

    /** Fallback: announce status after the grace window even if some sensors are silent. */
    private val announceRunnable = Runnable { announceStartupStatus(force = true) }
    
    companion object {
        const val ACTION_STOP = "com.example.treel_tpms.STOP_SERVICE"
    }

    private val notificationRefreshTicker = object : Runnable {
        override fun run() {
            ensureSource()
            updateNotificationWithLatestData()
            pushWidget(force = true)
            handler.postDelayed(this, 10_000)
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val scanRecord = result.scanRecord
            val manufacturerData = scanRecord?.manufacturerSpecificData?.let {
                if (it.size() > 0) it.valueAt(0) else null
            } ?: scanRecord?.getManufacturerSpecificData(0x0000)
            handleAdvertisement(result.device.address, result.rssi, manufacturerData)
        }
    }

    /**
     * Common entry for advertisements from either source: the phone's own BLE scan
     * ([scanCallback]) or the ESP32 USB adapter ([UsbEspLink]). [manufacturerData] is the
     * manufacturer payload without the 2-byte company id.
     */
    private fun handleAdvertisement(address: String, rssi: Int, manufacturerData: ByteArray?) {
        // Match device with registered configuration in DB
        val config = sensorConfigs.find { it.sensorMac.equals(address, ignoreCase = true) }
        if (config == null || !config.enabled) return

        val parsedData = packetParser.parse(manufacturerData)
        if (parsedData != null) {
            val (pressure, temp) = parsedData
            val mac = config.sensorMac

            val reading = SensorReading(
                sensorMac = mac,
                tyrePosition = config.tyrePosition,
                pressurePsi = pressure,
                tempC = temp,
                batteryPct = 100,
                rssi = rssi
            )

            sensorRepository.updateReading(reading)
            watchdog.updateSeen(mac)
            tripDetector.onReadingReceived(reading)

            evaluateAlarms(mac, reading)
            announceStartupStatus(force = false)
            pushWidget()
        }
    }

    // ---- "no signal" (timed-out sensor) alerts: short, once per outage, never continuous ----
    private val deadAlerted = mutableSetOf<String>()
    private val stopDeadSound = Runnable {
        val states = sensorRepository.sensorStates.value
        val realAlarm = sensorRepository.alarmStates.value.any {
            it.value == AlarmState.TRIGGERED && it.key !in mutedSensors && states[it.key] != SensorState.DEAD
        }
        if (!realAlarm) soundPlayer.stopSound()
    }

    @Volatile private var deadBeepUntilMs = 0L

    private fun deadAlert(mac: String) {
        if (!deadAlerted.add(mac)) return          // already alerted for this outage
        deadBeepUntilMs = System.currentTimeMillis() + 6_000
        soundPlayer.playAlarmSound()
        handler.removeCallbacks(stopDeadSound)
        handler.postDelayed(stopDeadSound, 6_000)
    }

    private fun evaluateAlarms(mac: String, reading: SensorReading) {
        val sensorState = sensorRepository.sensorStates.value[mac] ?: SensorState.ACTIVE
        val rawAlarmState = alarmEngine.evaluate(reading, sensorState)
        
        val finalAlarmState = if (snoozeManager.isSnoozed(mac)) {
            AlarmState.SNOOZED
        } else {
            rawAlarmState
        }
        
        sensorRepository.updateAlarm(mac, finalAlarmState)

        val isMuted = mac in mutedSensors
        val isDead = sensorState == SensorState.DEAD
        if (!isDead) deadAlerted.remove(mac)
        if (finalAlarmState == AlarmState.TRIGGERED && !isMuted && !inStartupGrace()) {
            // A silent/timed-out sensor beeps ONCE (a few seconds) instead of ringing until it speaks again.
            if (isDead) deadAlert(mac) else soundPlayer.playAlarmSound()
        } else {
            val anyTriggered = sensorRepository.alarmStates.value.any { it.value == AlarmState.TRIGGERED && it.key !in mutedSensors }
            if (!anyTriggered) soundPlayer.stopSound()
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Head units may have no Bluetooth at all: the adapter is then null and the ESP32 USB adapter is used.
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothAdapter = bluetoothManager?.adapter
        createNotificationChannel()
        
        // Dynamic Config: Observe sensor assignments. When the configuration changes
        // (after the initial load), restart the monitoring engine.
        serviceScope.launch {
            configRepository.getAllConfigs().collectLatest {
                sensorConfigs = it
                pushEspConfig()
                if (configsInitialized) {
                    restartMonitoring()
                } else {
                    configsInitialized = true
                }
            }
        }

        // Dynamic Packet Parser Config
        serviceScope.launch {
            packetConfigStore.config.collectLatest {
                packetParser.updateConfig(it)
            }
        }

        // Dynamic Alarm Config (thresholds, snooze, delay)
        serviceScope.launch {
            alarmConfigStore.config.collectLatest { config ->
                alarmEngine.updateConfig(config)
                snoozeManager.snoozeDurationMs = config.snoozeMin * 60 * 1000L
            }
        }

        // Dynamic Settings (timeout thresholds + muted sensors)
        serviceScope.launch {
            settingsDataStore.settingsFlow.collectLatest { settings ->
                watchdog.staleThresholdMs = settings.warningThresholdMin * 60 * 1000L
                watchdog.deadTimeoutMs = settings.deadTimeoutMin * 60 * 1000L
                mutedSensors = settings.mutedSensors
            }
        }

        // Snooze / clear must silence the sound immediately, not only when the next reading arrives
        // (with sensors that report rarely that could be many minutes).
        serviceScope.launch {
            sensorRepository.alarmStates.collect { alarms ->
                val states = sensorRepository.sensorStates.value
                val realAlarm = alarms.any {
                    it.value == AlarmState.TRIGGERED && it.key !in mutedSensors && states[it.key] != SensorState.DEAD
                }
                if (!realAlarm && System.currentTimeMillis() >= deadBeepUntilMs) soundPlayer.stopSound()
            }
        }

        // ESP32 USB adapter plugged in / removed -> switch between it and the phone's own Bluetooth
        serviceScope.launch {
            espLink.state.collectLatest { ensureSource() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        TpmsOverlayManager.setServiceRunning(applicationContext, true)
        if (!isServiceRunning) {
            isServiceRunning = true
            try {
                val notification = createNotification("Monitoring NX TPMS Sensors...")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            } catch (e: Exception) {
                Log.e("BleMonitorService", "Foreground start failed: ${e.message}")
                stopSelf()
                return START_NOT_STICKY
            }

            // Fresh start: clear any stale watchdog timestamps (avoids an instant DEAD
            // alarm on app restart) and arm the startup grace + announcement.
            monitorStartMs = System.currentTimeMillis()
            announcedStartup = false
            watchdog.reset()
            startWatchdogWorker()
            espLink.onAdvertisement = { adv -> handleAdvertisement(adv.mac, adv.rssi, adv.payload) }
            espLink.start()
            pushEspConfig()
            ensureSource()
            handler.post(notificationRefreshTicker)
            // Announcement: if every sensor reports, we announce early (in the scan
            // callback). Otherwise this fallback fires at the dead timeout and reports
            // which sensors are still silent.
            handler.removeCallbacks(announceRunnable)
            handler.postDelayed(announceRunnable, watchdog.deadTimeoutMs)
        }
        return START_STICKY
    }

    private fun startWatchdogWorker() {
        watchdog.start { mac, state ->
            sensorRepository.updateState(mac, state)
            val readings = sensorRepository.sensorReadings.value
            readings[mac]?.let { reading ->
                evaluateAlarms(mac, reading)
            } ?: run {
                // Sensor went dead but never produced a reading this session — show it,
                // but only sound the alarm after the startup grace window.
                if (state == SensorState.DEAD) {
                    sensorRepository.updateAlarm(mac, AlarmState.TRIGGERED)
                    if (!inStartupGrace() && mac !in mutedSensors) deadAlert(mac)
                }
            }
            pushWidget()
        }
    }

    /** Restart the BLE scan + watchdog after a sensor configuration change. */
    private fun restartMonitoring() {
        if (!isServiceRunning) return
        Log.i("BleMonitorService", "Sensor config changed — restarting monitoring engine")
        stopNativeScan()
        watchdog.reset()
        deadAlerted.clear()
        announcedStartup = false
        monitorStartMs = System.currentTimeMillis()
        pushEspConfig()
        ensureSource()
        handler.removeCallbacks(announceRunnable)
        handler.postDelayed(announceRunnable, watchdog.deadTimeoutMs)
    }

    /**
     * Announce the overall tyre status by voice (once per monitoring start).
     *
     * Called on every reading: announces early as soon as all configured sensors have
     * reported. If some are still silent when the grace window ends, [force] is true and
     * we announce anyway, reporting the silent ones as "no signal".
     */
    private fun announceStartupStatus(force: Boolean) {
        if (announcedStartup) return
        val active = sensorConfigs.filter { it.enabled }
        if (active.isEmpty()) return
        val readings = sensorRepository.sensorReadings.value
        val allReported = active.all { readings.containsKey(it.sensorMac) }
        if (!allReported && !force) return

        announcedStartup = true
        val alarms = sensorRepository.alarmStates.value
        val states = sensorRepository.sensorStates.value
        val problems = active.mapNotNull { c ->
            val pos = positionSpeech(c.tyrePosition)
            when {
                !readings.containsKey(c.sensorMac) -> "$pos has no signal"
                states[c.sensorMac] == SensorState.DEAD -> "$pos has no signal"
                alarms[c.sensorMac] == AlarmState.TRIGGERED -> "$pos has an alarm"
                states[c.sensorMac] == SensorState.WARNING -> "$pos warning"
                else -> null
            }
        }
        val message = if (problems.isEmpty()) {
            "All tyres are healthy."
        } else {
            "Attention. " + problems.joinToString(". ") + "."
        }
        speechAnnouncer.announce(message)
    }

    // ---- Home-screen / car-launcher widgets (2x2 and 3x2) ----

    private fun widgetSlot(position: TyrePosition): TyreSlot {
        val cfg = sensorConfigs.firstOrNull { it.tyrePosition == position && it.enabled } ?: return TyreSlot()
        val reading = sensorRepository.sensorReadings.value[cfg.sensorMac] ?: return TyreSlot()
        val state = sensorRepository.sensorStates.value[cfg.sensorMac]
        val alarm = sensorRepository.alarmStates.value[cfg.sensorMac]
        val status = when {
            state == SensorState.DEAD -> TyreStatus.NO_DATA
            alarm == AlarmState.TRIGGERED -> TyreStatus.ALARM
            alarm == AlarmState.SNOOZED || state == SensorState.WARNING -> TyreStatus.WARNING
            else -> TyreStatus.OK
        }
        return TyreSlot(
            pressurePsi = reading.pressurePsi,
            tempC = reading.tempC.toFloat(),
            batteryPct = null, // service currently hard-codes 100%, so don't display a fake value
            status = status
        )
    }

    /** Push the latest readings to the widgets. [stale] = mark as "no signal" (used on shutdown). */
    private fun pushWidget(force: Boolean = false, stale: Boolean = false) {
        try {
            val state = TpmsWidgetState(
                frontLeft = widgetSlot(TyrePosition.FRONT_LEFT),
                frontRight = widgetSlot(TyrePosition.FRONT_RIGHT),
                rearLeft = widgetSlot(TyrePosition.REAR_LEFT),
                rearRight = widgetSlot(TyrePosition.REAR_RIGHT),
                spare = widgetSlot(TyrePosition.SPARE),
                updatedAtMs = if (stale) 1L else System.currentTimeMillis()
            )
            TpmsCarWidgetUpdater.push(applicationContext, state, force)
        } catch (e: Exception) {
            Log.e("BleMonitorService", "Widget update failed: ${e.message}")
        }
    }

    private fun positionSpeech(pos: TyrePosition): String = when (pos) {
        TyrePosition.FRONT_LEFT -> "Front left"
        TyrePosition.FRONT_RIGHT -> "Front right"
        TyrePosition.REAR_LEFT -> "Rear left"
        TyrePosition.REAR_RIGHT -> "Rear right"
        TyrePosition.SPARE -> "Spare"
    }

    /** Tell the ESP32 which sensors to forward (called on handshake, config change and restart). */
    private fun pushEspConfig() {
        espLink.setMonitorConfig(sensorConfigs.filter { it.enabled }.map { it.sensorMac })
    }

    /**
     * Pick the advert source: the ESP32 USB adapter whenever it is connected, otherwise the phone's
     * own Bluetooth (if the device has it and it is switched on). Re-evaluated every few seconds.
     */
    private fun ensureSource() {
        if (!isServiceRunning) return
        if (espLink.isConnected) {
            if (nativeScanning) stopNativeScan()
        } else {
            if (nativeScanning && bluetoothAdapter?.isEnabled != true) nativeScanning = false // BT got switched off
            if (!nativeScanning) startBleScan()
        }
    }

    private fun sourceLabel(): String = when {
        espLink.isConnected -> "ESP32 USB"
        nativeScanning -> "Bluetooth"
        bluetoothAdapter == null -> "no Bluetooth, searching for ESP32 USB adapter"
        else -> "Bluetooth off, searching for ESP32 USB adapter"
    }

    private fun stopNativeScan() {
        try { bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback) } catch (_: Exception) {}
        nativeScanning = false
    }

    private fun startBleScan() {
        val scanner = bluetoothAdapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner.startScan(null, settings, scanCallback)
            nativeScanning = true
        } catch (e: SecurityException) {
            Log.e("BleMonitorService", "Missing runtime BLE permissions — native scan disabled")
        }
    }

    private fun updateNotificationWithLatestData() {
        val readings = sensorRepository.sensorReadings.value
        val alarmCount = sensorRepository.alarmStates.value.count { it.value == AlarmState.TRIGGERED }
        val deadCount = sensorRepository.sensorStates.value.count { it.value == SensorState.DEAD }

        val content = when {
            alarmCount > 0 -> "⚠️ $alarmCount ALARMS DETECTED! Check tyres."
            deadCount > 0 -> "📡 $deadCount SENSORS LOST SIGNAL."
            readings.isEmpty() -> "Waiting for NX sensors... (${sourceLabel()})"
            else -> {
                val worstPsi = readings.values.minOfOrNull { it.pressurePsi } ?: 0f
                "All Systems Normal. Low: ${"%.1f".format(worstPsi)} PSI"
            }
        }

        if (content == lastNotificationText) return    // nothing changed: skip the binder call
        lastNotificationText = content
        val notification = createNotification(content)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotification(content: String): Notification {
        val pendingIntent = Intent(this, MainActivity::class.java).let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        
        val stopIntent = Intent(this, BleMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NX TPMS")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Monitoring", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "TPMS Monitor Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(serviceChannel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(notificationRefreshTicker)
        handler.removeCallbacks(announceRunnable)
        handler.removeCallbacks(stopDeadSound)
        stopNativeScan()
        espLink.onAdvertisement = null
        espLink.stop()
        watchdog.stop()
        soundPlayer.stopSound()
        speechAnnouncer.shutdown()
        tripDetector.endTrip()
        TpmsOverlayManager.setServiceRunning(applicationContext, false) // remove floating overlay
        pushWidget(force = true, stale = true)
        isServiceRunning = false
        super.onDestroy()
    }
}
