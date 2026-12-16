package app.cinekano

import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable

internal object Dialogs {
    fun builder(context: Context): AlertDialog.Builder {
        return object : AlertDialog.Builder(context) {
            override fun create(): AlertDialog {
                val dialog = super.create()
                dialog.setOnShowListener {
                    dialog.window?.let { window ->
                        val surface = GradientDrawable().apply {
                            setColor(0xff111318.toInt())
                            cornerRadius = 24f * context.resources.displayMetrics.density
                            setStroke(1, 0xff282c36.toInt())
                        }
                        window.setBackgroundDrawable(surface)
                    }
                    val density = context.resources.displayMetrics.density
                    val accent = PhoneBrand.read(context).accent
                    for (which in intArrayOf(
                        AlertDialog.BUTTON_POSITIVE,
                        AlertDialog.BUTTON_NEGATIVE,
                        AlertDialog.BUTTON_NEUTRAL,
                    )) {
                        dialog.getButton(which)?.let { button ->
                            button.isAllCaps = false
                            button.setTextColor(accent)
                            button.minHeight = (48 * density).toInt()
                        }
                    }
                }
                return dialog
            }
        }
    }
}
