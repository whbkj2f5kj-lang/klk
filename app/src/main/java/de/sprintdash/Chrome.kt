package de.sprintdash

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** Gemeinsamer Rahmen beider Bildschirme. Alles in Entwurfskoordinaten 915 × 412. */
object Chrome {
    const val W = 915f
    const val H = 412f

    private val framePath = Path().apply {
        moveTo(34f, 6f); lineTo(881f, 6f); lineTo(909f, 34f); lineTo(909f, 378f)
        lineTo(881f, 406f); lineTo(34f, 406f); lineTo(6f, 378f); lineTo(6f, 34f); close()
    }
    private val stripPath = Path().apply {
        moveTo(300f, 6f); lineTo(615f, 6f); lineTo(603f, 12f); lineTo(312f, 12f); close()
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF050607.toInt() }
    private val vignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 6f, 0f, 406f,
            intArrayOf(0x26000000, 0x8C000000.toInt(), 0xE6000000.toInt()),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
        shader = LinearGradient(
            6f, 0f, 909f, 0f,
            intArrayOf(0xFF3A4856.toInt(), 0xFF1A222B.toInt(), 0xFF3A4856.toInt()),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val strip = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hair = Paint().apply {
        shader = LinearGradient(
            24f, 0f, 891f, 0f,
            intArrayOf(0x002A3846, 0xFF2A3846.toInt(), 0x002A3846),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
    }

    fun draw(c: Canvas, accent: Int) {
        c.drawColor(Color.BLACK)
        c.drawPath(framePath, fill)
        c.drawPath(framePath, vignette)
        c.drawPath(framePath, rim)
        strip.color = withAlpha(accent, 217)
        c.drawPath(stripPath, strip)
    }

    fun hairline(c: Canvas, y: Float) {
        c.drawRect(24f, y, 891f, y + 1f, hair)
    }

    fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    /** Skalierung + Versatz, damit der Entwurf mittig und vollständig auf jedes Display passt. */
    fun fit(viewW: Int, viewH: Int): FloatArray {
        val s = minOf(viewW / W, viewH / H)
        return floatArrayOf(s, (viewW - W * s) / 2f, (viewH - H * s) / 2f)
    }

    /** Baseline, damit Text vertikal mittig auf cy sitzt. */
    fun centerBaseline(p: Paint, cy: Float): Float {
        val fm = p.fontMetrics
        return cy - (fm.ascent + fm.descent) / 2f
    }

    val TEXT = 0xFFE9EEF2.toInt()
    val MUTED = 0xFF8A96A3.toInt()
    val DIM = 0xFF5F6C78.toInt()
    val GREEN = 0xFF34D17A.toInt()
    val AMBER = 0xFFFFB020.toInt()
    val RED = 0xFFFF2D3A.toInt()
}
