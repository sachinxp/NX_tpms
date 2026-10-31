package com.example.treel_tpms.boot

import android.content.Context

/** "Start monitoring (and the floating overlay) automatically when the device boots". Default ON. */
object AutostartPrefs {
    private const val PREFS = "tpms_autostart"
    private const val KEY = "enabled"

    fun isEnabled(c: Context): Boolean =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)

    fun setEnabled(c: Context, on: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }
}
