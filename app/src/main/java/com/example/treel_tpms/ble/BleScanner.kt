package com.example.treel_tpms.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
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
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter
    private val scanner = bluetoothAdapter?.bluetoothLeScanner

    private val _discoveredDevices = MutableStateFlow<Set<ScanResult>>(emptySet())
    val discoveredDevices = _discoveredDevices.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val current = _discoveredDevices.value.toMutableSet()
            // Add or update device
            current.removeIf { it.device.address == result.device.address }
            current.add(result)
            _discoveredDevices.value = current
            
            externalCallback?.onScanResult(callbackType, result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            val current = _discoveredDevices.value.toMutableSet()
            results.forEach { result ->
                current.removeIf { it.device.address == result.device.address }
                current.add(result)
            }
            _discoveredDevices.value = current
        }
    }

    private var externalCallback: ScanCallback? = null

    @SuppressLint("MissingPermission")
    fun startScan(callback: ScanCallback? = null) {
        this.externalCallback = callback
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        
        val filter = ScanFilter.Builder()
            .setDeviceName("TREEL")
            .build()

        scanner?.startScan(listOf(filter), settings, scanCallback)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanner?.stopScan(scanCallback)
        externalCallback = null
    }
}
