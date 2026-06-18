package com.example.treel_tpms.ui.dashboard.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.treel_tpms.alarm.AlarmState
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.watchdog.SensorState
import kotlinx.coroutines.delay

private val glassShape = RoundedCornerShape(16.dp)

@Composable
fun TyreCard(
    position: TyrePosition,
    modifier: Modifier = Modifier,
    alarmState: AlarmState = AlarmState.CLEAR,
    sensorState: SensorState = SensorState.ACTIVE,
    pressure: String = "--",
    temp: String = "--",
    snoozeRemainingSec: Int = 0,
    onClick: () -> Unit = {}
) {
    val psi = pressure.toFloatOrNull()
    val pressureFraction = psi?.let { (it / 40f).coerceIn(0f, 1f) } ?: 0.5f

    var displaySec by remember(alarmState) { mutableIntStateOf(snoozeRemainingSec) }
    LaunchedEffect(displaySec) {
        if (displaySec > 0) {
            delay(1000)
            displaySec--
        }
    }

    val infiniteTransition = rememberInfiniteTransition()
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    val borderGlow = when {
        alarmState == AlarmState.TRIGGERED -> StatusRed.copy(alpha = glowAlpha)
        alarmState == AlarmState.SNOOZED -> StatusYellow.copy(alpha = 0.5f)
        sensorState == SensorState.DEAD -> StatusRed.copy(alpha = glowAlpha * 0.5f)
        sensorState == SensorState.STALE -> StatusYellow.copy(alpha = glowAlpha)
        else -> NeonGreen.copy(alpha = glowAlpha * 0.3f)
    }

    val statusLabel = when {
        alarmState == AlarmState.TRIGGERED -> "ALARM"
        alarmState == AlarmState.SNOOZED -> "SNOOZED"
        sensorState == SensorState.DEAD -> "NO SIGNAL"
        sensorState == SensorState.STALE -> "STALE"
        else -> "NORMAL"
    }
    val statusColor = when {
        alarmState == AlarmState.TRIGGERED -> StatusRed
        alarmState == AlarmState.SNOOZED -> StatusYellow
        sensorState == SensorState.DEAD -> StatusRed.copy(alpha = 0.5f)
        sensorState == SensorState.STALE -> StatusYellow
        else -> StatusGreen
    }

    Box(
        modifier = modifier
            .padding(6.dp)
            .clip(glassShape)
            .background(GlassWhite, glassShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, DarkSlateLight.copy(alpha = 0.3f))
                    ),
                    glassShape
                )
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TireIcon(size = 18.dp, color = borderGlow)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = positionLabel(position),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (alarmState == AlarmState.SNOOZED) "SNOOZED" else pressure,
                            color = if (alarmState == AlarmState.SNOOZED) StatusYellow else NeonGreen,
                            fontSize = if (alarmState == AlarmState.SNOOZED) 14.sp else 22.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        if (alarmState != AlarmState.SNOOZED) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "PSI",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    if (alarmState == AlarmState.SNOOZED) {
                        Text(
                            text = "${displaySec}s remaining",
                            color = StatusYellow.copy(alpha = 0.7f),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    } else {
                        val barValue = psi?.let { String.format("%.1f", it / 14.504f) } ?: "--"
                        Text(
                            text = "$barValue BAR",
                            color = Color.White.copy(alpha = 0.4f),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = temp,
                            color = NeonCyan,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "\u00B0C",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    val fahr = temp.toFloatOrNull()?.let { String.format("%.0f", it * 1.8f + 32f) } ?: "--"
                    Text(
                        text = "$fahr \u00B0F",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(Modifier.width(8.dp))

                StatusArc(
                    fraction = pressureFraction,
                    size = 48.dp,
                    strokeWidth = 4.dp
                )
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, borderGlow.copy(alpha = 0.1f)),
                        startX = 0f,
                        endX = 2f
                    ),
                    glassShape
                )
        )
    }
}

@Composable
private fun TireIcon(size: Dp, color: Color) {
    Canvas(modifier = Modifier.size(size)) {
        val cx = size.toPx() / 2
        val cy = size.toPx() / 2
        val r = size.toPx() / 2 * 0.7f
        drawCircle(color = color.copy(alpha = 0.3f), radius = r + 2f)
        drawCircle(color = color, radius = r, style = Stroke(width = 2f))
        drawCircle(color = color, radius = r * 0.3f, style = Stroke(width = 1.5f))
        for (i in 0..7) {
            val angle = Math.toRadians((i * 45.0))
            val sx = cx + kotlin.math.cos(angle).toFloat() * r * 0.6f
            val sy = cy + kotlin.math.sin(angle).toFloat() * r * 0.6f
            val ex = cx + kotlin.math.cos(angle).toFloat() * r
            val ey = cy + kotlin.math.sin(angle).toFloat() * r
            drawLine(color = color, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = 1.2f)
        }
    }
}

@Composable
private fun StatusArc(fraction: Float, size: Dp, strokeWidth: Dp) {
    val arcColor = when {
        fraction > 0.75f -> StatusGreen
        fraction > 0.5f -> StatusYellow
        else -> StatusRed
    }
    Canvas(modifier = Modifier.size(size)) {
        val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        val arcSize = Size(size.toPx() - strokeWidth.toPx() * 2, size.toPx() - strokeWidth.toPx() * 2)
        val topLeft = Offset(strokeWidth.toPx(), strokeWidth.toPx())

        drawArc(
            color = Color.White.copy(alpha = 0.1f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = arcColor,
            startAngle = 180f,
            sweepAngle = 180f * fraction.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
    }
}

private fun positionLabel(pos: TyrePosition): String = when (pos) {
    TyrePosition.FRONT_LEFT -> "FL"
    TyrePosition.FRONT_RIGHT -> "FR"
    TyrePosition.REAR_LEFT -> "RL"
    TyrePosition.REAR_RIGHT -> "RR"
    TyrePosition.SPARE -> "SPR"
}
