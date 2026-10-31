package com.example.treel_tpms.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import com.example.treel_tpms.esp.UsbEspLink
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One device found while scanning, from either the phone's Bluetooth or the ESP32 USB adapter.
 * [payloads] = manufacturer-specific data blocks (without company id), as PacketParser expects.
 * [device] keeps `item.device.address / .name` working for code written against ScanResult.
 */
data class ScanItem(
    val address: String,
    val name: String?,
    val rssi: Int,
    val payloads: List<ByteArray>,
    val viaEsp: Boolean = false
) {
    data class Dev(val address: String, val name: String?)
    val device: Dev get() = Dev(address, name)
}

@Singleton
class BleScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val espLink: UsbEspLink
) {
    // null on head units without Bluetooth: must not crash
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _discoveredDevices = MutableStateFlow<List<ScanResult>>(emptyList())
    val discoveredDevices = _discoveredDevices.asStateFlow()

    /** Unified list (native Bluetooth or ESP32). The scan screen uses this one. */
    private val _items = MutableStateFlow<List<ScanItem>>(emptyList())
    val devices = _items.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(false)
    val isBluetoothEnabled = _isBluetoothEnabled.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning = _isScanning.asStateFlow()

    /** true while the ESP32 USB adapter is connected: scanning then goes through it. */
    private val _espConnected = MutableStateFlow(false)
    val espConnected = _espConnected.asStateFlow()

    private var usingEsp = false
    private var externalCallback: ScanCallback? = null

    private fun fromResult(r: ScanResult): ScanItem {
        val md = r.scanRecord?.manufacturerSpecificData
        val blocks = ArrayList<ByteArray>()
        if (md != null) for (i in 0 until md.size()) md.valueAt(i)?.let { blocks.add(it) }
        return ScanItem(r.device.address, r.device.name, r.rssi, blocks)
    }

    private fun publish(results: List<ScanResult>) {
        _discoveredDevices.value = results
        _items.value = results.map { fromResult(it) }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val current = _discoveredDevices.value.toMutableList()
            val idx = current.indexOfFirst { it.device.address == result.device.address }
            if (idx >= 0) current[idx] = result else current.add(result)
            publish(current)
            externalCallback?.onScanResult(callbackType, result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            val current = _discoveredDevices.value.toMutableList()
            results.forEach { result ->
                val idx = current.indexOfFirst { it.device.address == result.device.address }
                if (idx >= 0) current[idx] = result else current.add(result)
            }
            publish(current)
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e("BleScanner", "Scan failed with error code $errorCode")
            _isScanning.value = false
        }
    }

    private val btStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> _isBluetoothEnabled.value = true
                BluetoothAdapter.STATE_OFF -> {
                    _isBluetoothEnabled.value = false
                    if (!usingEsp) _isScanning.value = false
                }
            }
        }
    }

    init {
        _isBluetoothEnabled.value = bluetoothManager?.adapter?.isEnabled ?: false
        if (bluetoothManager != null) {
            runCatching { context.registerReceiver(btStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)) }
        }
        // ESP32 results + connection state
        scope.launch {
            espLink.discovered.collect { list ->
                if (usingEsp) _items.value = list.map {
                    ScanItem(it.mac, it.name.ifBlank { null }, it.rssi, listOf(it.payload), viaEsp = true)
                }
            }
        }
        scope.launch {
            espLink.state.collect { st ->
                val connected = st == UsbEspLink.State.CONNECTED
                _espConnected.value = connected
                if (!connected && usingEsp) { usingEsp = false; _isScanning.value = false }
            }
        }
    }

    private fun resolveScanner(): BluetoothLeScanner? {
        val adapter = bluetoothManager?.adapter
        if (adapter == null) {
            _isBluetoothEnabled.value = false
            return null
        }
        val enabled = adapter.isEnabled
        _isBluetoothEnabled.value = enabled
        return if (enabled) adapter.bluetoothLeScanner else null
    }

    @SuppressLint("MissingPermission")
    fun startScan(callback: ScanCallback? = null) {
        this.externalCallback = callback
        _discoveredDevices.value = emptyList()
        _items.value = emptyList()

        // ESP32 adapter present: it replaces the phone's Bluetooth for scanning
        if (espLink.isConnected) {
            runCatching { resolveScanner()?.stopScan(scanCallback) }
            usingEsp = true
            espLink.startDiscovery(-1)          // -1 = forward every device (the screen filters TPMS)
            _isScanning.value = true
            return
        }
        usingEsp = false
        val scanner = resolveScanner()
        if (scanner == null) {
            Log.w("BleScanner", "Cannot start scan: Bluetooth is off or unavailable and no ESP32 adapter")
            _isScanning.value = false
            return
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.stopScan(scanCallback)
        scanner.startScan(null, settings, scanCallback)
        _isScanning.value = true
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        externalCallback = null
        _isScanning.value = false
        if (usingEsp) {
            usingEsp = false
            espLink.stopDiscovery()
            return
        }
        try {
            resolveScanner()?.stopScan(scanCallback)
        } catch (_: Exception) { }
    }
}
