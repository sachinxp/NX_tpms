package com.example.treel_tpms.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tiles = listOf(
        SettingsTile(Icons.Default.Notifications, "Alarm Thresholds", "Set pressure & temp safety limits", onNavigateToAlarms),
        SettingsTile(Icons.Default.BluetoothSearching, "Sensor Management", "Pair & configure sensors", onNavigateToSensors),
        SettingsTile(Icons.Default.DirectionsCar, "Vehicle Profiles", "Manage multiple vehicles", onNavigateToProfiles),
        SettingsTile(Icons.Default.SettingsEthernet, "Packet Format", "Configure BLE data offsets", onNavigateToPacketFormat),
        SettingsTile(Icons.Default.Timer, "Sensor Timeouts", "Stale & dead sensor delays", onNavigateToTimeouts),
        SettingsTile(Icons.Default.FileDownload, "Export Logs", "Save tyre history to storage") {
            viewModel.exportAllData { file ->
                if (file != null) {
                    Toast.makeText(context, "Exported to ${file.name}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "No data to export", Toast.LENGTH_SHORT).show()
                }
            }
        }
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            tiles.chunked(2).forEach { rowTiles ->
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowTiles.forEach { tile ->
                        SettingsTileCard(tile)
                    }
                }
            }
        }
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
