package com.example.treel_tpms.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val glassShape = RoundedCornerShape(14.dp)

@Composable
fun AlarmConfigScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val alarmConfig by viewModel.alarmConfig.collectAsState()

    var lowPressure by remember(alarmConfig) { mutableFloatStateOf(alarmConfig?.pressureLow ?: 25f) }
    var highPressure by remember(alarmConfig) { mutableFloatStateOf(alarmConfig?.pressureHigh ?: 45f) }
    var highTemp by remember(alarmConfig) { mutableIntStateOf(alarmConfig?.tempHigh ?: 80) }
    var snoozeMin by remember(alarmConfig) { mutableIntStateOf(alarmConfig?.snoozeMin ?: 5) }
    var alertDelaySec by remember(alarmConfig) { mutableIntStateOf(alarmConfig?.alertDelaySec ?: 0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkSlate)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        AlarmPageStatusBar(onBack = onBack, title = "ALARM THRESHOLDS")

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
                    text = "PRESSURE & TEMPERATURE LIMITS",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))

                ThresholdSlider(
                    label = "Min Pressure",
                    value = lowPressure,
                    unit = "PSI",
                    range = 15f..50f,
                    onStepper = { delta ->
                        lowPressure = (lowPressure + delta).coerceIn(15f, 50f)
                    },
                    color = StatusGreen
                )
                Spacer(Modifier.height(8.dp))

                ThresholdSlider(
                    label = "Max Pressure",
                    value = highPressure,
                    unit = "PSI",
                    range = 25f..65f,
                    onStepper = { delta ->
                        highPressure = (highPressure + delta).coerceIn(25f, 65f)
                    },
                    color = StatusYellow
                )
                Spacer(Modifier.height(8.dp))

                ThresholdSlider(
                    label = "Max Temperature",
                    value = highTemp.toFloat(),
                    unit = "\u00B0C",
                    range = 50f..120f,
                    onStepper = { delta ->
                        highTemp = (highTemp + delta).coerceIn(50, 120)
                    },
                    color = StatusRed
                )

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Spacer(Modifier.height(10.dp))

                Text(
                    text = "ALARM BEHAVIOR",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))

                ThresholdSlider(
                    label = "Snooze Duration",
                    value = snoozeMin.toFloat(),
                    unit = "MIN",
                    range = 1f..30f,
                    onStepper = { delta ->
                        snoozeMin = (snoozeMin + delta).coerceIn(1, 30)
                    },
                    color = NeonCyan
                )
                Spacer(Modifier.height(8.dp))

                ThresholdSlider(
                    label = "Alert Delay",
                    value = alertDelaySec.toFloat(),
                    unit = "SEC",
                    range = 0f..30f,
                    onStepper = { delta ->
                        alertDelaySec = (alertDelaySec + delta).coerceIn(0, 30)
                    },
                    color = NeonCyan
                )

                Spacer(Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(NeonGreen.copy(alpha = 0.08f))
                        .border(0.5.dp, NeonGreen.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                        .clickable {
                            viewModel.updateAlarmThresholds(lowPressure, highPressure, highTemp)
                            viewModel.updateSnoozeMin(snoozeMin)
                            viewModel.updateAlertDelaySec(alertDelaySec)
                            onBack()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SAVE ALL",
                        color = NeonGreen.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmPageStatusBar(onBack: () -> Unit, title: String) {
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
        Text(title, color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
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
private fun ThresholdSlider(
    label: String,
    value: Float,
    unit: String,
    range: ClosedFloatingPointRange<Float>,
    onStepper: (Int) -> Unit,
    color: Color
) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    value.toInt().toString(),
                    color = color,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(4.dp))
                Text(unit, color = Color.White.copy(alpha = 0.35f), fontSize = 8.sp, fontFamily = FontFamily.Monospace)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepperBtn(text = "-", onClick = { onStepper(-1) })
            Canvas(
                modifier = Modifier.weight(1f).height(22.dp)
            ) {
                val trackH = 4f; val trackY = size.height / 2f; val pad = 4f; val trackW = size.width - pad * 2
                drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(pad, trackY - trackH / 2f), Size(trackW, trackH), CornerRadius(trackH / 2f))
                val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                val fillW = trackW * fraction
                drawRoundRect(color.copy(alpha = 0.5f), Offset(pad, trackY - trackH / 2f), Size(fillW, trackH), CornerRadius(trackH / 2f))
                val knobX = pad + fillW
                drawCircle(color, radius = 7f, center = Offset(knobX, trackY))
                drawCircle(Color.White, radius = 3f, center = Offset(knobX, trackY))
            }
            StepperBtn(text = "+", onClick = { onStepper(1) })
        }
    }
}

@Composable
private fun StepperBtn(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.06f))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}
