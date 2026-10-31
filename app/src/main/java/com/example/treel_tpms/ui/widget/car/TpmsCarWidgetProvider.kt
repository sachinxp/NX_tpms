package com.example.treel_tpms.ui.widget.car

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.SystemClock
import android.widget.RemoteViews
import com.example.treel_tpms.MainActivity
import com.example.treel_tpms.R

/** Shared logic for the two sizes. Transparent background; shows all 5 tyre readings. */
abstract class BaseTpmsCarWidgetProvider(private val mode: WidgetMode) : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, manager, it, mode) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        update(context, manager, appWidgetId, mode)
    }

    companion object {
        @Volatile private var carCache: Bitmap? = null
        @Volatile private var carCacheLoaded = false

        /**
         * Car picture: drop a transparent PNG named `tpms_widget_car.png` into res/drawable
         * (e.g. a Nexon side/3-quarter view facing left) and it is used automatically;
         * otherwise the app's existing `ic_car_topdown` is used.
         */
        private fun carBitmap(context: Context): Bitmap? {
            if (carCacheLoaded) return carCache
            val res = context.resources
            var id = res.getIdentifier("tpms_widget_car", "drawable", context.packageName)
            val isDefault = id == 0
            if (isDefault) id = R.drawable.ic_car_topdown
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(res, id, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 640) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            carCache = runCatching {
                val full = BitmapFactory.decodeResource(res, id, opts)
                // the default picture has a faint ground reflection in its bottom ~20%: crop it off
                if (isDefault && full != null)
                    Bitmap.createBitmap(full, 0, 0, full.width, (full.height * 0.805f).toInt())
                else full
            }.getOrNull()
            carCacheLoaded = true
            return carCache
        }

        fun update(context: Context, manager: AppWidgetManager, appWidgetId: Int, mode: WidgetMode) {
            val opts = manager.getAppWidgetOptions(appWidgetId)
            val density = context.resources.displayMetrics.density
            val defW = if (mode == WidgetMode.COMPACT) 150 else 260
            val defH = 150
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0).takeIf { it > 0 } ?: defW
            val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: defH

            val state = TpmsWidgetStore.load(context).let {
                // nothing stored yet: show sample values so the widget is not blank
                if (it.updatedAtMs == 0L) TpmsWidgetState.sample(System.currentTimeMillis()) else it
            }
            val bitmap = TpmsCarRenderer.render(
                state, (wDp * density).toInt(), (hDp * density).toInt(), mode, carBitmap(context)
            )

            val views = RemoteViews(context.packageName, R.layout.tpms_car_widget)
            views.setImageViewBitmap(R.id.car_widget_image, bitmap)

            val launch = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(
                context, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.car_widget_root, pi)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}

class TpmsCarWidget2x2Provider : BaseTpmsCarWidgetProvider(WidgetMode.COMPACT)

class TpmsCarWidget3x2Provider : BaseTpmsCarWidgetProvider(WidgetMode.WIDE)

/** Call from anywhere (service / repository) whenever readings change. Cheap and self-throttled. */
object TpmsCarWidgetUpdater {
    private const val MIN_INTERVAL_MS = 5_000L

    @Volatile
    private var lastPush = 0L
    @Volatile
    private var lastSave = 0L

    fun push(context: Context, state: TpmsWidgetState, force: Boolean = false) {
        val app = context.applicationContext
        // Self-throttle: persisting + overlay + widget redraw at most every 2 s (forced pushes always go through).
        val t = SystemClock.elapsedRealtime()
        if (!force && t - lastSave < 2_000L) return
        lastSave = t
        TpmsWidgetStore.save(app, state)
        // floating overlay (no-op unless enabled + permission granted)
        com.example.treel_tpms.ui.overlay.TpmsOverlayManager.update(app, state)

        val manager = AppWidgetManager.getInstance(app)
        val ids2 = manager.getAppWidgetIds(ComponentName(app, TpmsCarWidget2x2Provider::class.java))
        val ids3 = manager.getAppWidgetIds(ComponentName(app, TpmsCarWidget3x2Provider::class.java))
        if (ids2.isEmpty() && ids3.isEmpty()) return

        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastPush < MIN_INTERVAL_MS) return
        lastPush = now
        ids2.forEach { BaseTpmsCarWidgetProvider.update(app, manager, it, WidgetMode.COMPACT) }
        ids3.forEach { BaseTpmsCarWidgetProvider.update(app, manager, it, WidgetMode.WIDE) }
    }
}
