package com.example.treel_tpms.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.treel_tpms.esp.UsbEspLink
import com.example.treel_tpms.ui.overlay.OverlaySettingsCard
import com.example.treel_tpms.ui.theme.DarkSlate
import com.example.treel_tpms.ui.theme.GlassWhite
import com.example.treel_tpms.ui.theme.NeonGreen
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** Lets composables reach the singleton USB link without touching SettingsViewModel. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface EspLinkEntryPoint {
    fun espLink(): UsbEspLink
}

@Composable
fun rememberEspLink(): UsbEspLink {
    val ctx = LocalContext.current.applicationContext
    return remember { EntryPointAccessors.fromApplication(ctx, EspLinkEntryPoint::class.java).espLink() }
}

private val mono = FontFamily.Monospace

/** Dark glass dialog matching the Settings screen. */
@Composable
fun SettingsDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(14.dp)
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .heightIn(max = 420.dp)
                .clip(shape)
                .background(DarkSlate)
                .border(0.5.dp, Color.White.copy(alpha = 0.12f), shape)
                .padding(14.dp)
        ) {
            Text(
                title.uppercase(), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp,
                fontFamily = mono, letterSpacing = 2.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("CLOSE", color = NeonGreen, fontSize = 11.sp, fontFamily = mono) }
            }
        }
    }
}

@Composable
fun OverlayDialog(onDismiss: () -> Unit) {
    SettingsDialog("Floating Overlay", onDismiss) { OverlaySettingsCard() }
}

@Composable
fun EspAdapterDialog(onDismiss: () -> Unit) {
    val esp = rememberEspLink()
    val state by esp.state.collectAsState()
    val info by esp.info.collectAsState()
    val found by esp.discovered.collectAsState()
    var scanning by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    val flash by esp.flashState.collectAsState()
    val raw by esp.rawTail.collectAsState()
    val crash by esp.crashInfo.collectAsState()
    val diag by esp.diagInfo.collectAsState()
    val ctx = LocalContext.current

    fun startFlash(bytes: ByteArray, name: String) {
        // ".merged.bin" = bootloader+partitions+app at 0x0; plain app image goes to 0x10000
        esp.flashFirmware(bytes, if (name.contains("merged", ignoreCase = true)) 0x0 else 0x10000)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Thread {
            val bytes = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (bytes == null || bytes.isEmpty()) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(ctx, "Could not read that file", Toast.LENGTH_SHORT).show()
                }
            } else startFlash(bytes, uri.lastPathSegment ?: "")
        }.start()
    }

    val connected = state == UsbEspLink.State.CONNECTED
    val statusText = when (state) {
        UsbEspLink.State.CONNECTED -> "Connected"
        UsbEspLink.State.HANDSHAKING -> "Handshaking..."
        UsbEspLink.State.SEARCHING -> "Searching for adapter on USB"
        UsbEspLink.State.STOPPED -> "Stopped (monitoring service not running)"
    }

    SettingsDialog("ESP32 Adapter", { if (scanning) esp.stopDiscovery(); onDismiss() }) {
        Text(
            "BLE adapter over USB serial for head units without Bluetooth. Used automatically when " +
                "plugged in; otherwise the built-in Bluetooth is used.",
            color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp, fontFamily = mono
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(9.dp).clip(RoundedCornerShape(5.dp))
                    .background(if (connected) NeonGreen else Color.White.copy(alpha = 0.3f))
            )
            Spacer(Modifier.width(8.dp))
            Text(statusText, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontFamily = mono, fontWeight = FontWeight.Bold)
        }
        if (!connected) Text(
            if (raw.isEmpty()) "RX: (nothing received)" else "RX: $raw",
            color = Color.White.copy(alpha = 0.4f), fontSize = 8.sp, fontFamily = mono
        )
        if (!connected && diag.isNotEmpty()) Text(
            "DIAG: $diag",
            color = Color(0xFF80D8FF), fontSize = 9.sp, fontFamily = mono
        )
        if (!connected && crash.isNotEmpty()) Text(
            "CRASH: $crash",
            color = Color(0xFFFF8A80), fontSize = 9.sp, fontFamily = mono
        )
        info?.let {
            Text(it, color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, fontFamily = mono)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(
            enabled = connected,
            onClick = {
                if (scanning) esp.stopDiscovery() else esp.startDiscovery()
                scanning = !scanning
            }
        ) {
            Text(
                if (scanning) "STOP SCAN" else "SCAN FOR SENSORS VIA ESP32",
                color = if (connected) NeonGreen else Color.White.copy(alpha = 0.3f),
                fontSize = 11.sp, fontFamily = mono
            )
        }
        if (!connected) {
            Text("Plug in the ESP32 and allow USB access (tick \"always\").",
                color = Color.White.copy(alpha = 0.35f), fontSize = 10.sp, fontFamily = mono)
        }
        Spacer(Modifier.height(10.dp))
        Text("FIRMWARE", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp,
            fontFamily = mono, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
        Row {
            TextButton(enabled = !flash.running, onClick = {
                val bytes = runCatching { ctx.assets.open("esp32/nxtpms_esp32.merged.bin").use { it.readBytes() } }.getOrNull()
                if (bytes == null) Toast.makeText(ctx, "No bundled firmware. Use 'From file'.", Toast.LENGTH_LONG).show()
                else startFlash(bytes, "merged")
            }) { Text("FLASH BUNDLED", color = NeonGreen, fontSize = 11.sp, fontFamily = mono) }
            TextButton(enabled = !flash.running, onClick = { picker.launch(arrayOf("*/*")) }) {
                Text("FROM FILE...", color = NeonGreen, fontSize = 11.sp, fontFamily = mono)
            }
            TextButton(enabled = !flash.running, onClick = { esp.resetAdapter() }) {
                Text("RESET", color = NeonGreen, fontSize = 11.sp, fontFamily = mono)
            }
        }
        if (flash.message.isNotEmpty()) {
            Text(flash.message, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontFamily = mono)
            if (flash.running) androidx.compose.material3.LinearProgressIndicator(
                progress = { flash.percent / 100f }, color = NeonGreen,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
        Text("Do not unplug the adapter while flashing.", color = Color.White.copy(alpha = 0.3f), fontSize = 9.sp, fontFamily = mono)
        if (scanning) {
            Spacer(Modifier.height(6.dp))
            Text("FOUND ${found.size}", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp,
                fontFamily = mono, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
            found.sortedByDescending { it.rssi }.take(12).forEach { d ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(8.dp)).background(GlassWhite).padding(8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(d.name.ifBlank { "(no name)" }, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontFamily = mono)
                        Text(d.mac, color = Color.White.copy(alpha = 0.4f), fontSize = 9.sp, fontFamily = mono)
                    }
                    Text("${d.rssi} dBm", color = NeonGreen.copy(alpha = 0.8f), fontSize = 10.sp, fontFamily = mono)
                }
            }
        }
    }
}
