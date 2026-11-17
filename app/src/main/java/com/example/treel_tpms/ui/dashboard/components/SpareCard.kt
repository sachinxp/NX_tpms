package com.example.treel_tpms.ui.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.treel_tpms.alarm.AlarmState
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.watchdog.SensorState

private val cardShape = RoundedCornerShape(Radii.card)
private val chipShape = RoundedCornerShape(Radii.chip)

/**
 * Spare tyre card — wide and short. Horizontal layout: Spare › Pressure › Graph.
 */
@Composable
fun SpareCard(
    modifier: Modifier = Modifier,
    alarmState: AlarmState = AlarmState.CLEAR,
    sensorState: SensorState = SensorState.DEAD,
    pressure: String = "--",
    temp: String = "--",
    lastSeenMs: Long? = null,
    onClick: () -> Unit = {}
) {
    val psi = pressure.toFloatOrNull()
    val fraction = psi?.let { (it / 40f).coerceIn(0f, 1f) } ?: 0.5f
    val lastSeenText = lastSeenAgoText(lastSeenMs)

    // Status is conveyed by COLOUR only.
    val statusColor = when {
        alarmState == AlarmState.TRIGGERED -> AppColors.danger
        alarmState == AlarmState.SNOOZED -> AppColors.warning
        sensorState == SensorState.DEAD -> AppColors.danger
        sensorState == SensorState.WARNING -> AppColors.warning
        else -> AppColors.success
    }

    val cardFill = when {
        alarmState == AlarmState.TRIGGERED -> AppColors.danger.copy(alpha = 0.60f)
        alarmState == AlarmState.SNOOZED -> AppColors.warning.copy(alpha = 0.30f)
        sensorState == SensorState.WARNING -> AppColors.warning.copy(alpha = 0.22f)
        else -> Color.Transparent
    }
    val alarmed = alarmState == AlarmState.TRIGGERED
    Row(
        modifier = modifier
            .clip(cardShape)
            .background(cardFill, cardShape)
            .border(if (alarmed) 3.dp else 0.5.dp, if (alarmed) AppColors.danger else AppColors.warning.copy(alpha = 0.4f), cardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1) Spare label + status
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Spare",
                    color = AppColors.warning,
                    fontSize = FontSize.subhead,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = AppFont.family
                )
                Spacer(Modifier.width(Spacing.sm))
                // Status = colour-only dot.
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
            }
            if (lastSeenText != null) {
                Text(
                    lastSeenText,
                    color = AppColors.labelTertiary,
                    fontSize = FontSize.caption2,
                    fontFamily = AppFont.family
                )
            }
        }

        VerticalDivider()

        // 2) Pressure (+ temp)
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
            Text(
                pressure,
                color = AppColors.labelPrimary,
                fontSize = FontSize.title2,
                fontWeight = FontWeight.Bold,
                fontFamily = AppFont.family
            )
            Spacer(Modifier.width(Spacing.xs))
            Text(
                "PSI",
                color = AppColors.labelTertiary,
                fontSize = FontSize.caption2,
                fontFamily = AppFont.family,
                modifier = Modifier.padding(bottom = 3.dp)
            )
            Spacer(Modifier.width(Spacing.md))
            Text(
                "$temp°C",
                color = NeonCyan,
                fontSize = FontSize.footnote,
                fontFamily = AppFont.family,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }

        VerticalDivider()

        // 3) Graph
        Box(modifier = Modifier.padding(start = Spacing.md), contentAlignment = Alignment.Center) {
            StatusArc(fraction = fraction, size = 40.dp, strokeWidth = 4.dp)
        }
    }
}

@Composable
private fun VerticalDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = Spacing.sm)
            .width(1.dp)
            .height(28.dp)
            .background(AppColors.separator)
    )
}
