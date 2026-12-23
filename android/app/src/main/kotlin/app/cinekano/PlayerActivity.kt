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
import app.cinekano.core.SupplementalAnimeIds
import app.cinekano.core.Models.Anime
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
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.function.IntConsumer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private var requestedCaption: String? = null
    private var explicitCaption = false
    private lateinit var languageButton: android.widget.Button
    private lateinit var seasonPanel: LinearLayout
    private var testOffers = emptyList<AnimePlaybackCatalogue.Offer>()
    private var player: ExoPlayer? = null
    private lateinit var view: PlayerView
    private lateinit var root: FrameLayout
    private lateinit var videoFrame: FrameLayout
    private lateinit var page: ScrollView
    private lateinit var compact: LinearLayout
    private lateinit var compactStatus: TextView
    private lateinit var busy: ProgressBar

    private val work = Executors.newFixedThreadPool(2)
    private val extraLookup = Executors.newSingleThreadExecutor()
    private var extraTask: java.util.concurrent.Future<List<AnimePlaybackCatalogue.Offer>>? = null
    private val main = Handler(Looper.getMainLooper())
    private val failedOffers: MutableSet<String> = Collections.synchronizedSet(HashSet())

    private lateinit var source: CatalogSource
    private var sourceId: String = "anime"
    private lateinit var navigator: EpisodeNavigator
    internal var playerSeason by mutableStateOf<List<Episode>>(emptyList())
        private set
    private val playerSummaries = LinkedHashMap<String, String>()
    private var previousEpisode: Episode? = null
    private var nextEpisode: Episode? = null
    private var navigationTask: Future<*>? = null
    private var navigationGeneration = 0
    private lateinit var seriesHeading: TextView
    private lateinit var episodeCaption: TextView
    private var navigationFailed = false

    private var supplementalAnime: Anime? = null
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

    internal val trackPicker = TrackPicker()

    internal fun tr(de: String, eng: String): String = AppLanguage.text(de, eng)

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
        requestedCaption = saved?.getString("requestedCaption")
        explicitCaption = saved?.getBoolean("explicitCaption") == true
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
        val extraId = SupplementalAnimeIds.malId(episodeUrl)
            ?.takeIf { sourceId == "anime" && SupplementalAnimeIds.number(episodeUrl) != null }
        if (extraId != null) {
            val names = intent.getStringArrayListExtra("introTitles").orEmpty()
            val item = Anime(
                SupplementalAnimeIds.series(extraId), names.firstOrNull().orEmpty().ifBlank { seriesTitle },
                poster, "", "", "", names.joinToString("|"),
            )
            supplementalAnime = item
            source = AnimePlaybackCatalogue.supplementalSource(source, item)
        }
        navigator = EpisodeNavigator(source)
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
            subtitleView?.apply {
                setApplyEmbeddedStyles(false)
                setApplyEmbeddedFontSizes(false)
                setStyle(androidx.media3.ui.CaptionStyleCompat(
                    Color.WHITE, Color.TRANSPARENT, Color.TRANSPARENT,
                    androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                    Color.BLACK, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC),
                ))
            }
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
        compactStatus.visibility = View.GONE
        compact.addView(compactStatus)
        val languageRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), 0, dp(16f), dp(6f))
        }
        languageRow.addView(text(tr("Sprache", "Language"), 13f))
        languageButton = android.widget.Button(this).apply {
            text = "… ▾"
            val themeColors = PhoneBrand.read(this@PlayerActivity)
            backgroundTintList = null
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            textSize = 13f
            includeFontPadding = false
            stateListAnimator = null
            elevation = 0f
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(themeColors.secondary),
                playerSurface(themeColors.background, themeColors.surface, 16f), null)
            setTextColor(themeColors.text)
            setPadding(dp(11f), dp(6f), dp(11f), dp(6f))
            isAllCaps = false
            isFocusable = true
            setOnClickListener { chooseSource(this) }
        }
        languageRow.addView(languageButton, LinearLayout.LayoutParams(-2, -2).apply {
            marginStart = dp(8f)
            topMargin = dp(9f)
            bottomMargin = dp(9f)
        })
        languageRow.post {
            val hit = android.graphics.Rect()
            languageButton.getHitRect(hit)
            hit.inset(-dp(6f), -dp(9f))
            languageRow.touchDelegate = android.view.TouchDelegate(hit, languageButton)
        }
        compact.addView(languageRow)
        seasonPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(16f), dp(8f), dp(16f), dp(10f))
        }
        compact.addView(seasonPanel)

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
        val playing = active
        val badge = playing?.let { Languages.label(it.trackKey, it.language, en) }
        updateLanguageButton(player?.currentTracks)
        compactStatus.visibility = if (value.isBlank() || value == badge) View.GONE else View.VISIBLE
    }

    private fun updateLanguageButton(tracks: Tracks?) {
        if (!::languageButton.isInitialized) return
        val offer = active
        val caption = tracks?.groups?.firstNotNullOfOrNull { group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@firstNotNullOfOrNull null
            val index = (0 until group.length).firstOrNull { group.isTrackSelected(it) }
            index?.let { group.getTrackFormat(it).language }
        }?.takeUnless { it.isBlank() || it == "und" }
        val text = when {
            offer == null -> "…"
            sourceId == "anime" && caption != null -> AnimePlaybackCatalogue.flag(caption) + " Sub"
            offer.trackKey == "ja" -> tr("Auswählen", "Select")
            else -> Languages.label(offer.trackKey, offer.language, en)
        }
        languageButton.text = "$text ▾"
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
                !isInPictureInPictureMode && !trackPicker.isOpen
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
        val current = episodeUrl
        extraTask?.cancel(true)
        val extra = if (sourceId == "anime") {
            val names = listOf(seriesTitle) + intent.getStringArrayListExtra("introTitles").orEmpty() +
                ContentIds.rootUrl(current).trimEnd('/').substringAfterLast('/').replace('-', ' ')
            val standalone = supplementalAnime
            extraLookup.submit<List<AnimePlaybackCatalogue.Offer>> {
                runCatching {
                    if (standalone != null) AnimePlaybackCatalogue.supplementalOffers(standalone, current)
                    else AnimePlaybackCatalogue.findForEpisode(names, current)
                }.getOrDefault(emptyList())
            }
        } else null
        extraTask = extra
        pending = work.submit {
            try {
                val primary = runCatching { source.episode(current) }
                val primaryOffers = primary.getOrNull()?.providers.orEmpty()
                    .filter { "${it.url}#${it.trackKey}" !in failedOffers }
                val ready = primaryOffers.any { it.trackKey == preferredTrack }
                var defer = false
                val alternatives = when {
                    extra == null -> emptyList()
                    refresh || explicitCaption || requestedCaption != null || primaryOffers.isEmpty() -> extra.get()
                    else -> try {
                        extra.get(if (ready) 0L else 1200L, TimeUnit.MILLISECONDS)
                    } catch (_: TimeoutException) {
                        defer = true
                        emptyList()
                    }
                }
                val original = primary.getOrNull() ?: if (alternatives.isNotEmpty()) EpisodePage(title, emptyList())
                    else throw primary.exceptionOrNull() ?: IOException("No source")
                val page = original.copy(providers = original.providers + alternatives.map { it.provider })
                if (Thread.currentThread().isInterrupted || request != generation) return@submit
                val titleKey = series.ifBlank { ContentIds.rootUrl(current) }
                TitleLanguageCache.merge(
                    applicationContext, sourceId, titleKey,
                    AnimePlaybackCatalogue.options(original.providers, alternatives),
                    supplemental = alternatives.isNotEmpty(),
                )
                val sub = when {
                    sourceId != "anime" -> null
                    preferredTrack == "ja" -> requestedCaption
                    explicitCaption && preferredTrack.startsWith("ja+") -> preferredTrack.substringAfter('+')
                    else -> null
                }
                val available = if (sub == null) page.providers else page.providers.filter { provider ->
                    provider.trackKey == "ja+$sub" || alternatives.any { offer ->
                        offer.provider == provider && offer.provider.trackKey == "ja" &&
                            offer.captions.any { AnimePlaybackCatalogue.captionCode(it.label) == sub }
                    }
                }
                if (sub != null && available.isEmpty()) {
                    main.post {
                        if (valid(request)) {
                            testOffers = alternatives
                            episode = page
                            failure(tr("Dieser Untertitel ist gerade nicht erreichbar.", "This subtitle is currently unavailable."))
                        }
                    }
                    return@submit
                }
                val selected =
                    available.firstOrNull {
                        it.trackKey == preferredTrack && "${it.url}#${it.trackKey}" !in failedOffers
                    } ?: available.firstOrNull { "${it.url}#${it.trackKey}" !in failedOffers }
                        ?: throw IOException(
                            tr("Dieses Video ist gerade nicht verfügbar.", "This video is currently unavailable.")
                        )
                // A refreshed missing track must not silently change the audio/subtitle language.
                if (refresh && selected.trackKey != preferredTrack && sub == null) {
                    throw IOException(
                        tr(
                            "Die gewählte Sprache ist gerade nicht verfügbar.",
                            "Your selected language is currently unavailable.",
                        )
                    )
                }
                main.post {
                    if (valid(request)) {
                        testOffers = alternatives
                        episode = page
                        if (defer && extra != null) {
                            extraLookup.submit {
                                val more = runCatching { extra.get() }.getOrNull().orEmpty()
                                if (more.isNotEmpty()) TitleLanguageCache.merge(
                                    applicationContext, sourceId, titleKey,
                                    AnimePlaybackCatalogue.options(original.providers, more),
                                    supplemental = true,
                                )
                                main.post {
                                    if (!stopped && extraTask === extra && episodeUrl == current && episode === page && more.isNotEmpty()) {
                                        testOffers = more
                                        val enriched = page.copy(providers = page.providers + more.map { it.provider })
                                        episode = enriched
                                        if (trackPicker.isAudioOpen) showAnimeLanguageMenu(null, enriched)
                                    }
                                }
                            }
                        }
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
                        if (sourceId == "anime" && supplementalAnime == null) {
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
                        if (sub != null) {
                            requestedCaption = sub.takeIf { selected.trackKey == "ja" }
                            requestedAudio = selected.trackKey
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
        if (stopped) return
        val request = ++generation
        val catalogue = source
        val captions = testOffers.firstOrNull { it.provider == offer }
            ?.let { AnimePlaybackCatalogue.playableCaptions(it, requestedCaption) }.orEmpty()
        pending?.cancel(true)
        setStatus(tr("Video wird geladen …", "Loading video…"))
        pending = work.submit {
            try {
                val media = catalogue.resolve(offer)
                main.post {
                    if (valid(request)) {
                        active = offer
                        attach(media, captions)
                    }
                }
            } catch (error: Exception) {
                main.post { if (valid(request)) tryNext(offer, error) }
            }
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

    private fun attach(media: Media, captions: List<AnimePlaybackCatalogue.Caption>) {
        player?.let {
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
            .setMediaSourceFactory(DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(this, http)))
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
            .setPreferredAudioLanguage(if (sourceId == "anime" && active?.trackKey?.substringBefore("+") == "ja") "ja" else requestedAudio.substringBefore("+"))
            .setPreferredTextLanguage(requestedCaption)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, explicitCaption && requestedCaption == null)
            .build()
        sampleAt = 0L
        sampleWasPlaying = false
        player = exo
        view.player = exo
        active?.let { setStatus(Languages.label(it.trackKey, it.language, en)) }
        exo.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                if (player !== exo) return
                updateLanguageButton(tracks)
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
            .setSubtitleConfigurations(captions
                .distinctBy { AnimePlaybackCatalogue.captionCode(it.label) ?: it.label }
                .map { caption ->
                    val code = AnimePlaybackCatalogue.captionCode(caption.label)
                    MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(caption.url))
                        .setLabel(code?.let { AnimePlaybackCatalogue.captionName(it, en) } ?: caption.label)
                        .setLanguage(code)
                        .setMimeType(caption.mime)
                        .setSelectionFlags(if (code != null && code == requestedCaption) C.SELECTION_FLAG_DEFAULT else 0)
                        .build()
                })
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

    private fun chooseSubtitles() {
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
                    ?.let { Locale.forLanguageTag(it).getDisplayName(AppLanguage.locale) }
                val name = listOfNotNull(language, format.label).filter { it.isNotBlank() }
                    .distinct().joinToString(" · ").ifBlank { tr("Untertitel", "Subtitles") }
                labels.add(if (name in labels) "$name · ${labels.size}" else name)
                choices.add(TrackSelectionOverride(group.mediaTrackGroup, listOf(i)))
                if (group.isTrackSelected(i)) selected = choices.size
            }
        }
        if (choices.isEmpty()) return
        trackPicker.show(TrackPicker.Kind.SUBTITLES, labels, selected, IntConsumer { index ->
            if (engine !== player || index !in labels.indices) return@IntConsumer
            explicitCaption = true
            requestedCaption = if (index == 0) null else choices[index-1].let {
                it.mediaTrackGroup.getFormat(it.trackIndices.first()).language
            }
            val params = engine.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, index == 0)
            if (index > 0) params.setOverrideForType(choices[index - 1])
            engine.trackSelectionParameters = params.build()
        })
    }

    internal fun chooseSource() = chooseSource(null)

    private fun chooseSource(anchor: View?) {
        val currentEp = episode
        if (currentEp == null || currentEp.providers.isEmpty()) {
            if (pending?.isDone == false) return
            failedOffers.clear()
            loadOffers(true)
            return
        }
        if (sourceId == "anime") {
            showAnimeLanguageMenu(anchor, currentEp)
            return
        }
        val languages = linkedMapOf<String, String>()
        val providers = currentEp.providers + movieAudio
        for (p in providers) {
            if (p.trackKey == "ja") continue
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
                    if (code == "ja") continue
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
        val canChooseSubtitles = engine?.currentTracks?.groups?.any { group ->
            group.type == C.TRACK_TYPE_TEXT && (0 until group.length).any { group.isTrackSupported(it) }
        } == true
        if (languages.isEmpty() && !canChooseSubtitles) return
        val keys = ArrayList(languages.keys)
        val labels = ArrayList(languages.values)
        if (canChooseSubtitles) labels.add(tr("Untertitel", "Subtitles"))
        val select = IntConsumer { which ->
            if (episode !== currentEp || engine !== player) return@IntConsumer
            if (canChooseSubtitles && which == keys.size) {
                chooseSubtitles()
                return@IntConsumer
            }
            if (which !in keys.indices) return@IntConsumer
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
        }
        if (anchor == null) trackPicker.show(TrackPicker.Kind.AUDIO, labels, keys.indexOf(selected), select)
        else showLanguageDropdown(anchor, labels, select)
    }

    private fun showLanguageDropdown(anchor: View, labels: List<String>, select: IntConsumer) {
        val colors = PhoneBrand.read(this)
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
        }
        val screen = resources.displayMetrics
        val content = ScrollView(this).apply { addView(menu) }
        val width = min(dp(276f), screen.widthPixels - dp(32f))
        val popup = android.widget.PopupWindow(content, width, -2, true).apply {
            setBackgroundDrawable(playerSurface(colors.background, colors.secondary, 20f))
            elevation = dp(12f).toFloat()
            isOutsideTouchable = true
        }
        labels.forEachIndexed { index, label ->
            val heading = label == "Dub" || label == "Sub"
            val option = text(label, if (heading) 13f else 15f).apply {
                setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
                if (heading) {
                    setTextColor(colors.accent)
                    setTypeface(typeface, Typeface.BOLD)
                    if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
                } else {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(48f)
                    background = playerSurface(colors.top, colors.surface, 12f)
                    setOnClickListener {
                        popup.dismiss()
                        select.accept(index)
                    }
                }
            }
            menu.addView(option, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4f) })
        }
        menu.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        popup.height = min(menu.measuredHeight, popup.getMaxAvailableHeight(anchor) - dp(8f))
        popup.showAsDropDown(anchor, 0, dp(4f))
    }

    private fun playerSurface(fill: Int, outline: Int, radius: Float) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(fill)
            setStroke(dp(1f), outline)
            cornerRadius = dp(radius).toFloat()
        }

    private fun showAnimeLanguageMenu(anchor: View?, page: EpisodePage) {
        val labels = mutableListOf<String>()
        val actions = mutableListOf<(() -> Unit)?>()
        var selected = -1
        fun add(label: String, checked: Boolean = false, action: (() -> Unit)? = null) {
            if (checked && selected < 0) selected = labels.size
            labels.add(label)
            actions.add(action)
        }
        val selectedEpisode = episodeUrl
        val playingTrack = active?.trackKey ?: preferredTrack
        val selectedCaption = requestedCaption
        fun pick(offer: Provider, caption: String?) {
            if (episodeUrl != selectedEpisode || episode?.providers?.contains(offer) != true) return
            explicitCaption = true
            requestedCaption = caption
            requestedAudio = offer.trackKey
            if (active == offer && player?.playerError == null && player != null && testOffers.any { it.provider == offer }) {
                val engine = player ?: return
                val available = engine.currentTracks.groups.firstNotNullOfOrNull { group ->
                    (0 until group.length).firstOrNull {
                        caption != null && group.type == C.TRACK_TYPE_TEXT && group.isTrackSupported(it) &&
                            (AnimePlaybackCatalogue.captionCode(group.getTrackFormat(it).language.orEmpty())
                                ?: AnimePlaybackCatalogue.captionCode(group.getTrackFormat(it).label.orEmpty())) == caption
                    }?.let { TrackSelectionOverride(group.mediaTrackGroup, listOf(it)) }
                }
                if (caption == null || available != null) {
                    val params = engine.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, caption == null)
                    if (available != null) params.setOverrideForType(available)
                    engine.trackSelectionParameters = params.build()
                    return
                }
            }
            preferredTrack = offer.trackKey
            failedOffers.clear()
            resolve(offer, userChoice = true)
        }
        val dubs = page.providers.filter { it.trackKey !in setOf("ja", "und") && '+' !in it.trackKey }
            .distinctBy { it.trackKey }
        if (dubs.isNotEmpty()) add("Dub")
        dubs.forEach { offer ->
            add(AnimePlaybackCatalogue.captionName(offer.trackKey, en), offer.trackKey == playingTrack) { pick(offer, null) }
        }
        val subIndex = labels.size
        val sources = testOffers.filter { it.provider.trackKey == "ja" }
            .sortedBy { it.provider != active }
        val codes = linkedSetOf<String>()
        val engine = player
        if (engine != null && active?.trackKey == "ja") {
            for (group in engine.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }) {
                for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val format = group.getTrackFormat(i)
                    val code = AnimePlaybackCatalogue.captionCode(format.language.orEmpty())
                        ?: AnimePlaybackCatalogue.captionCode(format.label.orEmpty()) ?: continue
                    if (!codes.add(code)) continue
                    val selection = TrackSelectionOverride(group.mediaTrackGroup, listOf(i))
                    add(AnimePlaybackCatalogue.captionName(code, en), selectedCaption == code ||
                        (selectedCaption == null && group.isTrackSelected(i))) {
                        if (engine === player) {
                            explicitCaption = true
                            requestedCaption = code
                            engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(selection).build()
                        }
                    }
                }
            }
        }
        for (offer in sources) {
            for (caption in offer.captions) {
                val code = AnimePlaybackCatalogue.captionCode(caption.label) ?: continue
                if (!codes.add(code)) continue
                add(AnimePlaybackCatalogue.captionName(code, en), playingTrack == "ja" && selectedCaption == code) {
                    pick(offer.provider, code)
                }
            }
        }
        for (hard in page.providers.filter { it.trackKey.startsWith("ja+") }) {
            val code = hard.trackKey.substringAfter('+')
            if (codes.add(code)) add(AnimePlaybackCatalogue.captionName(code, en), hard.trackKey == playingTrack) {
                pick(hard, null)
            }
        }
        if (labels.size > subIndex) {
            labels.add(subIndex, "Sub")
            actions.add(subIndex, null)
            if (selected >= subIndex) selected++
        }
        if (labels.isEmpty()) {
            Toast.makeText(this, tr("Keine Untertitel gefunden.", "No subtitles found."), Toast.LENGTH_SHORT).show()
            return
        }
        val select = IntConsumer { index -> actions.getOrNull(index)?.invoke() }
        if (anchor != null) showLanguageDropdown(anchor, labels, select)
        else trackPicker.show(TrackPicker.Kind.AUDIO, labels, selected, select)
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

        generation++
        navigationGeneration++
        navigationTask?.cancel(true)
        extraTask?.cancel(true)
        pending?.cancel(true)
        clearSkip()
        main.removeCallbacks(tick)
        player?.let {
            playing = it.playWhenReady
            save()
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
        state.putString("requestedCaption", requestedCaption)
        state.putBoolean("explicitCaption", explicitCaption)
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
        extraLookup.shutdownNow()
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

    internal fun playerSeasonTitle(): String {
        val number = episodeUrl.substringAfter("/staffel-", "").substringBefore('/').toIntOrNull()
        return when {
            number == 0 -> tr("Filme & Specials", "Movies & specials")
            number != null -> tr("Staffel $number", "Season $number")
            else -> tr("Staffelfolgen", "Season episodes")
        }
    }

    internal fun playerEpisodeWatched(entry: Episode): Boolean = store?.watched(entry.url) ?: entry.seen

    internal fun togglePlayerEpisodeWatched(entry: Episode) {
        if (!entry.available) return
        if (ContentIds.episodeKey(entry.url) == ContentIds.episodeKey(episodeUrl)) save()
        store?.toggleWatched(entry.url)
    }

    internal fun openPlayerEpisode(entry: Episode) {
        if (ContentIds.episodeKey(entry.url) != ContentIds.episodeKey(episodeUrl)) changeEpisode(entry)
    }

    internal suspend fun playerEpisodeSummary(url: String): String {
        if (url == episodeUrl && episode != null) return episode?.description.orEmpty()
        playerSummaries[url]?.let { return it }
        if (source.url(url).isBlank()) return ""
        val synopsis = try {
            kotlinx.coroutines.withContext(Dispatchers.IO) { source.episode(url).description }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ""
        }
        if (playerSummaries.size >= 32) playerSummaries.keys.firstOrNull()?.let(playerSummaries::remove)
        playerSummaries[url] = synopsis
        return synopsis
    }

    private fun loadNavigation() {
        val request = ++navigationGeneration
        val current = episodeUrl
        navigationFailed = false
        previousEpisode = null
        nextEpisode = null
        if (tv) playerSeason = emptyList()
        navigationTask?.cancel(true)
        navigationTask = work.submit {
            try {
                val n = navigator.around(current)
                main.post {
                    if (!stopped && !isDestroyed && request == navigationGeneration) {
                        previousEpisode = n.previous
                        nextEpisode = n.next
                        if (tv) playerSeason = n.seasonEpisodes else showSeasonEpisodes(n.seasonEpisodes)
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

    private fun showSeasonEpisodes(items: List<Episode>) {
        seasonPanel.removeAllViews()
        seasonPanel.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        if (items.isEmpty()) return
        val colors = PhoneBrand.read(this)
        seasonPanel.background = null
        (seasonPanel.layoutParams as? LinearLayout.LayoutParams)?.apply {
            setMargins(0, 0, 0, dp(12f))
        }
        val number = episodeUrl.substringAfter("/staffel-", "").substringBefore('/').toIntOrNull()
        val heading = if (number != null) tr("Staffel $number", "Season $number") else tr("Folgen", "Episodes")
        seasonPanel.addView(text(heading, 18f).apply {
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(6f), 0, dp(3f))
        })
        seasonPanel.addView(text(seriesTitle, 13f).apply {
            setTextColor(colors.accent)
            setPadding(0, 0, 0, dp(12f))
        })
        val scroll = ScrollView(this).apply {
            isNestedScrollingEnabled = true
            isFillViewport = true
            setOnTouchListener { view, event ->
                view.parent.requestDisallowInterceptTouchEvent(
                    event.actionMasked != android.view.MotionEvent.ACTION_UP &&
                        event.actionMasked != android.view.MotionEvent.ACTION_CANCEL,
                )
                false
            }
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var selected: View? = null
        for (entry in items) {
            val current = ContentIds.episodeKey(entry.url) == ContentIds.episodeKey(episodeUrl)
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10f), dp(12f), dp(10f), dp(12f))
                background = playerSurface(if (current) colors.top else colors.background,
                    if (current) colors.accent else colors.surface, 16f)
                if (!entry.available) alpha = .45f
                if (entry.available && !current) setOnClickListener { changeEpisode(entry) }
            }
            if (current) selected = row
            val dot = View(this)
            if (current) {
                dot.background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(colors.accent, colors.accent, (colors.accent and 0xffffff) or 0x66000000, colors.accent and 0xffffff)
                ).apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                    gradientRadius = dp(10f).toFloat()
                }
                dot.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        if (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) return
                        v.startAnimation(android.view.animation.AlphaAnimation(1f, .18f).apply {
                            duration = 850L
                            repeatMode = android.view.animation.Animation.REVERSE
                            repeatCount = android.view.animation.Animation.INFINITE
                        })
                    }
                    override fun onViewDetachedFromWindow(v: View) = v.clearAnimation()
                })
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(20f), dp(20f)))
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12f), 0, dp(4f), 0)
            }
            info.addView(text(entry.title, 15f).apply { setTypeface(typeface, Typeface.BOLD) })
            val detail = text("", 12f)
            info.addView(detail)
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            val mark = text("", 19f).apply { gravity = Gravity.CENTER }
            fun update() {
                val watched = store?.watched(entry.url) ?: entry.seen
                val state = when {
                    !entry.available -> tr("Demnächst", "Soon")
                    watched -> tr("Gesehen", "Watched")
                    else -> tr("Nicht gesehen", "Not watched")
                }
                detail.text = "${entry.number} · $state"
                detail.setTextColor(if (watched) colors.accent else colors.text)
                mark.text = if (watched) "✓" else "○"
                mark.contentDescription = if (watched) tr("Als ungesehen markieren", "Mark unwatched")
                    else tr("Als gesehen markieren", "Mark watched")
            }
            update()
            if (entry.available) {
                mark.setOnClickListener {
                    store?.toggleWatched(entry.url)
                    update()
                }
                row.addView(mark, LinearLayout.LayoutParams(dp(48f), dp(48f)))
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10f) })
        }
        scroll.addView(list)
        seasonPanel.addView(scroll, LinearLayout.LayoutParams(-1, dp(290f)))
        selected?.let { activeRow -> scroll.post { scroll.scrollTo(0, activeRow.top) } }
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
            view.player = null
            it.release()
            player = null
        }
        clearSkip()
        dismissed.clear()
        testOffers = emptyList()
        episodeUrl = target.url
        if (::seasonPanel.isInitialized && !tv) seasonPanel.visibility = View.GONE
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
