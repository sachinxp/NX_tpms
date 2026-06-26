package com.example.treel_tpms.ui.sensorconfig

import android.bluetooth.le.ScanResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Delete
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
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.SensorConfigViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val glassShape = RoundedCornerShape(14.dp)
private val fieldShape = RoundedCornerShape(8.dp)

@Composable
fun SensorConfigScreen(
    onBack: () -> Unit,
    viewModel: SensorConfigViewModel = hiltViewModel()
) {
    val sensorConfigs by viewModel.sensorConfigs.collectAsState()
    var showScanSheet by remember { mutableStateOf(false) }
    var selectedResult by remember { mutableStateOf<ScanResult?>(null) }
    var showPositionDialog by remember { mutableStateOf(false) }

    // Full-screen scanning. Stays open through assignment so multiple sensors can be
    // paired without re-scanning; already-assigned sensors are filtered out.
    if (showScanSheet) {
        val assignedMacs = sensorConfigs.map { it.sensorMac }.toSet()
        BleDeviceListScreen(
            assignedMacs = assignedMacs,
            onClose = { showScanSheet = false },
            onDeviceSelected = { result ->
                selectedResult = result
                showPositionDialog = true
            }
        )
        if (showPositionDialog && selectedResult != null) {
            val assignedByPosition = sensorConfigs.associate { it.tyrePosition to it.sensorMac }
            PositionSelectionDialog(
                assignedByPosition = assignedByPosition,
                onDismiss = {
                    showPositionDialog = false
                    selectedResult = null
                },
                onPositionSelected = { position ->
                    viewModel.saveSensorAssignment(
                        mac = selectedResult!!.device.address,
                        position = position,
                        name = selectedResult!!.device.name ?: "NX Sensor"
                    )
                    showPositionDialog = false
                    selectedResult = null
                    // Scan stays open; the newly assigned sensor drops off the list.
                }
            )
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        SensorConfigStatusBar(onBack = onBack)

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite).padding(14.dp)
            ) {
                Text(
                    text = "SENSOR CONFIGURATION",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))

                Box(
                    modifier = Modifier.fillMaxWidth().clip(fieldShape).background(NeonGreen.copy(alpha = 0.08f))
                        .border(0.5.dp, NeonGreen.copy(alpha = 0.2f), fieldShape)
                        .clickable { showScanSheet = true }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.BluetoothSearching, null, tint = NeonGreen.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        Text("SCAN FOR SENSORS", color = NeonGreen.copy(alpha = 0.8f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    }
                }

            }

            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).clip(glassShape).background(GlassWhite).padding(8.dp)
            ) {
                Text(
                    text = "PAIRED SENSORS",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )

                if (sensorConfigs.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No sensors paired", color = Color.White.copy(alpha = 0.4f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(sensorConfigs) { config ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        config.tyrePosition.name.replace("_", " "),
                                        color = NeonGreen.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        config.sensorMac,
                                        color = Color.White.copy(alpha = 0.35f), fontSize = 8.sp, fontFamily = FontFamily.Monospace
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteSensor(config.sensorMac) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Delete, "Delete", tint = StatusRed.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SensorConfigStatusBar(onBack: () -> Unit) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    Row(
        modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NeonGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text("BLE DISCOVERY", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        Spacer(Modifier.weight(1f))
        Text(timeFormat.format(Date()), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Wifi, null, tint = NeonGreen.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
            Icon(Icons.Default.Bluetooth, null, tint = NeonGreen.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
        }
    }
}
