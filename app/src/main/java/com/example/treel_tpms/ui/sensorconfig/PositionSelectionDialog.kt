package com.example.treel_tpms.ui.sensorconfig

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.ui.theme.*

private val glassShape = RoundedCornerShape(14.dp)

@Composable
fun PositionSelectionDialog(
    onDismiss: () -> Unit,
    onPositionSelected: (TyrePosition) -> Unit,
    assignedByPosition: Map<TyrePosition, String> = emptyMap()
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSlateLight,
        titleContentColor = NeonGreen,
        textContentColor = Color.White.copy(alpha = 0.8f),
        title = {
            Text("SELECT TYRE POSITION", fontFamily = FontFamily.Monospace, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                TyrePosition.entries.forEach { position ->
                    val assignedMac = assignedByPosition[position]
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite)
                            .border(0.5.dp, Color.White.copy(alpha = 0.06f), glassShape)
                            .clickable { onPositionSelected(position) }   // always selectable (overwrite allowed)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            position.name.replace("_", " "),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        if (assignedMac != null) {
                            // Indicate the position is already taken — selecting overwrites it.
                            Text(
                                "assigned · overwrite",
                                color = StatusYellow.copy(alpha = 0.85f),
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = NeonGreen.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp)
            }
        }
    )
}
