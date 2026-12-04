package de.sprintdash

import android.content.SharedPreferences
import kotlin.math.abs
import kotlin.math.min

/**
 * Die Sprint hat keinen Gangsensor. Der Gang ergibt sich aus dem Verhältnis
 * Geschwindigkeit / (Drehzahl / 1000), also km/h pro 1000 U/min. Jeder Gang hat ein festes Verhältnis.
 *
 * - Anzeige wechselt erst, wenn ein Gang 300 ms stabil erkannt wird
 * - Kupplung gezogen, Schalten, Stillstand oder sehr niedrige Drehzahl: "–"
 * - Gelernte Werte werden während der Fahrt sanft nachgeführt (Reifen, Kette)
 */
class GearEstimator(private val prefs: SharedPreferences) {

    val ratios = FloatArray(GEARS) { prefs.getFloat("ratio_$it", 0f) }

    /** Im Demo-Modus feste Werte, die echten bleiben unangetastet. */
    var override: FloatArray? = null

    private var candidate = DASH
    private var candidateSince = 0L
    private var shown = DASH
    private var shownSince = 0L
    private var lastSave = 0L

    val learned: Boolean get() = (override ?: ratios).all { it > 0f }

    fun setRatios(values: FloatArray) {
        val e = prefs.edit()
        for (i in 0 until GEARS) {
            ratios[i] = values[i]
            e.putFloat("ratio_$i", values[i])
        }
        e.apply()
    }

    fun update(rpm: Float?, speed: Float?, now: Long): String {
        val r = override ?: ratios
        if (!r.all { it > 0f }) return "?"

        val ratio = if (rpm != null && speed != null && rpm > 0f) speed / (rpm / 1000f) else null
        val result = classify(r, rpm, speed, ratio)
        val c = result.first

        if (c != candidate) {
            candidate = c
            candidateSince = now
        }
        val needed = if (c == DASH) 400L else 300L
        if (now - candidateSince >= needed && shown != c) {
            shown = c
            shownSince = now
        }

        // Sanftes Nachführen: nur bei echter Fahrt, stabil erkanntem Gang und sehr gutem Treffer
        val gearIdx = shown.toIntOrNull()?.minus(1)
        if (override == null && gearIdx != null && ratio != null && c == shown &&
            now - shownSince > 2000L && result.second < 0.03f
        ) {
            ratios[gearIdx] = ratios[gearIdx] * 0.995f + ratio * 0.005f
            if (now - lastSave > 30_000L) {
                lastSave = now
                val e = prefs.edit()
                for (i in 0 until GEARS) e.putFloat("ratio_$i", ratios[i])
                e.apply()
            }
        }
        return shown
    }

    /** Liefert (Gang oder "–", relativer Fehler). */
    private fun classify(r: FloatArray, rpm: Float?, speed: Float?, ratio: Float?): Pair<String, Float> {
        if (rpm == null || speed == null || ratio == null) return DASH to 1f
        if (speed < 3f || rpm < 1400f) return DASH to 1f

        var best = 0
        var bestErr = Float.MAX_VALUE
        for (i in r.indices) {
            val e = abs(ratio - r[i]) / r[i]
            if (e < bestErr) {
                bestErr = e
                best = i
            }
        }
        val g = r[best]
        var gap = 1f
        if (best > 0) gap = min(gap, abs(g - r[best - 1]) / g)
        if (best < r.size - 1) gap = min(gap, abs(r[best + 1] - g) / g)
        val tolerance = min(0.08f, gap * 0.45f)
        return if (bestErr <= tolerance) (best + 1).toString() to bestErr else DASH to bestErr
    }

    companion object {
        const val GEARS = 6
        const val DASH = "–"
    }
}
