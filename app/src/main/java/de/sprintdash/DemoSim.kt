package de.sprintdash

import kotlin.math.sin

/**
 * Simulierte Fahrt zum Ausprobieren ohne Motorrad: hochschalten bis zum 6., dann runterbremsen.
 * Die Übersetzungen hier sind nur Beispielwerte für die Demo, nicht die echten der Sprint.
 */
class DemoSim {
    val ratios = floatArrayOf(13f, 19f, 24f, 28.5f, 32f, 35f)

    private var speed = 0f
    private var gear = 1
    private var accelerating = true
    private var last = 0L
    private var shiftUntil = 0L
    private var idleUntil = 0L
    var tripKm = 128.4
        private set

    fun step(now: Long) {
        if (last == 0L) {
            last = now
            idleUntil = now + 2500
        }
        val dt = (now - last) / 1000f
        last = now

        var rpm: Float
        if (now < idleUntil) {
            speed = 0f
            gear = 1
            rpm = 1150f + 30f * sin(now / 300.0).toFloat()
            accelerating = true
        } else if (now < shiftUntil) {
            // Kupplung gezogen beim Schalten: Drehzahl fällt, Geschwindigkeit bleibt
            rpm = (Hub.rpm.value ?: 3000f) - 9000f * dt
            speed += if (accelerating) 0f else -2f * dt
        } else {
            val a = if (accelerating) (11f - gear * 1.3f) else -7f
            speed = (speed + a * dt).coerceAtLeast(0f)
            rpm = speed / ratios[gear - 1] * 1000f
            if (accelerating && rpm > 8700f) {
                if (gear < 6) {
                    gear++
                    shiftUntil = now + 280
                } else {
                    accelerating = false
                }
            }
            if (!accelerating && rpm < 2600f && gear > 1) {
                gear--
                shiftUntil = now + 250
            }
            if (!accelerating && speed < 6f) {
                idleUntil = now + 3000
            }
            if (speed < 4f && accelerating) rpm = rpm.coerceAtLeast(1800f)
        }
        tripKm += speed * dt / 3600.0

        Hub.rpm.set(rpm.coerceIn(900f, 10000f))
        Hub.obdSpeed.set(speed)
        Hub.coolant.set(88f)
        Hub.intakeAir.set(9f)
        Hub.throttle.set(if (accelerating && now >= idleUntil) 55f + 20f * sin(now / 700.0).toFloat() else 0f)
        Hub.voltage.set(14.1f)
    }
}
