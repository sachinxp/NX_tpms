package com.example.treel_tpms.ui.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.example.treel_tpms.MainActivity
import com.example.treel_tpms.ui.widget.car.TpmsCarRenderer
import com.example.treel_tpms.ui.widget.car.TpmsWidgetState
import com.example.treel_tpms.ui.widget.car.TpmsWidgetStore
import com.example.treel_tpms.ui.widget.car.WidgetMode
import kotlin.math.abs

/** User options for the floating TPMS overlay (plain SharedPreferences, no Hilt). */
data class OverlaySettings(
    val enabled: Boolean = false,
    /** 20..100 percent opacity */
    val opacityPct: Int = 50,
    /** width in dp, 100..260 */
    val sizeDp: Int = 150,
    /** true = touches pass straight through to the app underneath */
    val locked: Boolean = false,
    val x: Int = -1,
    val y: Int = -1
) {
    companion object {
        private const val PREFS = "tpms_overlay"
        fun load(c: Context): OverlaySettings {
            val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return OverlaySettings(
                enabled = p.getBoolean("enabled", false),
                opacityPct = p.getInt("opacity", 50).coerceIn(20, 100),
                sizeDp = p.getInt("size", 150).coerceIn(100, 260),
                locked = p.getBoolean("locked", false),
                x = p.getInt("x", -1),
                y = p.getInt("y", -1)
            )
        }
    }

    fun save(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", enabled).putInt("opacity", opacityPct)
            .putInt("size", sizeDp).putBoolean("locked", locked)
            .putInt("x", x).putInt("y", y).apply()
    }
}

/**
 * Small always-on-top TPMS panel drawn over other apps (needs "Display over other apps").
 * Lives as long as the process; BleMonitorService (foreground) keeps the process alive and
 * feeds it through TpmsCarWidgetUpdater.push(), so no extra service is needed.
 */
object TpmsOverlayManager {
    private val main = Handler(Looper.getMainLooper())
    private var view: ImageView? = null
    private var params: WindowManager.LayoutParams? = null
    private var lastW = 0
    private var lastLocked = false
    private var lastRender = 0L
    @Volatile private var latest: TpmsWidgetState? = null
    /** Overlay is only shown while the monitoring service runs (Power button = service stop = overlay gone). */
    @Volatile private var serviceRunning = false

    fun setServiceRunning(context: Context, running: Boolean) {
        serviceRunning = running
        refresh(context)
    }

    fun canDraw(c: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(c)

    /** Called with every new reading (any thread). */
    fun update(context: Context, state: TpmsWidgetState) {
        latest = state
        val app = context.applicationContext
        main.post { sync(app, false) }
    }

    /** Call after changing settings so the change shows immediately. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        main.post { sync(app, true) }
    }

    /** Drop the window and rebuild it (used by "Reset position"). */
    fun recreate(context: Context) {
        val app = context.applicationContext
        main.post { remove(app); sync(app, true) }
    }

    private fun sync(app: Context, force: Boolean) {
        val s = OverlaySettings.load(app)
        if (!serviceRunning || !s.enabled || !canDraw(app)) { remove(app); return }
        val now = SystemClock.elapsedRealtime()
        if (!force && view != null && now - lastRender < 1000) return
        lastRender = now

        val density = app.resources.displayMetrics.density
        val wPx = (s.sizeDp * density).toInt()
        val hPx = (wPx * 1.0f).toInt()
        val state = latest ?: TpmsWidgetStore.load(app)
        val bmp: Bitmap = TpmsCarRenderer.render(state, wPx, hPx, WidgetMode.COMPACT, null, overlay = true)
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        var v = view
        if (v == null) {
            v = ImageView(app).apply { scaleType = ImageView.ScaleType.FIT_XY }
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val lp = WindowManager.LayoutParams(
                wPx, hPx, type, flagsFor(s.locked), PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = if (s.x >= 0) s.x else (16 * density).toInt()
                y = if (s.y >= 0) s.y else (80 * density).toInt()
            }
            v.setImageBitmap(bmp)
            v.alpha = s.opacityPct / 100f
            attachTouch(app, v, lp, wm)
            try { wm.addView(v, lp) } catch (e: Exception) { return }
            view = v; params = lp; lastW = wPx; lastLocked = s.locked
            return
        }

        v.setImageBitmap(bmp)
        v.alpha = s.opacityPct / 100f
        val lp = params ?: return
        if (wPx != lastW || s.locked != lastLocked) {
            lp.width = wPx; lp.height = hPx; lp.flags = flagsFor(s.locked)
            lastW = wPx; lastLocked = s.locked
            try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
        }
    }

    private fun flagsFor(locked: Boolean): Int {
        var f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (locked) f = f or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return f
    }

    private fun attachTouch(app: Context, v: View, lp: WindowManager.LayoutParams, wm: WindowManager) {
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    if (moved) {
                        lp.x = (startX + dx).toInt().coerceAtLeast(0)
                        lp.y = (startY + dy).toInt().coerceAtLeast(0)
                        try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) OverlaySettings.load(app).copy(x = lp.x, y = lp.y).save(app)
                    else app.startActivity(
                        Intent(app, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    )
                    true
                }
                else -> false
            }
        }
    }

    private fun remove(app: Context) {
        val v = view ?: return
        try { (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) {}
        view = null; params = null
    }
}
