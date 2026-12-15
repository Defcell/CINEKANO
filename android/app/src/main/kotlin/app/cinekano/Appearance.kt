package app.cinekano

import android.app.Activity
import android.content.Context

/** The Compose smartphone app has one fixed OLED brand palette. */
internal object Appearance {
    data class Palette(
        val name: String,
        val primary: Int,
        val secondary: Int,
        val style: Int,
    )

    val PALETTES = arrayOf(
        Palette("CINEKANO", 0xfffb7185.toInt(), 0xff831843.toInt(), R.style.Palette_Ocean)
    )
    private val TV = Palette("CINEKANO TV", 0xff88bdf2.toInt(), 0xff6a89a7.toInt(), R.style.Palette_Tv)

    fun index(c: Context): Int = 0

    fun current(c: Context): Palette = if (isTvDevice(c)) TV else PALETTES[0]

    fun apply(a: Activity) {
        val p = current(a)
        a.theme.applyStyle(p.style, true)
        MainActivity.ACCENT = p.primary
        MainActivity.PURPLE = p.secondary
    }
}
