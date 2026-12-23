package app.cinekano

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.airbnb.lottie.LottieAnimationView

/** Plays the bundled, device-specific intro once while the home data loads. */
@OptIn(UnstableApi::class)
internal class StartupSplash(activity: Activity) {
    private val overlay = FrameLayout(activity)
    private val logo = LottieAnimationView(activity)
    private val main = Handler(Looper.getMainLooper())
    private val useTvVideo = BuildConfig.FLAVOR == "tv"
    private val timeout = Runnable {
        animationFinished()
        ready()
    }
    private val reducedMotion = Settings.Global.getFloat(
        activity.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f

    private var ready = false
    private var ended = false
    private var paused = true
    private var fading = false
    private var videoPlayer: ExoPlayer? = null
    private var videoContainer: AspectRatioFrameLayout? = null
    var closed by androidx.compose.runtime.mutableStateOf(false)
        private set

    init {
        overlay.setBackgroundColor(Color.BLACK)
        overlay.isClickable = true
        overlay.isFocusable = true
        overlay.contentDescription = "CINEKANO"

        if (!useTvVideo) {
            logo.scaleType = ImageView.ScaleType.FIT_CENTER
            logo.setImageResource(R.drawable.brand_wordmark)
            overlay.addView(logo, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        }
        (activity.window.decorView as ViewGroup).addView(overlay, FrameLayout.LayoutParams(-1, -1))
        overlay.requestFocus()

        if (reducedMotion) {
            animationFinished()
        } else if (!useTvVideo) {
            setupLottie()
        }
    }

    private fun setupLottie() {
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
            // The phone intro is drawn on a tall portrait canvas; fill landscape screens instead of shrinking it.
            logo.scaleType = ImageView.ScaleType.CENTER_CROP
            if (!paused && !ended && !closed) logo.playAnimation()
        }
        logo.repeatCount = 0
        logo.setAnimation("brand/intro.json")
    }

    private fun startTvVideo(context: Context) {
        val surface = TextureView(context).apply { alpha = 0f }
        val container = AspectRatioFrameLayout(context).apply {
            setAspectRatio(16f / 9f)
            addView(surface, FrameLayout.LayoutParams(-1, -1))
        }
        overlay.addView(container, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        videoContainer = container
        try {
            val player = ExoPlayer.Builder(context).build()
            videoPlayer = player
            player.setVideoTextureView(surface)
            player.setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            player.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    surface.alpha = 1f
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) animationFinished()
                }

                override fun onPlayerError(error: PlaybackException) {
                    animationFinished()
                }
            })
            player.setMediaItem(MediaItem.fromUri("asset:///brand/tv-intro.mp4"))
            player.prepare()
            player.play()
        } catch (_: RuntimeException) {
            animationFinished()
        }
    }

    private fun releaseVideo() {
        val player = videoPlayer
        videoPlayer = null
        player?.release()
        videoContainer?.let { overlay.removeView(it) }
        videoContainer = null
    }

    private fun animationFinished() {
        if (ended || closed) return
        ended = true
        releaseVideo()
        finishIfReady()
    }

    fun ready() {
        ready = true
        finishIfReady()
    }

    private fun finishIfReady() {
        if (closed || paused || fading || !ended) return
        if (useTvVideo) {
            close()
            return
        }
        if (!ready) return
        fading = true
        if (reducedMotion) {
            close()
        } else {
            overlay.animate().alpha(0f).setDuration(350).withEndAction { close() }.start()
        }
    }

    fun pause() {
        paused = true
        main.removeCallbacks(timeout)
        logo.pauseAnimation()
        videoPlayer?.pause()
    }

    fun resume() {
        if (closed) return
        paused = false
        main.removeCallbacks(timeout)
        if (!ready || !ended) main.postDelayed(timeout, 12_000)
        if (!ended) {
            if (useTvVideo) {
                val player = videoPlayer
                if (player == null) startTvVideo(overlay.context) else player.play()
            } else if (logo.composition != null) {
                logo.resumeAnimation()
            }
        }
        finishIfReady()
    }

    fun close() {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(null)
        logo.removeAllAnimatorListeners()
        logo.cancelAnimation()
        releaseVideo()
        overlay.animate().cancel()
        (overlay.parent as? ViewGroup)?.removeView(overlay)
    }
}
