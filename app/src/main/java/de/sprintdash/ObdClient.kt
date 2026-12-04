package de.sprintdash

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * ELM327 über Bluetooth (SPP). Die Sprint ST 1050 spricht K-Line (KWP2000).
 * Weil nicht sicher ist, auf welche Adresse das Steuergerät hört, werden beim Verbinden
 * mehrere Varianten probiert. Alles wird ins Log geschrieben, damit wir es auswerten können.
 */
@SuppressLint("MissingPermission")
class ObdClient(
    private val context: Context,
    private val mac: String,
    private val log: Logger
) : Thread("obd") {

    @Volatile var running = true
    @Volatile var scanRequested = false

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    private var supported: Set<Int>? = null
    private var speedFails = 0
    private var speedAvailable = true
    private var errorsInRow = 0

    fun shutdown() {
        running = false
        interrupt()
        close()
    }

    override fun run() {
        while (running) {
            try {
                Hub.obdState = ObdState.CONNECTING
                Hub.status = "Verbinde mit OBD-Adapter …"
                connect()
                initElm()
                Hub.obdState = ObdState.CONNECTED
                Hub.status = null
                loop()
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                log.log("FEHLER: ${e.javaClass.simpleName}: ${e.message}")
                Hub.obdState = ObdState.ERROR
                Hub.status = e.message ?: "OBD-Fehler"
            } finally {
                close()
            }
            if (!running) break
            try {
                Thread.sleep(4000)
            } catch (e: InterruptedException) {
                break
            }
        }
        Hub.obdState = ObdState.OFF
    }

    private fun connect() {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = manager.adapter ?: throw IOException("Kein Bluetooth vorhanden")
        if (!adapter.isEnabled) throw IOException("Bluetooth ist aus")
        val device: BluetoothDevice = adapter.getRemoteDevice(mac)
        try {
            adapter.cancelDiscovery()
        } catch (_: SecurityException) {
        }
        log.log("Verbinde mit ${device.name ?: "?"} ($mac)")
        var s: BluetoothSocket = device.createRfcommSocketToServiceRecord(SPP)
        try {
            s.connect()
        } catch (e: IOException) {
            log.log("SPP fehlgeschlagen (${e.message}), versuche Kanal 1")
            try {
                s.close()
            } catch (_: IOException) {
            }
            val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            s = m.invoke(device, 1) as BluetoothSocket
            s.connect()
        }
        socket = s
        input = s.inputStream
        output = s.outputStream
        log.log("Bluetooth verbunden")
    }

    private fun close() {
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
        input = null
        output = null
    }

    /** Sendet einen Befehl und liest bis zum Prompt ">". */
    private fun cmd(c: String, timeoutMs: Long = 1500L): String {
        val ins = input ?: throw IOException("Nicht verbunden")
        val outs = output ?: throw IOException("Nicht verbunden")
        while (ins.available() > 0) ins.read()
        outs.write((c + "\r").toByteArray(Charsets.US_ASCII))
        outs.flush()
        val sb = StringBuilder()
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (ins.available() > 0) {
                val b = ins.read()
                if (b < 0) throw IOException("Verbindung beendet")
                val ch = b.toChar()
                if (ch == '>') break
                sb.append(ch)
            } else {
                Thread.sleep(4)
            }
        }
        val resp = sb.toString().replace("\u0000", "").trim()
        log.log("> $c  |  ${resp.replace("\r", " / ").replace("\n", " ")}")
        return resp
    }

    private fun initElm() {
        cmd("ATZ", 3000)
        Thread.sleep(500)
        cmd("ATE0")
        cmd("ATL0")
        cmd("ATS0")
        cmd("ATH0")
        cmd("ATAT1")
        cmd("ATI")

        // Kandidaten: (Protokoll, Header, Wakeup)
        val candidates = listOf(
            Triple("ATSP5", null, null),                    // KWP Fast-Init, Standard-OBD-Adressierung
            Triple("ATSP5", "8112F1", "8112F13E"),          // KWP Fast-Init, physikalisch an Motor-ECU 0x12
            Triple("ATSP5", "8111F1", "8111F13E"),
            Triple("ATSP5", "8110F1", "8110F13E"),
            Triple("ATSP4", null, null),                    // KWP 5-Baud-Init
            Triple("ATSP3", null, null)                     // ISO 9141-2
        )
        for ((proto, header, wakeup) in candidates) {
            if (!running) throw InterruptedException()
            Hub.status = "Suche Steuergerät ($proto${header?.let { " $it" } ?: ""}) …"
            cmd("ATPC")
            cmd(proto)
            if (header != null) cmd("ATSH$header") else if (proto == "ATSP5" || proto == "ATSP4") cmd("ATSHC133F1")
            if (wakeup != null) cmd("ATWM$wakeup")
            val r = cmd("0100", 8000)
            val bytes = parse(r, "4100")
            if (bytes != null && bytes.size >= 4) {
                supported = bitmap(bytes, 0x01)
                log.log("Steuergerät antwortet mit $proto ${header ?: ""}. PIDs: ${supported?.sorted()?.joinToString { "%02X".format(it) }}")
                val r2 = cmd("0120", 3000)
                parse(r2, "4120")?.let { if (it.size >= 4) supported = supported!! + bitmap(it, 0x21) }
                return
            }
            // Antwortet die ECU auf einen Tester-Present, aber nicht auf Modus 01, trotzdem merken
            val tp = cmd("3E", 3000)
            if (tp.replace(" ", "").contains("7E")) {
                log.log("ECU antwortet nur herstellerspezifisch ($proto ${header ?: ""}). Modus 01 nicht unterstützt.")
                supported = emptySet()
                return
            }
        }
        throw IOException("Steuergerät antwortet nicht (Zündung an? Notaus auf RUN?)")
    }

    private fun loop() {
        var i = 0
        while (running) {
            if (scanRequested) {
                scanRequested = false
                runScan()
            }
            val rpmB = query(0x0C)
            if (rpmB != null && rpmB.size >= 2) Hub.rpm.set(((rpmB[0] * 256) + rpmB[1]) / 4f)

            if (speedAvailable) {
                val sp = query(0x0D)
                if (sp != null && sp.isNotEmpty()) {
                    Hub.obdSpeed.set(sp[0].toFloat())
                    speedFails = 0
                } else if (++speedFails > 15) {
                    speedAvailable = false
                    log.log("ECU liefert keine Geschwindigkeit, nutze GPS")
                }
            }

            when (i % 4) {
                0 -> query(0x05)?.firstOrNull()?.let { Hub.coolant.set(it - 40f) }
                1 -> query(0x0F)?.firstOrNull()?.let { Hub.intakeAir.set(it - 40f) }
                2 -> query(0x11)?.firstOrNull()?.let { Hub.throttle.set(it * 100f / 255f) }
                3 -> {
                    val v = Regex("([0-9]+[.,][0-9]+)").find(cmd("ATRV", 800))?.groupValues?.get(1)
                    v?.replace(',', '.')?.toFloatOrNull()?.let { Hub.voltage.set(it) }
                }
            }
            i++
            if (errorsInRow > 12) throw IOException("Verbindung zum Steuergerät verloren")
        }
    }

    private fun query(pid: Int): List<Int>? {
        val s = supported
        if (s != null && s.isNotEmpty() && pid !in s) return null
        if (s != null && s.isEmpty()) return null
        val hex = "%02X".format(pid)
        val r = cmd("01$hex", 1200)
        val up = r.uppercase()
        if (up.contains("STOPPED") || up.contains("ERROR") || up.contains("UNABLE")) errorsInRow++ else errorsInRow = 0
        return parse(r, "41$hex")
    }

    /** Sucht eine Antwortzeile, die mit prefix beginnt, und gibt die Datenbytes danach zurück. */
    private fun parse(resp: String, prefix: String): List<Int>? {
        for (raw in resp.split('\r', '\n')) {
            val line = raw.replace(" ", "").uppercase()
            if (line.isEmpty() || !line.matches(Regex("[0-9A-F]+"))) continue
            val idx = line.indexOf(prefix)
            if (idx < 0) continue
            val data = line.substring(idx + prefix.length)
            val out = ArrayList<Int>()
            var k = 0
            while (k + 1 < data.length) {
                out.add(data.substring(k, k + 2).toInt(16))
                k += 2
            }
            return out
        }
        return null
    }

    private fun bitmap(bytes: List<Int>, base: Int): Set<Int> {
        val set = HashSet<Int>()
        for (b in 0 until 4) for (bit in 0 until 8) {
            if (bytes[b] and (0x80 shr bit) != 0) set.add(base + b * 8 + bit)
        }
        return set
    }

    /** Diagnose-Scan: alles abfragen und loggen, um Triumph-spezifische Werte (z. B. Leerlauf/Gang) zu finden. */
    private fun runScan() {
        log.log("===== DIAGNOSE-SCAN START =====")
        Hub.status = "Diagnose-Scan läuft …"
        val basic = listOf("ATDP", "ATRV", "0100", "0120", "0140", "0101", "0902", "1A80", "1A90", "1A9B", "1081", "1085", "3E")
        for (c in basic) {
            if (!running) return
            cmd(c, 2500)
        }
        for (lid in 0x00..0xFF) {
            if (!running) return
            Hub.status = "Diagnose-Scan: 21%02X".format(lid)
            cmd("21%02X".format(lid), 1200)
            if (lid % 16 == 0) cmd("3E", 800)
        }
        log.log("===== DIAGNOSE-SCAN ENDE =====")
        Hub.status = "Scan fertig – Log teilen im Menü"
    }

    companion object {
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
