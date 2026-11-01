package com.example.treel_tpms.ui.sensorconfig

import com.example.treel_tpms.ble.ScanItem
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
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
    var selectedResult by remember { mutableStateOf<ScanItem?>(null) }
    var showPositionDialog by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualMac by remember { mutableStateOf<String?>(null) }   // typed MAC waiting for a position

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
                        mac = selectedResult!!.address,
                        position = position,
                        name = selectedResult!!.name ?: "NX Sensor"
                    )
                    showPositionDialog = false
                    selectedResult = null
                    // Scan stays open; the newly assigned sensor drops off the list.
                }
            )
        }
        return
    }

    if (showManualDialog) {
        ManualMacDialog(
            onDismiss = { showManualDialog = false },
            onOk = { mac -> manualMac = mac; showManualDialog = false }
        )
    }
    manualMac?.let { mac ->
        PositionSelectionDialog(
            assignedByPosition = sensorConfigs.associate { it.tyrePosition to it.sensorMac },
            onDismiss = { manualMac = null },
            onPositionSelected = { position ->
                viewModel.saveSensorAssignment(mac = mac, position = position, name = "NX Sensor")
                manualMac = null
            }
        )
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

                Spacer(Modifier.height(8.dp))

                Box(
                    modifier = Modifier.fillMaxWidth().clip(fieldShape).background(Color.White.copy(alpha = 0.06f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.2f), fieldShape)
                        .clickable { showManualDialog = true }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Edit, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        Text("ENTER MAC MANUALLY", color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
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

/** Turns "aa:bb:cc:dd:ee:ff", "AA-BB-CC-DD-EE-FF" or "aabbccddeeff" into "AA:BB:CC:DD:EE:FF"; null if invalid. */
internal fun normalizeMac(input: String): String? {
    val hex = input.trim().uppercase(Locale.US).replace(Regex("[^0-9A-F]"), "")
    if (hex.length != 12) return null
    return hex.chunked(2).joinToString(":")
}

@Composable
private fun ManualMacDialog(onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val mac = normalizeMac(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSlateLight,
        title = { Text("Enter sensor MAC", color = Color.White, fontSize = 14.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Type the 12 hex digits printed on the sensor, e.g. 0E:5F:C4:0B:8E:44 (colons optional).",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(17) },
                    singleLine = true,
                    placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                    isError = text.isNotEmpty() && mac == null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii),
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, color = Color.White, fontSize = 14.sp)
                )
                if (text.isNotEmpty() && mac == null) {
                    Text("Needs exactly 12 hex digits (0-9, A-F).", color = StatusRed, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        },
        confirmButton = { TextButton(onClick = { mac?.let(onOk) }, enabled = mac != null) { Text("NEXT", color = if (mac != null) NeonGreen else Color.Gray) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = Color.White.copy(alpha = 0.7f)) } }
    )
}
