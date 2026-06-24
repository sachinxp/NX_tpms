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
import com.example.treel_tpms.repository.SensorConfigRepository
import com.example.treel_tpms.repository.SensorRepository
import com.example.treel_tpms.trip.TripDetector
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

    private var bluetoothAdapter: BluetoothAdapter? = null
    private val CHANNEL_ID = "TPMS_MONITOR_CHANNEL"
    private val NOTIFICATION_ID = 101
    private var isServiceRunning = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    private var sensorConfigs = listOf<SensorConfigEntity>()
    private var mutedSensors = emptySet<String>()
    private var configsInitialized = false
    private var announcedStartup = false
    private val handler = Handler(Looper.getMainLooper())
    
    companion object {
        const val ACTION_STOP = "com.example.treel_tpms.STOP_SERVICE"
    }

    private val notificationRefreshTicker = object : Runnable {
        override fun run() {
            updateNotificationWithLatestData()
            handler.postDelayed(this, 5000)
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val scanRecord = result.scanRecord

            // Match device with registered configuration in DB
            val config = sensorConfigs.find { it.sensorMac == device.address }
            if (config == null || !config.enabled) return

            // Extract manufacturer data
            val manufacturerData = scanRecord?.manufacturerSpecificData?.let { 
                if (it.size() > 0) it.valueAt(0) else null 
            } ?: scanRecord?.getManufacturerSpecificData(0x0000)

            val parsedData = packetParser.parse(manufacturerData)
            if (parsedData != null) {
                val (pressure, temp) = parsedData

                val reading = SensorReading(
                    sensorMac = device.address,
                    tyrePosition = config.tyrePosition,
                    pressurePsi = pressure,
                    tempC = temp,
                    batteryPct = 100,
                    rssi = result.rssi
                )

                sensorRepository.updateReading(reading)
                watchdog.updateSeen(device.address)
                tripDetector.onReadingReceived(reading)

                evaluateAlarms(device.address, reading)
                maybeAnnounceStartup()
            }
        }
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
        if (finalAlarmState == AlarmState.TRIGGERED && !isMuted) {
            soundPlayer.playAlarmSound()
        } else {
            val anyTriggered = sensorRepository.alarmStates.value.any { it.value == AlarmState.TRIGGERED && it.key !in mutedSensors }
            if (!anyTriggered) soundPlayer.stopSound()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter
        createNotificationChannel()
        
        // Dynamic Config: Observe sensor assignments. When the configuration changes
        // (after the initial load), restart the monitoring engine.
        serviceScope.launch {
            configRepository.getAllConfigs().collectLatest {
                sensorConfigs = it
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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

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

            startWatchdogWorker()
            startBleScan()
            handler.post(notificationRefreshTicker)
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
                if (state == SensorState.DEAD) {
                    sensorRepository.updateAlarm(mac, AlarmState.TRIGGERED)
                    soundPlayer.playAlarmSound()
                }
            }
        }
    }

    /** Restart the BLE scan + watchdog after a sensor configuration change. */
    private fun restartMonitoring() {
        if (!isServiceRunning) return
        Log.i("BleMonitorService", "Sensor config changed — restarting monitoring engine")
        try { bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback) } catch (_: Exception) {}
        watchdog.reset()
        announcedStartup = false
        startBleScan()
    }

    /**
     * Once every enabled, configured sensor has reported at least one reading,
     * announce the overall tyre status by voice (once).
     */
    private fun maybeAnnounceStartup() {
        if (announcedStartup) return
        val active = sensorConfigs.filter { it.enabled }
        if (active.isEmpty()) return
        val readings = sensorRepository.sensorReadings.value
        if (!active.all { readings.containsKey(it.sensorMac) }) return

        announcedStartup = true
        val alarms = sensorRepository.alarmStates.value
        val states = sensorRepository.sensorStates.value
        val problems = active.filter { c ->
            alarms[c.sensorMac] == AlarmState.TRIGGERED ||
                states[c.sensorMac] == SensorState.DEAD ||
                states[c.sensorMac] == SensorState.WARNING
        }
        val message = if (problems.isEmpty()) {
            "All tyres are healthy."
        } else {
            "Attention. " + problems.joinToString(". ") { c ->
                val pos = positionSpeech(c.tyrePosition)
                when {
                    states[c.sensorMac] == SensorState.DEAD -> "$pos has no signal"
                    alarms[c.sensorMac] == AlarmState.TRIGGERED -> "$pos has an alarm"
                    else -> "$pos warning"
                }
            } + "."
        }
        speechAnnouncer.announce(message)
    }

    private fun positionSpeech(pos: TyrePosition): String = when (pos) {
        TyrePosition.FRONT_LEFT -> "Front left"
        TyrePosition.FRONT_RIGHT -> "Front right"
        TyrePosition.REAR_LEFT -> "Rear left"
        TyrePosition.REAR_RIGHT -> "Rear right"
        TyrePosition.SPARE -> "Spare"
    }

    private fun startBleScan() {
        val scanner = bluetoothAdapter?.bluetoothLeScanner
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner?.startScan(null, settings, scanCallback)
        } catch (e: SecurityException) {
            Log.e("BleMonitorService", "Missing runtime BLE permissions — stopping service")
            stopSelf()
        }
    }

    private fun updateNotificationWithLatestData() {
        val readings = sensorRepository.sensorReadings.value
        val alarmCount = sensorRepository.alarmStates.value.count { it.value == AlarmState.TRIGGERED }
        val deadCount = sensorRepository.sensorStates.value.count { it.value == SensorState.DEAD }

        val content = when {
            alarmCount > 0 -> "⚠️ $alarmCount ALARMS DETECTED! Check tyres."
            deadCount > 0 -> "📡 $deadCount SENSORS LOST SIGNAL."
            readings.isEmpty() -> "Waiting for NX sensors..."
            else -> {
                val worstPsi = readings.values.minOfOrNull { it.pressurePsi } ?: 0f
                "All Systems Normal. Low: ${"%.1f".format(worstPsi)} PSI"
            }
        }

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
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (e: Exception) { 
            Log.e("BleMonitorService", "Scan cleanup failed: ${e.message}")
        }
        watchdog.stop()
        soundPlayer.stopSound()
        speechAnnouncer.shutdown()
        tripDetector.endTrip()
        isServiceRunning = false
        super.onDestroy()
    }
}
