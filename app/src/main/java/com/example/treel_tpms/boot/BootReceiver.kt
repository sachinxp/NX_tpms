package com.example.treel_tpms.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.treel_tpms.service.BleMonitorService

/**
 * Starts the monitoring service after boot / app update when Autostart is on. The service
 * also brings up the floating overlay and the ESP32 USB link, so everything runs in background.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in STARTERS) return
        if (!AutostartPrefs.isEnabled(context)) return
        try {
            val svc = Intent(context, BleMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(svc)
            else context.startService(svc)
        } catch (e: Exception) {
            Log.e("BootReceiver", "Autostart failed: ${e.message}")
        }
    }

    private companion object {
        val STARTERS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
    }
}
