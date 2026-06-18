package com.example.treel_tpms.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.alarm.AlarmState
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.ui.dashboard.components.ActiveAlarmPanel
import com.example.treel_tpms.ui.dashboard.components.CarDiagramZone
import com.example.treel_tpms.ui.dashboard.components.TyreCard
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.DashboardViewModel
import com.example.treel_tpms.viewmodel.TyreUiState
import com.example.treel_tpms.watchdog.SensorState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToHistory: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val tyreStates by viewModel.tyreStates.collectAsState()
    val activeAlarmCount by viewModel.activeAlarmCount.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkSlate)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        StatusBar(
            onNavigateToHistory = onNavigateToHistory,
            onNavigateToSettings = onNavigateToSettings
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            CarDiagramZone(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(0.35f)
            )

            TyreCardsGrid(
                tyreStates = tyreStates,
                activeAlarmCount = activeAlarmCount,
                onSnooze = { mac -> viewModel.snoozeAlarm(mac) },
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(0.65f)
            )
        }
    }
}

@Composable
private fun StatusBar(
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    val currentTime = timeFormat.format(Date())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DarkSlateLight)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "TREEL",
                color = NeonGreen,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.width(24.dp))
            Text(
                text = "TPMS",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 3.sp
            )
        }

        Text(
            text = currentTime,
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onNavigateToSettings, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = NeonGreen.copy(alpha = 0.8f),
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onNavigateToHistory, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = "History",
                    tint = NeonGreen.copy(alpha = 0.8f),
                    modifier = Modifier.size(22.dp)
                )
            }
            Icon(
                imageVector = Icons.Default.Bluetooth,
                contentDescription = "Bluetooth",
                tint = NeonGreen.copy(alpha = 0.9f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun TyreCardsGrid(
    tyreStates: List<TyreUiState>,
    activeAlarmCount: Int,
    onSnooze: (String) -> Unit,
    modifier: Modifier
) {
    Column(modifier = modifier.padding(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val fl = tyreStates.find { it.position == TyrePosition.FRONT_LEFT }
            val fr = tyreStates.find { it.position == TyrePosition.FRONT_RIGHT }
            TyreCard(
                position = TyrePosition.FRONT_LEFT,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                alarmState = fl?.alarmState ?: AlarmState.CLEAR,
                sensorState = fl?.sensorState ?: SensorState.DEAD,
                pressure = fl?.reading?.pressurePsi?.let { "%.1f".format(it) } ?: "--",
                temp = fl?.reading?.tempC?.toString() ?: "--",
                snoozeRemainingSec = fl?.snoozeRemainingSec ?: 0,
                onClick = { fl?.sensorMac?.let { onSnooze(it) } }
            )
            TyreCard(
                position = TyrePosition.FRONT_RIGHT,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                alarmState = fr?.alarmState ?: AlarmState.CLEAR,
                sensorState = fr?.sensorState ?: SensorState.DEAD,
                pressure = fr?.reading?.pressurePsi?.let { "%.1f".format(it) } ?: "--",
                temp = fr?.reading?.tempC?.toString() ?: "--",
                snoozeRemainingSec = fr?.snoozeRemainingSec ?: 0,
                onClick = { fr?.sensorMac?.let { onSnooze(it) } }
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val rl = tyreStates.find { it.position == TyrePosition.REAR_LEFT }
            val rr = tyreStates.find { it.position == TyrePosition.REAR_RIGHT }
            TyreCard(
                position = TyrePosition.REAR_LEFT,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                alarmState = rl?.alarmState ?: AlarmState.CLEAR,
                sensorState = rl?.sensorState ?: SensorState.DEAD,
                pressure = rl?.reading?.pressurePsi?.let { "%.1f".format(it) } ?: "--",
                temp = rl?.reading?.tempC?.toString() ?: "--",
                snoozeRemainingSec = rl?.snoozeRemainingSec ?: 0,
                onClick = { rl?.sensorMac?.let { onSnooze(it) } }
            )
            TyreCard(
                position = TyrePosition.REAR_RIGHT,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                alarmState = rr?.alarmState ?: AlarmState.CLEAR,
                sensorState = rr?.sensorState ?: SensorState.DEAD,
                pressure = rr?.reading?.pressurePsi?.let { "%.1f".format(it) } ?: "--",
                temp = rr?.reading?.tempC?.toString() ?: "--",
                snoozeRemainingSec = rr?.snoozeRemainingSec ?: 0,
                onClick = { rr?.sensorMac?.let { onSnooze(it) } }
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            val spare = tyreStates.find { it.position == TyrePosition.SPARE }
            SpareIndicator(
                pressure = spare?.reading?.pressurePsi?.let { "%.1f".format(it) } ?: "--",
                temp = spare?.reading?.tempC?.toString() ?: "--",
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            ActiveAlarmPanel(
                activeAlarms = activeAlarmCount,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun SpareIndicator(
    pressure: String,
    temp: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = GlassWhite,
            shape = MaterialTheme.shapes.small
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SPARE",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = pressure,
                    color = NeonGreen,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "PSI",
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = temp,
                    color = NeonCyan,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "\u00B0C",
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}


