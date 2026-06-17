package com.example.treel_tpms.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.HistoryViewModel
import com.patrykandpatrick.vico.compose.axis.horizontal.rememberBottomAxis
import com.patrykandpatrick.vico.compose.axis.vertical.rememberStartAxis
import com.patrykandpatrick.vico.compose.chart.Chart
import com.patrykandpatrick.vico.compose.chart.line.lineChart
import com.patrykandpatrick.vico.core.entry.entryModelOf
import java.text.SimpleDateFormat
import java.util.*

private val glassShape = RoundedCornerShape(14.dp)

@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val readings by viewModel.readings.collectAsState()
    val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    LaunchedEffect(Unit) { viewModel.loadAllHistory() }

    val chartEntryModel = remember(readings) {
        if (readings.isEmpty()) null
        else {
            val entries = readings.take(20).reversed().mapIndexed { index, reading ->
                index.toFloat() to reading.pressurePsi
            }
            entryModelOf(*entries.map { it.second as Number }.toTypedArray())
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        HistoryStatusBar(onBack = onBack)

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite).padding(14.dp)
            ) {
                Text(
                    text = "PRESSURE HISTORY",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))

                if (chartEntryModel != null) {
                    Chart(
                        chart = lineChart(),
                        model = chartEntryModel,
                        startAxis = rememberStartAxis(),
                        bottomAxis = rememberBottomAxis(),
                        modifier = Modifier.fillMaxWidth().height(200.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No historical data", color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).clip(glassShape).background(GlassWhite).padding(8.dp)
            ) {
                Text(
                    text = "RECENT READINGS",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(readings) { reading ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                reading.tyrePosition.name.replace("_", " "),
                                color = NeonGreen.copy(alpha = 0.7f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${"%.1f".format(reading.pressurePsi)} PSI",
                                color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = FontFamily.Monospace
                            )
                            Text(
                                "${reading.tempC}\u00B0C",
                                color = NeonCyan.copy(alpha = 0.7f), fontSize = 10.sp, fontFamily = FontFamily.Monospace
                            )
                            Text(
                                sdf.format(Date(reading.timestampMs)),
                                color = Color.White.copy(alpha = 0.35f), fontSize = 8.sp, fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryStatusBar(onBack: () -> Unit) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    Row(
        modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NeonGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text("HISTORY", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        Spacer(Modifier.weight(1f))
        Text(timeFormat.format(Date()), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Wifi, null, tint = NeonGreen.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
            Icon(Icons.Default.Bluetooth, null, tint = NeonGreen.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
        }
    }
}
