package de.sprintdash

import android.os.SystemClock

/** Ein Messwert mit Zeitstempel, damit veraltete Werte nicht angezeigt werden. */
class Reading {
    @Volatile var value: Float? = null
        private set
    @Volatile var time: Long = 0L
        private set

    fun set(v: Float?) {
        value = v
        time = SystemClock.elapsedRealtime()
    }

    fun fresh(maxAgeMs: Long): Float? {
        val v = value ?: return null
        return if (SystemClock.elapsedRealtime() - time <= maxAgeMs) v else null
    }

    fun clear() {
        value = null
        time = 0L
    }
}

enum class ObdState { OFF, CONNECTING, CONNECTED, ERROR }

data class Snapshot(
    val rpm: Float?,
    val speed: Float?,
    val speedFromObd: Boolean,
    val coolant: Float?,
    val intakeAir: Float?,
    val throttle: Float?,
    val voltage: Float?,
    val gear: String,
    val gearLearned: Boolean,
    val obdState: ObdState,
    val demo: Boolean,
    val tripKm: Double,
    val accent: Int,
    val status: String?
)
