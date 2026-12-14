package com.example.treel_tpms.ui.dashboard

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.alarm.AlarmState
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.service.BleMonitorService
import com.example.treel_tpms.ui.dashboard.components.CarDiagramZone
import com.example.treel_tpms.ui.dashboard.components.SpareCard
import com.example.treel_tpms.ui.dashboard.components.TyreCard
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.update.UpdatePrompt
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
    val carPhotoPath by viewModel.carPhotoPath.collectAsState()

    val context = LocalContext.current
    var showExitDialog by remember { mutableStateOf(false) }

    fun exitApp() {
        // Stop the foreground monitoring service, then close the app entirely.
        val stopIntent = Intent(context, BleMonitorService::class.java).apply {
            action = BleMonitorService.ACTION_STOP
        }
        runCatching { context.startService(stopIntent) }
        (context as? Activity)?.finishAndRemoveTask()
    }

    val isPortrait =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val goSettings = onNavigateToSettings
    val goHistory = onNavigateToHistory

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkSlate)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
    UpdatePrompt()
    Column(modifier = Modifier.fillMaxSize()) {
        StatusBar()

        if (isPortrait) {
            // Portrait: car on top, cards below.
            CarDiagramZone(
                carPhotoPath = carPhotoPath,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.32f)
            )
            TyreCardsGrid(
                tyreStates = tyreStates,
                onSnooze = { mac -> viewModel.snoozeAlarm(mac) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.68f)
            )
            ActionButtons(
                onNavigateToSettings = goSettings,
                onNavigateToHistory = goHistory,
                onExit = { showExitDialog = true }
            )
        } else {
            // Landscape: car on the left, cards on the right.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                CarDiagramZone(
                    carPhotoPath = carPhotoPath,
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.35f)
                )

                TyreCardsGrid(
                    tyreStates = tyreStates,
                    onSnooze = { mac -> viewModel.snoozeAlarm(mac) },
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.65f)
                )
            }
        }
    }
    // Large buttons at the bottom-left: easy to hit on a head unit (the top strip is covered by the OS bar).
    // Landscape: floating over the car area. Portrait: own row under the cards (see above).
    if (!isPortrait) {
        ActionButtons(
            onNavigateToSettings = goSettings,
            onNavigateToHistory = goHistory,
            onExit = { showExitDialog = true },
            modifier = Modifier.align(Alignment.BottomStart)
        )
    }
    }

    if (showExitDialog) {
        ExitConfirmDialog(
            onDismiss = { showExitDialog = false },
            onConfirm = {
                showExitDialog = false
                exitApp()
            }
        )
    }
}

@Composable
private fun ExitConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSlateLight,
        title = {
            Text(
                "Exit & Stop Monitoring?",
                color = AppColors.labelPrimary,
                fontSize = FontSize.headline,
                fontWeight = FontWeight.SemiBold,
                fontFamily = AppFont.family
            )
        },
        text = {
            Text(
                "This closes the app and stops background tyre monitoring. " +
                    "You will not receive pressure or temperature alerts until you reopen the app.",
                color = AppColors.labelSecondary,
                fontSize = FontSize.footnote,
                fontFamily = AppFont.family
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Exit", color = AppColors.danger, fontWeight = FontWeight.SemiBold, fontFamily = AppFont.family)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.accent, fontFamily = AppFont.family)
            }
        }
    )
}

@Composable
private fun StatusBar() {
    val fmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            kotlinx.coroutines.delay(10_000)
        }
    }
    val currentTime = fmt.format(now)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "NX",
                color = AppColors.success,
                fontSize = FontSize.headline,
                fontWeight = FontWeight.Bold,
                fontFamily = AppFont.family
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = "TPMS",
                color = AppColors.labelTertiary,
                fontSize = FontSize.caption,
                fontFamily = AppFont.family
            )
        }

        Text(
            text = currentTime,
            color = AppColors.labelSecondary,
            fontSize = FontSize.subhead,
            fontWeight = FontWeight.Medium,
            fontFamily = AppFont.family
        )

        Icon(Icons.Default.Bluetooth, "Bluetooth", tint = AppColors.success, modifier = Modifier.size(IconSize.md))
    }
}

@Composable
private fun ActionButtons(
    onNavigateToSettings: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        @Composable
        fun Btn(onClick: () -> Unit, icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, tint: Color) {
            IconButton(
                onClick = onClick,
                modifier = Modifier.size(60.dp).clip(CircleShape).background(DarkSlateLight)
            ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(32.dp)) }
        }
        Btn(onNavigateToSettings, Icons.Default.Settings, "Settings", AppColors.labelPrimary)
        Btn(onNavigateToHistory, Icons.Default.History, "History", AppColors.labelPrimary)
        Btn(onExit, Icons.Default.PowerSettingsNew, "Exit app", AppColors.danger)
    }
}

@Composable
private fun TyreCardsGrid(
    tyreStates: List<TyreUiState>,
    onSnooze: (String) -> Unit,
    modifier: Modifier
) {
    // Only snooze when the tyre is actually in an alarm state — tapping a healthy
    // tyre must not activate snooze.
    fun tapHandler(state: TyreUiState?): () -> Unit = {
        if (state?.alarmState == AlarmState.TRIGGERED) {
            state.sensorMac?.let { onSnooze(it) }
        }
    }

    Column(
        modifier = modifier.padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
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
                lastSeenMs = fl?.reading?.timestampMs,
                onClick = tapHandler(fl)
            )
            TyreCard(
                position = TyrePosition.FRONT_RIGHT,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                alarmState = fr?.alarmState ?: AlarmState.CLEAR,
                sensorState = fr?.sensorState ?: SensorState.DEAD,
                pressure = fr?.reading?.pressurePsi?.let { "%.1f".format(it) } ?: "--",
                temp = fr?.reading?.tempC?.toString() ?: "--",
                snoozeRemainingSec = fr?.snoozeRemainingSec ?: 0,
                lastSeenMs = fr?.reading?.timestampMs,
                onClick = tapHandler(fr)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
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
                lastSeenMs = rl?.reading?.timestampMs,
                onClick = tapHandler(rl)
            )
            TyreCard(
                position = TyrePosition.REAR_RIGHT,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                alarmState = rr?.alarmState ?: AlarmState.CLEAR,
                sensorState = rr?.sensorState ?: SensorState.DEAD,
                pressure = rr?.reading?.pressurePsi?.let { "%.1f".format(it) } ?: "--",
                temp = rr?.reading?.tempC?.toString() ?: "--",
                snoozeRemainingSec = rr?.snoozeRemainingSec ?: 0,
                lastSeenMs = rr?.reading?.timestampMs,
                onClick = tapHandler(rr)
            )
        }
        // Spare — full width (2×), half height. Layout: Spare › Pressure › Graph.
        Row(modifier = Modifier.fillMaxWidth().weight(0.5f)) {
            val spare = tyreStates.find { it.position == TyrePosition.SPARE }
            SpareCard(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                alarmState = spare?.alarmState ?: AlarmState.CLEAR,
                sensorState = spare?.sensorState ?: SensorState.DEAD,
                pressure = spare?.reading?.pressurePsi?.let { "%.1f".format(it) } ?: "--",
                temp = spare?.reading?.tempC?.toString() ?: "--",
                lastSeenMs = spare?.reading?.timestampMs,
                onClick = tapHandler(spare)
            )
        }
    }
}
