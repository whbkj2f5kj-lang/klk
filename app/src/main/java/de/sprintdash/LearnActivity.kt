package de.sprintdash

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast

class LearnActivity : Activity() {

    private val session = LearnSession()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Hub.learn = session
        val view = LearnView(this, session) { action ->
            when (action) {
                LearnView.Action.CANCEL -> finish()
                LearnView.Action.REDO -> session.redo()
                LearnView.Action.NEXT -> if (session.done) save() else session.next()
            }
        }
        setContentView(view)
        SystemUi.hide(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(this)
    }

    private fun save() {
        if (Hub.demoActive) {
            Toast.makeText(this, "Demo-Modus: Werte werden nicht gespeichert", Toast.LENGTH_LONG).show()
        } else {
            Hub.gears.setRatios(session.measured.copyOf())
            Toast.makeText(this, "Ganganzeige gespeichert", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    override fun onDestroy() {
        if (Hub.learn === session) Hub.learn = null
        super.onDestroy()
    }
}
