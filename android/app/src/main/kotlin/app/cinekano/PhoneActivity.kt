package app.cinekano

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModelProvider
import app.cinekano.core.ContentIds
import app.cinekano.core.SupplementalAnimeIds
import app.cinekano.core.Models.Episode

/** Entry point; all catalogue/account screens are rendered by Compose. */
class MainActivity : ComponentActivity() {
    companion object {
        @JvmField var BG = 0xff000000.toInt()
        @JvmField var PANEL = 0xff141414.toInt()
        @JvmField var WHITE = 0xfff5f5f7.toInt()
        @JvmField var MUTED = 0xffaaaab0.toInt()
        @JvmField var ACCENT = 0xfffb7185.toInt()
        @JvmField var PURPLE = 0xff831843.toInt()
    }

    private val playerResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null && ::model.isInitialized) {
                val source = data.getStringExtra("source") ?: "anime"
                if (source != model.media) model.navigate(if (source == "anime") "home" else source)
                data.getStringExtra("openSeries")?.let { model.openDetail(it) }
            }
        }

    private lateinit var model: PhoneModel
    private var startup by mutableStateOf<StartupSplash?>(null)
    private var updates: UpdateManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
        )
        super.onCreate(savedInstanceState)
        Appearance.apply(this)
        UiDesign.palette(this)
        if (Build.VERSION.SDK_INT >= 30) {
            window.decorView.windowInsetsController?.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
        }
        model = ViewModelProvider(this)[PhoneModel::class.java]
        if (!model.started) {
            model.started = true
            model.restore(savedInstanceState)
        }
        if (intent.getBooleanExtra("showAccount", false)) model.navigate("account")
        updates = UpdateManager(this)
        val playIntro = savedInstanceState == null && model.route == "home"
        setContent {
            var showNews by remember { mutableStateOf(ReleaseNews.check(this)) }
            CinekanoPhone(
                m = model,
                play = ::playEpisode,
                updates = { updates?.check(true) },
                updateDialog = {
                    if (model.activeProfile != null && !model.onboardingProfileChooser && showNews && (!playIntro || startup?.closed == true) && model.dialog == null) {
                        WhatsNew(model) { showNews = false }
                    } else if (model.activeProfile != null && !model.onboardingProfileChooser && !showNews) updates?.DialogContent(model.en)
                },
            )
            LaunchedEffect(startup, model.busy, model.home, model.failure, model.activeProfile, model.onboardingProfileChooser) {
                if (model.activeProfile == null || model.onboardingProfileChooser || (!model.busy && (model.home != null || model.failure != null))) startup?.ready()
            }
        }
        if (playIntro) startup = StartupSplash(this)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!model.back()) finish()
                }
            },
        )
        updates?.check(false)
    }

    internal fun playEpisode(
        episode: Episode,
        series: String,
        poster: String,
        track: String,
        seriesTitle: String,
    ) {
        if (!episode.available || episode.url.isBlank()) {
            return
        }
        val catalogs = (application as CinekanoApp).catalogs()
        val resolvedSource =
            if (SupplementalAnimeIds.number(episode.url) != null) "anime"
            else listOf(model.media, "anime", "series", "movies")
                .distinct()
                .firstOrNull { catalogs.source(it).url(episode.url).isNotBlank() }
                ?: return
        val anime = SupplementalAnimeIds.malId(episode.url)
            ?.let(AnimePlaybackCatalogue::cachedSupplementalAnime) ?: model.detail?.anime?.takeIf {
            (resolvedSource == "anime" || resolvedSource == "series") && ContentIds.seriesKey(it.url) == ContentIds.seriesKey(episode.url)
        }
        playerResult.launch(
            Intent(this, PlayerActivity::class.java)
                .putStringArrayListExtra(
                    "introTitles",
                    arrayListOf<String>().apply {
                        if (anime != null) {
                            add(anime.title)
                            addAll(anime.aliases.split("|", ";", " / "))
                        }
                    },
                )
                .putExtra("source", resolvedSource)
                .putExtra("episode", episode.url)
                .putExtra("title", episode.title)
                .putExtra("series", series)
                .putExtra("poster", poster)
                .putExtra("track", track)
                .putExtra("provider", "")
                .putExtra("language", if (model.en) "en" else "de")
                .putExtra("seriesTitle", seriesTitle)
        )
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isTvDevice(this) && keyCode == KeyEvent.KEYCODE_MENU && ::model.isInitialized) {
            model.navigate("account")
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::model.isInitialized) model.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        startup?.resume()
        updates?.resumeInstall()
        updates?.check(false)
        if (::model.isInitialized) model.resume()
    }

    override fun onPause() {
        startup?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        startup?.close()
        updates?.close()
        super.onDestroy()
    }
}
