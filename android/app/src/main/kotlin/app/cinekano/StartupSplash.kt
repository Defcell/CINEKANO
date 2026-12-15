package app.cinekano

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.airbnb.lottie.LottieAnimationView

/** Plays the bundled, device-specific intro once while the home data loads. */
internal class StartupSplash(activity: Activity) {
    private val overlay = FrameLayout(activity)
    private val logo = LottieAnimationView(activity)
    private val main = Handler(Looper.getMainLooper())
    private val reducedMotion = Settings.Global.getFloat(
        activity.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f

    private var ready = false
    private var ended = false
    private var paused = false
    private var closed = false

    init {
        overlay.setBackgroundColor(Color.BLACK)
        overlay.isClickable = true
        overlay.isFocusable = true
        overlay.contentDescription = "CINEKANO"

        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        logo.setImageResource(R.drawable.brand_wordmark)
        overlay.addView(logo, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        (activity.window.decorView as ViewGroup).addView(overlay, FrameLayout.LayoutParams(-1, -1))
        overlay.requestFocus()

        logo.setFailureListener {
            logo.setImageResource(R.drawable.brand_wordmark)
            animationFinished()
        }
        logo.addAnimatorListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                animationFinished()
            }
        })
        logo.addLottieOnCompositionLoadedListener {
            if (reducedMotion) {
                logo.progress = 1f
                animationFinished()
            } else if (!paused) {
                logo.playAnimation()
            }
        }
        logo.repeatCount = 0
        logo.setAnimation("brand/intro.json")
        main.postDelayed({
            ended = true
            ready()
            finishIfReady()
        }, 12000)
    }

    private fun animationFinished() {
        ended = true
        finishIfReady()
    }

    fun ready() {
        ready = true
        finishIfReady()
    }

    private fun finishIfReady() {
        if (closed || paused || !ready || !ended) return
        if (reducedMotion) {
            close()
        } else {
            overlay.animate().alpha(0f).setDuration(350).withEndAction { close() }.start()
        }
    }

    fun pause() {
        paused = true
        logo.pauseAnimation()
    }

    fun resume() {
        paused = false
        if (!reducedMotion && !ended && logo.composition != null) {
            logo.resumeAnimation()
        }
        finishIfReady()
    }

    fun close() {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(null)
        logo.removeAllAnimatorListeners()
        logo.cancelAnimation()
        overlay.animate().cancel()
        (overlay.parent as? ViewGroup)?.removeView(overlay)
    }
}
