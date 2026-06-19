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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BleScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager

    private val _discoveredDevices = MutableStateFlow<List<ScanResult>>(emptyList())
    val discoveredDevices = _discoveredDevices.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(false)
    val isBluetoothEnabled = _isBluetoothEnabled.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning = _isScanning.asStateFlow()

    private var externalCallback: ScanCallback? = null

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val current = _discoveredDevices.value.toMutableList()
            val idx = current.indexOfFirst { it.device.address == result.device.address }
            if (idx >= 0) current[idx] = result else current.add(result)
            _discoveredDevices.value = current
            externalCallback?.onScanResult(callbackType, result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            val current = _discoveredDevices.value.toMutableList()
            results.forEach { result ->
                val idx = current.indexOfFirst { it.device.address == result.device.address }
                if (idx >= 0) current[idx] = result else current.add(result)
            }
            _discoveredDevices.value = current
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
                    _isScanning.value = false
                }
            }
        }
    }

    init {
        _isBluetoothEnabled.value = bluetoothManager.adapter?.isEnabled ?: false
        context.registerReceiver(btStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
    }

    private fun resolveScanner(): BluetoothLeScanner? {
        val adapter = bluetoothManager.adapter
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
        val scanner = resolveScanner()
        if (scanner == null) {
            Log.w("BleScanner", "Cannot start scan: Bluetooth is off or unavailable")
            return
        }
        _discoveredDevices.value = emptyList()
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
        try {
            resolveScanner()?.stopScan(scanCallback)
        } catch (_: Exception) { }
    }
}
