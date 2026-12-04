package de.sprintdash

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import java.util.Calendar
import java.util.Locale

/** Lernmodus-Bildschirm nach dem Entwurf. */
class LearnView(
    context: Context,
    private val session: LearnSession,
    private val onAction: (Action) -> Unit
) : View(context) {

    enum class Action { CANCEL, REDO, NEXT }

    private var fit = floatArrayOf(1f, 0f, 0f)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wrap = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val tmp = RectF()
    private val btnCancel = RectF()
    private val btnRedo = RectF()
    private val btnNext = RectF()
    private var pressed: RectF? = null
    private val box = RectF(32f, 161f, 182f, 311f)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Fonts.load(context)
        postInvalidateOnAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fit = Chrome.fit(w, h)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = (e.x - fit[1]) / fit[0]
        val y = (e.y - fit[2]) / fit[0]
        val hit = listOf(btnCancel, btnRedo, btnNext).firstOrNull { it.contains(x, y) }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressed = hit
            MotionEvent.ACTION_UP -> {
                if (hit != null && hit == pressed) {
                    when (hit) {
                        btnCancel -> onAction(Action.CANCEL)
                        btnRedo -> onAction(Action.REDO)
                        btnNext -> onAction(Action.NEXT)
                    }
                }
                pressed = null
            }
            MotionEvent.ACTION_CANCEL -> pressed = null
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val accent = Hub.accent
        canvas.save()
        canvas.translate(fit[1], fit[2])
        canvas.scale(fit[0], fit[0])
        Chrome.draw(canvas, accent)
        drawHeader(canvas)
        drawChips(canvas, accent)
        drawMiddle(canvas, accent)
        drawButtons(canvas, accent)
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawHeader(c: Canvas) {
        text.textAlign = Paint.Align.LEFT
        text.typeface = Fonts.ui
        text.textSize = 10f
        text.letterSpacing = 0.3f
        text.color = Chrome.MUTED
        c.drawText("EINSTELLUNGEN · GANGANZEIGE", 32f, 34f, text)
        text.typeface = Fonts.regular400
        text.textSize = 26f
        text.letterSpacing = 0f
        text.color = Chrome.TEXT
        c.drawText("Gänge anlernen", 32f, 64f, text)
        val cal = Calendar.getInstance()
        text.typeface = Fonts.regular500
        text.textSize = 19f
        text.textAlign = Paint.Align.RIGHT
        c.drawText(String.format(Locale.GERMANY, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)), 883f, 52f, text)
    }

    private fun drawChips(c: Canvas, accent: Int) {
        val w = (851f - 50f) / 6f
        for (i in 0 until GearEstimator.GEARS) {
            val g = i + 1
            val x = 32f + i * (w + 10f)
            tmp.set(x, 82f, x + w, 128f)
            val done = session.measured[i] > 0f
            val active = !session.done && session.gear == g
            p.style = Paint.Style.FILL
            p.color = if (active) 0xFF0D1720.toInt() else 0xFF0A1016.toInt()
            c.drawRoundRect(tmp, 12f, 12f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = if (active) 2f else 1f
            p.color = if (active) accent else 0xFF18222C.toInt()
            c.drawRoundRect(tmp, 12f, 12f, p)
            p.style = Paint.Style.FILL

            val sub = when {
                done -> "OK"
                active -> "MISST"
                else -> ""
            }
            text.typeface = Fonts.regular400
            text.textSize = 24f
            text.letterSpacing = 0f
            val wn = text.measureText(g.toString())
            text.typeface = Fonts.ui
            text.textSize = 10f
            text.letterSpacing = 0.1f
            val ws = if (sub.isEmpty()) 0f else text.measureText(sub) + 10f
            var tx = tmp.centerX() - (wn + ws) / 2f
            text.textAlign = Paint.Align.LEFT
            text.typeface = Fonts.regular400
            text.textSize = 24f
            text.letterSpacing = 0f
            text.color = if (done || active) Chrome.TEXT else 0xFF55616D.toInt()
            c.drawText(g.toString(), tx, Chrome.centerBaseline(text, tmp.centerY()), text)
            tx += wn + 10f
            if (sub.isNotEmpty()) {
                text.typeface = Fonts.ui
                text.textSize = 10f
                text.letterSpacing = 0.1f
                text.color = if (done) Chrome.GREEN else accent
                c.drawText(sub, tx, Chrome.centerBaseline(text, tmp.centerY()), text)
            }
        }
    }

    private fun drawMiddle(c: Canvas, accent: Int) {
        // Große Gangbox
        p.style = Paint.Style.FILL
        for (i in 4 downTo 1) {
            tmp.set(box)
            tmp.inset(-i * 5f, -i * 5f)
            p.color = Chrome.withAlpha(accent, 10)
            c.drawRoundRect(tmp, 26f + i * 5f, 26f + i * 5f, p)
        }
        p.color = 0xFF0A1016.toInt()
        c.drawRoundRect(box, 26f, 26f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = accent
        c.drawRoundRect(box, 26f, 26f, p)
        p.style = Paint.Style.FILL

        if (session.done) {
            val check = Path().apply {
                moveTo(72f, 238f); lineTo(98f, 264f); lineTo(146f, 208f)
            }
            p.style = Paint.Style.STROKE
            p.strokeWidth = 9f
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.color = Chrome.GREEN
            c.drawPath(check, p)
            p.style = Paint.Style.FILL
        } else {
            text.textAlign = Paint.Align.CENTER
            text.typeface = Fonts.regular400
            text.textSize = 128f
            text.letterSpacing = 0f
            text.color = Chrome.TEXT
            c.drawText(session.gear.toString(), box.centerX(), Chrome.centerBaseline(text, box.centerY()), text)
        }

        // Text rechts
        val tx = 214f
        val tw = 669
        val title: String
        val sub: String
        if (session.done) {
            title = "Alle sechs Gänge gemessen."
            sub = "Speichern übernimmt die Werte für die Ganganzeige. Sie werden danach beim Fahren automatisch fein nachgeführt."
        } else if (session.currentMeasured) {
            title = "${session.gear}. Gang ist gespeichert."
            sub = "Weiter zum nächsten Gang, oder neu messen, falls etwas nicht gepasst hat."
        } else {
            title = "${session.gear}. Gang einlegen und ein paar Sekunden gleichmäßig fahren."
            sub = "Kupplung loslassen, Gas konstant halten. Der Wert wird übernommen, sobald er stabil bleibt."
        }
        wrap.typeface = Fonts.ui
        wrap.textSize = 21f
        wrap.color = Chrome.TEXT
        val l1 = StaticLayout.Builder.obtain(title, 0, title.length, wrap, tw)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.2f).build()
        var y = 176f
        c.save(); c.translate(tx, y); l1.draw(c); c.restore()
        y += l1.height + 8f
        wrap.textSize = 13f
        wrap.color = Chrome.MUTED
        val l2 = StaticLayout.Builder.obtain(sub, 0, sub.length, wrap, tw)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.3f).build()
        c.save(); c.translate(tx, y); l2.draw(c); c.restore()
        y += l2.height + 14f

        // Fortschritt
        val prog = if (session.done || session.currentMeasured) 1f else session.progress
        tmp.set(tx, y, tx + tw, y + 10f)
        p.color = 0xFF121A22.toInt()
        c.drawRoundRect(tmp, 5f, 5f, p)
        if (prog > 0.01f) {
            tmp.set(tx, y, tx + tw * prog, y + 10f)
            p.color = Chrome.withAlpha(accent, 60)
            val glow = RectF(tmp)
            glow.inset(-3f, -3f)
            c.drawRoundRect(glow, 8f, 8f, p)
            p.color = accent
            c.drawRoundRect(tmp, 5f, 5f, p)
        }
        y += 30f

        text.textAlign = Paint.Align.LEFT
        text.typeface = Fonts.ui
        text.textSize = 13f
        text.letterSpacing = 0f
        text.color = if (session.error) Chrome.AMBER else Chrome.MUTED
        c.drawText(session.message, tx, y, text)

        val r = session.liveRatio
        if (r != null && !session.done) {
            text.textAlign = Paint.Align.RIGHT
            text.typeface = Fonts.ui
            text.textSize = 13f
            text.color = Chrome.MUTED
            val unit = " km/h pro 1000 U/min"
            c.drawText(unit, tx + tw, y, text)
            val uw = text.measureText(unit)
            text.typeface = Fonts.regular500
            text.textSize = 17f
            text.color = Chrome.TEXT
            c.drawText(String.format(Locale.GERMANY, "%.1f", r), tx + tw - uw, y, text)
        }
    }

    private fun drawButtons(c: Canvas, accent: Int) {
        val nextLabel = if (session.done) "Speichern" else "Weiter"
        val nextEnabled = session.done || session.currentMeasured
        text.typeface = Fonts.ui
        text.textSize = 15f
        text.letterSpacing = 0f
        val top = 344f
        val bottom = 396f
        var right = 883f
        val wNext = text.measureText(nextLabel) + 60f
        btnNext.set(right - wNext, top, right, bottom)
        right -= wNext + 12f
        val wRedo = text.measureText("Gang neu messen") + 52f
        btnRedo.set(right - wRedo, top, right, bottom)
        right -= wRedo + 12f
        val wCancel = text.measureText("Abbrechen") + 52f
        btnCancel.set(right - wCancel, top, right, bottom)

        button(c, btnCancel, "Abbrechen", false, true, accent)
        button(c, btnRedo, "Gang neu messen", false, !session.done, accent)
        button(c, btnNext, nextLabel, true, nextEnabled, accent)
    }

    private fun button(c: Canvas, r: RectF, label: String, primary: Boolean, enabled: Boolean, accent: Int) {
        val down = pressed == r
        p.style = Paint.Style.FILL
        if (primary && enabled) {
            p.color = if (down) Chrome.withAlpha(accent, 200) else accent
            c.drawRoundRect(r, 14f, 14f, p)
        } else {
            p.color = if (down) 0xFF131C25.toInt() else 0xFF0A1016.toInt()
            c.drawRoundRect(r, 14f, 14f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1f
            p.color = 0xFF22303C.toInt()
            c.drawRoundRect(r, 14f, 14f, p)
            p.style = Paint.Style.FILL
        }
        text.textAlign = Paint.Align.CENTER
        text.typeface = if (primary) Fonts.uiBold else Fonts.ui
        text.textSize = 15f
        text.color = when {
            !enabled -> 0xFF4A5560.toInt()
            primary -> 0xFF04121A.toInt()
            else -> Chrome.TEXT
        }
        c.drawText(label, r.centerX(), Chrome.centerBaseline(text, r.centerY()), text)
    }
}
