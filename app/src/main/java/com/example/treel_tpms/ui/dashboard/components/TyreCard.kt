package com.example.treel_tpms.ui.dashboard.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.treel_tpms.alarm.AlarmState
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.watchdog.SensorState
import kotlinx.coroutines.delay

private val cardShape = RoundedCornerShape(Radii.card)
private val chipShape = RoundedCornerShape(Radii.chip)

@Composable
fun TyreCard(
    position: TyrePosition,
    modifier: Modifier = Modifier,
    alarmState: AlarmState = AlarmState.CLEAR,
    sensorState: SensorState = SensorState.ACTIVE,
    pressure: String = "--",
    temp: String = "--",
    snoozeRemainingSec: Int = 0,
    lastSeenMs: Long? = null,
    onClick: () -> Unit = {}
) {
    val psi = pressure.toFloatOrNull()
    val pressureFraction = psi?.let { (it / 40f).coerceIn(0f, 1f) } ?: 0.5f

    var displaySec by remember(snoozeRemainingSec) { mutableIntStateOf(snoozeRemainingSec) }
    LaunchedEffect(displaySec) {
        if (displaySec > 0) {
            delay(1000)
            displaySec--
        }
    }

    val lastSeenText = lastSeenAgoText(lastSeenMs)

    // Static (no infinite animation): the old pulsing glow forced a redraw of every card ~60x/second,
    // far too heavy for a low-end head unit.
    val glowAlpha = 0.8f

    val borderGlow = when {
        alarmState == AlarmState.TRIGGERED -> AppColors.danger.copy(alpha = glowAlpha)
        alarmState == AlarmState.SNOOZED -> AppColors.warning.copy(alpha = 0.5f)
        sensorState == SensorState.DEAD -> AppColors.danger.copy(alpha = glowAlpha * 0.5f)
        sensorState == SensorState.WARNING -> AppColors.warning.copy(alpha = glowAlpha)
        else -> AppColors.success.copy(alpha = glowAlpha * 0.3f)
    }

    // Status is conveyed by COLOUR only (no Normal/Warning/No-signal text).
    val statusColor = when {
        alarmState == AlarmState.TRIGGERED -> AppColors.danger
        alarmState == AlarmState.SNOOZED -> AppColors.warning
        sensorState == SensorState.DEAD -> AppColors.danger
        sensorState == SensorState.WARNING -> AppColors.warning
        else -> AppColors.success
    }

    // Whole-card highlight so an alarm is obvious at a glance while driving.
    val cardFill = when {
        alarmState == AlarmState.TRIGGERED -> AppColors.danger.copy(alpha = 0.60f)
        alarmState == AlarmState.SNOOZED -> AppColors.warning.copy(alpha = 0.30f)
        sensorState == SensorState.WARNING -> AppColors.warning.copy(alpha = 0.22f)
        else -> Color.Transparent
    }
    val borderWidth = if (alarmState == AlarmState.TRIGGERED) 3.dp else 0.5.dp
    val borderColor = if (alarmState == AlarmState.TRIGGERED) AppColors.danger else AppColors.separator
    Box(
        modifier = modifier
            .clip(cardShape)
            .background(cardFill, cardShape)
            .border(borderWidth, borderColor, cardShape)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md, vertical = Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TireIcon(size = IconSize.sm, color = borderGlow)
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        text = positionLabel(position),
                        color = AppColors.labelPrimary,
                        fontSize = FontSize.footnote,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = AppFont.family
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Snooze keeps a countdown (it conveys time, not just status).
                        if (alarmState == AlarmState.SNOOZED && displaySec > 0) {
                            Text(
                                text = "${displaySec}s",
                                color = AppColors.warning,
                                fontSize = FontSize.caption2,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = AppFont.family
                            )
                            Spacer(Modifier.width(Spacing.xs))
                        }
                        // Status = colour-only dot.
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                    }
                    // Live "last signal received" counter.
                    if (lastSeenText != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = lastSeenText,
                            color = AppColors.labelTertiary,
                            fontSize = FontSize.caption2,
                            fontFamily = AppFont.family
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = pressure,
                            color = AppColors.labelPrimary,
                            fontSize = FontSize.title2,
                            fontWeight = FontWeight.Bold,
                            fontFamily = AppFont.family
                        )
                        Spacer(Modifier.width(Spacing.xs))
                        Text(
                            text = "PSI",
                            color = AppColors.labelTertiary,
                            fontSize = FontSize.caption2,
                            fontFamily = AppFont.family,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = temp,
                            color = NeonCyan,
                            fontSize = FontSize.subhead,
                            fontWeight = FontWeight.Medium,
                            fontFamily = AppFont.family
                        )
                        Spacer(Modifier.width(Spacing.xs))
                        Text(
                            text = "°C",
                            color = AppColors.labelTertiary,
                            fontSize = FontSize.caption2,
                            fontFamily = AppFont.family,
                            modifier = Modifier.padding(bottom = 1.dp)
                        )
                    }
                }

                Spacer(Modifier.width(Spacing.sm))

                StatusArc(
                    fraction = pressureFraction,
                    size = 40.dp,
                    strokeWidth = 4.dp
                )
            }
        }
    }
}

/** Returns a live "Ns ago" style string that re-ticks every second, or null if never seen. */
@Composable
fun lastSeenAgoText(lastSeenMs: Long?): String? {
    if (lastSeenMs == null) return null
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(5000)
        }
    }
    val secs = ((nowMs - lastSeenMs) / 1000).coerceAtLeast(0)
    return when {
        secs < 1 -> "just now"
        secs < 60 -> "${secs}s ago"
        secs < 3600 -> "${secs / 60}m ago"
        else -> "${secs / 3600}h ago"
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
fun StatusArc(fraction: Float, size: Dp, strokeWidth: Dp) {
    val arcColor = when {
        fraction > 0.75f -> AppColors.success
        fraction > 0.5f -> AppColors.warning
        else -> AppColors.danger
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
    TyrePosition.FRONT_LEFT -> "Front Left"
    TyrePosition.FRONT_RIGHT -> "Front Right"
    TyrePosition.REAR_LEFT -> "Rear Left"
    TyrePosition.REAR_RIGHT -> "Rear Right"
    TyrePosition.SPARE -> "Spare"
}
