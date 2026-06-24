package com.example.treel_tpms.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val glassShape = RoundedCornerShape(14.dp)

@Composable
fun SensorTimeoutConfigScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settingsState.collectAsState()
    var warningThreshold by remember(settings) { mutableStateOf((settings?.warningThresholdMin ?: 7).toString()) }
    var deadTimeout by remember(settings) { mutableStateOf((settings?.deadTimeoutMin ?: 10).toString()) }

    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        TimeoutStatusBar(onBack = onBack)

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp).verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite).padding(14.dp)
            ) {
                Text(
                    text = "SENSOR TIMEOUT CONFIGURATION",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))

                TimeoutField("Warning Threshold (Minutes)", warningThreshold, { warningThreshold = it }, "Tyre turns amber after this delay")
                Spacer(Modifier.height(12.dp))
                TimeoutField("Dead Timeout (Minutes)", deadTimeout, { deadTimeout = it }, "Marked no-signal / alarm after this delay")

                Spacer(Modifier.height(16.dp))

                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(NeonGreen.copy(alpha = 0.08f))
                        .border(0.5.dp, NeonGreen.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                        .clickable {
                            viewModel.updateTimeouts(warningThreshold.toIntOrNull() ?: 7, deadTimeout.toIntOrNull() ?: 10)
                            onBack()
                        }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("SAVE THRESHOLDS", color = NeonGreen.copy(alpha = 0.8f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
            }
        }
    }
}

@Composable
private fun TimeoutStatusBar(onBack: () -> Unit) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    Row(
        modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NeonGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text("TIMEOUT CONFIG", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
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
private fun TimeoutField(label: String, value: String, onValueChange: (String) -> Unit, hint: String) {
    Column {
        Text(label, color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.05f)).border(0.5.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = LocalTextStyle.current.copy(color = NeonGreen, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text(hint, color = Color.White.copy(alpha = 0.25f), fontSize = 8.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
    }
}
