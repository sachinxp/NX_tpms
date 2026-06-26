package com.example.treel_tpms.ui.sensorconfig

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.SensorConfigViewModel

private val glassShape = RoundedCornerShape(14.dp)
private val fieldShape = RoundedCornerShape(8.dp)

@Composable
fun ExchangeTyresScreen(
    onBack: () -> Unit,
    viewModel: SensorConfigViewModel = hiltViewModel()
) {
    val configs by viewModel.sensorConfigs.collectAsState()
    val context = LocalContext.current
    val byPosition = configs.associateBy { it.tyrePosition }

    var first by remember { mutableStateOf<TyrePosition?>(null) }
    var second by remember { mutableStateOf<TyrePosition?>(null) }

    fun toggle(p: TyrePosition) {
        when (p) {
            first -> first = null
            second -> second = null
            else -> if (first == null) first = p else if (second == null) second = p else { first = second; second = p }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NeonGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Default.SwapHoriz, null, tint = NeonCyan.copy(alpha = 0.9f), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("EXCHANGE TYRES", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp).verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite).padding(14.dp)
            ) {
                Text(
                    "Pick two positions to swap their sensors — use this after a tyre rotation.",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.height(12.dp))

                if (configs.isEmpty()) {
                    Text("No sensors paired", color = Color.White.copy(alpha = 0.4f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                } else {
                    TyrePosition.entries.forEach { p ->
                        val mac = byPosition[p]?.sensorMac
                        val order = when (p) { first -> "1"; second -> "2"; else -> null }
                        val selected = order != null
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(fieldShape)
                                .background(if (selected) NeonCyan.copy(alpha = 0.14f) else GlassWhite)
                                .border(0.5.dp, if (selected) NeonCyan.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.06f), fieldShape)
                                .clickable { toggle(p) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    p.name.replace("_", " "),
                                    color = if (selected) NeonCyan else Color.White.copy(alpha = 0.85f),
                                    fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold
                                )
                                Text(
                                    mac ?: "empty",
                                    color = Color.White.copy(alpha = 0.35f), fontSize = 8.sp, fontFamily = FontFamily.Monospace
                                )
                            }
                            if (order != null) {
                                Box(
                                    modifier = Modifier.size(20.dp).clip(RoundedCornerShape(10.dp)).background(NeonCyan.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(order, color = NeonCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    val ready = first != null && second != null && first != second
                    Box(
                        modifier = Modifier.fillMaxWidth().clip(fieldShape)
                            .background(if (ready) NeonCyan.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
                            .border(0.5.dp, if (ready) NeonCyan.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.08f), fieldShape)
                            .clickable(enabled = ready) {
                                val a = first!!; val b = second!!
                                viewModel.exchangePositions(a, b)
                                Toast.makeText(
                                    context,
                                    "Swapped ${a.name.replace("_", " ")} ↔ ${b.name.replace("_", " ")}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                first = null; second = null
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "SWAP SELECTED",
                            color = if (ready) NeonCyan else Color.White.copy(alpha = 0.3f),
                            fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                        )
                    }
                }
            }
        }
    }
}
