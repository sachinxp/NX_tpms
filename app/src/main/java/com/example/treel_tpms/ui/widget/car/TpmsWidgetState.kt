package com.example.treel_tpms.ui.widget.car

import android.content.Context

/**
 * Plain, dependency-free model for the car-launcher widget.
 * Nothing here touches Hilt / Room / DataStore, so the widget (and the renderer)
 * can be lifted into any other module or app unchanged.
 */
enum class TyreStatus { OK, WARNING, ALARM, NO_DATA }

data class TyreSlot(
    val pressurePsi: Float? = null,
    val tempC: Float? = null,
    val batteryPct: Int? = null,
    val status: TyreStatus = TyreStatus.NO_DATA
)

data class TpmsWidgetState(
    val frontLeft: TyreSlot = TyreSlot(),
    val frontRight: TyreSlot = TyreSlot(),
    val rearLeft: TyreSlot = TyreSlot(),
    val rearRight: TyreSlot = TyreSlot(),
    val spare: TyreSlot = TyreSlot(),
    /** true = show BAR instead of PSI */
    val useBar: Boolean = false,
    /** Epoch millis of the latest sensor update; 0 = never. */
    val updatedAtMs: Long = 0L
) {
    /** Worst status across the four road tyres (spare is shown but does not drive the header). */
    val overall: TyreStatus
        get() {
            val road = listOf(frontLeft, frontRight, rearLeft, rearRight).map { it.status }
            return when {
                road.any { it == TyreStatus.ALARM } -> TyreStatus.ALARM
                road.any { it == TyreStatus.WARNING } -> TyreStatus.WARNING
                road.all { it == TyreStatus.NO_DATA } -> TyreStatus.NO_DATA
                else -> TyreStatus.OK
            }
        }

    companion object {
        /** Handy for previews / first-run so the widget never looks empty. */
        fun sample(now: Long = System.currentTimeMillis()) = TpmsWidgetState(
            frontLeft = TyreSlot(32.4f, 27f, 92, TyreStatus.OK),
            frontRight = TyreSlot(32.1f, 28f, 88, TyreStatus.OK),
            rearLeft = TyreSlot(24.8f, 31f, 75, TyreStatus.WARNING),
            rearRight = TyreSlot(33.0f, 29f, 90, TyreStatus.OK),
            spare = TyreSlot(36.0f, 24f, 81, TyreStatus.OK),
            updatedAtMs = now
        )
    }
}

/** Tiny SharedPreferences persistence so the widget survives launcher / process restarts. */
object TpmsWidgetStore {
    private const val PREFS = "tpms_car_widget"
    private const val KEY_BAR = "use_bar"
    private const val KEY_TS = "updated_at"
    private val SLOT_KEYS = listOf("fl", "fr", "rl", "rr", "sp")

    fun save(context: Context, s: TpmsWidgetState) {
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        e.putBoolean(KEY_BAR, s.useBar)
        e.putLong(KEY_TS, s.updatedAtMs)
        val slots = listOf(s.frontLeft, s.frontRight, s.rearLeft, s.rearRight, s.spare)
        SLOT_KEYS.forEachIndexed { i, k ->
            val slot = slots[i]
            if (slot.pressurePsi != null) e.putFloat("${k}_p", slot.pressurePsi) else e.remove("${k}_p")
            if (slot.tempC != null) e.putFloat("${k}_t", slot.tempC) else e.remove("${k}_t")
            if (slot.batteryPct != null) e.putInt("${k}_b", slot.batteryPct) else e.remove("${k}_b")
            e.putString("${k}_s", slot.status.name)
        }
        e.apply()
    }

    fun load(context: Context): TpmsWidgetState {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun slot(k: String) = TyreSlot(
            pressurePsi = if (p.contains("${k}_p")) p.getFloat("${k}_p", 0f) else null,
            tempC = if (p.contains("${k}_t")) p.getFloat("${k}_t", 0f) else null,
            batteryPct = if (p.contains("${k}_b")) p.getInt("${k}_b", 0) else null,
            status = runCatching { TyreStatus.valueOf(p.getString("${k}_s", null) ?: "") }
                .getOrDefault(TyreStatus.NO_DATA)
        )
        return TpmsWidgetState(
            frontLeft = slot("fl"),
            frontRight = slot("fr"),
            rearLeft = slot("rl"),
            rearRight = slot("rr"),
            spare = slot("sp"),
            useBar = p.getBoolean(KEY_BAR, false),
            updatedAtMs = p.getLong(KEY_TS, 0L)
        )
    }
}
