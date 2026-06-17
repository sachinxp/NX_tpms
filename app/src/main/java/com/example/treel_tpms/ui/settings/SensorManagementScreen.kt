package com.example.treel_tpms.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.data.db.entities.SensorConfigEntity
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val glassShape = RoundedCornerShape(14.dp)

@Composable
fun SensorManagementScreen(
    onBack: () -> Unit,
    onNavigateToDiscovery: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val sensorConfigs by viewModel.sensorConfigs.collectAsState()
    val settings by viewModel.settingsState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkSlate)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        SensorStatusBar(onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(glassShape)
                    .background(GlassWhite)
                    .padding(14.dp)
            ) {
                Text(
                    text = "SENSOR MANAGEMENT",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                ReScanBtn(onNavigateToDiscovery = onNavigateToDiscovery)
                Spacer(Modifier.height(14.dp))

                TyrePosition.entries.forEach { position ->
                    if (position == TyrePosition.SPARE) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(vertical = 4.dp))
                    }
                    val muted = settings?.mutedSensors ?: emptySet()
                    val config = sensorConfigs.find { it.tyrePosition == position }
                    SensorItem(
                        position = position,
                        config = config,
                        isMuted = config != null && config.sensorMac in muted,
                        onNavigateToDiscovery = onNavigateToDiscovery,
                        onToggleMute = { mac -> viewModel.toggleSensorMuted(mac) }
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun SensorStatusBar(onBack: () -> Unit) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    val currentTime = timeFormat.format(Date())
    Row(
        modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.ArrowBack, "Back", tint = NeonGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text("SENSOR MANAGEMENT", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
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
private fun ReScanBtn(onNavigateToDiscovery: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(8.dp))
            .background(NeonGreen.copy(alpha = 0.08f))
            .border(1.dp, NeonGreen.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
            .clickable { onNavigateToDiscovery() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            "DISCOVER NEW SENSORS",
            color = NeonGreen.copy(alpha = 0.8f),
            fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp
        )
    }
}

@Composable
private fun SensorItem(
    position: TyrePosition,
    config: SensorConfigEntity?,
    isMuted: Boolean,
    onNavigateToDiscovery: () -> Unit,
    onToggleMute: (String) -> Unit
) {
    val isSpare = position == TyrePosition.SPARE
    val labelColor = if (isSpare) Color(0xFFFFA500).copy(alpha = 0.8f) else NeonGreen.copy(alpha = 0.7f)
    val label = when (position) {
        TyrePosition.FRONT_LEFT -> "FL"; TyrePosition.FRONT_RIGHT -> "FR"
        TyrePosition.REAR_LEFT -> "RL"; TyrePosition.REAR_RIGHT -> "RR"; TyrePosition.SPARE -> "SPR"
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = labelColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(10.dp))
            Text(
                config?.sensorMac?.takeLast(8)?.replace("", ":")?.drop(1)?.dropLast(1) ?: "--:--:--:--",
                color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp, fontFamily = FontFamily.Monospace
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (config != null) {
                IconButton(onClick = { onToggleMute(config.sensorMac) }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.NotificationsOff,
                        if (isMuted) "Alarm silenced" else "Alarm active",
                        tint = if (isMuted) StatusYellow.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Icon(Icons.Default.CheckCircle, "Paired", tint = StatusGreen, modifier = Modifier.size(16.dp))
            } else {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(NeonCyan.copy(alpha = 0.12f))
                        .border(0.5.dp, NeonCyan.copy(alpha = 0.3f), RoundedCornerShape(4.dp)).clickable { onNavigateToDiscovery() }.padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text("PAIR", color = NeonCyan.copy(alpha = 0.7f), fontSize = 8.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
        }
    }
}
