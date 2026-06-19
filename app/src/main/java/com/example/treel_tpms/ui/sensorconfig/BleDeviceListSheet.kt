package com.example.treel_tpms.ui.sensorconfig

import android.Manifest
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.example.treel_tpms.ble.BleScanner
import com.example.treel_tpms.ble.PacketParser
import com.example.treel_tpms.ui.theme.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

private val glassShape = RoundedCornerShape(14.dp)

private data class DeviceInfo(
    val name: String,
    val address: String,
    val type: String,
    val pressurePsi: Float?
)

private fun detectDeviceInfo(result: ScanResult, parser: PacketParser): DeviceInfo {
    val name = result.device.name ?: ""
    val address = result.device.address
    val scanRecord = result.scanRecord
    val manData = scanRecord?.manufacturerSpecificData
    if (manData != null) {
        for (i in 0 until manData.size()) {
            val key = manData.keyAt(i)
            val data = manData.valueAt(i)
            if (key == 0x004C && data.size >= 2 && data[0] == 0x02.toByte()) {
                return DeviceInfo(name, address, "iBeacon", null)
            }
            val parsed = parser.parse(data)
            if (parsed != null) {
                return DeviceInfo(name, address, "TREEL", parsed.first)
            }
        }
    }
    return DeviceInfo(name, address, "Unknown", null)
}

private fun matchesPacketFormat(result: ScanResult, parser: PacketParser): Boolean {
    val info = detectDeviceInfo(result, parser)
    return info.type == "TREEL"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BleDeviceListSheet(
    onDismiss: () -> Unit,
    onDeviceSelected: (ScanResult) -> Unit,
    wrapper: BleScannerWrapper = hiltViewModel()
) {
    val allDevices by wrapper.bleScanner.discoveredDevices.collectAsState()
    val bluetoothEnabled by wrapper.bleScanner.isBluetoothEnabled.collectAsState()
    val isScanning by wrapper.bleScanner.isScanning.collectAsState()
    var showAll by remember { mutableStateOf(false) }
    var showDebug by remember { mutableStateOf(true) }
    var scanDurationSec by remember { mutableIntStateOf(0) }
    val sheetState = rememberModalBottomSheetState()
    val context = LocalContext.current
    var permissionsGranted: Boolean by remember { mutableStateOf(hasBlePermissions(context)) }
    var locationEnabled by remember { mutableStateOf(isLocationEnabled(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        permissionsGranted = hasBlePermissions(context)
    }

    LaunchedEffect(Unit) {
        if (!permissionsGranted) {
            permissionLauncher.launch(blePermissions())
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            locationEnabled = isLocationEnabled(context)
            delay(3000)
        }
    }

    val canScan = permissionsGranted && bluetoothEnabled && locationEnabled

    DisposableEffect(canScan) {
        if (canScan) {
            wrapper.bleScanner.startScan()
        }
        onDispose {
            wrapper.bleScanner.stopScan()
        }
    }

    LaunchedEffect(isScanning) {
        while (isScanning) {
            scanDurationSec += 2
            delay(2000)
        }
        scanDurationSec = 0
    }

    val filteredDevices = remember(allDevices, showAll, wrapper.parser) {
        if (showAll) {
            allDevices.toList()
        } else {
            allDevices.filter { matchesPacketFormat(it, wrapper.parser) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DarkSlate,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DISCOVERED SENSORS",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (showAll) NeonGreen.copy(alpha = 0.12f) else NeonCyan.copy(alpha = 0.12f))
                            .clickable { showAll = !showAll }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            if (showAll) Icons.Default.FilterListOff else Icons.Default.FilterList,
                            null,
                            tint = if (showAll) NeonGreen else NeonCyan,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (showAll) "All devices" else "Matched only",
                            color = if (showAll) NeonGreen else NeonCyan,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (showDebug) NeonGreen.copy(alpha = 0.12f) else GlassWhite)
                            .clickable { showDebug = !showDebug }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Default.BugReport,
                            null,
                            tint = if (showDebug) NeonGreen else Color.White.copy(alpha = 0.4f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            if (!bluetoothEnabled) {
                Box(
                    modifier = Modifier.fillMaxWidth().clip(glassShape).background(StatusRed.copy(alpha = 0.12f))
                        .border(0.5.dp, StatusRed.copy(alpha = 0.3f), glassShape).padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Bluetooth is off — enable it to discover devices",
                        color = StatusRed.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            } else if (!locationEnabled && !showDebug) {
                Box(
                    modifier = Modifier.fillMaxWidth().clip(glassShape).background(StatusRed.copy(alpha = 0.12f))
                        .border(0.5.dp, StatusRed.copy(alpha = 0.3f), glassShape).padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Location is off — enable it for BLE scanning",
                        color = StatusRed.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (showDebug && bluetoothEnabled) {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(glassShape)
                        .background(if (isScanning) NeonGreen.copy(alpha = 0.08f) else GlassWhite)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier.size(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (isScanning) NeonGreen else StatusRed)
                            )
                            Text(
                                if (isScanning) "Scanning (${scanDurationSec}s)" else "Idle",
                                color = if (isScanning) NeonGreen else Color.White.copy(alpha = 0.5f),
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${allDevices.size} device(s)",
                                color = Color.White.copy(alpha = 0.4f),
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { wrapper.bleScanner.startScan() },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, "Restart scan", tint = NeonGreen, modifier = Modifier.size(14.dp))
                            }
                            IconButton(
                                onClick = { wrapper.bleScanner.stopScan() },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(Icons.Default.Stop, "Stop scan", tint = StatusRed, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier.size(5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (locationEnabled) NeonGreen else StatusRed)
                            )
                            Text(
                                if (locationEnabled) "Location ON" else "Location OFF",
                                color = if (locationEnabled) NeonGreen else StatusRed,
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier.size(5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (permissionsGranted) NeonGreen else StatusRed)
                            )
                            Text(
                                "Permissions OK",
                                color = if (permissionsGranted) NeonGreen else StatusRed,
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (bluetoothEnabled && filteredDevices.isEmpty() && !isScanning) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Scan is idle — tap \u25B6 to start",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (bluetoothEnabled && filteredDevices.isEmpty() && isScanning) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (showAll) "No BLE devices found" else "No matching devices found",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (filteredDevices.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredDevices) { result ->
                        val info = remember(result, wrapper.parser) { detectDeviceInfo(result, wrapper.parser) }
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite)
                                .border(0.5.dp, Color.White.copy(alpha = 0.06f), glassShape)
                                .clickable { onDeviceSelected(result) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Bluetooth, null, tint = NeonCyan.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                info.name.ifEmpty { "" },
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                info.address,
                                color = Color.White.copy(alpha = 0.4f),
                                fontSize = 9.sp, fontFamily = FontFamily.Monospace
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                info.type,
                                color = when (info.type) {
                                    "TREEL" -> NeonGreen
                                    "iBeacon" -> NeonCyan
                                    else -> Color.White.copy(alpha = 0.4f)
                                },
                                fontSize = 9.sp, fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (info.pressurePsi != null) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "%.1f PSI".format(info.pressurePsi),
                                    color = NeonGreen,
                                    fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun hasBlePermissions(context: Context): Boolean {
    val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    return permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}

private fun blePermissions(): Array<String> {
    val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    return permissions.toTypedArray()
}

private fun isLocationEnabled(context: Context): Boolean {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        lm.isLocationEnabled
    } else {
        @Suppress("DEPRECATION")
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }
}

@HiltViewModel
class BleScannerWrapper @Inject constructor(
    val bleScanner: BleScanner,
    val parser: PacketParser
) : ViewModel()
