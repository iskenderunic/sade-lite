package com.mustafaiskender.sadelite

import android.content.Context
import android.graphics.Typeface

/**
 * Launcher'ın yazı tipi. Paketle gelen fontlar değişken ağırlıklıdır (tek dosyada incelikten
 * kalına); istenen ağırlık [get] ile seçilir. Lisansları proje kökündeki `licenses/` klasöründedir.
 */
object Fonts {

    const val OUTFIT = 0
    const val JOSEFIN = 1
    const val JOST = 2
    const val MONTSERRAT = 3
    const val SYSTEM = 4

    const val LIGHT = 300
    const val REGULAR = 400
    const val MEDIUM = 500
    const val BOLD = 700

    private var family = OUTFIT
    private val cache = HashMap<Int, Typeface>()

    /** Kullanılacak yazı tipini seçer; görünümler oluşturulmadan önce çağrılmalı. */
    fun use(family: Int) {
        if (family == this.family) return
        this.family = family
        cache.clear()
    }

    fun light(context: Context) = get(context, LIGHT)
    fun regular(context: Context) = get(context, REGULAR)
    fun medium(context: Context) = get(context, MEDIUM)
    fun bold(context: Context) = get(context, BOLD)

    fun get(context: Context, weight: Int): Typeface = cache.getOrPut(weight) {
        val file = when (family) {
            OUTFIT -> "outfit.ttf"
            JOSEFIN -> "josefin_sans.ttf"
            JOST -> "jost.ttf"
            MONTSERRAT -> "montserrat.ttf"
            else -> null
        } ?: return@getOrPut system(weight)
        try {
            Typeface.Builder(context.assets, "fonts/$file")
                .setFontVariationSettings("'wght' $weight")
                .build()
        } catch (e: Exception) {
            system(weight)
        }
    }

    private fun system(weight: Int): Typeface = when (weight) {
        LIGHT -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        BOLD -> Typeface.create("sans-serif", Typeface.BOLD)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }
}
