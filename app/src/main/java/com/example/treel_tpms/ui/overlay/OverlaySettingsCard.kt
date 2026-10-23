package com.example.treel_tpms.ui.overlay

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * "Floating overlay" controls for the Settings screen. Drop `OverlaySettingsCard()` into
 * SettingsScreen's column; it reads/writes OverlaySettings directly (no ViewModel needed).
 */
@Composable
fun OverlaySettingsCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var s by remember { mutableStateOf(OverlaySettings.load(ctx)) }
    var granted by remember { mutableStateOf(TpmsOverlayManager.canDraw(ctx)) }

    // re-check the permission when coming back from the system settings screen
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) granted = TpmsOverlayManager.canDraw(ctx)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    fun update(n: OverlaySettings) { s = n; n.save(ctx); TpmsOverlayManager.refresh(ctx) }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Floating overlay", style = MaterialTheme.typography.titleMedium)
            Text(
                "Small tyre-pressure panel shown over other apps, even full-screen ones.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Show over other apps")
                Switch(checked = s.enabled, onCheckedChange = { on ->
                    if (on && !granted) requestOverlayPermission(ctx) else update(s.copy(enabled = on))
                })
            }
            if (!granted) {
                Text(
                    "Permission needed: Display over other apps.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = { requestOverlayPermission(ctx) }) { Text("Grant permission") }
            }
            Text("Opacity: ${s.opacityPct}%")
            Slider(
                value = s.opacityPct.toFloat(), valueRange = 20f..100f,
                onValueChange = { update(s.copy(opacityPct = it.toInt())) }
            )
            Text("Size: ${s.sizeDp} dp")
            Slider(
                value = s.sizeDp.toFloat(), valueRange = 100f..260f,
                onValueChange = { update(s.copy(sizeDp = it.toInt())) }
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Lock (touch passes through)")
                Switch(checked = s.locked, onCheckedChange = { update(s.copy(locked = it)) })
            }
            OutlinedButton(onClick = {
                s = s.copy(x = -1, y = -1); s.save(ctx); TpmsOverlayManager.recreate(ctx)
            }) { Text("Reset position") }
        }
    }
}

private fun requestOverlayPermission(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(
            ctx, "Not available here. Run: adb shell appops set ${ctx.packageName} SYSTEM_ALERT_WINDOW allow",
            Toast.LENGTH_LONG
        ).show()
    }
}
