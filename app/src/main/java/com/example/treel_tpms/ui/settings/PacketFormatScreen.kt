package com.example.treel_tpms.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val glassShape = RoundedCornerShape(14.dp)
private val fieldShape = RoundedCornerShape(8.dp)

@Composable
fun PacketFormatScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val packetConfig by viewModel.packetConfig.collectAsState()
    var length by remember(packetConfig) { mutableStateOf((packetConfig?.packetLength ?: 23).toString()) }
    var pOffset by remember(packetConfig) { mutableStateOf((packetConfig?.pressureByteOffset ?: 21).toString()) }
    var tOffset by remember(packetConfig) { mutableStateOf((packetConfig?.tempByteOffset ?: 22).toString()) }
    var pScaling by remember(packetConfig) { mutableStateOf((packetConfig?.pressureScaling ?: 1.0f).toString()) }
    var tSubtract by remember(packetConfig) { mutableStateOf((packetConfig?.tempOffset ?: 110).toString()) }

    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        PacketStatusBar(onBack = onBack)

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp).verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite).padding(14.dp)
            ) {
                Text(
                    text = "BLE PACKET PARSER",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))

                PacketField("Packet Total Length", length, { length = it }, KeyboardType.Number)
                Spacer(Modifier.height(10.dp))
                PacketField("Pressure Byte Index", pOffset, { pOffset = it }, KeyboardType.Number)
                Spacer(Modifier.height(10.dp))
                PacketField("Temperature Byte Index", tOffset, { tOffset = it }, KeyboardType.Number)
                Spacer(Modifier.height(10.dp))
                PacketField("Pressure Scaling Factor", pScaling, { pScaling = it }, KeyboardType.Decimal)
                Spacer(Modifier.height(10.dp))
                PacketField("Temperature Offset", tSubtract, { tSubtract = it }, KeyboardType.Number)

                Spacer(Modifier.height(16.dp))

                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(NeonGreen.copy(alpha = 0.08f))
                        .border(0.5.dp, NeonGreen.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                        .clickable {
                            viewModel.updatePacketConfig(
                                com.example.treel_tpms.data.datastore.PacketConfig(
                                    packetLength = length.toIntOrNull() ?: 23,
                                    pressureByteOffset = pOffset.toIntOrNull() ?: 21,
                                    tempByteOffset = tOffset.toIntOrNull() ?: 22,
                                    pressureScaling = pScaling.toFloatOrNull() ?: 1.0f,
                                    tempOffset = tSubtract.toIntOrNull() ?: 110
                                )
                            )
                            onBack()
                        }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("UPDATE PARSER", color = NeonGreen.copy(alpha = 0.8f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
            }
        }
    }
}

@Composable
private fun PacketStatusBar(onBack: () -> Unit) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    Row(
        modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.ArrowBack, "Back", tint = NeonGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text("PACKET FORMAT", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        Spacer(Modifier.weight(1f))
        Text(timeFormat.format(Date()), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Wifi, null, tint = NeonGreen.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
            Icon(Icons.Default.Bluetooth, null, tint = NeonGreen.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun PacketField(label: String, value: String, onValueChange: (String) -> Unit, keyboardType: KeyboardType) {
    Column {
        Text(label, color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier.fillMaxWidth().clip(fieldShape).background(Color.White.copy(alpha = 0.05f)).border(0.5.dp, Color.White.copy(alpha = 0.1f), fieldShape).padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = LocalTextStyle.current.copy(color = NeonGreen, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
