package com.example.treel_tpms.ui.widget.car

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** COMPACT = 2x2 widget, WIDE = 3x2 widget. */
enum class WidgetMode { COMPACT, WIDE }

/**
 * Draws the TPMS car widget on a plain Canvas (transparent background).
 * Works for the AppWidget (Bitmap -> RemoteViews) and for any launcher view calling [draw] directly.
 *
 * Layout: a car picture in the middle, a status-coloured value card per tyre, a connector
 * line from each card to its wheel, and a spare-tyre chip. All five readings are always shown.
 *
 * Car picture is a 3/4 front-left view (car faces LEFT), so the front pair sits on the left
 * and the rear pair on the right. Anchor points below are fractions of the picture rectangle
 * and can be tuned if you swap in another image (e.g. a transparent Nexon PNG).
 */
object TpmsCarRenderer {

    private const val STALE_MS = 120_000L
    private const val PSI_TO_BAR = 0.0689476f

    private val C_OK = 0xFF00E676.toInt()
    private val C_WARN = 0xFFFFEB3B.toInt()
    private val C_ALARM = 0xFFFF1744.toInt()
    private val C_NONE = 0xFF9AA5BD.toInt()
    private const val C_TEXT = 0xFFFFFFFF.toInt()
    private val C_DIM = 0xFFC3CCE0.toInt()
    private val C_TEMP = 0xFF00E5FF.toInt()
    private val C_CARD = 0x66000000   // translucent dark chip so text is readable on any wallpaper

