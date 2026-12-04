package de.sprintdash

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Zentrale Datendrehscheibe: OBD, GPS und Demo schreiben hinein, die Ansichten lesen alle 50 ms. */
object Hub {
    lateinit var prefs: SharedPreferences
        private set
    lateinit var logger: Logger
        private set
    lateinit var gears: GearEstimator
        private set
    private lateinit var appContext: Context

    val rpm = Reading()
    val obdSpeed = Reading()
    val gpsSpeed = Reading()
    val coolant = Reading()
    val intakeAir = Reading()
    val throttle = Reading()
    val voltage = Reading()

    @Volatile var obdState = ObdState.OFF
    @Volatile var status: String? = null

    var learn: LearnSession? = null

    var snapshot: Snapshot? = null
        private set

    private val listeners = ArrayList<(Snapshot) -> Unit>()
    private val handler = Handler(Looper.getMainLooper())
    private var obd: ObdClient? = null
    private var demo: DemoSim? = null
    private var tripKm = 0.0
    private var lastStep = 0L
    private var lastTripSave = 0L
    private var gpsStarted = false
    private var started = false

    val demoActive: Boolean get() = demo != null

    var accent: Int
        get() = prefs.getInt("accent", 0xFF39C6FF.toInt())
        set(v) = prefs.edit().putInt("accent", v).apply()

    var obdMac: String?
        get() = prefs.getString("obd_mac", null)
        set(v) = prefs.edit().putString("obd_mac", v).apply()

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences("sprintdash", Context.MODE_PRIVATE)
        logger = Logger(appContext)
        gears = GearEstimator(prefs)
        tripKm = prefs.getFloat("trip_km", 0f).toDouble()
        if (prefs.getBoolean("demo", false)) demo = DemoSim()
        gears.override = demo?.ratios
    }

    fun start() {
        if (started) return
        started = true
        restartObd()
        handler.post(tick)
    }

    fun stop() {
        started = false
        handler.removeCallbacks(tick)
        obd?.shutdown()
        obd = null
        saveTrip()
    }

    fun restartObd() {
        obd?.shutdown()
        obd = null
        val mac = obdMac
        if (mac == null || demo != null) {
            obdState = ObdState.OFF
            status = if (demo == null) "Lange drücken: Menü → OBD-Adapter wählen" else null
            return
        }
        obd = ObdClient(appContext, mac, logger).also { it.start() }
    }

    fun requestScan(): Boolean {
        val o = obd ?: return false
        if (obdState != ObdState.CONNECTED) return false
        o.scanRequested = true
        return true
    }

    fun setDemo(on: Boolean) {
        prefs.edit().putBoolean("demo", on).apply()
        demo = if (on) DemoSim() else null
        gears.override = demo?.ratios
        listOf(rpm, obdSpeed, gpsSpeed, coolant, intakeAir, throttle, voltage).forEach { it.clear() }
        if (started) restartObd()
    }

    fun resetTrip() {
        tripKm = 0.0
        saveTrip()
    }

    private fun saveTrip() {
        prefs.edit().putFloat("trip_km", tripKm.toFloat()).apply()
    }

    @SuppressLint("MissingPermission")
    fun startGps() {
        if (gpsStarted) return
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 200L, 0f, gpsListener, Looper.getMainLooper())
            gpsStarted = true
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    private val gpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (demo == null && location.hasSpeed()) gpsSpeed.set(location.speed * 3.6f)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    fun addListener(l: (Snapshot) -> Unit) {
        listeners.add(l)
        snapshot?.let(l)
    }

    fun removeListener(l: (Snapshot) -> Unit) {
        listeners.remove(l)
    }

    private val tick = object : Runnable {
        override fun run() {
            step()
            handler.postDelayed(this, 50L)
        }
    }

    private fun step() {
        val now = SystemClock.elapsedRealtime()
        demo?.step(now)

        val r = rpm.fresh(1500)
        val obdSp = obdSpeed.fresh(1500)
        val speed = obdSp ?: gpsSpeed.fresh(3000)

        if (lastStep > 0 && speed != null && demo == null) {
            tripKm += speed * (now - lastStep) / 3_600_000.0
        }
        lastStep = now
        if (now - lastTripSave > 10_000L) {
            lastTripSave = now
            saveTrip()
        }

        val gear = gears.update(r, speed, now)
        learn?.feed(r, speed, now)

        val snap = Snapshot(
            rpm = r,
            speed = speed,
            speedFromObd = obdSp != null,
            coolant = coolant.fresh(10_000),
            intakeAir = intakeAir.fresh(10_000),
            throttle = throttle.fresh(10_000),
            voltage = voltage.fresh(15_000),
            gear = gear,
            gearLearned = gears.learned,
            obdState = obdState,
            demo = demo != null,
            tripKm = if (demo != null) demo!!.tripKm else tripKm,
            accent = accent,
            status = status
        )
        snapshot = snap
        for (l in ArrayList(listeners)) l(snap)
    }
}
