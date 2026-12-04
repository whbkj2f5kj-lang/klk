package de.sprintdash

import android.content.Context
import android.graphics.Typeface

/** Saira (variable Schrift) aus den Assets, sonst Systemschrift als Ersatz. */
object Fonts {
    lateinit var italic600: Typeface
    lateinit var italic500: Typeface
    lateinit var regular500: Typeface
    lateinit var regular400: Typeface
    lateinit var regular600: Typeface
    lateinit var ui: Typeface
    lateinit var uiBold: Typeface
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val files = try {
            context.assets.list("fonts")?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
        fun make(file: String, weight: Int, fallback: Typeface): Typeface {
            if (file !in files) return fallback
            return try {
                Typeface.Builder(context.assets, "fonts/$file")
                    .setFontVariationSettings("'wght' $weight")
                    .build() ?: fallback
            } catch (_: Exception) {
                fallback
            }
        }
        val condItalic = Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC)
        val cond = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
        val condBold = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        italic600 = make("SairaItalic.ttf", 600, condItalic)
        italic500 = make("SairaItalic.ttf", 500, condItalic)
        regular600 = make("Saira.ttf", 600, condBold)
        regular500 = make("Saira.ttf", 500, cond)
        regular400 = make("Saira.ttf", 400, cond)
        ui = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        uiBold = Typeface.create("sans-serif", Typeface.BOLD)
    }
}
