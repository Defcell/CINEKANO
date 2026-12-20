package app.cinekano

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Rational
import android.view.Gravity
import android.view.KeyEvent
import android.graphics.drawable.GradientDrawable
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import app.cinekano.core.MovieCatalog
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.PlayerView
import app.cinekano.core.CatalogSource
import app.cinekano.core.ContentIds
import app.cinekano.core.EpisodeNavigator
import app.cinekano.core.HttpTransport
import app.cinekano.core.Models.Episode
import app.cinekano.core.Models.EpisodePage
import app.cinekano.core.Models.Media
import app.cinekano.core.Models.Provider
import app.cinekano.core.ProviderLanguages
import java.util.Locale
import app.cinekano.core.StreamResolver
import app.cinekano.core.SiteClient
import java.io.IOException
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Collections
import java.util.TreeMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.function.IntConsumer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private lateinit var view: PlayerView
    private lateinit var root: FrameLayout
    private lateinit var videoFrame: FrameLayout
    private lateinit var page: ScrollView
    private lateinit var compact: LinearLayout
    private lateinit var compactStatus: TextView
    private lateinit var busy: ProgressBar

    private val work = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val failedOffers: MutableSet<String> = Collections.synchronizedSet(HashSet())

    private lateinit var source: CatalogSource
    private var sourceId: String = "anime"
    private lateinit var navigator: EpisodeNavigator
    private var previousEpisode: Episode? = null
    private var nextEpisode: Episode? = null
    private var navigationTask: Future<*>? = null
    private var navigationGeneration = 0
    private lateinit var seriesHeading: TextView
    private lateinit var episodeCaption: TextView
    private var navigationFailed = false

    private var pending: Future<*>? = null

    @Volatile
    private var generation = 0
    private lateinit var site: SiteClient
    private var store: PlaybackStore? = null
    private var previewScope = ""
    private var lastPreviewAt = 0L

    private var seriesTitle = ""
    private var episodeUrl = ""
    private var title = "CINEKANO"
    private var poster = ""
    private var series = ""
    private var preferredProvider = ""
    private var preferredTrack = "de"
    // The chosen audio may be embedded in a source listed under another language.
    private var requestedAudio = "de"
    private var requestedHeight = 0
    private var accountScope = "guest"
    private var en = false
    private var tv = false
    private var playing = true
    private var renewed = false
    private var seenAttempted = false
    private var stopped = false
    private var fullscreen = false
    // 0 = original (fit), 1 = zoom (crop to fill), 2 = stretch (fill, ignoring the aspect ratio)
    private var resizeMode by mutableIntStateOf(0)
    private var autoplay by mutableStateOf(false)
    private var compactOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    private var position = 0L
    private var duration = 0L
    private var watched = 0L
    private var sampleAt = 0L
    private var samplePosition = 0L
    private var sampleWasPlaying = false
    private var unrecordedViewing = 0L
    private val movieSegments = ArrayList<LongRange>()
    private var lastSavedAt = 0L
    private var episode: EpisodePage? = null
    private var active: Provider? = null

    private var movieLookup: Job? = null
    private var movieAudio = emptyList<Provider>()
    private var introLookup: Job? = null
    private var skipMarkers = emptyList<AnimeIntroTimes.Marker>()
    private var skipLength = 0L
    private lateinit var skipButton: android.widget.Button
    private var skipTarget: AnimeIntroTimes.Marker? = null
    private var skipKey = 0
    private val dismissed = mutableSetOf<String>()

    private var playbackOverlay: View? = null
    private var commentsPanel: View? = null
    private var verification: StreamVerificationDialog? = null

    internal val trackPicker = TrackPicker()
    internal var hasSubtitles by mutableStateOf(false)
        private set

    internal fun tr(de: String, eng: String): String = if (en) eng else de

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        Appearance.apply(this)
        val app = application as CinekanoApp
        site = app.site
        sourceId = intent.getStringExtra("source") ?: "anime"
        source = try {
            app.catalogs().source(sourceId)
        } catch (_: IllegalArgumentException) {
            finish()
            return
        }
        navigator = EpisodeNavigator(source)
        val rawPlaybackScope = if (sourceId == "anime") "guest" else "local_$sourceId"
        val playbackScope = ProfileStore.scope(app.activeProfileIdSnapshot(), rawPlaybackScope)
        accountScope = app.accountScopeSnapshot()
        store = PlaybackStore(this, playbackScope)
        previewScope = playbackScope
        tv = isTvDevice(this)
        en = intent.getStringExtra("language") == "en"

        seriesTitle = intent.getStringExtra("seriesTitle").orEmpty()
        episodeUrl = intent.getStringExtra("episode").orEmpty()
        title = intent.getStringExtra("title") ?: "CINEKANO"
        poster = intent.getStringExtra("poster").orEmpty()
        series = intent.getStringExtra("series").orEmpty()
        preferredProvider = ""
        preferredTrack = intent.getStringExtra("track") ?: "de"
        requestedAudio = saved?.getString("requestedAudio") ?: preferredTrack
        val profilePrefs = ProfileStore.preferences(this)
        requestedHeight = saved?.getInt("videoHeight")
            ?: profilePrefs.getInt("videoHeight", 0)
        val previousZoom = saved?.takeIf { it.containsKey("zoomToFill") }?.getBoolean("zoomToFill")
            ?: profilePrefs.getBoolean("playerZoomToFill", false)
        val preferredResize = profilePrefs.getInt("playerResizeMode", if (previousZoom) 1 else 0)
        resizeMode = (saved?.getInt("resizeMode", preferredResize) ?: preferredResize)
            .takeIf { it in 0..2 } ?: 0
        autoplay = tv && profilePrefs.getBoolean("playerAutoplay", false)

        if (saved != null) {
            episodeUrl = saved.getString("episodeUrl", episodeUrl)
            title = saved.getString("episodeTitle", title)
        }
        if (source.url(episodeUrl).isBlank()) {
            finish()
            return
        }
        compactOrientation = saved?.getInt("compactOrientation", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
            ?: requestedOrientation
        fullscreen = tv || (saved?.getBoolean("fullscreen") == true)
        if (saved != null) {
            position = saved.getLong("position")
            playing = saved.getBoolean("playing", true)
            watched = saved.getLong("watched")
            preferredProvider = saved.getString("provider", preferredProvider)
            preferredTrack = saved.getString("track", preferredTrack)
            seenAttempted = saved.getBoolean("seen")
        } else {
            val old = store?.resumeEntry(episodeUrl, preferredTrack)
            if (old != null && (old.duration <= 0 || old.position < old.duration - 20000)) {
                position = old.position
            }
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)

        page = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
        }
        compact = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(32f))
        }
        page.addView(compact)
        root.addView(page, FrameLayout.LayoutParams(-1, -1))

        videoFrame = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        compact.addView(videoFrame)

        seriesHeading = text(currentMainTitle(), 20f).apply {
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(16f), dp(20f), dp(16f), 0)
            contentDescription = tr("Zur Serienübersicht", "Open title details")
            isFocusable = true
            setOnClickListener { openTitle() }
        }
        compact.addView(seriesHeading)

        view = PlayerView(this).apply {
            setBackgroundColor(Color.BLACK)
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setKeepContentOnPlayerReset(true)
            findViewById<View>(androidx.media3.ui.R.id.exo_settings)?.visibility = View.GONE
            (findViewById<View>(androidx.media3.ui.R.id.exo_progress) as? DefaultTimeBar)?.let {
                it.setPlayedColor(MainActivity.ACCENT)
                it.setScrubberColor(MainActivity.PURPLE)
            }
            controllerShowTimeoutMs = 3000
            useController = false
        }
        videoFrame.addView(view, FrameLayout.LayoutParams(-1, -1))

        episodeCaption = text(title, 15f).apply {
            visibility =
                if (sourceId == "movies" || title.isBlank() || title == seriesHeading.text.toString()) {
                    View.GONE
                } else {
                    View.VISIBLE
                }
            setPadding(dp(16f), dp(6f), dp(16f), dp(10f))
        }
        compact.addView(episodeCaption)

        compactStatus = text(tr("Video wird vorbereitet …", "Preparing video …"), 13f).apply {
            setPadding(dp(16f), dp(8f), dp(16f), 0)
            setTextColor(MainActivity.MUTED)
        }
        compact.addView(compactStatus)

        busy = ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(
                if (tv) MainActivity.ACCENT else PhoneBrand.read(this@PlayerActivity).accent
            )
        }
        videoFrame.addView(busy, FrameLayout.LayoutParams(dp(38f), dp(38f), Gravity.CENTER))

        playbackOverlay = JellyPlayerOverlay.create(this, en)
        videoFrame.addView(playbackOverlay, 1, FrameLayout.LayoutParams(-1, -1))

        saved?.getStringArrayList("skipDismissed")?.let { dismissed.addAll(it) }
        skipButton = android.widget.Button(this).apply {
            isAllCaps = false
            visibility = View.GONE
            // On touch, a focusable-in-touch-mode button consumes the first tap for focus.
            isFocusableInTouchMode = tv
            isFocusable = tv
            isSingleLine = true
            includeFontPadding = false
            stateListAnimator = null
            backgroundTintList = null
            elevation = 0f
            minWidth = 0
            minHeight = 0
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            val accent = PhoneBrand.read(this@PlayerActivity).accent
            fun highlight(focused: Boolean) {
                val light = focused && androidx.core.graphics.ColorUtils.calculateLuminance(accent) > 0.4
                setTextColor(if (light) Color.BLACK else Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(6f).toFloat()
                    setColor(if (focused) accent else 0xe61a1d23.toInt())
                }
            }
            highlight(false)
            if (tv) setOnFocusChangeListener { _, focused -> highlight(focused) }
            setOnClickListener {
                val marker = skipTarget ?: return@setOnClickListener
                val engine = player ?: return@setOnClickListener
                if (engine.currentPosition in marker.startMs until marker.deadline) {
                    dismissed.add(marker.type)
                    displaySkip(null)
                    engine.seekTo(marker.endMs)
                }
            }
        }
        videoFrame.addView(skipButton, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM))

        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val fill = fullscreen || isInPictureInPictureMode
                v.setPadding(
                    if (fill) 0 else bars.left,
                    if (fill) 0 else bars.top,
                    if (fill) 0 else bars.right,
                    if (fill) 0 else bars.bottom,
                )
            } else {
                v.fitsSystemWindows = !fullscreen
            }
            layoutVideo(fullscreen || isInPictureInPictureMode)
            insets
        }
        root.addOnLayoutChangeListener { _, l, t, rr, bb, ol, ot, orr, obb ->
            if (rr - l != orr - ol || bb - t != obb - ot) {
                layoutVideo(fullscreen || isInPictureInPictureMode)
            }
        }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goBack()
                }
            },
        )
        layoutVideo(fullscreen)
        applyWindowMode()
        if (fullscreen && !tv) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        view.requestFocus()
    }

    private fun setStatus(value: String) {
        compactStatus.text = value
    }

    internal fun goBack() {
        if (fullscreen && !tv && !isInPictureInPictureMode) setFullscreen(false) else finish()
    }

    private fun setFullscreen(value: Boolean) {
        if (fullscreen == value) return
        fullscreen = value
        layoutVideo(value)
        applyWindowMode()
        if (!tv) {
            requestedOrientation = if (value) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else compactOrientation
        }
        view.showController()
        updatePip()
    }

    private fun layoutVideo(fill: Boolean) {
        if (!::videoFrame.isInitialized) return
        val target: ViewGroup = if (fill) root else compact
        if (videoFrame.parent !== target) {
            (videoFrame.parent as? ViewGroup)?.removeView(videoFrame)
            if (fill) root.addView(videoFrame) else compact.addView(videoFrame, 0)
        }
        page.visibility = if (fill) View.GONE else View.VISIBLE
        if (fill) {
            videoFrame.layoutParams = FrameLayout.LayoutParams(-1, -1)
        } else {
            val rootWidth = if (root.width > 0) root.width else resources.displayMetrics.widthPixels
            val available = max(1, rootWidth - root.paddingLeft - root.paddingRight - compact.paddingLeft - compact.paddingRight)
            val height = if (root.height > 0) root.height else resources.displayMetrics.heightPixels
            val width = min(available, (max(dp(160f).toFloat(), height * (if (tv) 0.65f else 0.55f)) * 16f / 9f).toInt())
            videoFrame.layoutParams = LinearLayout.LayoutParams(width, (width * 9f / 16f).roundToInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        if (::skipButton.isInitialized) {
            val small = !tv && !fill
            val inset = dp(if (small) 10f else 16f)
            skipButton.setPadding(inset, 0, inset, 0)
            skipButton.textSize = if (tv) 16f else if (small) 12f else 14f
            val params = skipButton.layoutParams as FrameLayout.LayoutParams
            params.height = dp(if (tv) 48f else if (small) 34f else 44f)
            params.marginEnd = dp(if (tv) 48f else if (small) 12f else 24f)
            params.bottomMargin = dp(if (tv) 98f else if (small) 26f else 72f)
            skipButton.layoutParams = params
        }
        view.resizeMode =
            if (!fullscreen || isInPictureInPictureMode) AspectRatioFrameLayout.RESIZE_MODE_FIT
            else when (resizeMode) {
                1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
    }

    internal fun engine(): ExoPlayer? = player

    internal fun skipFocused() = ::skipButton.isInitialized && skipButton.hasFocus()

    private fun updateSkip(positionMs: Long) {
        for (marker in skipMarkers) if (positionMs >= marker.deadline) dismissed.add(marker.type)
        displaySkip(skipMarkers.firstOrNull {
            it.type !in dismissed && positionMs in it.startMs until it.deadline &&
                !isInPictureInPictureMode && verification == null && !trackPicker.isOpen
        })
    }

    private fun displaySkip(marker: AnimeIntroTimes.Marker?) {
        if (marker == skipTarget) return
        skipTarget = marker
        if (marker == null) {
            val restore = tv && skipButton.hasFocus()
            skipButton.visibility = View.GONE
            if (restore) playbackOverlay?.requestFocus()
            return
        }
        skipButton.text = if (marker.type == "op") tr("Intro überspringen", "Skip intro")
            else tr("Outro überspringen", "Skip outro")
        skipButton.visibility = View.VISIBLE
        if (tv) skipButton.post { if (skipTarget == marker) skipButton.requestFocus() }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER ||
            key == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            // Keep the entire press, including repeats and key-up after the button disappears.
            if (skipKey == key && (event.action == KeyEvent.ACTION_UP || event.repeatCount > 0)) {
                if (event.action == KeyEvent.ACTION_UP) skipKey = 0
                return true
            }
            if (::skipButton.isInitialized && skipButton.hasFocus() && skipTarget != null) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    skipKey = key
                    skipButton.performClick()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun clearSkip() {
        introLookup?.cancel()
        skipLength = 0
        skipMarkers = emptyList()
        displaySkip(null)
    }

    private fun loadIntroTimes(length: Long) {
        val engine = player ?: return
        val page = episode ?: return
        if (busy.visibility == View.VISIBLE || (sourceId != "anime" && sourceId != "series") || engine.playbackState != Player.STATE_READY ||
            length <= 0 || length == skipLength || page.seasonNumber < 0 || page.episodeNumber < 1) return
        clearSkip()
        skipLength = length
        val slug = ContentIds.rootUrl(episodeUrl).trimEnd('/').substringAfterLast('/')
        val names = intent.getStringArrayListExtra("introTitles").orEmpty() +
            listOf(seriesTitle, slug.replace('-', ' '))
        introLookup = lifecycleScope.launch {
            val markers = if (sourceId == "series") {
                SeriesIntroTimes.find(getSharedPreferences("imdb-ids", MODE_PRIVATE),
                    slug, names, page.seasonNumber, page.episodeNumber, length)
            } else {
                AnimeIntroTimes.find(getSharedPreferences("mal-ids", MODE_PRIVATE),
                    slug, names, page.seasonNumber, page.episodeNumber, length)
            }
            if (player !== engine || stopped) return@launch
            skipMarkers = markers
            while (!stopped && player === engine && markers.any { it.type !in dismissed }) {
                updateSkip(engine.currentPosition)
                delay(100)
            }
        }
    }

    internal fun hasPrevious(): Boolean = previousEpisode != null

    internal fun hasNext(): Boolean = nextEpisode != null

    internal fun retryNavigation(): Boolean = navigationFailed

    internal fun expanded(): Boolean = fullscreen

    internal fun resizeModeIndex(): Int = resizeMode

    internal fun resizeModeLabel(mode: Int = resizeMode): String = when (mode) {
        1 -> "Zoom"
        2 -> tr("Strecken", "Stretch")
        else -> "Original"
    }

    internal fun autoplayEnabled(): Boolean = autoplay

    internal fun toggleAutoplay() {
        autoplay = !autoplay
        ProfileStore.preferences(this).edit().putBoolean("playerAutoplay", autoplay).apply()
    }

    internal fun currentMainTitle(): String {
        var custom = CustomTitles.get(this, series.ifBlank { episodeUrl })
        if (custom.isBlank()) custom = seriesTitle
        return custom.ifBlank { title }
    }

    internal fun currentEpisodeSubtitle(): String {
        if (sourceId == "movies" || title.isBlank()) return ""
        val mainTitle = currentMainTitle()
        return if (title == mainTitle) "" else title
    }

    internal fun currentTitle(): String {
        val mainTitle = currentMainTitle()
        val episodeTitle = currentEpisodeSubtitle()
        return if (episodeTitle.isBlank()) mainTitle else "$mainTitle · $episodeTitle"
    }

    internal fun previous() {
        changeEpisode(previousEpisode)
    }

    internal fun next() {
        if (navigationFailed) loadNavigation() else changeEpisode(nextEpisode)
    }

    internal fun expand() {
        setFullscreen(!fullscreen)
    }

    internal fun toggleResize() {
        resizeMode = (resizeMode + 1) % 3
        ProfileStore.preferences(this).edit().putInt("playerResizeMode", resizeMode).apply()
        layoutVideo(fullscreen)
    }

    private fun text(value: String, sp: Float) = TextView(this).apply {
        text = value
        setTextColor(if (tv) Color.WHITE else PhoneBrand.read(this@PlayerActivity).text)
        textSize = sp
        typeface = Typeface.DEFAULT
    }

    override fun onStart() {
        super.onStart()
        stopped = false
        if (::view.isInitialized && !isFinishing && player == null) {
            loadOffers(false)
            loadNavigation()
        }
    }

    private fun loadOffers(refresh: Boolean) {
        val request = ++generation
        pending?.cancel(true)
        busy.visibility = View.VISIBLE
        setStatus(tr("Video wird geladen …", "Loading video …"))
        pending = work.submit {
            try {
                val page = source.episode(episodeUrl)
                if (Thread.currentThread().isInterrupted || request != generation) return@submit
                val selected =
                    page.providers.firstOrNull {
                        it.trackKey == preferredTrack && "${it.url}#${it.trackKey}" !in failedOffers
                    } ?: page.providers.firstOrNull { "${it.url}#${it.trackKey}" !in failedOffers }
                        ?: throw IOException(
                            tr("Dieses Video ist gerade nicht verfügbar.", "This video is currently unavailable.")
                        )
                // A refreshed missing track must not silently change the audio/subtitle language.
                if (refresh && selected.trackKey != preferredTrack) {
                    throw IOException(
                        tr(
                            "Die gewählte Sprache ist gerade nicht verfügbar.",
                            "Your selected language is currently unavailable.",
                        )
                    )
                }
                main.post {
                    if (valid(request)) {
                        episode = page
                        val movies = source as? MovieCatalog
                        if (movies != null) {
                            movieLookup?.cancel()
                            movieAudio = emptyList()
                            movieLookup = lifecycleScope.launch {
                                val offers = runInterruptible(Dispatchers.IO) {
                                    movies.additionalAudio(page.title, page.movieInfo)
                                }
                                if (episode === page) {
                                    val existing = page.providers.mapTo(mutableSetOf()) { it.trackKey }
                                    movieAudio = offers.filter { existing.add(it.trackKey) }
                                }
                            }
                        }
                        commentsPanel?.let { compact.removeView(it) }
                        commentsPanel = null
                        if (sourceId == "anime") {
                            commentsPanel = JellyPlayerOverlay.comments(
                                this,
                                page.seriesId,
                                page.episodeId,
                                en,
                            ) {
                                startActivity(Intent(this, MainActivity::class.java).putExtra("showAccount", true))
                            }
                            compact.addView(commentsPanel)
                        }
                        resolve(selected, userChoice = false)
                    }
                }
            } catch (e: Exception) {
                main.post {
                    if (valid(request)) failure(sourceMessage(e))
                }
            }
        }
    }

    private fun resolve(offer: Provider, userChoice: Boolean, verified: Boolean = false) {
        verification?.close()
        verification = null
        clearSkip()
        main.removeCallbacks(tick)
        if (userChoice) renewed = false
        player?.let { currentPlayer ->
            position = currentPlayer.currentPosition
            playing = currentPlayer.playWhenReady
            if (currentPlayer.duration > 0) duration = currentPlayer.duration
            save()
            currentPlayer.pause()
        }
        if (verified) playing = true
        val request = ++generation
        pending?.cancel(true)
        busy.visibility = View.VISIBLE
        setStatus(tr("Video wird vorbereitet …", "Preparing video …"))
        pending = work.submit {
            try {
                val media: Media =
                    if (verified) {
                        StreamResolver(
                            HttpTransport(),
                            CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER),
                            emptySet(),
                            URI.create(episodeUrl).resolve("/").toString(),
                        ).resolve(offer)
                    } else {
                        source.resolve(offer)
                    }
                main.post {
                    if (valid(request)) {
                        active = offer
                        preferredProvider = offer.name
                        preferredTrack = offer.trackKey
                        attach(media)
                    }
                }
            } catch (e: Exception) {
                main.post {
                    if (valid(request)) {
                        if (e is StreamResolver.VerificationRequiredException) verifyOffer(offer, request)
                        else tryNext(offer, e)
                    }
                }
            }
        }
    }

    private fun verifyOffer(offer: Provider, request: Int) {
        busy.visibility = View.GONE
        setStatus(tr("Bestätigung erforderlich", "Verification required"))
        if (verification != null) return
        try {
            verification = StreamVerificationDialog(
                this,
                episodeUrl,
                offer,
                { u -> source.url(u).isNotBlank() },
                en,
                success = { result ->
                    verification = null
                    if (!valid(request)) return@StreamVerificationDialog
                    source.acceptBrowserSession(result.sourceOrigin, result.cookies)
                    failedOffers.add("${offer.url}#${offer.trackKey}")
                    resolve(
                        Provider(offer.name, offer.language, result.providerUrl, offer.trackKey, offer.linkId),
                        userChoice = false,
                        verified = true,
                    )
                },
                cancel = {
                    verification = null
                    if (valid(request)) setStatus(tr("Bestätigung abgebrochen", "Verification cancelled"))
                },
                error = {
                    verification = null
                    if (valid(request)) {
                        failure(
                            tr(
                                "Die Bestätigung konnte nicht geladen werden. Versuche es erneut.",
                                "Verification could not load. Please try again.",
                            )
                        )
                    }
                },
            )
        } catch (_: RuntimeException) {
            verification = null
            failure(
                tr(
                    "Die Bestätigung konnte nicht geöffnet werden. Prüfe, ob Android System WebView verfügbar und aktuell ist.",
                    "Verification could not open. Check that Android System WebView is available and up to date.",
                )
            )
        }
    }

    private fun tryNext(failed: Provider, error: Throwable) {
        if (generateSequence(error) { it.cause }.any {
                when (it) {
                    is HttpDataSource.InvalidResponseCodeException -> it.responseCode in setOf(401, 403, 429)
                    is StreamResolver.ProviderResponseException -> it.status !in 500..599 && it.status != 408
                    is StreamResolver.VerificationRequiredException -> true
                    else -> false
                }
            }) {
            failure(sourceMessage(error))
            return
        }
        failedOffers.add("${failed.url}#${failed.trackKey}")
        renewed = false
        val next = episode?.providers?.firstOrNull {
            it.trackKey == failed.trackKey && "${it.url}#${it.trackKey}" !in failedOffers
        }
        if (next != null) {
            resolve(next, userChoice = false)
        } else {
            failure(sourceMessage(error))
        }
    }

    private fun valid(request: Int): Boolean =
        !isFinishing && !isDestroyed && !stopped && request == generation

    private fun attach(media: Media) {
        player?.let {
            hasSubtitles = false
            view.player = null
            it.release()
        }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(HttpTransport.USER_AGENT)
            .setAllowCrossProtocolRedirects(false)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000)
        if (media.referer.isNotBlank()) {
            http.setDefaultRequestProperties(mapOf("Referer" to media.referer))
        }
        val exo = ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableDecoderFallback(true))
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .build()
        exo.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        exo.setHandleAudioBecomingNoisy(true)
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(requestedAudio.substringBefore("+"))
            .build()
        sampleAt = 0L
        sampleWasPlaying = false
        player = exo
        view.player = exo
        active?.let { setStatus(Languages.label(it.trackKey, it.language, en)) }
        exo.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                if (player !== exo) return
                hasSubtitles = tracks.groups.any { group ->
                    group.type == C.TRACK_TYPE_TEXT && (0 until group.length).any { group.isTrackSupported(it) }
                }
                if (requestedHeight <= 0) return
                val options = qualityOptions(tracks)
                val target = options[requestedHeight] ?: return
                if (!exo.trackSelectionParameters.overrides.containsValue(target)) {
                    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                        .setOverrideForType(target).build()
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                busy.visibility = if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                if (state == Player.STATE_READY) {
                    duration = if (exo.duration > 0) exo.duration else 0
                    if (player === exo) loadIntroTimes(duration)
                }
                if (state == Player.STATE_ENDED && player === exo) {
                    save()
                    advanceAfterPlayback(exo)
                }
                updatePip()
            }

            override fun onIsPlayingChanged(value: Boolean) {
                if (player === exo) sampleViewing(exo, playingNow = value)
                updatePip()
                if (value) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (player !== exo) return
                sampleViewing(exo, oldPosition.positionMs)
                samplePosition = newPosition.positionMs
                updateSkip(newPosition.positionMs)
            }

            override fun onPlayerError(error: PlaybackException) {
                var code = 0
                var cause: Throwable? = error
                while (cause != null) {
                    if (cause is HttpDataSource.InvalidResponseCodeException) code = cause.responseCode
                    cause = cause.cause
                }
                if (player !== exo) return
                clearSkip()
                if ((code == 410 || code == 403) && !renewed && active !in movieAudio) {
                    renewed = true
                    save()
                    loadOffers(true)
                    return
                }
                val current = active
                if (current != null) tryNext(current, error) else failure(sourceMessage(error))
            }
        })
        val item = MediaItem.Builder()
            .setUri(media.url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
        if (media.mimeType.isNotBlank()) item.setMimeType(media.mimeType)
        exo.setMediaItem(item.build(), max(0L, position))
        exo.prepare()
        exo.playWhenReady = playing
        view.showController()
        main.removeCallbacks(tick)
        main.postDelayed(tick, 1000)
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            val currentPlayer = player
            if (currentPlayer == null || stopped) return
            val now = SystemClock.elapsedRealtime()
            sampleViewing(currentPlayer)
            position = currentPlayer.currentPosition
            if (currentPlayer.duration > 0) duration = currentPlayer.duration
            loadIntroTimes(currentPlayer.duration)
            val ep = episode
            if (
                sourceId == "anime" &&
                !seenAttempted &&
                watched >= 120000 &&
                site.signedIn() &&
                accountScope == site.accountScope() &&
                ep != null &&
                ep.episodeId > 0
            ) {
                seenAttempted = true
                work.execute {
                    try {
                        site.markSeen(ep, accountScope)
                    } catch (_: Exception) {
                        main.post {
                            if (!isFinishing && ::compactStatus.isInitialized) {
                                setStatus(tr("Gesehen-Status nicht synchronisiert", "Watched status was not synced"))
                            }
                        }
                    }
                }
            }
            if (now - lastSavedAt >= 10000) {
                save()
                lastSavedAt = now
            }
            main.postDelayed(this, 1000)
        }
    }

    internal fun chooseSubtitles() {
        val engine = player ?: return
        val labels = arrayListOf(tr("Aus", "Off"))
        val choices = mutableListOf<TrackSelectionOverride>()
        var selected = 0
        for (group in engine.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_TEXT) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val language = format.language?.takeUnless { it == "und" }
                    ?.let { Locale.forLanguageTag(it).getDisplayName(if (en) Locale.ENGLISH else Locale.GERMAN) }
                val name = listOfNotNull(language, format.label).filter { it.isNotBlank() }
                    .distinct().joinToString(" · ").ifBlank { tr("Untertitel", "Subtitles") }
                labels.add(if (name in labels) "$name · ${labels.size}" else name)
                choices.add(TrackSelectionOverride(group.mediaTrackGroup, listOf(i)))
                if (group.isTrackSelected(i)) selected = choices.size
            }
        }
        if (choices.isEmpty()) return
        trackPicker.show(TrackPicker.Kind.SUBTITLES, labels, selected, IntConsumer { index ->
            if (engine !== player) return@IntConsumer
            val params = engine.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, index == 0)
            if (index > 0) params.setOverrideForType(choices[index - 1])
            engine.trackSelectionParameters = params.build()
        })
    }

    internal fun chooseSource() {
        val currentEp = episode
        if (currentEp == null || currentEp.providers.isEmpty()) {
            failedOffers.clear()
            loadOffers(true)
            return
        }
        val languages = linkedMapOf<String, String>()
        val providers = currentEp.providers + movieAudio
        for (p in providers) {
            languages.putIfAbsent(p.trackKey, Languages.label(p.trackKey, p.language, en))
        }
        val audio = linkedMapOf<String, TrackSelectionOverride>()
        val engine = player
        var selected = preferredTrack
        if (engine != null && engine.playerError == null) {
            val groups = engine.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
            val count = groups.sumOf { group -> (0 until group.length).count { group.isTrackSupported(it) } }
            for (group in groups) {
                for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val format = group.getTrackFormat(i)
                    val language = ProviderLanguages.key(format.language.orEmpty())
                        ?: ProviderLanguages.key(format.label.orEmpty())
                    // Keep the provider's hard-sub edition distinct from an unsubtitled original.
                    val code = when {
                        count == 1 && (language == null || preferredTrack.startsWith("$language+")) -> preferredTrack
                        language != null -> language
                        else -> "embedded-${audio.size}"
                    }
                    val picked = group.isTrackSelected(i)
                    if (code in audio && !picked) continue
                    val label = when {
                        code.startsWith("embedded-") -> format.label?.takeIf { it.isNotBlank() }
                            ?: tr("Tonspur", "Audio track") + " ${audio.size + 1}"
                        else -> Languages.label(code, code, en)
                    }
                    val channels = when (format.channelCount) {
                        1 -> "Mono"
                        2 -> "Stereo"
                        6 -> "5.1"
                        8 -> "7.1"
                        else -> null
                    }
                    audio[code] = TrackSelectionOverride(group.mediaTrackGroup, listOf(i))
                    languages[code] = if (channels == null) label else "$label · $channels"
                    if (picked) selected = code
                }
            }
        }
        val keys = ArrayList(languages.keys)
        val labels = ArrayList(languages.values)
        trackPicker.show(TrackPicker.Kind.AUDIO, labels, keys.indexOf(selected), IntConsumer { which ->
            if (episode !== currentEp || engine !== player) return@IntConsumer
            val override = audio[keys[which]]
            if (override != null && engine != null && engine === player && engine.playerError == null) {
                engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon()
                    .setOverrideForType(override).build()
                if (!keys[which].startsWith("embedded-")) requestedAudio = keys[which]
                setStatus(labels[which])
                return@IntConsumer
            }
            if (providers.none { it.trackKey == keys[which] }) return@IntConsumer
            preferredTrack = keys[which]
            requestedAudio = preferredTrack
            failedOffers.clear()
            val next = providers.first { it.trackKey == preferredTrack }
            resolve(next, userChoice = true)
        })
    }

    internal fun chooseQuality() {
        val currentPlayer = player ?: return
        val labels = ArrayList<String>()
        val choices = ArrayList<TrackSelectionOverride?>()
        labels.add(tr("Automatisch", "Auto"))
        choices.add(null)
        for ((height, override) in qualityOptions(currentPlayer.currentTracks)) {
            labels.add("${height}p")
            choices.add(override)
        }
        var selected = 0
        for (i in 1 until choices.size) {
            if (currentPlayer.trackSelectionParameters.overrides.containsValue(choices[i])) selected = i
        }
        trackPicker.show(TrackPicker.Kind.VIDEO, labels, selected, IntConsumer { which ->
            val p = player
            if (p == null || p !== currentPlayer) return@IntConsumer
            val builder: TrackSelectionParameters.Builder =
                p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            requestedHeight = labels[which].removeSuffix("p").toIntOrNull() ?: 0
            choices[which]?.let { builder.setOverrideForType(it) }
            p.trackSelectionParameters = builder.build()
        })
    }

    private fun sourceMessage(error: Throwable): String {
        val causes = generateSequence(error) { it.cause }.toList()
        val status = causes.firstNotNullOfOrNull {
            when (it) {
                is HttpDataSource.InvalidResponseCodeException -> it.responseCode
                is StreamResolver.ProviderResponseException -> it.status
                else -> null
            }
        }
        return when {
            causes.any { it is UnknownHostException || it is SocketTimeoutException } -> tr(
                "Der Videodienst ist über diese Verbindung nicht erreichbar. Prüfe deine Internet- oder VPN-Verbindung.",
                "The video service is unreachable on this connection. Check your internet or VPN connection.",
            )
            status == 403 || status == 401 -> tr(
                "Der Videodienst hat diese Wiedergabeanfrage abgelehnt (HTTP $status).",
                "The video service declined this playback request (HTTP $status).",
            )
            status == 429 -> tr(
                "Der Videodienst erhält gerade zu viele Anfragen. Versuche es später erneut.",
                "The video service is receiving too many requests. Please try again later.",
            )
            else -> tr(
                "Das Video konnte nicht gestartet werden. Bitte versuche es erneut.",
                "The video could not start. Please try again.",
            )
        }
    }

    private fun failure(message: String?) {
        busy.visibility = View.GONE
        setStatus(tr("Video nicht verfügbar", "Video unavailable"))
        if (isInPictureInPictureMode) return
        val dialog = Dialogs.builder(this)
            .setTitle(tr("Kurzer Zwischenstopp", "A quick pause"))
            .setMessage(message ?: tr("Das Video konnte nicht geladen werden.", "The video could not load."))
        val tracks = (episode?.providers.orEmpty() + movieAudio).map { it.trackKey }.distinct()
        if (sourceId != "movies" || tracks.size > 1) {
            dialog.setPositiveButton(tr("Sprache wählen", "Choose language")) { _, _ -> chooseSource() }
        }
        dialog.setNeutralButton(tr("Erneut versuchen", "Try again")) { _, _ ->
                failedOffers.clear()
                val supplementary = movieAudio.firstOrNull { it.trackKey == preferredTrack }
                if (supplementary != null) resolve(supplementary, userChoice = true) else loadOffers(true)
            }
            .setNegativeButton(tr("Zurück", "Back")) { _, _ -> finish() }
            .show()
    }

    internal fun pipAvailable(): Boolean =
        Build.VERSION.SDK_INT >= 26 && !tv && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun updatePip() {
        if (Build.VERSION.SDK_INT < 26 || !pipAvailable()) return
        try {
            val b = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
            if (Build.VERSION.SDK_INT >= 31) {
                b.setAutoEnterEnabled(player?.isPlaying == true).setSeamlessResizeEnabled(true)
            }
            val rect = Rect()
            view.getGlobalVisibleRect(rect)
            if (!rect.isEmpty) b.setSourceRectHint(rect)
            setPictureInPictureParams(b.build())
        } catch (_: IllegalArgumentException) {
        }
    }

    internal fun enterPip() {
        if (Build.VERSION.SDK_INT >= 26 && pipAvailable() && player != null) {
            updatePip()
            try {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                )
            } catch (_: IllegalStateException) {
                Toast.makeText(
                    this,
                    tr("Bild-in-Bild ist auf diesem Gerät nicht erlaubt.", "Picture in picture is not allowed on this device."),
                    Toast.LENGTH_SHORT,
                ).show()
            } catch (_: IllegalArgumentException) {
                Toast.makeText(
                    this,
                    tr("Bild-in-Bild ist auf diesem Gerät nicht erlaubt.", "Picture in picture is not allowed on this device."),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    override fun onPictureInPictureModeChanged(pip: Boolean, configuration: Configuration) {
        super.onPictureInPictureModeChanged(pip, configuration)
        view.useController = false
        playbackOverlay?.visibility = if (pip) View.GONE else View.VISIBLE
        layoutVideo(pip || fullscreen)
        applyWindowMode()
    }

    private fun applyWindowMode() {
        val fill = fullscreen || isInPictureInPictureMode
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.decorView.windowInsetsController?.let { c ->
                if (fill) c.hide(WindowInsets.Type.systemBars()) else c.show(WindowInsets.Type.systemBars())
                c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (fill) 5894 else 0
        }
        if (Build.VERSION.SDK_INT >= 28) {
            val attributes = window.attributes
            attributes.layoutInDisplayCutoutMode =
                if (fill) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            window.attributes = attributes
        }
        if (::root.isInitialized) root.requestApplyInsets()
    }

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused && ::root.isInitialized) applyWindowMode()
    }

    override fun onConfigurationChanged(configuration: Configuration) {
        super.onConfigurationChanged(configuration)
        layoutVideo(fullscreen || isInPictureInPictureMode)
        applyWindowMode()
        updatePip()
    }

    override fun onKeyDown(key: Int, event: KeyEvent): Boolean {
        if (key == KeyEvent.KEYCODE_MEDIA_NEXT) {
            changeEpisode(nextEpisode)
            return true
        }
        if (key == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
            changeEpisode(previousEpisode)
            return true
        }
        if (key == KeyEvent.KEYCODE_MENU) {
            chooseSource()
            return true
        }
        return super.onKeyDown(key, event)
    }

    private fun sampleViewing(
        engine: Player,
        positionMs: Long = engine.currentPosition,
        playingNow: Boolean = engine.isPlaying,
    ) {
        val now = SystemClock.elapsedRealtime()
        val elapsed = (now - sampleAt).coerceAtLeast(0)
        val advanced = positionMs - samplePosition
        if (sampleWasPlaying && samplePosition >= 0 && advanced > 0 && elapsed > 0) {
            val maxAdvance = elapsed * engine.playbackParameters.speed + 1_000
            if (advanced <= maxAdvance) {
                val viewed = min(elapsed, (advanced / engine.playbackParameters.speed).toLong())
                watched += viewed
                unrecordedViewing += viewed
                if (sourceId == "movies") movieSegments.add(samplePosition..positionMs)
            }
        }
        sampleAt = now
        samplePosition = positionMs
        sampleWasPlaying = playingNow
    }

    private fun save() {
        player?.let {
            sampleViewing(it)
            position = it.currentPosition
            if (it.duration > 0) duration = it.duration
            val ended = it.playbackState == Player.STATE_ENDED
            if (unrecordedViewing > 0 || ended) {
                store?.recordViewing(
                    episodeUrl, unrecordedViewing, sourceId == "movies", movieSegments, duration, ended,
                )
                unrecordedViewing = 0
                movieSegments.clear()
            }
        }
        val preview = player
        val now = android.os.SystemClock.elapsedRealtime()
        if (preview != null && preview.playbackState == androidx.media3.common.Player.STATE_READY &&
            preview.videoSize.width > 0 && position > 750 && ::view.isInitialized &&
            (stopped || now - lastPreviewAt >= 4000)
        ) {
            lastPreviewAt = now
            PlaybackPreviewFrames.capture(applicationContext, previewScope, episodeUrl, view.videoSurfaceView)
        }
        val activeOffer = active
        if (activeOffer != null) {
            store?.save(
                PlaybackStore.Entry(
                    episodeUrl,
                    title,
                    poster,
                    series,
                    activeOffer.trackKey,
                    activeOffer.name,
                    position,
                    duration,
                    System.currentTimeMillis(),
                    seriesTitle,
                )
            )
        }
    }

    override fun onStop() {
        stopped = true
        movieLookup?.cancel()
        verification?.close()
        verification = null
        generation++
        navigationGeneration++
        navigationTask?.cancel(true)
        pending?.cancel(true)
        clearSkip()
        main.removeCallbacks(tick)
        player?.let {
            playing = it.playWhenReady
            save()
            hasSubtitles = false
            view.player = null
            it.release()
            player = null
        }
        super.onStop()
    }

    override fun onSaveInstanceState(state: Bundle) {
        save()
        state.putString("episodeUrl", episodeUrl)
        state.putString("episodeTitle", title)
        state.putLong("position", position)
        state.putBoolean("playing", player?.playWhenReady ?: playing)
        state.putLong("watched", watched)
        state.putString("provider", preferredProvider)
        state.putString("track", preferredTrack)
        state.putString("requestedAudio", requestedAudio)
        state.putInt("videoHeight", requestedHeight)
        state.putBoolean("seen", seenAttempted)
        state.putBoolean("fullscreen", fullscreen)
        state.putInt("resizeMode", resizeMode)
        state.putInt("compactOrientation", compactOrientation)
        state.putStringArrayList("skipDismissed", ArrayList(dismissed))
        super.onSaveInstanceState(state)
    }

    override fun onDestroy() {
        generation++
        work.shutdownNow()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    internal fun openTitle() {
        save()
        setResult(
            RESULT_OK,
            Intent()
                .putExtra("openSeries", series.ifBlank { ContentIds.rootUrl(episodeUrl) })
                .putExtra("source", sourceId),
        )
        finish()
    }

    private fun loadNavigation() {
        val request = ++navigationGeneration
        val current = episodeUrl
        navigationFailed = false
        previousEpisode = null
        nextEpisode = null
        navigationTask?.cancel(true)
        navigationTask = work.submit {
            try {
                val n = navigator.around(current)
                main.post {
                    if (!stopped && !isDestroyed && request == navigationGeneration) {
                        previousEpisode = n.previous
                        nextEpisode = n.next
                        player?.let(::advanceAfterPlayback)
                    }
                }
            } catch (_: Exception) {
                main.post {
                    if (!stopped && request == navigationGeneration) navigationFailed = true
                }
            }
        }
    }

    private fun advanceAfterPlayback(engine: ExoPlayer) {
        if (!autoplay || engine.playbackState != Player.STATE_ENDED) return
        val target = nextEpisode ?: return
        // Episode changes release the player and must run outside its callbacks.
        main.post {
            if (autoplay && !stopped && !isFinishing && !isDestroyed &&
                player === engine && engine.playbackState == Player.STATE_ENDED && nextEpisode == target
            ) changeEpisode(target)
        }
    }

    private fun changeEpisode(target: Episode?) {
        if (target == null || !target.available || source.url(target.url).isBlank()) return
        save()
        generation++
        pending?.cancel(true)
        main.removeCallbacks(tick)
        player?.let {
            hasSubtitles = false
            view.player = null
            it.release()
            player = null
        }
        clearSkip()
        dismissed.clear()
        episodeUrl = target.url
        title = target.title
        position = 0
        duration = 0
        watched = 0
        seenAttempted = false
        renewed = false
        playing = true
        active = null
        episode = null
        preferredTrack = requestedAudio
        failedOffers.clear()
        val old = store?.resumeEntry(episodeUrl, preferredTrack)
        if (old != null && (old.duration <= 0 || old.position < old.duration - 20000)) {
            position = old.position
        }
        store?.selectSeason(series, episodeUrl)
        episodeCaption.text = title
        episodeCaption.visibility =
            if (sourceId == "movies" || title.isBlank() || title == seriesHeading.text.toString()) {
                View.GONE
            } else {
                View.VISIBLE
            }
        intent.putExtra("episode", episodeUrl).putExtra("title", title)
        loadOffers(false)
        loadNavigation()
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        fun qualityOptions(tracks: Tracks): Map<Int, TrackSelectionOverride> {
            val resolutions = TreeMap<Int, TrackSelectionOverride>(Comparator.reverseOrder())
            val rates = HashMap<Int, Int>()
            for (group in tracks.groups) {
                if (group.type == C.TRACK_TYPE_VIDEO) {
                    for (i in 0 until group.length) {
                        if (group.isTrackSupported(i)) {
                            val f = group.getTrackFormat(i)
                            val prevRate = rates[f.height]
                            if (f.height > 0 && (prevRate == null || f.bitrate > prevRate)) {
                                rates[f.height] = f.bitrate
                                resolutions[f.height] = TrackSelectionOverride(group.mediaTrackGroup, listOf(i))
                            }
                        }
                    }
                }
            }
            return resolutions
        }
    }
}
