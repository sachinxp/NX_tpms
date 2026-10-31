package com.example.treel_tpms.ui.sensorconfig

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.example.treel_tpms.ble.BleScanner
import com.example.treel_tpms.ble.PacketParser
import com.example.treel_tpms.ble.ScanItem
import com.example.treel_tpms.ui.theme.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

private val cardShape = RoundedCornerShape(Radii.field)

private fun parsePressure(item: ScanItem, parser: PacketParser): Float? {
    for (block in item.payloads) {
        val parsed = parser.parse(block)
        if (parsed != null) return parsed.first
    }
    return null
}

/**
 * Full-screen (non-floating) device discovery screen.
 *
 * - Stays open through assignment so multiple sensors can be paired in one session.
 * - Hides sensors that are already assigned ([assignedMacs]).
 * - Actively prompts the user to enable Bluetooth and Location when they are off.
 */
@Composable
fun BleDeviceListScreen(
    assignedMacs: Set<String>,
    onClose: () -> Unit,
    onDeviceSelected: (ScanItem) -> Unit,
    wrapper: BleScannerWrapper = hiltViewModel()
) {
    val allDevices by wrapper.bleScanner.devices.collectAsState()
    val bluetoothEnabled by wrapper.bleScanner.isBluetoothEnabled.collectAsState()
    val isScanning by wrapper.bleScanner.isScanning.collectAsState()
    // ESP32 USB adapter connected => it does the scanning (head units without Bluetooth)
    val espMode by wrapper.bleScanner.espConnected.collectAsState()
    var showAll by remember { mutableStateOf(false) }
    var scanDurationSec by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val hasNativeBle = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) }
    var permissionsGranted by remember { mutableStateOf(hasBlePermissions(context)) }
    var locationEnabled by remember { mutableStateOf(isLocationEnabled(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionsGranted = hasBlePermissions(context) }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { /* state updates via BleScanner's receiver */ }

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { locationEnabled = isLocationEnabled(context) }

    LaunchedEffect(Unit) {
        if (!permissionsGranted && !espMode && hasNativeBle) permissionLauncher.launch(blePermissions())
    }

    // Keep location status fresh while the screen is open.
    LaunchedEffect(Unit) {
        while (true) {
            locationEnabled = isLocationEnabled(context)
            delay(2000)
        }
    }

    val canScan = espMode || (permissionsGranted && bluetoothEnabled && locationEnabled)

    DisposableEffect(canScan, espMode) {
        if (canScan) wrapper.bleScanner.startScan()
        onDispose { wrapper.bleScanner.stopScan() }
    }

    LaunchedEffect(isScanning) {
        while (isScanning) {
            scanDurationSec += 2
            delay(2000)
        }
        scanDurationSec = 0
    }

    val devices = remember(allDevices, showAll, assignedMacs, wrapper.parser) {
        allDevices
            .filter { it.address !in assignedMacs }              // hide already-assigned
            .filter { showAll || parsePressure(it, wrapper.parser) != null }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Bluetooth, null, tint = AppColors.accent, modifier = Modifier.size(IconSize.md))
            Spacer(Modifier.width(Spacing.sm))
            Column {
                Text(
                    "Discover Sensors",
                    color = AppColors.labelPrimary,
                    fontSize = FontSize.headline,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = AppFont.family
                )
                if (espMode) Text(
                    "via ESP32 USB adapter",
                    color = AppColors.accent,
                    fontSize = FontSize.caption,
                    fontFamily = AppFont.family
                )
            }
            Spacer(Modifier.weight(1f))
            // Filter toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(Radii.chip))
                    .background(AppColors.surface)
                    .clickable { showAll = !showAll }
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
            ) {
                Icon(
                    if (showAll) Icons.Default.FilterListOff else Icons.Default.FilterList,
                    null,
                    tint = if (showAll) AppColors.warning else AppColors.accent,
                    modifier = Modifier.size(IconSize.sm)
                )
                Spacer(Modifier.width(Spacing.xs))
                Text(
                    if (showAll) "All" else "TPMS only",
                    color = if (showAll) AppColors.warning else AppColors.accent,
                    fontSize = FontSize.caption,
                    fontFamily = AppFont.family
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Close, "Done", tint = AppColors.labelSecondary, modifier = Modifier.size(IconSize.md))
            }
        }

        Column(modifier = Modifier.weight(1f).fillMaxWidth().padding(Spacing.md)) {

            // Readiness gate — actionable prompts to enable BT / Location.
            if (!espMode && !hasNativeBle) {
                EnableBanner(
                    icon = Icons.Default.Bluetooth,
                    message = "No Bluetooth on this device. Plug in the ESP32 adapter (USB) to scan.",
                    actionLabel = "Retry",
                    onAction = { wrapper.bleScanner.startScan() }
                )
                Spacer(Modifier.height(Spacing.sm))
            }
            if (!espMode && hasNativeBle && !bluetoothEnabled) {
                EnableBanner(
                    icon = Icons.Default.Bluetooth,
                    message = "Bluetooth is off. Turn it on to discover sensors.",
                    actionLabel = "Turn On",
                    onAction = { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                )
                Spacer(Modifier.height(Spacing.sm))
            }
            if (!espMode && hasNativeBle && !locationEnabled) {
                EnableBanner(
                    icon = Icons.Default.LocationOn,
                    message = "Location is off. BLE scanning needs Location enabled.",
                    actionLabel = "Open Settings",
                    onAction = { locationSettingsLauncher.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                )
                Spacer(Modifier.height(Spacing.sm))
            }
            if (!espMode && hasNativeBle && !permissionsGranted) {
                EnableBanner(
                    icon = Icons.Default.Bluetooth,
                    message = "Bluetooth & Location permissions are required to scan.",
                    actionLabel = "Grant",
                    onAction = { permissionLauncher.launch(blePermissions()) }
                )
                Spacer(Modifier.height(Spacing.sm))
            }

            // Scan status row
            if (espMode || (bluetoothEnabled && permissionsGranted)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(cardShape)
                        .background(if (isScanning) AppColors.success.copy(alpha = 0.10f) else AppColors.surface)
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Box(
                            modifier = Modifier.size(8.dp).clip(RoundedCornerShape(4.dp))
                                .background(if (isScanning) AppColors.success else AppColors.labelTertiary)
                        )
                        Text(
                            if (isScanning) "Scanning… ${scanDurationSec}s" + (if (espMode) " · ESP32" else "") else "Idle",
                            color = if (isScanning) AppColors.success else AppColors.labelSecondary,
                            fontSize = FontSize.footnote,
                            fontFamily = AppFont.family
                        )
                        Text(
                            "${devices.size} found",
                            color = AppColors.labelTertiary,
                            fontSize = FontSize.caption,
                            fontFamily = AppFont.family
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        IconButton(onClick = { wrapper.bleScanner.startScan() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.PlayArrow, "Rescan", tint = AppColors.success, modifier = Modifier.size(IconSize.md))
                        }
                        IconButton(onClick = { wrapper.bleScanner.stopScan() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Stop, "Stop", tint = AppColors.danger, modifier = Modifier.size(IconSize.md))
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
            }

            // Empty states
            if (canScan && devices.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(Spacing.xxl), contentAlignment = Alignment.Center) {
                    Text(
                        if (isScanning) (if (showAll) "No BLE devices found yet…" else "No TPMS sensors found yet…")
                        else "Tap ▶ to start scanning",
                        color = AppColors.labelTertiary,
                        fontSize = FontSize.subhead,
                        fontFamily = AppFont.family
                    )
                }
            }

            if (devices.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    items(devices) { result ->
                        val psi = remember(result, wrapper.parser) { parsePressure(result, wrapper.parser) }
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(cardShape).background(AppColors.surface)
                                .border(0.5.dp, AppColors.separator, cardShape)
                                .clickable { onDeviceSelected(result) }
                                .padding(horizontal = Spacing.md, vertical = Spacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Bluetooth, null, tint = AppColors.accent, modifier = Modifier.size(IconSize.md))
                            Spacer(Modifier.width(Spacing.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                val name = result.name?.takeIf { it.isNotBlank() } ?: "Unknown sensor"
                                Text(
                                    name,
                                    color = AppColors.labelPrimary,
                                    fontSize = FontSize.subhead,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = AppFont.family,
                                    maxLines = 1
                                )
                                Text(
                                    result.address,
                                    color = AppColors.labelTertiary,
                                    fontSize = FontSize.caption,
                                    fontFamily = AppFont.family
                                )
                            }
                            if (psi != null) {
                                Text(
                                    "%.1f PSI".format(psi),
                                    color = AppColors.success,
                                    fontSize = FontSize.subhead,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = AppFont.family
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnableBanner(
    icon: ImageVector,
    message: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(cardShape)
            .background(AppColors.warning.copy(alpha = 0.12f))
            .border(0.5.dp, AppColors.warning.copy(alpha = 0.3f), cardShape)
            .padding(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = AppColors.warning, modifier = Modifier.size(IconSize.md))
        Spacer(Modifier.width(Spacing.sm))
        Text(
            message,
            color = AppColors.labelSecondary,
            fontSize = FontSize.footnote,
            fontFamily = AppFont.family,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(Spacing.sm))
        Box(
            modifier = Modifier.clip(RoundedCornerShape(Radii.chip))
                .background(AppColors.warning.copy(alpha = 0.2f))
                .clickable(onClick = onAction)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
        ) {
            Text(actionLabel, color = AppColors.warning, fontSize = FontSize.footnote, fontWeight = FontWeight.SemiBold, fontFamily = AppFont.family)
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
