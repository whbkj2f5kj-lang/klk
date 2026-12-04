package de.sprintdash

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

/** Fahransicht, gezeichnet nach dem Entwurf (Koordinaten 915 × 412, auf das Display skaliert). */
class DashboardView(context: Context) : View(context) {

    var onLongPress: (() -> Unit)? = null
    var onGearTap: (() -> Unit)? = null

    private var snap: Snapshot? = null
    private var shownRpm = 0f
    private var fit = floatArrayOf(1f, 0f, 0f)

    // ---- Drehzahlband-Geometrie ----
    private val x0 = 32f
    private val len = 728f
    private val y0 = 330f
    private val rise = 212f
    private fun s(t: Float): Float = (0.6 * (0.5 - 0.5 * cos(PI * t)) + 0.4 * t.toDouble().pow(1.5)).toFloat()
    private fun topX(t: Float) = x0 + len * t
    private fun topY(t: Float) = y0 - rise * s(t)

    private val ribbon = Path()
    private val edge = Path()
    private val ticks = Path()
    private val labelX = FloatArray(11)
    private val labelY = FloatArray(11)

    init {
        val n = 80
        ribbon.moveTo(topX(0f), topY(0f))
        edge.moveTo(topX(0f), topY(0f) - 4f)
        for (i in 1..n) {
            val t = i / n.toFloat()
            ribbon.lineTo(topX(t), topY(t))
            edge.lineTo(topX(t), topY(t) - 4f)
        }
        for (i in n downTo 0) {
            val t = i / n.toFloat()
            ribbon.lineTo(topX(t), topY(t) + 6f + 36f * t)
        }
        ribbon.close()
        for (k in 0..20) {
            val t = k / 20f
            val x = topX(t)
            val y = topY(t)
            val major = k % 2 == 0
            ticks.moveTo(x, y - 8f)
            ticks.lineTo(x, y - if (major) 15f else 11f)
            if (major) {
                labelX[k / 2] = x
                labelY[k / 2] = y - 22f
            }
        }
        isClickable = true
    }

