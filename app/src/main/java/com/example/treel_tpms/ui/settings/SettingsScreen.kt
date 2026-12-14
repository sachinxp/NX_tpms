package com.example.treel_tpms.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.treel_tpms.viewmodel.ConfigBackupViewModel
import com.example.treel_tpms.update.UpdateManager
import com.example.treel_tpms.update.UpdateViewModel
import java.io.File
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.boot.AutostartPrefs
import com.example.treel_tpms.esp.UsbEspLink
import com.example.treel_tpms.ui.overlay.OverlaySettings
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val glassShape = RoundedCornerShape(14.dp)

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigateToAlarms: () -> Unit,
    onNavigateToProfiles: () -> Unit,
    onNavigateToPacketFormat: () -> Unit,
    onNavigateToTimeouts: () -> Unit,
    onNavigateToSensors: () -> Unit = {},
    onNavigateToVehiclePhoto: () -> Unit = {},
    onNavigateToTerms: () -> Unit = {},
    onNavigateToExchange: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settingsState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkSlate)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        SettingsStatusBar(onBack = onBack)

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            SideNavBar(onBack = onBack)

            SettingsGrid(
                viewModel = viewModel,
                onNavigateToAlarms = onNavigateToAlarms,
                onNavigateToSensors = onNavigateToSensors,
                onNavigateToProfiles = onNavigateToProfiles,
                onNavigateToPacketFormat = onNavigateToPacketFormat,
                onNavigateToTimeouts = onNavigateToTimeouts,
                onNavigateToVehiclePhoto = onNavigateToVehiclePhoto,
                onNavigateToTerms = onNavigateToTerms,
                onNavigateToExchange = onNavigateToExchange,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun SettingsStatusBar(onBack: () -> Unit) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    val currentTime = timeFormat.format(Date())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DarkSlateLight)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NeonGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text("SETTINGS", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, letterSpacing = 3.sp)
        Spacer(Modifier.weight(1f))
        Text(currentTime, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Wifi, null, tint = NeonGreen.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
            Icon(Icons.Default.Bluetooth, null, tint = NeonGreen.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun SideNavBar(onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxHeight().width(44.dp).background(DarkSlateLight).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Dashboard, "Dashboard", tint = NeonGreen.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = {}, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Settings, "Settings", tint = NeonGreen, modifier = Modifier.size(18.dp))
        }
    }
}

private data class SettingsTile(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit
)

