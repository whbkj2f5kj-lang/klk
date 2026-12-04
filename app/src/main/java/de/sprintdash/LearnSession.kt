package de.sprintdash

import java.util.Locale
import kotlin.math.abs

/** Lernmodus: Gang für Gang einige Sekunden gleichmäßig fahren, das Verhältnis wird übernommen. */
class LearnSession {
    var gear = 1
        private set
    val measured = FloatArray(GearEstimator.GEARS)
    var progress = 0f
        private set
    var liveRatio: Float? = null
        private set
    var message = "Losfahren, mindestens 10 km/h"
        private set
    var error = false
        private set

    private val window = ArrayDeque<Float>()
    private var stableSince = 0L
    private var errorUntil = 0L

    val done: Boolean get() = gear > GearEstimator.GEARS
    val currentMeasured: Boolean get() = !done && measured[gear - 1] > 0f

    fun feed(rpm: Float?, speed: Float?, now: Long) {
        if (done || currentMeasured) return
        if (error && now > errorUntil) error = false
        if (rpm == null || speed == null) {
            resetWindow(now)
            liveRatio = null
            setMsg("Warte auf Drehzahl und Geschwindigkeit …", false)
            return
        }
        if (speed < 10f || rpm < 1500f) {
            resetWindow(now)
            liveRatio = null
            if (!error) setMsg("Losfahren, mindestens 10 km/h", false)
            return
        }
        val r = speed / (rpm / 1000f)
        liveRatio = r
        window.addLast(r)
        while (window.size > 60) window.removeFirst()
        val mean = window.average().toFloat()
        val dev = window.maxOf { abs(it - mean) } / mean
        if (dev > 0.02f) {
            resetWindow(now)
            window.addLast(r)
            setMsg("Gas gleichmäßig halten …", false)
        }
        progress = ((now - stableSince) / HOLD_MS.toFloat()).coerceIn(0f, 1f)
        if (progress < 1f) {
            if (!error) setMsg(String.format(Locale.GERMANY, "Stabil seit %.1f s", (now - stableSince) / 1000f), false)
            return
        }
        val idx = gear - 1
        if (idx > 0 && measured[idx - 1] > 0f && mean <= measured[idx - 1] * 1.05f) {
            setMsg("Wert passt nicht: liegt nicht über Gang ${gear - 1}. Richtiger Gang drin?", true)
            errorUntil = now + 4000L
            resetWindow(now)
            return
        }
        measured[idx] = mean
        setMsg(String.format(Locale.GERMANY, "Gang %d gespeichert: %.1f km/h pro 1000 U/min", gear, mean), false)
    }

    fun next() {
        if (currentMeasured) {
            gear++
            progress = 0f
            window.clear()
            error = false
            message = if (done) "Alle Gänge gemessen" else "Losfahren, mindestens 10 km/h"
        }
    }

    fun redo() {
        if (!done) {
            measured[gear - 1] = 0f
            progress = 0f
            window.clear()
            error = false
            message = "Losfahren, mindestens 10 km/h"
        }
    }

    private fun resetWindow(now: Long) {
        window.clear()
        stableSince = now
        progress = 0f
    }

    private fun setMsg(m: String, isError: Boolean) {
        message = m
        error = isError
    }

    companion object {
        const val HOLD_MS = 2500L
    }
}