    // ---- Farben / Stifte ----
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 118f, 0f, 336f, 0xFF1A2631.toInt(), 0xFF0B1117.toInt(), Shader.TileMode.CLAMP)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        strokeCap = Paint.Cap.ROUND
        color = 0x8CFFFFFF.toInt()
        pathEffect = DashPathEffect(floatArrayOf(0.1f, 5.4f), 0f)
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        strokeCap = Paint.Cap.ROUND
        color = 0xCCFFFFFF.toInt()
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val gearRect = RectF(785f, 226f, 883f, 338f)
    private val tmpRect = RectF()

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true
        override fun onLongPress(e: MotionEvent) {
            onLongPress?.invoke()
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val x = (e.x - fit[1]) / fit[0]
            val y = (e.y - fit[2]) / fit[0]
            if (x > 760f && y > 190f && y < 350f) onGearTap?.invoke()
            return true
        }
    })

    override fun onTouchEvent(event: MotionEvent): Boolean = gestures.onTouchEvent(event) || super.onTouchEvent(event)

    fun update(s: Snapshot) {
        snap = s
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Fonts.load(context)
        postInvalidateOnAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fit = Chrome.fit(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val s = snap
        val accent = s?.accent ?: 0xFF39C6FF.toInt()
        val target = s?.rpm ?: 0f
        shownRpm += (target - shownRpm) * 0.3f
        val rpm = shownRpm.coerceIn(0f, 10000f)
        val shift = target >= 8800f

        canvas.save()
        canvas.translate(fit[1], fit[2])
        canvas.scale(fit[0], fit[0])

        Chrome.draw(canvas, accent)
        Chrome.hairline(canvas, 46f)
        Chrome.hairline(canvas, 352f)

        drawRibbon(canvas, rpm, shift, accent)
        drawTopBar(canvas, s, accent)
        drawSpeed(canvas, s)
        drawGear(canvas, s, shift, accent)
        drawBottom(canvas, s)

        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawRibbon(c: Canvas, rpm: Float, shift: Boolean, accent: Int) {
        c.save()
        c.clipPath(ribbon)
        c.drawRect(0f, 0f, Chrome.W, Chrome.H, track)
        p.style = Paint.Style.FILL
        p.color = 0xFF4A121A.toInt()
        c.drawRect(x0 + len * 0.95f, 0f, Chrome.W, Chrome.H, p)
        val fw = len * rpm / 10000f
        if (fw > 1f) {
            val end = if (shift) 0xFFFFFFFF.toInt() else accent
            fillPaint.shader = LinearGradient(
                x0, 0f, x0 + fw, 0f,
                intArrayOf(Chrome.withAlpha(accent, 64), Chrome.withAlpha(accent, 217), end),
                floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP
            )
            c.drawRect(x0, 0f, x0 + fw, Chrome.H, fillPaint)
            p.color = 0xFFFFFFFF.toInt()
            c.drawRect(x0 + fw - 2f, 0f, x0 + fw + 1f, Chrome.H, p)
        }
        c.restore()
        c.drawPath(edge, dotted)
        c.drawPath(ticks, tickPaint)

        text.typeface = Fonts.italic500
        text.textSize = 15f
        text.textAlign = Paint.Align.CENTER
        text.letterSpacing = 0f
        for (v in 0..10) {
            text.color = when {
                v == 10 -> 0xFFFF4651.toInt()
                v * 1000 <= rpm + 1 -> Chrome.TEXT
                else -> Chrome.DIM
            }
            c.drawText(v.toString(), labelX[v], labelY[v], text)
        }
    }

    private fun drawTopBar(c: Canvas, s: Snapshot?, accent: Int) {
        val base = 32f
        // Uhrzeit
        val cal = Calendar.getInstance()
        text.textAlign = Paint.Align.LEFT
        text.typeface = Fonts.regular500
        text.textSize = 19f
        text.color = Chrome.TEXT
        text.letterSpacing = 0.02f
        c.drawText(String.format(Locale.GERMANY, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)), 32f, base, text)

        // Trip mittig
        val trip = String.format(Locale.GERMANY, "%.1f", s?.tripKm ?: 0.0)
        text.typeface = Fonts.uiBold
        text.textSize = 11f
        text.letterSpacing = 0.145f
        val wLabel = text.measureText("TRIP A")
        text.typeface = Fonts.regular500
        text.textSize = 18f
        text.letterSpacing = 0f
        val wVal = text.measureText(trip)
        text.typeface = Fonts.ui
        text.textSize = 12f
        val wUnit = text.measureText(" km")
        var x = 457.5f - (wLabel + 10f + wVal + wUnit) / 2f
        text.typeface = Fonts.uiBold
        text.textSize = 11f
        text.letterSpacing = 0.145f
        text.color = accent
        c.drawText("TRIP A", x, base, text)
        x += wLabel + 10f
        text.typeface = Fonts.regular500
        text.textSize = 18f
        text.letterSpacing = 0f
        text.color = Chrome.TEXT
        c.drawText(trip, x, base, text)
        x += wVal
        text.typeface = Fonts.ui
        text.textSize = 12f
        text.color = Chrome.MUTED
        c.drawText(" km", x, base, text)

        // Verbindungsstatus rechts
        val (label, dot) = when {
            s == null -> "OBD" to Chrome.DIM
            s.demo -> "DEMO" to accent
            s.obdState == ObdState.CONNECTED -> "OBD" to Chrome.GREEN
            s.obdState == ObdState.CONNECTING -> "OBD …" to Chrome.AMBER
            s.obdState == ObdState.ERROR -> "OBD" to Chrome.RED
            else -> "KEIN OBD" to Chrome.DIM
        }
        text.typeface = Fonts.uiBold
        text.textSize = 11f
        text.letterSpacing = 0.11f
        text.color = 0xFFA9B4BF.toInt()
        text.textAlign = Paint.Align.RIGHT
        c.drawText(label, 883f, base - 1f, text)
        val lw = text.measureText(label)
        p.style = Paint.Style.FILL
        p.color = Chrome.withAlpha(dot, 70)
        c.drawCircle(883f - lw - 11.5f, 25f, 6f, p)
        p.color = dot
        c.drawCircle(883f - lw - 11.5f, 25f, 3.5f, p)
        if (s != null && s.speed != null && !s.speedFromObd && !s.demo) {
            text.color = Chrome.MUTED
            c.drawText("GPS", 883f - lw - 26f, base - 1f, text)
        }

        // Hinweise (Verbindungsaufbau, Scan …)
        val msg = s?.status
        if (msg != null) {
            text.typeface = Fonts.ui
            text.textSize = 12f
            text.letterSpacing = 0f
            text.textAlign = Paint.Align.CENTER
            val w = text.measureText(msg)
            tmpRect.set(600f - w / 2f - 14f, 58f, 600f + w / 2f + 14f, 82f)
            p.color = 0xFF0E151C.toInt()
            c.drawRoundRect(tmpRect, 12f, 12f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1f
            p.color = 0xFF1A242E.toInt()
            c.drawRoundRect(tmpRect, 12f, 12f, p)
            p.style = Paint.Style.FILL
            text.color = 0xFFA9B4BF.toInt()
            c.drawText(msg, 600f, Chrome.centerBaseline(text, 70f), text)
        }
    }

    private fun drawSpeed(c: Canvas, s: Snapshot?) {
        val speed = s?.speed
        val str = if (speed == null) "–" else speed.roundToInt().toString()
        text.textAlign = Paint.Align.LEFT
        text.typeface = Fonts.italic600
        text.textSize = 124f
        text.letterSpacing = -0.016f
        text.color = Chrome.TEXT
        c.drawText(str, 30f, 156f, text)
        val w = text.measureText(str)
        text.typeface = Fonts.ui
        text.textSize = 16f
        text.letterSpacing = 0f
        text.color = Chrome.MUTED
        c.drawText("km/h", 30f + w + 10f, 156f, text)

        val rpm = s?.rpm
        val rs = if (rpm == null) "–" else String.format(Locale.GERMANY, "%,d", (rpm / 10f).roundToInt() * 10)
        text.typeface = Fonts.regular400
        text.textSize = 20f
        text.color = Chrome.TEXT
        c.drawText(rs, 34f, 188f, text)
        val rw = text.measureText(rs)
        text.typeface = Fonts.ui
        text.textSize = 11f
        text.color = Chrome.MUTED
        c.drawText("U/min", 34f + rw + 6f, 188f, text)
    }

    private fun drawGear(c: Canvas, s: Snapshot?, shift: Boolean, accent: Int) {
        val gear = s?.gear ?: GearEstimator.DASH
        val numeric = gear.toIntOrNull() != null
        val unknown = gear == "?"
        val bg: Int
        val fg: Int
        val border: Int
        val glow: Int
        when {
            numeric && shift -> { bg = 0xFFFFFFFF.toInt(); fg = 0xFF05080B.toInt(); border = bg; glow = 0xFFFFFFFF.toInt() }
            numeric -> { bg = 0xFF0B1218.toInt(); fg = 0xFFFFFFFF.toInt(); border = 0xFF2A3846.toInt(); glow = accent }
            unknown -> { bg = 0xFF0B1218.toInt(); fg = accent; border = accent; glow = accent }
            else -> { bg = 0xFF0B1218.toInt(); fg = Chrome.DIM; border = 0xFF1E2A35.toInt(); glow = 0 }
        }
        p.style = Paint.Style.FILL
        if (glow != 0) {
            for (i in 4 downTo 1) {
                tmpRect.set(gearRect)
                tmpRect.inset(-i * 5f, -i * 5f)
                p.color = Chrome.withAlpha(glow, if (shift && numeric) 26 else 10)
                c.drawRoundRect(tmpRect, 16f + i * 5f, 16f + i * 5f, p)
            }
        }
        p.color = bg
        c.drawRoundRect(gearRect, 16f, 16f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f
        p.color = border
        c.drawRoundRect(gearRect, 16f, 16f, p)
        p.style = Paint.Style.FILL

        text.textAlign = Paint.Align.CENTER
        text.typeface = Fonts.regular600
        text.textSize = 98f
        text.letterSpacing = 0f
        text.color = fg
        c.drawText(gear, gearRect.centerX(), Chrome.centerBaseline(text, gearRect.centerY()), text)

        if (unknown) {
            text.typeface = Fonts.uiBold
            text.textSize = 10f
            text.letterSpacing = 0.15f
            text.color = accent
            c.drawText("ANLERNEN", gearRect.centerX(), 216f, text)
        }
    }

    private fun drawBottom(c: Canvas, s: Snapshot?) {
        val cellW = 851f / 4f
        val cy = 381f
        p.style = Paint.Style.FILL
        p.color = 0xFF18222C.toInt()
        for (i in 1..3) c.drawRect(32f + cellW * i, 362f, 33f + cellW * i, 400f, p)

        val coolant = s?.coolant
        val volt = s?.voltage
        val air = s?.intakeAir
        val thr = s?.throttle
        val coolColor = when {
            coolant == null -> Chrome.DIM
            coolant > 110f -> Chrome.RED
            coolant > 104f -> Chrome.AMBER
            coolant < 60f -> 0xFF8FDDFF.toInt()
            else -> Chrome.GREEN
        }
        val voltColor = when {
            volt == null -> Chrome.DIM
            volt < 12.2f || volt > 15f -> Chrome.RED
            volt < 12.6f -> Chrome.AMBER
            else -> Chrome.GREEN
        }
        cell(c, 0, cellW, cy, 0, coolColor, coolant?.let { it.roundToInt().toString() }, "°C")
        cell(c, 1, cellW, cy, 1, voltColor, volt?.let { String.format(Locale.GERMANY, "%.1f", it) }, "V")
        cell(c, 2, cellW, cy, 2, if (air == null) Chrome.DIM else 0xFF8FDDFF.toInt(), air?.let { it.roundToInt().toString() }, "°C")
        cell(c, 3, cellW, cy, 3, if (thr == null) Chrome.DIM else 0xFFA9B4BF.toInt(), thr?.let { it.roundToInt().toString() }, "%")
    }

    private fun cell(c: Canvas, i: Int, cellW: Float, cy: Float, icon: Int, color: Int, value: String?, unit: String) {
        val v = value ?: "––"
        text.textAlign = Paint.Align.LEFT
        text.typeface = Fonts.regular500
        text.textSize = 21f
        text.letterSpacing = 0f
        val wv = text.measureText(v)
        text.typeface = Fonts.ui
        text.textSize = 12f
        val wu = text.measureText(unit)
        val total = 22f + 10f + wv + 4f + wu
        var x = 32f + cellW * i + (cellW - total) / 2f

        c.save()
        c.translate(x, cy - 11f)
        iconPaint.color = color
        drawIcon(c, icon)
        c.restore()
        x += 32f

        text.typeface = Fonts.regular500
        text.textSize = 21f
        text.color = if (value == null) Chrome.DIM else Chrome.TEXT
        val baseline = Chrome.centerBaseline(text, cy)
        c.drawText(v, x, baseline, text)
        x += wv + 4f
        text.typeface = Fonts.ui
        text.textSize = 12f
        text.color = Chrome.MUTED
        c.drawText(unit, x, baseline, text)
    }

    private val iconPath = Path()

    private fun drawIcon(c: Canvas, which: Int) {
        iconPath.reset()
        when (which) {
            0 -> { // Thermometer
                iconPath.moveTo(10f, 2f); iconPath.lineTo(10f, 13f)
                iconPath.addCircle(10f, 16f, 3.2f, Path.Direction.CW)
                iconPath.moveTo(13f, 5f); iconPath.lineTo(16f, 5f)
                iconPath.moveTo(13f, 8f); iconPath.lineTo(16f, 8f)
                iconPath.moveTo(13f, 11f); iconPath.lineTo(15f, 11f)
            }
            1 -> { // Batterie
                iconPath.addRoundRect(RectF(1.5f, 6f, 20.5f, 18.5f), 2f, 2f, Path.Direction.CW)
                iconPath.moveTo(5f, 6f); iconPath.lineTo(5f, 4f); iconPath.lineTo(8f, 4f); iconPath.lineTo(8f, 6f)
                iconPath.moveTo(14f, 6f); iconPath.lineTo(14f, 4f); iconPath.lineTo(17f, 4f); iconPath.lineTo(17f, 6f)
                iconPath.moveTo(5f, 12f); iconPath.lineTo(8f, 12f)
                iconPath.moveTo(14f, 12f); iconPath.lineTo(17f, 12f)
                iconPath.moveTo(15.5f, 10.5f); iconPath.lineTo(15.5f, 13.5f)
            }
            2 -> { // Luft
                iconPath.moveTo(1.5f, 8f); iconPath.lineTo(13.5f, 8f)
                iconPath.arcTo(RectF(10.5f, 2f, 16.5f, 8f), 90f, -270f)
                iconPath.moveTo(1.5f, 13f); iconPath.lineTo(17.5f, 13f)
                iconPath.arcTo(RectF(14.5f, 13f, 20.5f, 19f), -90f, 270f)
            }
            else -> { // Gas
                iconPath.arcTo(RectF(2.5f, 8.5f, 19.5f, 25.5f), 180f, 180f, true)
                iconPath.moveTo(11f, 17f); iconPath.lineTo(15f, 11f)
            }
        }
        c.drawPath(iconPath, iconPaint)
    }
}