    private val MONO_BOLD: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val MONO: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)

    // wheel anchors on the car picture (fraction of picture width, height)
    private val A_FL = floatArrayOf(0.16f, 0.88f)   // near-side front (visible)
    private val A_RL = floatArrayOf(0.90f, 0.77f)   // near-side rear  (visible)
    private val A_FR = floatArrayOf(0.36f, 0.80f)   // far-side front  (hidden -> hollow marker)
    private val A_RR = floatArrayOf(0.76f, 0.70f)   // far-side rear   (hidden -> hollow marker)

    fun statusColor(s: TyreStatus): Int = when (s) {
        TyreStatus.OK -> C_OK
        TyreStatus.WARNING -> C_WARN
        TyreStatus.ALARM -> C_ALARM
        TyreStatus.NO_DATA -> C_NONE
    }

    /** Renders to a Bitmap (ARGB, fully transparent where nothing is drawn). Size is clamped. */
    fun render(state: TpmsWidgetState, widthPx: Int, heightPx: Int, mode: WidgetMode, car: Bitmap?, overlay: Boolean = false): Bitmap {
        var w = max(widthPx, 160)
        var h = max(heightPx, 160 * 2 / 3)
        val scale = min(1f, min(640f / w, 420f / h))
        w = (w * scale).toInt()
        h = (h * scale).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)   // starts fully transparent
        draw(Canvas(bmp), state, w.toFloat(), h.toFloat(), System.currentTimeMillis(), mode, car, overlay)
        return bmp
    }

    /** 2x2 (COMPACT): title + five reading cards, no car.  3x2 (WIDE): bigger cards around the car. */
    fun draw(c: Canvas, state: TpmsWidgetState, w: Float, h: Float, now: Long, mode: WidgetMode, car: Bitmap?, overlay: Boolean = false) {
        val compact = mode == WidgetMode.COMPACT
        val stale = state.updatedAtMs == 0L || now - state.updatedAtMs > STALE_MS
        fun eff(s: TyreSlot) = if (stale) TyreStatus.NO_DATA else s.status
        val overall = if (stale) TyreStatus.NO_DATA else state.overall

        drawTitle(c, w, h, overall, if (state.useBar) "BAR" else "PSI", compact)

        if (compact) {
            val margin = w * 0.02f
            val gap = w * 0.03f
            val titleH = h * 0.14f
            val spareH = h * (if (overlay) 0.24f else 0.17f)
            val cardW = (w - 2 * margin - gap) / 2f
            val cardH = (h - titleH - margin - spareH - 2 * gap) / 2f
            val r1 = titleH
            val r2 = titleH + cardH + gap
            val x1 = margin
            val x2 = margin + cardW + gap
            drawCard(c, RectF(x1, r1, x1 + cardW, r1 + cardH), "FL", state.frontLeft, eff(state.frontLeft), state.useBar, stale, true, overlay)
            drawCard(c, RectF(x2, r1, x2 + cardW, r1 + cardH), "FR", state.frontRight, eff(state.frontRight), state.useBar, stale, true, overlay)
            drawCard(c, RectF(x1, r2, x1 + cardW, r2 + cardH), "RL", state.rearLeft, eff(state.rearLeft), state.useBar, stale, true, overlay)
            drawCard(c, RectF(x2, r2, x2 + cardW, r2 + cardH), "RR", state.rearRight, eff(state.rearRight), state.useBar, stale, true, overlay)
            val sy = r2 + cardH + gap
            if (overlay) drawSpare(c, RectF(margin, sy, w - margin, sy + spareH), state.spare, eff(state.spare), state.useBar, stale, true, true)
            else drawSpare(c, RectF(w * 0.2f, sy, w * 0.8f, sy + spareH), state.spare, eff(state.spare), state.useBar, stale, true, false)
            return
        }

        // ---------------- WIDE (3x2): big cards left/right, car in the middle ----------------
        val margin = w * 0.012f
        val cardW = w * 0.285f
        val cardH = h * 0.37f
        val leftX = margin
        val rightX = w - margin - cardW
        val topY = h * 0.10f
        val botY = h * 0.53f
        val rFR = RectF(leftX, topY, leftX + cardW, topY + cardH)
        val rRR = RectF(rightX, topY, rightX + cardW, topY + cardH)
        val rFL = RectF(leftX, botY, leftX + cardW, botY + cardH)
        val rRL = RectF(rightX, botY, rightX + cardW, botY + cardH)

        val cx = w / 2f
        val aspect = if (car != null) car.width.toFloat() / car.height else 2.3f
        val imgW = min(w * 0.36f, h * 0.42f * aspect)
        val imgH = imgW / aspect
        val imgCy = h * 0.43f
        val img = RectF(cx - imgW / 2f, imgCy - imgH / 2f, cx + imgW / 2f, imgCy + imgH / 2f)
        drawCarPicture(c, img, car)

        fun anchor(a: FloatArray) = floatArrayOf(img.left + img.width() * a[0], img.top + img.height() * a[1])

        data class Spot(val slot: TyreSlot, val label: String, val card: RectF, val a: FloatArray, val hidden: Boolean, val left: Boolean)

        val spots = listOf(
            Spot(state.frontRight, "FR", rFR, anchor(A_FR), true, true),
            Spot(state.rearRight, "RR", rRR, anchor(A_RR), true, false),
            Spot(state.frontLeft, "FL", rFL, anchor(A_FL), false, true),
            Spot(state.rearLeft, "RL", rRL, anchor(A_RL), false, false)
        )
        val dotR = max(3f, w * 0.011f)
        for (s in spots) {
            val st = eff(s.slot)
            val col = statusColor(st)
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = col; alpha = 190; strokeWidth = max(1.5f, w * 0.004f); style = Paint.Style.STROKE
            }
            val sx = if (s.left) s.card.right else s.card.left
            c.drawLine(sx, s.card.centerY(), s.a[0], s.a[1], line)
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = col
                style = if (s.hidden) Paint.Style.STROKE else Paint.Style.FILL
                strokeWidth = max(2f, dotR * 0.55f)
            }
            c.drawCircle(s.a[0], s.a[1], dotR, dot)
            drawCard(c, s.card, s.label, s.slot, st, state.useBar, stale, false, false)
        }

        val spareW = w * 0.34f
        val spareH = h * 0.16f
        val spareTop = h * 0.80f
        drawSpare(c, RectF(cx - spareW / 2f, spareTop, cx + spareW / 2f, spareTop + spareH),
            state.spare, eff(state.spare), state.useBar, stale, false, false)
    }

    private fun drawTitle(c: Canvas, w: Float, h: Float, overall: TyreStatus, unit: String, compact: Boolean) {
        val ts = h * (if (compact) 0.085f else 0.065f)
        val pad = w * 0.03f
        val baseY = if (compact) h * 0.105f else h * 0.075f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = MONO_BOLD; textSize = ts }
        p.color = statusColor(overall)
        c.drawCircle(pad + ts * 0.33f, baseY - ts * 0.33f, ts * 0.30f, p)
        p.color = C_TEXT
        c.drawText("TPMS", pad + ts * 0.95f, baseY, p)
        if (compact) {
            p.typeface = MONO; p.color = C_DIM; p.textAlign = Paint.Align.RIGHT; p.textSize = ts * 0.85f
            c.drawText(unit, w - pad, baseY, p)
        }
    }

    // ------------------------------------------------------------------ car picture

    private fun drawCarPicture(c: Canvas, dst: RectF, car: Bitmap?) {
        if (car != null) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            c.drawBitmap(car, null, dst, p)
            return
        }
        // fallback silhouette if no picture resource is available
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B6E98.toInt() }
        c.drawRoundRect(RectF(dst.left, dst.top + dst.height() * 0.30f, dst.right, dst.bottom - dst.height() * 0.12f),
            dst.height() * 0.2f, dst.height() * 0.2f, p)
        p.color = 0xFF8EA2CC.toInt()
        c.drawRoundRect(RectF(dst.left + dst.width() * 0.22f, dst.top, dst.right - dst.width() * 0.22f, dst.top + dst.height() * 0.42f),
            dst.height() * 0.15f, dst.height() * 0.15f, p)
    }

    // ------------------------------------------------------------------ value cards

    private fun fmt(psi: Float?, bar: Boolean): String = psi?.let {
        if (bar) String.format(Locale.US, "%.2f", it * PSI_TO_BAR) else String.format(Locale.US, "%.1f", it)
    } ?: "--"

    private fun drawCard(
        c: Canvas, r: RectF, label: String, slot: TyreSlot, st: TyreStatus,
        bar: Boolean, stale: Boolean, compact: Boolean, alarmOnlyBorder: Boolean
    ) {
        val col = statusColor(st)
        val cr = r.height() * 0.18f
        c.drawRoundRect(r, cr, cr, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C_CARD })
        // overlay: border only on ALARM (red); normal / warning / no-data show no border
        if (!alarmOnlyBorder || st == TyreStatus.ALARM) {
            c.drawRoundRect(r, cr, cr, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; color = col; strokeWidth = max(2f, r.height() * 0.03f)
            })
        }

        val pad = r.width() * 0.08f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // label (+ battery on the wide widget)
        p.typeface = MONO_BOLD; p.textSize = r.height() * 0.19f; p.color = col; p.textAlign = Paint.Align.LEFT
        c.drawText(label, r.left + pad, r.top + r.height() * 0.25f, p)
        if (!compact) {
            slot.batteryPct?.let {
                p.typeface = MONO; p.color = if (it < 20) C_ALARM else C_DIM
                p.textAlign = Paint.Align.RIGHT; p.textSize = r.height() * 0.16f
                c.drawText("$it%", r.right - pad, r.top + r.height() * 0.25f, p)
            }
        }

        // pressure value (+ unit on the wide widget), shrunk to fit
        val value = fmt(slot.pressurePsi, bar)
        val unit = if (bar) "BAR" else "PSI"
        val avail = r.width() - 2 * pad
        val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = MONO_BOLD; textSize = r.height() * 0.40f }
        val up = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = MONO; textSize = r.height() * 0.15f }
        val gap = r.width() * 0.03f
        val total = vp.measureText(value) + if (compact) 0f else gap + up.measureText(unit)
        if (total > avail) {
            val f = avail / total
            vp.textSize *= f; up.textSize *= f
        }
        vp.color = if (stale) C_DIM else C_TEXT
        up.color = C_DIM
        val baseY = r.top + r.height() * 0.65f
        c.drawText(value, r.left + pad, baseY, vp)
        if (!compact) c.drawText(unit, r.left + pad + vp.measureText(value) + gap, baseY, up)

        // temperature
        val t = slot.tempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "--°C"
        p.typeface = MONO_BOLD; p.textAlign = Paint.Align.LEFT; p.textSize = r.height() * 0.19f
        p.color = if (stale) C_DIM else C_TEMP
        c.drawText(t, r.left + pad, r.top + r.height() * 0.91f, p)
    }

    private fun drawSpare(
        c: Canvas, r: RectF, slot: TyreSlot, st: TyreStatus, bar: Boolean, stale: Boolean, compact: Boolean,
        alarmOnlyBorder: Boolean
    ) {
        val col = statusColor(st)
        val cr = r.height() * 0.30f
        c.drawRoundRect(r, cr, cr, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C_CARD })
        if (!alarmOnlyBorder || st == TyreStatus.ALARM) {
            c.drawRoundRect(r, cr, cr, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; color = col; strokeWidth = max(2f, r.height() * 0.05f)
            })
        }

        // spare-tyre icon: ring + hub
        val ir = r.height() * 0.28f
        val icx = r.left + r.height() * 0.52f
        val icy = r.centerY()
        c.drawCircle(icx, icy, ir, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B0F1A.toInt() })
        c.drawCircle(icx, icy, ir, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = col; strokeWidth = ir * 0.30f
        })
        c.drawCircle(icx, icy, ir * 0.30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B3550.toInt() })

        val tx = icx + ir + r.height() * 0.20f
        val avail = r.right - tx - r.height() * 0.14f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = MONO_BOLD }

        p.color = col; p.textSize = r.height() * (if (alarmOnlyBorder) 0.30f else if (compact) 0.26f else 0.25f)
        c.drawText("SP", tx, r.top + r.height() * (if (alarmOnlyBorder) 0.36f else 0.38f), p)

        val v = fmt(slot.pressurePsi, bar)
        val t = slot.tempC?.let { String.format(Locale.US, "%.0f°", it) } ?: "--°"
        val line = if (compact) "$v $t" else "$v ${if (bar) "BAR" else "PSI"}  $t"
        p.color = if (stale) C_DIM else C_TEXT
        p.textSize = r.height() * (if (alarmOnlyBorder) 0.38f else 0.30f)
        val m = p.measureText(line)
        if (m > avail) p.textSize *= avail / m
        c.drawText(line, tx, r.top + r.height() * 0.82f, p)
    }
}
