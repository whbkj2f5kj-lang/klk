package de.sprintdash

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Schreibt OBD-Verkehr in eine Textdatei (Android/data/de.sprintdash/files/logs). */
class Logger(context: Context) {
    private val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "logs").apply { mkdirs() }
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.GERMANY)
    val file: File = File(dir, "obd-" + SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(Date()) + ".txt")

    @Synchronized
    fun log(line: String) {
        try {
            file.appendText(timeFmt.format(Date()) + "  " + line + "\n")
        } catch (_: Exception) {
        }
    }

    /** Letzter Teil des Logs als Text, zum Teilen per Messenger/Mail. */
    fun tail(maxChars: Int = 300_000): String {
        if (!file.exists()) return "(noch kein Log vorhanden)"
        val text = file.readText()
        return if (text.length <= maxChars) text else text.substring(text.length - maxChars)
    }
}
