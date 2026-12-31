package app.cinekano

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.StateListAnimator
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.widget.Button

internal object Dialogs {
    fun builder(context: Context): AlertDialog.Builder {
        return object : AlertDialog.Builder(context) {
            override fun create(): AlertDialog {
                val dialog = super.create()
                dialog.setOnShowListener {
                    val tv = isTvDevice(context)
                    val metrics = context.resources.displayMetrics
                    dialog.window?.let { window ->
                        val surface = GradientDrawable().apply {
                            setColor(if (tv) Color.BLACK else 0xff111318.toInt())
                            cornerRadius = 24f * context.resources.displayMetrics.density
                            setStroke(metrics.density.toInt().coerceAtLeast(1), if (tv) 0x40ffffff else 0x1fffffff)
                        }
                        window.setBackgroundDrawable(surface)
                        if (tv) window.setLayout(
                            minOf((metrics.widthPixels * .92f).toInt(), (420 * metrics.density).toInt()),
                            android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                        )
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
                            button.applyTvButtonMotion()
                        }
                    }
                }
                return dialog
            }
        }
    }
}

/** Compose-free counterpart for the app's native error and verification dialogs. */
internal fun Button.applyTvButtonMotion() {
    if (!isTvDevice(context)) return
    val accent = PhoneBrand.read(context).accent
    val enabled = android.R.attr.state_enabled
    val pressed = intArrayOf(enabled, android.R.attr.state_pressed)
    val focused = intArrayOf(enabled, android.R.attr.state_focused)
    val rest = intArrayOf()
    val radius = 12f * resources.displayMetrics.density
    fun fill(alpha: Int): GradientDrawable = GradientDrawable().apply {
        cornerRadius = radius
        setColor((alpha shl 24) or (accent and 0xffffff))
    }
    backgroundTintList = null
    background = StateListDrawable().apply {
        addState(pressed, fill(112))
        addState(focused, fill(80))
        addState(rest, fill(22))
    }
    setTextColor(ColorStateList(
        arrayOf(intArrayOf(-enabled), focused, rest),
        intArrayOf(Color.GRAY, Color.WHITE, PhoneBrand.read(context).text),
    ))
    fun scaleTo(scale: Float) = ObjectAnimator.ofPropertyValuesHolder(
        this,
        PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
        PropertyValuesHolder.ofFloat(View.SCALE_Y, scale),
    ).apply { duration = 145L }
    stateListAnimator = StateListAnimator().apply {
        addState(pressed, scaleTo(.98f))
        addState(focused, scaleTo(1.035f))
        addState(rest, scaleTo(1f))
    }
}