@Composable
private fun SettingsGrid(
    viewModel: SettingsViewModel,
    onNavigateToAlarms: () -> Unit,
    onNavigateToSensors: () -> Unit,
    onNavigateToProfiles: () -> Unit,
    onNavigateToPacketFormat: () -> Unit,
    onNavigateToTimeouts: () -> Unit,
    onNavigateToVehiclePhoto: () -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToExchange: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showOverlay by remember { mutableStateOf(false) }
    var showEsp by remember { mutableStateOf(false) }
    var autostart by remember { mutableStateOf(AutostartPrefs.isEnabled(context)) }
    val backupVm: ConfigBackupViewModel = hiltViewModel()
    val updateVm: UpdateViewModel = hiltViewModel()
    val updateState by updateVm.state.collectAsState()
    // Fallback location if the head unit has no file picker.
    val fallbackFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "nx_tpms_config.json")

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    fun doImport(text: String) = backupVm.import(text) { r ->
        r.onSuccess { toast("Imported: $it") }.onFailure { toast("Import failed: ${it.message}") }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) backupVm.export { r ->
            r.onSuccess { json ->
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } }
                    .onSuccess { toast("Configuration exported") }
                    .onFailure { toast("Export failed: ${it.message}") }
            }.onFailure { toast("Export failed: ${it.message}") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)?.use { String(it.readBytes()) } }.getOrNull()
            if (text == null) toast("Cannot read file") else doImport(text)
        }
    }
    val overlayOn = remember(showOverlay) { OverlaySettings.load(context).enabled }
    val esp = rememberEspLink()
    val espState by esp.state.collectAsState()
    val tiles = listOf(
        SettingsTile(Icons.Default.Notifications, "Alarm Thresholds", "Set pressure & temp safety limits", onNavigateToAlarms),
        SettingsTile(Icons.Default.BluetoothSearching, "Sensor Management", "Pair & configure sensors", onNavigateToSensors),
        SettingsTile(Icons.Default.SwapHoriz, "Exchange Tyres", "Swap sensor positions (rotation)", onNavigateToExchange),
        SettingsTile(Icons.Default.DirectionsCar, "Vehicle Profiles", "Manage multiple vehicles", onNavigateToProfiles),
        SettingsTile(Icons.Default.AddPhotoAlternate, "Vehicle Photo", "Change the car image", onNavigateToVehiclePhoto),
        SettingsTile(Icons.Default.SettingsEthernet, "Packet Format", "Configure BLE data offsets", onNavigateToPacketFormat),
        SettingsTile(Icons.Default.Timer, "Sensor Timeouts", "Stale & dead sensor delays", onNavigateToTimeouts),
        SettingsTile(
            Icons.Default.Usb, "ESP32 Adapter",
            if (espState == UsbEspLink.State.CONNECTED) "Connected via USB" else "USB Bluetooth adapter"
        ) { showEsp = true },
        SettingsTile(Icons.Default.Layers, "Floating Overlay", if (overlayOn) "On · over other apps" else "Off · tyre panel over apps") { showOverlay = true },
        SettingsTile(
            Icons.Default.PowerSettingsNew, "Autostart",
            if (autostart) "On · starts at boot" else "Off · start manually"
        ) {
            autostart = !autostart
            AutostartPrefs.setEnabled(context, autostart)
            Toast.makeText(context, if (autostart) "Autostart ON" else "Autostart OFF", Toast.LENGTH_SHORT).show()
        },
        SettingsTile(Icons.Default.FileDownload, "Export Logs", "Save tyre history to storage") {
            viewModel.exportAllData { file ->
                if (file != null) {
                    Toast.makeText(context, "Exported to ${file.name}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "No data to export", Toast.LENGTH_SHORT).show()
                }
            }
        },
        SettingsTile(Icons.Default.Upload, "Export Configuration", "Sensors, alarms, timeouts → file") {
            try { exportLauncher.launch("nx_tpms_config.json") } catch (e: Exception) {
                backupVm.export { r ->
                    r.onSuccess { json ->
                        runCatching { fallbackFile.writeText(json) }
                            .onSuccess { toast("Saved to ${fallbackFile.absolutePath}") }
                            .onFailure { toast("Export failed: ${it.message}") }
                    }.onFailure { toast("Export failed: ${it.message}") }
                }
            }
        },
        SettingsTile(Icons.Default.Download, "Import Configuration", "Restore from a saved file") {
            try { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } catch (e: Exception) {
                if (fallbackFile.exists()) doImport(fallbackFile.readText())
                else toast("No file picker available and no file at ${fallbackFile.absolutePath}")
            }
        },
        SettingsTile(
            Icons.Default.SystemUpdate, "App Update",
            when (val u = updateState) {
                is UpdateManager.State.Ready -> "V${u.info.versionName} ready · tap to install"
                is UpdateManager.State.Downloading -> "Downloading V${u.info.versionName} · ${u.percent}%"
                is UpdateManager.State.Checking -> "Checking…"
                is UpdateManager.State.Error -> "Check failed · tap to retry"
                else -> "V${updateVm.currentVersionName} · tap to check"
            }
        ) {
            if (updateState is UpdateManager.State.Ready) updateVm.install()
            else { updateVm.check(force = true); toast("Checking for updates…") }
        },
        SettingsTile(Icons.Default.Gavel, "Terms & Licence", "Open source · disclaimer", onNavigateToTerms)
    )

    if (showOverlay) OverlayDialog { showOverlay = false }
    if (showEsp) EspAdapterDialog { showEsp = false }

    val settings by viewModel.settingsState.collectAsState()
    val isPortrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val columns = if (isPortrait) 2 else 3

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OrientationSelector(
            current = settings?.orientationMode ?: "landscape",
            onSelect = { viewModel.setOrientationMode(it) }
        )
        // Tile grid: balanced columns that adapt to orientation.
        tiles.chunked(columns).forEach { rowTiles ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowTiles.forEach { tile ->
                    Box(modifier = Modifier.weight(1f)) {
                        SettingsTileCard(tile)
                    }
                }
                repeat(columns - rowTiles.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun OrientationSelector(current: String, onSelect: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(glassShape)
            .background(GlassWhite)
            .padding(12.dp)
    ) {
        Text(
            "SCREEN ORIENTATION",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrientationOption("Portrait", Icons.Default.StayCurrentPortrait, current == "portrait", Modifier.weight(1f)) { onSelect("portrait") }
            OrientationOption("Landscape", Icons.Default.StayCurrentLandscape, current == "landscape", Modifier.weight(1f)) { onSelect("landscape") }
            OrientationOption("Both", Icons.Default.ScreenRotation, current == "both", Modifier.weight(1f)) { onSelect("both") }
        }
    }
}

@Composable
private fun OrientationOption(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = NeonGreen
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .border(0.5.dp, if (selected) accent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (selected) accent else Color.White.copy(alpha = 0.4f), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = if (selected) accent else Color.White.copy(alpha = 0.5f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun SettingsTileCard(tile: SettingsTile) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .clip(glassShape)
            .background(GlassWhite)
            .border(0.5.dp, Color.White.copy(alpha = 0.06f), glassShape)
            .clickable(onClick = tile.onClick)
            .padding(14.dp)
    ) {
        Column {
            Icon(
                imageVector = tile.icon,
                contentDescription = null,
                tint = NeonGreen.copy(alpha = 0.7f),
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tile.title,
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = tile.subtitle,
                color = Color.White.copy(alpha = 0.35f),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
