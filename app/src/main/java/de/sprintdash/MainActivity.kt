package de.sprintdash

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var dash: DashboardView
    private val listener: (Snapshot) -> Unit = { dash.update(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyBrightness()
        dash = DashboardView(this)
        dash.onLongPress = { showMenu() }
        dash.onGearTap = { if (!Hub.gears.learned) openLearn() }
        setContentView(dash)
        SystemUi.hide(this)
        requestNeededPermissions()
        Hub.start()
        if (has(Manifest.permission.ACCESS_FINE_LOCATION)) Hub.startGps()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(this)
    }

    override fun onResume() {
        super.onResume()
        Hub.addListener(listener)
    }

    override fun onPause() {
        Hub.removeListener(listener)
        super.onPause()
    }

    override fun onDestroy() {
        if (isFinishing) Hub.stop()
        super.onDestroy()
    }

    // ---------- Berechtigungen ----------

    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun requestNeededPermissions() {
        val needed = ArrayList<String>()
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !has(Manifest.permission.BLUETOOTH_CONNECT)) {
            needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (has(Manifest.permission.ACCESS_FINE_LOCATION)) Hub.startGps()
        Hub.restartObd()
    }

    // ---------- Menü (lange auf den Bildschirm drücken) ----------

    private fun dialog() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    private fun showMenu() {
        val demo = Hub.demoActive
        val bright = Hub.prefs.getBoolean("max_brightness", true)
        val items = arrayOf(
            "OBD-Adapter wählen" + (Hub.obdMac?.let { "  ($it)" } ?: ""),
            "Ganganzeige anlernen",
            if (demo) "Demo-Modus ausschalten" else "Demo-Modus einschalten",
            "Akzentfarbe",
            "Trip A zurücksetzen",
            "Diagnose-Scan starten (für Auswertung)",
            "OBD-Log teilen",
            if (bright) "Helligkeit: automatisch" else "Helligkeit: immer maximal"
        )
        dialog().setTitle("Sprint Dash").setItems(items) { _, which ->
            when (which) {
                0 -> chooseAdapter()
                1 -> openLearn()
                2 -> Hub.setDemo(!demo)
                3 -> chooseAccent()
                4 -> Hub.resetTrip()
                5 -> if (!Hub.requestScan()) toast("Erst mit dem Motorrad verbinden (Zündung an)") else toast("Scan läuft, dauert ca. 2 Minuten")
                6 -> shareLog()
                7 -> {
                    Hub.prefs.edit().putBoolean("max_brightness", !bright).apply()
                    applyBrightness()
                }
            }
        }.show()
    }

    private fun openLearn() {
        startActivity(Intent(this, LearnActivity::class.java))
    }

    @SuppressLint("MissingPermission")
    private fun chooseAdapter() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !has(Manifest.permission.BLUETOOTH_CONNECT)) {
            requestNeededPermissions()
            return
        }
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null || !adapter.isEnabled) {
            toast("Bitte Bluetooth einschalten")
            return
        }
        val devices = adapter.bondedDevices.toList()
        if (devices.isEmpty()) {
            toast("Zuerst den OBD-Adapter in den Bluetooth-Einstellungen koppeln (PIN meist 1234)")
            return
        }
        val names = devices.map { (it.name ?: "Unbekannt") + "\n" + it.address }.toTypedArray()
        dialog().setTitle("OBD-Adapter").setItems(names) { _, i ->
            Hub.obdMac = devices[i].address
            if (Hub.demoActive) Hub.setDemo(false) else Hub.restartObd()
        }.show()
    }

    private fun chooseAccent() {
        val names = arrayOf("Cyan", "Orange", "Weiß", "Mint", "Rot")
        val colors = intArrayOf(0xFF39C6FF.toInt(), 0xFFFF8A1F.toInt(), 0xFFE4E9EE.toInt(), 0xFF7CFFB2.toInt(), 0xFFFF3B47.toInt())
        dialog().setTitle("Akzentfarbe").setItems(names) { _, i -> Hub.accent = colors[i] }.show()
    }

    private fun shareLog() {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Sprint Dash OBD-Log")
            putExtra(Intent.EXTRA_TEXT, Hub.logger.tail())
        }
        startActivity(Intent.createChooser(send, "OBD-Log teilen"))
    }

    private fun applyBrightness() {
        val max = Hub.prefs.getBoolean("max_brightness", true)
        window.attributes = window.attributes.apply {
            screenBrightness = if (max) 1f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
