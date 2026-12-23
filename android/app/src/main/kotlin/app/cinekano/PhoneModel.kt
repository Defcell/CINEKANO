package app.cinekano

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.cinekano.core.ContentIds
import app.cinekano.core.SupplementalAnimeIds
import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.CalendarEpisode
import app.cinekano.core.Models.Collection as AnimeCollection
import app.cinekano.core.Models.CollectionDetails
import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.Episode
import app.cinekano.core.Models.Home
import app.cinekano.core.Models.Link
import app.cinekano.core.PublicCollections
import app.cinekano.core.SiteClient
import app.cinekano.core.SeriesAccount
import app.cinekano.core.SiteParser
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.UnknownHostException
import java.util.Locale

internal sealed interface PhoneDialog {
    data object ReleaseNotes : PhoneDialog


    data class Info(val title: String, val message: String) : PhoneDialog

    data class Confirm(val title: String, val message: String, val accept: () -> Unit) :
        PhoneDialog

    data class Choices(
        val title: String,
        val labels: List<String>,
        val selected: Int,
        val choose: (Int) -> Unit,
    ) : PhoneDialog

    data class EditCollection(
        val collection: AnimeCollection?,
        val details: CollectionDetails?,
        val initial: Anime? = null,
        val createdId: Long? = null,
        val error: String? = null,
    ) : PhoneDialog

    data class CollectionPicker(
        val anime: Anime,
        val collections: List<AnimeCollection>,
        val checked: Set<Long>,
    ) : PhoneDialog

    data object Notifications : PhoneDialog

    data class HomeCollectionPicker(val catalog: String) : PhoneDialog
}

/** Retained state and existing data contracts; never retains a password in saved state. */
internal object PhoneAccountActions {
    val mutex = Mutex()
}

// A failed request must leave the previous page and its continuation intact.
internal suspend fun fetchMoviePage(
    cursor: String,
    visited: Set<String>,
    fetch: () -> AccountPage,
): AccountPage {
    var retries = 0
    while (true) {
        try {
            val page = runInterruptible(Dispatchers.IO) { fetch() }
            if (page.nextUrl.isNotBlank() && (page.nextUrl == cursor || page.nextUrl in visited)) {
                throw IOException("Movie pagination loop")
            }
            if (page.items.isEmpty() && page.nextUrl.isBlank()) throw IOException("Missing movie page")
            return page
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            if (retries == 2) throw error
            delay(if (retries++ == 0) 1200L else 3500L)
        }
    }
}

internal class PhoneModel(app: Application) : AndroidViewModel(app) {
    val site = (app as CinekanoApp).site
    private val gateways
        get() = (app as CinekanoApp).catalogs()

    private val source
        get() = gateways.source(media)

    private fun localCollections(catalog: String = media): CollectionStore =
        CollectionStore(app, activeProfileId.ifBlank { "unassigned" }, catalog)

    private var forceLocalCollections = false
    var remoteSeriesCollections by mutableStateOf(false)
        private set

    val canEditCollections: Boolean
        get() = media in setOf("anime", "series", "movies")

    private val communityModels = mutableMapOf<String, CommunityModel>()
    fun communityFor(catalog: String) =
        communityModels.getOrPut(catalog) {
            CommunityModel(
                catalog,
                localCollections(),
                gateways.publicCollections(catalog),
                viewModelScope,
            )
        }

    val community
        get() = communityFor(media)

    fun browseCommunity(saved: Boolean = false) {
        if (media == "movies") return
        community.browse(saved)
        navigate("community")
    }

    internal data class HomeCollection(
        val key: String,
        val title: String,
        val ownId: Long? = null,
        val publicEntry: PublicCollections.Entry? = null,
    )

    private var homeCollectionRevision by mutableIntStateOf(0)
    val collectionListRevision get() = homeCollectionRevision

    private fun collectionFlagKey(catalog: String, kind: String): String {
        val scope = if (catalog == "anime" && signedIn) accountSnapshot() else "local"
        return "tv_collections_${catalog}_${scope}_$kind"
    }

    private fun collectionFlags(catalog: String, kind: String): Set<String> {
        @Suppress("UNUSED_VARIABLE")
        val revision = homeCollectionRevision
        return prefs().getStringSet(collectionFlagKey(catalog, kind), emptySet()).orEmpty()
    }

    private fun toggleCollectionFlag(catalog: String, kind: String, key: String) {
        val flags = collectionFlags(catalog, kind)
        prefs().edit().putStringSet(
            collectionFlagKey(catalog, kind),
            if (key in flags) flags - key else flags + key,
        ).apply()
        homeCollectionRevision++
    }

    private fun collectionKey(id: Long): String = when {
        id < 0 && media == "series" -> "own:${-id}"
        id < 0 -> "local:${-id}"
        media == "series" -> "series-account:$id"
        else -> "own:$id"
    }

    fun ownCollectionFavorite(id: Long) = collectionKey(id) in collectionFlags(media, "favorites")

    fun toggleOwnCollectionFavorite(id: Long) {
        val key = collectionKey(id)
        if (ownCollectionFavorite(id) && key in collectionFlags(media, "home")) {
            toggleCollectionFlag(media, "home", key)
        }
        toggleCollectionFlag(media, "favorites", key)
    }

    fun homeCollectionPinned(catalog: String, key: String) = key in collectionFlags(catalog, "home")

    fun toggleHomeCollection(catalog: String, key: String) = toggleCollectionFlag(catalog, "home", key)

    suspend fun favoriteHomeCollections(
        catalog: String,
        ownFavorites: Set<String>,
    ): List<HomeCollection> =
        withContext(Dispatchers.IO) {
            val store = localCollections(catalog)
            val localPrefix = if (catalog == "series") "own" else "local"
            val local = store.all().map { HomeCollection("$localPrefix:${it.id}", it.title, ownId = it.id) }
            val remote = when {
                catalog == "anime" && signedIn -> runCatching { site.collections() }.getOrDefault(emptyList())
                    .map { HomeCollection("own:${it.id}", it.title, ownId = it.id) }
                catalog == "series" && seriesSignedIn -> runCatching { (app as CinekanoApp).seriesAccount.collections() }
                    .getOrDefault(emptyList()).map { HomeCollection("series-account:${it.id}", it.title, ownId = it.id) }
                else -> emptyList()
            }
            val saved = if (catalog == "movies") emptyList() else
                store.saved(catalog).map { HomeCollection(it.url, it.title, publicEntry = it) }
            (local + remote + saved).sortedWith(compareByDescending<HomeCollection> { it.key in ownFavorites }
                .thenBy { it.title.lowercase() })
        }

    fun ownHomeFavorites(catalog: String = media) = collectionFlags(catalog, "favorites")

    suspend fun homeCollectionTitles(catalog: String, entry: HomeCollection): List<Anime> =
        withContext(Dispatchers.IO) {
            when {
                entry.publicEntry != null -> gateways.publicCollections(catalog).items(entry.publicEntry, "").items
                entry.ownId == null -> emptyList()
                entry.key.startsWith("series-account:") && seriesSignedIn ->
                    (app as CinekanoApp).seriesAccount.collectionItems(entry.ownId).items
                entry.key.startsWith("local:") || catalog == "series" && entry.key.startsWith("own:") ->
                    localCollections(catalog).items(entry.ownId)
                catalog == "anime" && signedIn -> site.collectionItems(entry.ownId).items
                else -> emptyList()
            }
        }

    fun customTitle(url: String): String = CustomTitles.get(app, url)

    fun displayTitle(url: String, original: String): String =
        customTitle(url).ifBlank { original }

    fun displayTitle(item: Anime): String = displayTitle(item.url, item.title)

    fun artworkSource(catalog: String = media) = gateways.source(catalog)

    private val selections = mutableMapOf<String, TitelAuswahl>()

    fun titleSelection(section: String): TitelAuswahl =
        selections.getOrPut("$media:$route:$section") { TitelAuswahl() }

    val rootRoute
        get() = if (media == "anime") "home" else media

    var profiles by mutableStateOf(ProfileStore.all(app))
        private set

    var activeProfile by mutableStateOf(ProfileStore.active(app))
        private set

    val activeProfileId: String
        get() = activeProfile?.id.orEmpty()

    var editingProfileId by mutableStateOf<String?>(null)
        private set

    var profileReturnRoute by mutableStateOf("home")
        private set

    var onboardingProfileChooser by mutableStateOf(false)
        private set

    private fun prefs(profileId: String = activeProfileId) = ProfileStore.preferences(app, profileId)

    private fun loadLanguage(profileId: String) {
        AppLanguage.select(prefs(profileId).getString("language", "en"))
    }

    var phoneBrand by mutableStateOf(PhoneBrand.read(app))
        private set

    fun changePhoneBrand(brand: PhoneBrand) {
        brand.save(app)
        phoneBrand = brand
    }

    val en get() = AppLanguage.code != "de"

    var route by mutableStateOf("home")
        private set

    var media by mutableStateOf("anime")
        private set

    var preferredTrack by mutableStateOf(prefs().getString("videoLanguage", "en") ?: "en")
        private set
    var videoQuality by mutableIntStateOf(prefs().getInt("videoHeight", 0))
        private set

    var coverTilt by mutableStateOf(prefs().getBoolean("coverTilt", true))
        private set

    fun changeCoverTilt(enabled: Boolean) {
        coverTilt = enabled
        prefs().edit().putBoolean("coverTilt", enabled).apply()
    }

    fun setVideoDefaults(language: String = preferredTrack, height: Int = videoQuality) {
        preferredTrack = language
        videoQuality = height
        prefs().edit().putString("videoLanguage", language).putInt("videoHeight", height).apply()
    }

    var origin = "home"
    var busy by mutableStateOf(false)
        private set

    var failure by mutableStateOf<String?>(null)
        private set

    var notice by mutableStateOf("")
    var home by mutableStateOf<Home?>(null)
        private set

    var history by mutableStateOf<List<Anime>>(emptyList())
        private set

    var historyLoading by mutableStateOf(false)
        private set

    var historyError by mutableStateOf(false)
        private set

    var catalog by mutableStateOf<List<Anime>>(emptyList())
        private set

    var query by mutableStateOf("")
    private var searchTerm by mutableStateOf("")
    val availabilitySearchTerm get() = searchTerm
    private var searchJob: Job? = null
    private var malSearch by mutableStateOf("" to emptyList<Anime>())
    private var malJob: Job? = null
    private var animeIndexJob: Job? = null
    private var supplementalSearchJob: Job? = null
    private var supplementalSearchTerm by mutableStateOf("")
    private var supplementalIds by mutableStateOf<Set<Int>>(emptySet())
    private var franchiseSearchParents by mutableStateOf<Map<Int, Anime>>(emptyMap())
    private var comingAnime by mutableStateOf<List<Anime>>(emptyList())
    private var comingAnimeJob: Job? = null
    private val availabilitySlots = Semaphore(3)
    private data class SearchAvailability(val available: Boolean?, val checkedAt: Long)
    private val searchAvailability = mutableStateMapOf<String, SearchAvailability>()
    private val checkingAvailability = mutableSetOf<String>()

    val matches by derivedStateOf {
        val results = if (media == "anime" && selectedGenre.isBlank()) {
            val supplemental = malSearch.second.takeIf { malSearch.first == searchTerm }.orEmpty()
            AnimeSeasons.combine(catalog, supplemental, searchTerm)
        } else if (media == "series" || searchTerm.isBlank()) {
            catalog
        } else {
            SiteParser.search(catalog, searchTerm)
        }
        val linkedResults = if (media == "anime" && supplementalSearchTerm == searchTerm) {
            results.map { item -> franchiseSearchParents[SupplementalAnimeIds.malId(item.url)] ?: item }
                .distinctBy { ContentIds.seriesKey(it.url).ifBlank { it.url } }
        } else results
        if (media != "anime") linkedResults else linkedResults.filter { item ->
            val cached = searchAvailability[ContentIds.seriesKey(item.url)]
            when {
                AnimeSeasons.isSeasonItem(item) -> AnimeAvailability.inComingSeason(item, comingAnime) ||
                    supplementalSearchTerm == searchTerm && SupplementalAnimeIds.malId(item.url) in supplementalIds
                cached?.available == false && SystemClock.elapsedRealtime() - cached.checkedAt < 15 * 60 * 1000L ->
                    AnimeAvailability.inComingSeason(item, comingAnime)
                else -> true
            }
        }
    }

    suspend fun checkSearchAnime(item: Anime) {
        if (media != "anime" || route != "search" || searchTerm.isBlank() || AnimeSeasons.isSeasonItem(item)) return
        val root = ContentIds.rootUrl(item.url)
        val key = ContentIds.seriesKey(root)
        if (key.isBlank() || AnimeAvailability.inComingSeason(item, comingAnime)) return
        val cached = searchAvailability[key]
        if (cached != null && SystemClock.elapsedRealtime() - cached.checkedAt < 15 * 60 * 1000L) return
        if (!checkingAvailability.add(key)) return
        try {
            val availability = availabilitySlots.withPermit {
                runInterruptible(Dispatchers.IO) {
                    AnimeAvailability.check(root, site::detail) { url ->
                        val providers = site.episode(url).providers
                        providers.isNotEmpty() || AnimePlaybackCatalogue.findForEpisode(listOf(item.title), url).isNotEmpty()
                    }
                }
            }
            if (searchAvailability.size >= 256) searchAvailability.keys.firstOrNull()?.let(searchAvailability::remove)
            searchAvailability[key] = SearchAvailability(availability, SystemClock.elapsedRealtime())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // No playable offer was disproved when the catalogue could not be reached.
        } finally {
            checkingAvailability.remove(key)
        }
    }

    private fun loadComingAnimeForSearch() {
        val next = AnimeSeasons.next(AnimeSeasons.current())
        comingAnime = AnimeSeasons.cached(next)
        if (comingAnimeJob?.isActive == true || comingAnime.isNotEmpty()) return
        comingAnimeJob = viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                runCatching { AnimeSeasons.load(next) }.getOrDefault(emptyList())
            }
            comingAnime = items
        }
    }

    var genres by mutableStateOf<List<Link>>(emptyList())
        private set

    var selectedGenre by mutableStateOf("")
        private set

    var genresLoading by mutableStateOf(false)
        private set

    private val savedGenres = mutableMapOf<String, String>()
    private val savedQueries = mutableMapOf<String, String>()

    fun chooseGenre(value: String) {
        searchTerm = query
        selectedGenre = value
        savedGenres[media] = value
        shown = 48
        searchJob?.cancel()
        malJob?.cancel()
        searchEpoch++
        searchLoading = false
        searchError = false
        loadCatalog(false)
    }

    private fun loadGenres() {
        val id = media
        val current = source
        genresLoading = true
        viewModelScope.launch {
            try {
                val values = withContext(Dispatchers.IO) { current.genres() }
                if (media == id) genres = values
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (media == id) {
                    notice = tr("Genres gerade nicht verfügbar.", "Genres are currently unavailable.")
                }
            } finally {
                if (media == id) genresLoading = false
            }
        }
    }

    var catalogNext by mutableStateOf("")
        private set

    var searchLoading by mutableStateOf(false)
        private set

    var searchError by mutableStateOf(false)
        private set

    private var searchEpoch = 0
    var shown by mutableIntStateOf(48)
    var heroIndex by mutableIntStateOf(0)
    var kind by mutableStateOf("watchlist")
        private set

    var followedItems by mutableStateOf<List<Anime>>(emptyList())
        private set

    var libraryItems by mutableStateOf<List<Anime>>(emptyList())
        private set

    var homeWatchlist by mutableStateOf<List<Anime>>(emptyList())
        private set

    var homeSubscriptions by mutableStateOf<List<Anime>>(emptyList())
        private set

    var localWatchlistItems by mutableStateOf<List<Anime>>(emptyList())
        private set

    var localFollowedItems by mutableStateOf<List<Anime>>(emptyList())
        private set

    var collections by mutableStateOf<List<AnimeCollection>>(emptyList())
        private set

    var nextPage by mutableStateOf("")
        private set

    var collection by mutableStateOf<AnimeCollection?>(null)
        private set

    var detail by mutableStateOf<Detail?>(null)
        private set

    var detailUrl by mutableStateOf("")
        private set

    var seasons by mutableStateOf<List<Link>>(emptyList())
        private set

    var pendingSeason by mutableStateOf("")
        private set

    var watchlisted by mutableStateOf(false)
        private set

    var following by mutableStateOf(false)
        private set

    var seriesSignedIn by mutableStateOf((app as CinekanoApp).hasSeriesSession)
        private set

    fun openSeriesAccount() {
        seriesSignedIn = (app as CinekanoApp).hasSeriesSession
        navigate("seriesAccount")
        if (!seriesSignedIn) return
        val cinekano = app as CinekanoApp
        val account = cinekano.seriesAccount
        mutate(block = {
            account.verify().also { cinekano.refreshSeriesSession(account, it) }
        }) { connected ->
            if (cinekano.seriesAccount !== account) return@mutate
            if (seriesSignedIn != connected) {
                seriesSignedIn = connected
                loadHomeLists()
            }
        }
    }

    fun loginSeries(email: String, password: CharArray) {
        if (actionBusy) {
            password.fill('\u0000')
            return
        }
        val cinekano = app as CinekanoApp
        loginFailure = null
        mutate(
            allowRealmChange = true,
            onFailure = {
                loginFailure = if (it is SeriesAccount.InvalidCredentials) {
                    tr("E-Mail-Adresse oder Passwort ist falsch.", "Email address or password is incorrect.")
                } else {
                    tr("Die Anmeldung konnte nicht bestätigt werden.", "Sign-in could not be confirmed.")
                }
            },
            block = {
                cinekano.seriesAccount.login(email.trim(), password)
                cinekano.saveSeriesSession(true)
            },
        ) {
            seriesSignedIn = true
            loadHomeLists()
            navigate("account")
            checkFeed(true)
        }
    }

    fun logoutSeries() {
        val cinekano = app as CinekanoApp
        dialog = PhoneDialog.Confirm(
            tr("Abmelden?", "Sign out?"),
            tr("Die Serien-Sitzung wird von diesem Gerät entfernt.", "This removes the series session from this device."),
        ) {
            mutate(allowRealmChange = true, block = {
                try {
                    cinekano.seriesAccount.logout()
                } catch (_: IOException) {
                    // The client clears the local session even if the server is unavailable.
                } finally {
                    cinekano.saveSeriesSession(false)
                }
            }) {
                seriesSignedIn = false
                navigate("account")
                checkFeed(true)
            }
        }
    }

    var loginFailure by mutableStateOf<String?>(null)
        private set
    var actionBusy by mutableStateOf(false)
        private set

    var calendar by mutableStateOf<Map<String, List<CalendarEpisode>>>(emptyMap())
        private set

    var calendarSelectedDay by mutableStateOf("")
        private set

    var randomBusy by mutableStateOf(false)
        private set

    private var calendarAt = 0L
    private val calendarCache = mutableMapOf<String, Pair<Long, Map<String, List<CalendarEpisode>>>>()

    var dialog by mutableStateOf<PhoneDialog?>(null)
    var revision by mutableIntStateOf(0)
        private set

    var notifications by mutableStateOf<List<SubscriptionFeed.Notice>>(emptyList())
        private set

    var started = false
    private var renderedRealm = (app as CinekanoApp).accountScopeSnapshot()
    private var epoch = 0
    private var seasonEpoch = 0
    private var feedAt = 0L
    private var feedJob: Job? = null
    private var feedRefreshQueued = false
    private val actions = PhoneAccountActions.mutex
    private val detailCache =
        object : LinkedHashMap<String, Detail>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Detail>?) =
                size > 16
        }
    val signedIn
        get() = (app as CinekanoApp).accountScopeSnapshot() != "guest"

    fun localScopeFor(catalog: String = media): String =
        ProfileStore.scope(activeProfileId, if (catalog == "anime") "guest" else "local_$catalog")

    fun playbackScope(catalog: String = media): String = localScopeFor(catalog)

    private fun notificationScope(profileId: String = activeProfileId): String =
        ProfileStore.scope(profileId, "inbox")

    fun accountSignedInFor(catalog: String = media): Boolean =
        when (catalog) {
            "anime" -> signedIn
            "series" -> seriesSignedIn
            else -> false
        }

    val accountActive
        get() = accountSignedInFor(media)

    val accountAnime
        get() = media == "anime" && accountSignedInFor("anime")

    val scope
        get() =
            if (media == "anime" && accountSignedInFor("anime")) {
                ProfileStore.scope(activeProfileId, (app as CinekanoApp).accountScopeSnapshot())
            } else {
                localScopeFor(media)
            }

    fun unreadNotificationCount(): Int {
        @Suppress("UNUSED_VARIABLE")
        val observed = revision
        return if (activeProfileId.isBlank()) 0 else SubscriptionFeed(app, notificationScope()).unread()
    }

    fun nextDefaultProfileName(): String = ProfileStore.nextDefaultName(app)

    fun nextDefaultProfileAvatar(): ProfileAvatar = ProfileStore.nextDefaultAvatar(app)

    var showReturnedProfileMenu by mutableStateOf(false)
        private set
    private var profileMenuReturnRoute: String? = null

    fun dismissReturnedProfileMenu() {
        showReturnedProfileMenu = false
    }

    fun openProfiles(returnRoute: String = route, fromMenu: Boolean = false) {
        profileMenuReturnRoute = returnRoute.takeIf { fromMenu }
        profileReturnRoute = if (returnRoute in listOf("profiles", "editProfile", "createProfile")) rootRoute else returnRoute
        navigate("profiles")
    }

    fun openEditProfile(profileId: String = activeProfileId, returnRoute: String = route, fromMenu: Boolean = false) {
        if (fromMenu) profileMenuReturnRoute = returnRoute
        if (profileId.isBlank()) return
        if (returnRoute !in listOf("editProfile", "createProfile")) {
            profileReturnRoute = returnRoute
        }
        editingProfileId = profileId
        navigate("editProfile")
    }

    fun openCreateProfile(returnRoute: String = route) {
        if (returnRoute !in listOf("editProfile", "createProfile")) {
            profileReturnRoute = returnRoute
        }
        editingProfileId = null
        navigate("createProfile")
    }

    fun finishOnboardingWithProfile(id: String) {
        if (actionBusy) return
        onboardingProfileChooser = false
        if (id == activeProfileId) {
            navigate(rootRoute)
            checkFeed(true)
        } else {
            val selected = ProfileStore.select(app, id) ?: return
            resetStateForProfile(selected.id, targetRoute = "home")
        }
    }

    fun createProfile(name: String, avatarId: String) {
        if (actionBusy) return
        val created = ProfileStore.create(app, name, avatarId)
        resetStateForProfile(created.id, targetRoute = "home")
    }

    fun updateProfile(id: String, name: String, avatarId: String) {
        ProfileStore.update(app, id, name, avatarId)
        profiles = ProfileStore.all(app)
        activeProfile = ProfileStore.active(app)
        revision++
        back()
    }

    fun switchProfile(id: String) {
        if (actionBusy) return
        if (onboardingProfileChooser) {
            finishOnboardingWithProfile(id)
            return
        }
        if (id == activeProfileId) {
            navigate(rootRoute)
            return
        }
        val selected = ProfileStore.select(app, id) ?: return
        resetStateForProfile(selected.id)
    }

    fun deleteProfile(id: String) {
        if (actionBusy || id == activeProfileId) return
        val target = ProfileStore.byId(app, id) ?: return
        dialog = PhoneDialog.Confirm(
            tr("Profil löschen?", "Delete profile?"),
            tr(
                "„${target.name}“ und alle zugehörigen Einstellungen, Logins, Sammlungen und Verläufe werden entfernt.",
                "\"${target.name}\" and all of its settings, logins, collections, and watch history will be removed.",
            ),
        ) delete@{
            if (!ProfileStore.delete(app, id)) return@delete
            profiles = ProfileStore.all(app)
            activeProfile = ProfileStore.active(app)
            revision++
            if (route == "editProfile" && editingProfileId == id) {
                editingProfileId = null
                navigate("profiles")
            }
        }
    }

    private fun resetStateForProfile(profileId: String, targetRoute: String = "home") {
        tvBackPages.clear()
        profileMenuReturnRoute = null
        showReturnedProfileMenu = false
        epoch++
        seasonEpoch++
        searchEpoch++
        searchJob?.cancel()
        movieIndexJob?.cancel()
        movieIndexEpoch++
        feedAt = 0L
        feedJob?.cancel()
        feedJob = null
        feedRefreshQueued = false
        busy = false
        failure = null
        loginFailure = null
        dialog = null

        (app as CinekanoApp).switchProfile(profileId)
        seriesSignedIn = (app as CinekanoApp).hasSeriesSession
        profiles = ProfileStore.all(app)
        activeProfile = ProfileStore.active(app)
        if (profileId.isBlank()) {
            onboardingProfileChooser = false
        }

        phoneBrand = PhoneBrand.read(app)
        loadLanguage(profileId)
        site.language(if (en) "en" else "de")
        preferredTrack = prefs(profileId).getString("videoLanguage", "en") ?: "en"
        videoQuality = prefs(profileId).getInt("videoHeight", 0)
        coverTilt = prefs(profileId).getBoolean("coverTilt", true)
        homeCollectionRevision++

        communityModels.clear()
        selections.clear()
        renderedRealm = (app as CinekanoApp).accountScopeSnapshot()
        media = "anime"
        remoteSeriesCollections = false
        origin = "home"
        feed = "calendar"
        kind = "watchlist"
        query = ""
        searchTerm = ""
        selectedGenre = ""
        savedGenres.clear()
        savedQueries.clear()
        home = null
        catalog = emptyList()
        genres = emptyList()
        catalogNext = ""
        history = emptyList()
        historyLoading = false
        historyError = false
        followedItems = emptyList()
        libraryItems = emptyList()
        homeWatchlist = emptyList()
        homeSubscriptions = emptyList()
        localWatchlistItems = emptyList()
        localFollowedItems = emptyList()
        collections = emptyList()
        collection = null
        nextPage = ""
        detail = null
        detailUrl = ""
        seasons = emptyList()
        seasonScreen = null
        pendingSeason = ""
        watchlisted = false
        following = false
        calendar = emptyMap()
        calendarAt = 0L
        calendarSelectedDay = ""
        calendarCache.clear()
        notifications = emptyList()
        detailCache.clear()
        featuredInfo.clear()
        featuredRequests.clear()
        movieIndexes.clear()
        shown = 48
        heroIndex = 0
        editingProfileId = null
        revision++

        if (profileId.isNotBlank()) {
            navigate(targetRoute)
            if (!onboardingProfileChooser && targetRoute == "home") {
                checkFeed(true)
            }
        } else {
            route = "home"
        }
    }

    val app: Application
        get() = getApplication()

    fun tr(de: String, english: String) = AppLanguage.text(de, english)

    private var homeListsRequest = 0L

    init {
        site.language(if (en) "en" else "de")
    }

    fun restore(state: Bundle?) {
        if (activeProfile == null) {
            route = "home"
            return
        }
        if (state == null) {
            navigate("home")
            return
        }
        media = state.getString("media", "anime")
        origin = state.getString("origin", "home")
        query = state.getString("query", "")
        searchTerm = query
        kind = state.getString("kind", "watchlist")
        when (val target = state.getString("route", "home")) {
            "community" -> browseCommunity(state.getBoolean("savedOnly"))
            "shelf" -> navigate(rootRoute)
            "detail" -> {
                openDetail(state.getString("detail", ""))
                val seasonUrl = state.getString("seasonScreen")
                if (seasonUrl != null) {
                    seasonScreen = Link(state.getString("seasonTitle", ""), seasonUrl)
                }
            }
            "collection" -> {
                val id = state.getLong("collectionId", 0)
                if (id != 0L) {
                    openCollection(AnimeCollection(id, state.getString("collectionTitle", ""), 0))
                } else {
                    navigate("library")
                }
            }
            else -> navigate(target)
        }
    }

    fun save(out: Bundle) {
        out.putString("route", route)
        out.putString("media", media)
        out.putString("origin", origin)
        out.putString("detail", seasonScreen?.url ?: detailUrl)
        seasonScreen?.let {
            out.putString("seasonScreen", it.url)
            out.putString("seasonTitle", it.title)
        }
        out.putString("query", query)
        out.putString("kind", kind)
        if (route == "community") out.putBoolean("savedOnly", community.savedOnly)
        collection?.let {
            out.putLong("collectionId", it.id)
            out.putString("collectionTitle", it.title)
        }
    }

    private fun message(e: Exception): String = when {
        generateSequence<Throwable>(e) { it.cause }.any { it is UnknownHostException } -> tr(
            "Der Dienst ist gerade nicht erreichbar. Prüfe deine Internet- oder VPN-Verbindung.",
            "The service is currently unreachable. Check your internet or VPN connection.",
        )
        en -> tr("Anfrage fehlgeschlagen.", "The request could not be completed. Check your connection or sign in again.")
        else -> e.uiMessageOr("Der Dienst ist gerade nicht erreichbar. Bitte versuche es erneut.")
    }

    private fun <T> load(block: () -> T, done: (T) -> Unit) {
        val ticket = ++epoch
        val realm = scope
        val sourceId = media
        busy = true
        failure = null
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { block() }
                if (ticket == epoch) {
                    if (sourceId != media) return@launch
                    if (sourceId == "anime" && realm != scope) {
                        clearPrivate()
                        busy = false
                        notice = tr("Deine Anmeldung hat sich geändert.", "Your sign-in has changed.")
                        navigate("account")
                    } else {
                        busy = false
                        done(result)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (ticket == epoch) {
                    busy = false
                    failure = message(error)
                }
            }
        }
    }

    fun <T> mutate(
        allowRealmChange: Boolean = false,
        onFailure: (Exception) -> Unit = { notice = message(it) },
        block: () -> T,
        done: (T) -> Unit,
    ) {
        if (actionBusy) return
        actionBusy = true
        val page = epoch
        val realm = (app as CinekanoApp).accountScopeSnapshot()
        viewModelScope.launch {
            try {
                val result =
                    actions.withLock {
                        withContext(Dispatchers.IO) {
                            if (!allowRealmChange && realm != (app as CinekanoApp).accountScopeSnapshot()) {
                                throw IOException("Das Konto wurde gewechselt.")
                            }
                            block()
                        }
                    }
                if (allowRealmChange && realm != (app as CinekanoApp).accountScopeSnapshot()) {
                    clearPrivate()
                }
                if (page == epoch) {
                    if (allowRealmChange || realm == (app as CinekanoApp).accountScopeSnapshot()) {
                        revision++
                        done(result)
                    } else {
                        clearPrivate()
                        navigate("account")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (page == epoch) onFailure(error)
            } finally {
                actionBusy = false
            }
        }
    }

    private fun clearPrivate() {
        selections.clear()
        renderedRealm = (app as CinekanoApp).accountScopeSnapshot()
        history = emptyList()
        followedItems = emptyList()
        libraryItems = emptyList()
        homeWatchlist = emptyList()
        homeSubscriptions = emptyList()
        collections = emptyList()
        notifications =
            if (activeProfileId.isBlank()) emptyList()
            else SubscriptionFeed(app, notificationScope()).notices()
        collection = null
        nextPage = ""
        watchlisted = false
        following = false
        detailCache.clear()
        detail = null
        revision++
    }

    private data class TvBackPage(
        val route: String, val media: String, val kind: String, val feed: String,
        val collection: AnimeCollection?, val localCollections: Boolean, val remoteCollections: Boolean,
    )

    private fun recordTvPage(destination: String?) {
        if (!isTvDevice(app) || returningToTvPage || route == destination || route == "detail" ||
            destination in listOf("profiles", "editProfile", "createProfile") ||
            route in listOf("profiles", "editProfile", "createProfile")) return
        val current = TvBackPage(route, media, kind, feed, collection, forceLocalCollections, remoteSeriesCollections)
        val last = tvBackPages.lastOrNull()
        if (last == null || last.route != current.route || last.media != current.media) {
            tvBackPages.addLast(current)
        }
        if (tvBackPages.size > 30) tvBackPages.removeFirst()
    }
    private val tvBackPages = ArrayDeque<TvBackPage>()
    private var returningToTvPage = false
    var tvReturnFocus by mutableStateOf(false)

    var tvEntryGeneration by mutableIntStateOf(0)
        private set
    var tvEntryTarget by mutableStateOf<String?>(null)
        private set

    fun navigateFromTvRail(target: String) {
        if (target == "discover") {
            feed = if (media == "movies") "recommendations" else "calendar"
            calendarSelectedDay = ""
        }
        navigate(if (target == "home") rootRoute else target)
        requestTvEntry(target)
    }

    fun requestTvEntry(target: String) {
        tvEntryGeneration++
        tvEntryTarget = target
    }

    fun completeTvEntry() {
        tvEntryTarget = null
    }

    fun navigate(destination: String?) {
        tvEntryTarget = null
        val dest =
            when (destination) {
                null,
                "anime" -> "home"
                "settings" -> "account"
                else -> destination
            }
        recordTvPage(dest)
        epoch++
        seasonEpoch++
        searchEpoch++
        searchJob?.cancel()
        pendingSeason = ""
        busy = false
        failure = null
        loginFailure = null
        dialog = null
        savedQueries[media] = query
        val previousMedia = media
        if (dest == "home") media = "anime"
        else if (dest == "movies" || dest == "series") media = dest
        if (previousMedia != media) {
            forceLocalCollections = false
            remoteSeriesCollections = false
            kind = "watchlist"
            collection = null
            collections = emptyList()
            feed = if (media == "movies") "recommendations" else "calendar"
            val cachedCal = calendarCache[media]
            calendar = cachedCal?.second ?: emptyMap()
            calendarAt = cachedCal?.first ?: 0L
            calendarSelectedDay = ""
            movieIndexJob?.cancel()
            movieIndexEpoch++
            searchLoading = false
            searchError = false
            shown = 48
            home = null
            catalog = emptyList()
            query = savedQueries[media].orEmpty()
            searchTerm = query
            selectedGenre = savedGenres[media].orEmpty()
            genres = emptyList()
            catalogNext = ""
            detail = null
            seasons = emptyList()
            heroIndex = 0
        }
        seasonScreen = null
        route = dest
        when (dest) {
            "home",
            "movies",
            "series" -> loadHome(false)
            "discover" ->
                when {
                    feed == "watched" -> loadHistory()
                    media == "anime" || media == "series" -> {
                        if (feed != "calendar") feed = "calendar"
                        loadCalendar(false)
                    }
                    else -> loadHome(false)
                }
            "search" -> {
                loadCatalog(false)
                loadGenres()
            }
            "library" -> loadFavorites()
            "localLibrary" -> {
                val localScope = localScopeFor(media)
                localWatchlistItems = Library(app, localScope, false).all()
                localFollowedItems = Library(app, localScope, true).all()
            }
            "listAll" -> loadLibrary()
            "collection" -> collection?.let { openCollection(it) }
            "calendar" -> loadCalendar(true)
            "notifications" -> {
                readNotificationInbox()
                checkFeed(false)
            }
        }
    }

    private var detailListsChanged = false
    internal var closeFlight: (() -> Unit)? = null

    // Returning to a retained grid must not restart pagination from the first page.
    internal fun finishFlight() {
        if (route != "detail") return
        if (detailListsChanged && origin in setOf("collection", "listAll", "localListAll", "library", "localLibrary")) {
            back()
        } else {
            epoch++
            seasonEpoch++
            busy = false
            failure = null
            route = origin
        }
    }

    fun back(): Boolean {
        if (dialog != null) {
            dialog = null
            return true
        }
        if (activeProfile == null) {
            return false
        }
        if (onboardingProfileChooser) {
            if (route == "editProfile" || route == "createProfile") {
                editingProfileId = null
                navigate("profiles")
                return true
            }
            return false
        }
        val menuOrigin = profileMenuReturnRoute
        if (menuOrigin != null && (route == "profiles" || (route == "editProfile" && profileReturnRoute != "profiles"))) {
            profileMenuReturnRoute = null
            editingProfileId = null
            returningToTvPage = true
            try {
                navigate(menuOrigin)
            } finally {
                returningToTvPage = false
            }
            showReturnedProfileMenu = true
            return true
        }
        if (route == "editProfile" || route == "createProfile") {
            editingProfileId = null
            val target = if (profileReturnRoute in listOf("editProfile", "createProfile")) rootRoute else profileReturnRoute
            navigate(target)
            return true
        }
        if (route == "profiles") {
            val target = if (profileReturnRoute in listOf("profiles", "editProfile", "createProfile")) rootRoute else profileReturnRoute
            navigate(target)
            return true
        }
        if (isTvDevice(app) && route != "detail") {
            if (route == "community" && community.close()) {
                tvReturnFocus = true
                return true
            }
            val previous = tvBackPages.removeLastOrNull()
            if (previous != null) {
                returningToTvPage = true
                try {
                    if (media != previous.media) {
                        navigate(if (previous.media == "anime") "home" else previous.media)
                    }
                    kind = previous.kind
                    feed = previous.feed
                    collection = previous.collection
                    forceLocalCollections = previous.localCollections
                    remoteSeriesCollections = previous.remoteCollections
                    navigate(previous.route)
                    tvReturnFocus = true
                } finally {
                    returningToTvPage = false
                }
                return true
            }
        }
        if (route == "community") {
            if (!community.close()) navigate("library")
            return true
        }
        if (route == "detail") {
            if (isTvDevice(app) && seasonScreen == null) tvReturnFocus = true
            if (seasonScreen != null) {
                extraSeason = null
                seasonScreen = null
                pendingSeason = ""
                seasonEpoch++
                return true
            }
            closeFlight?.let { it(); return true }
            if (origin == "collection" && collection != null) {
                openCollection(collection!!)
                return true
            }
            if (origin in setOf("home", "movies", "series", "shelf", "search", "discover")) {
                finishFlight()
                return true
            }
            navigate(if (origin == "detail") "home" else origin)
            return true
        }
        if (route == "login" || route == "aniworld" || route == "seriesAccount") {
            navigate("account")
            return true
        }
        if (route == "localListAll") {
            navigate("localLibrary")
            return true
        }
        if (route == "localLibrary") {
            navigate("library")
            return true
        }
        if (route == "listAll") {
            navigate("library")
            return true
        }
        if (route == "collection") {
            openLibrary("collections", seriesCollections = remoteSeriesCollections, localCollections = forceLocalCollections)
            return true
        }
        val root = if (media == "anime") "home" else media
        if (route != root) {
            navigate(root)
            return true
        }
        return false
    }

    fun refresh() {
        when (route) {
            "home",
            "movies",
            "series" -> loadHome(true)
            "discover" ->
                if ((media == "anime" || media == "series") && feed != "watched") loadCalendar(true)
                else selectFeed(feed)
            "search" -> loadCatalog(true)
            "library" -> loadFavorites()
            "listAll" -> loadLibrary()
            "detail" -> openDetail(detailUrl)
            else -> navigate(route)
        }
    }

    var refreshing by mutableStateOf(false)
        private set

    fun reloadAll() {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            try {
                val sourceId = media
                val selected = source
                val result = withContext(Dispatchers.IO) {
                    if (sourceId == "anime") site.catalog(true)
                    selected.home(true)
                }
                if (media == sourceId) home = result
                checkFeed(true)
                notice = tr("Aktualisiert", "Updated")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                notice = message(error)
            } finally {
                refreshing = false
            }
        }
    }

    val categoryArtwork = mutableStateMapOf<String, String>()
    var feed by mutableStateOf("calendar")
        private set

    fun selectFeed(value: String) {
        feed = value
        if (value == "calendar") calendarSelectedDay = ""
        navigate("discover")
    }

    fun selectCalendarDay(day: String) {
        calendarSelectedDay = day
    }

    private fun loadCalendar(force: Boolean) {
        val sourceId = media
        val selected = source
        val cached = calendarCache[sourceId]
        val currentCal = if (calendar.isNotEmpty()) calendar else cached?.second.orEmpty()
        val currentAt = if (calendar.isNotEmpty()) calendarAt else cached?.first ?: 0L
        val now = SystemClock.elapsedRealtime()
        if (!force && currentCal.isNotEmpty() && now - currentAt < 300_000L) {
            calendar = currentCal
            calendarAt = currentAt
            return
        }
        if (currentCal.isEmpty() || force) {
            load({ selected.calendar() }) {
                val ts = SystemClock.elapsedRealtime()
                calendarCache[sourceId] = ts to it
                if (media == sourceId) {
                    calendar = it
                    calendarAt = ts
                }
            }
        } else {
            calendar = currentCal
            calendarAt = currentAt
            val page = epoch
            viewModelScope.launch {
                try {
                    val result = withContext(Dispatchers.IO) { selected.calendar() }
                    val ts = SystemClock.elapsedRealtime()
                    calendarCache[sourceId] = ts to result
                    if (page == epoch && media == sourceId) {
                        calendar = result
                        calendarAt = ts
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                }
            }
        }
    }

    fun openRandomTitle(open: (String) -> Unit = ::openDetail) {
        if (randomBusy) return
        val sourceId = media
        val current = source
        val page = epoch
        val cachedHome = home?.shelves?.flatMap { it.items }.orEmpty()
        randomBusy = true
        viewModelScope.launch {
            try {
                val pool = withContext(Dispatchers.IO) {
                    val items = when (sourceId) {
                        "anime" -> site.catalog(false)
                        else -> try {
                            current.browse("", "").items.ifEmpty { cachedHome }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            cachedHome
                        }
                    }
                    items.distinctBy { ContentIds.seriesKey(it.url) }
                }
                if (sourceId != media || page != epoch) return@launch
                val currentKey = ContentIds.seriesKey(detailUrl)
                val candidates = if (pool.size > 1 && currentKey.isNotBlank()) {
                    pool.filter { ContentIds.seriesKey(it.url) != currentKey }.ifEmpty { pool }
                } else {
                    pool
                }
                val picked = candidates.randomOrNull()
                if (picked != null && picked.url.isNotBlank()) {
                    open(picked.url)
                } else {
                    notice = tr("Gerade kein Zufallstitel gefunden.", "No random title found right now.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (sourceId == media && page == epoch) notice = message(error)
            } finally {
                randomBusy = false
            }
        }
    }

    var seasonShelf by mutableStateOf<List<Anime>?>(null)
        private set

    fun showAnimeSeason(title: String, items: List<Anime>) {
        seasonShelf = items
        shelfTitle = title
        navigate("shelf")
        if (isTvDevice(app)) requestTvEntry("shelf")
    }

    private val seasonalMatches = mutableMapOf<String, Anime>()
    private var openedMalItem: Anime? = null

    fun openSeasonalAnime(item: Anime) {
        if (media != "anime") return
        val parent = AnimeFranchise.cachedParent(item.url)
        if (parent != null && parent.url != item.url) {
            if (AnimeSeasons.isSeasonItem(parent)) openSeasonalAnime(parent) else openDetail(parent.url)
            return
        }
        if (route != "detail") origin = route
        detailListsChanged = false
        seasonScreen = null
        seasons = emptyList()
        seasonEpoch++
        pendingSeason = ""
        detailUrl = item.url
        openedMalItem = item
        detail = null
        route = "detail"
        val cached = catalog
        val knownSeason = AnimePlaybackCatalogue.localSeasonForMal(item.url)
        load({
            val cachedPool = site.cachedCatalogue() + cached
            fun knownTitle(slug: String): Anime {
                val url = "${SiteParser.BASE}/anime/$slug"
                return cachedPool.firstOrNull { ContentIds.seriesKey(it.url) == url }
                    ?: item.copy(url = url)
            }
            if (knownSeason != null) {
                val match = knownTitle(knownSeason.first)
                return@load Triple(match, match.url + "/staffel-${knownSeason.second}", true)
            }
            AnimePlaybackCatalogue.canonicalSlug(item.url)?.let { slug ->
                val match = knownTitle(slug)
                return@load Triple(match, match.url, false)
            }
            fun direct(match: Anime) = Triple(match, match.url, true)
            AnimeSeasons.match(item, cachedPool)?.let { return@load direct(it) }

            val suggestions = runCatching { site.suggestTitles(item.title) }
            AnimeSeasons.match(item, suggestions.getOrDefault(emptyList()))?.let { return@load direct(it) }
            SeasonEnglishTitle.matchAlias(item)?.takeUnless { it.equals(item.title, ignoreCase = true) }?.let { english ->
                val localized = runCatching { site.suggestTitles(english) }.getOrDefault(emptyList())
                AnimeSeasons.match(item, localized)?.let { return@load direct(it) }
            }

            var related = item
            val visited = mutableSetOf(item.url)
            for (step in 1..2) {
                val earlier = runCatching { AnimeSeasons.televisionPrequels(related) }
                    .getOrDefault(emptyList()).singleOrNull() ?: break
                if (!visited.add(earlier.url)) break
                val linked = AnimePlaybackCatalogue.localSeasonForMal(earlier.url)
                if (linked != null) {
                    val match = knownTitle(linked.first)
                    return@load Triple(match, match.url + "/staffel-${linked.second}", false)
                }
                val previous = AnimeSeasons.match(earlier, cachedPool) ?: runCatching {
                    AnimeSeasons.match(earlier, site.suggestTitles(earlier.title))
                }.getOrNull()
                if (previous != null) return@load Triple(previous, previous.url, false)
                related = earlier
            }

            val catalogue = if (cachedPool.isEmpty()) runCatching { site.catalog(false) } else Result.success(cachedPool)
            val pool = catalogue.getOrDefault(emptyList())
            val match = AnimeSeasons.match(item, pool)
            if (match != null) direct(match)
            else if (runCatching { AnimePlaybackCatalogue.supplementalDetail(item) }.getOrNull() != null) null
            else if (catalogue.isFailure && suggestions.isFailure && pool.isEmpty()) {
                throw (suggestions.exceptionOrNull() ?: IOException("Catalogue unavailable"))
            } else null
        }) { result ->
            if (result != null) {
                val (match, target, sameEntry) = result
                var migrated = false
                for (follow in if (sameEntry) listOf(false, true) else emptyList()) {
                    val library = Library(app, localScopeFor(media), follow)
                    if (library.contains(item.url)) {
                        library.set(match, true)
                        if (library.contains(match.url)) {
                            library.set(item, false)
                            migrated = true
                        }
                    }
                }
                if (migrated) loadHomeLists()
                if (sameEntry && knownSeason == null) AnimePlaybackCatalogue.bindSeason(match.url, item.url, item.title)
                if (sameEntry) {
                    seasonalMatches[ContentIds.seriesKey(match.url)] = match.copy(
                        aliases = listOf(match.aliases, item.title, item.aliases).joinToString("|"))
                }
                openDetail(target)
            } else {
                detail = AnimePlaybackCatalogue.cachedSupplementalDetail(item) ?: Detail(item, emptyList(), emptyList())
                route = "detail"
                loadMembership(item)
            }
        }
    }

    var shelfIndex by mutableIntStateOf(0)
    var shelfTitle by mutableStateOf("")

    fun showShelf(index: Int, title: String) {
        seasonShelf = null
        shelfIndex = index
        shelfTitle = title
        navigate("shelf")
    }

    private fun loadHome(force: Boolean) {
        val selected = source
        loadHomeLists()
        load({ selected.home(force) }) {
            home = it
            it.featured.firstOrNull()?.let { item ->
                categoryArtwork[media] = item.backdrop.ifBlank { item.poster }
            }
            if (accountActive) loadHistory()
        }
    }

    private fun loadHomeLists() {
        val request = ++homeListsRequest
        val sourceId = media
        val profile = activeProfileId
        val localScope = localScopeFor(sourceId)
        homeWatchlist = Library(app, localScope, false).all()
        homeSubscriptions = if (sourceId == "movies") emptyList() else Library(app, localScope, true).all()
        if (!accountSignedInFor(sourceId)) return
        val realm = accountSnapshot()
        val seriesAccount = (app as CinekanoApp).seriesAccount
        viewModelScope.launch {
            try {
                val (watchlist, subscribed) = withContext(Dispatchers.IO) {
                    if (sourceId == "series") {
                        seriesAccount.listItems("watchlist") to seriesAccount.listItems("subscribed")
                    } else {
                        site.accountList("watchlist", "", null).items to
                            site.accountList("subscribed", "", null).items
                    }
                }
                if (request == homeListsRequest && profile == activeProfileId && sourceId == media &&
                    accountSignedInFor(sourceId) && realm == accountSnapshot()) {
                    homeWatchlist = watchlist + Library(app, localScope).all().filter(AnimeSeasons::isSeasonItem)
                    homeSubscriptions = subscribed + Library(app, localScope, true).all().filter(AnimeSeasons::isSeasonItem)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                // Keep the local lists visible while the account service is unavailable.
            }
        }
    }

    private fun loadHistory() {
        history = emptyList()
        historyError = false
        if (!accountActive) {
            historyLoading = false
            return
        }
        historyLoading = true
        val page = epoch
        val catalog = media
        val profile = activeProfileId
        val realm = scope
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { accountPage(catalog, "watch-history") }
                if (page == epoch && profile == activeProfileId && realm == scope) {
                    history = result.items.distinctBy { ContentIds.seriesKey(it.url) }.take(12)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (page == epoch) historyError = true
            } finally {
                if (page == epoch) historyLoading = false
            }
        }
    }

    private fun accountPage(catalog: String, kind: String, next: String? = null) =
        if (catalog == "series") (app as CinekanoApp).seriesAccount.accountList(kind, next)
        else site.accountList(kind, "", next)

    val featuredInfo = mutableStateMapOf<String, Anime>()
    private val featuredRequests = mutableSetOf<String>()

    fun prepareFeatured(anime: Anime) {
        if (!featuredRequests.add(anime.url)) return
        val selected = source
        viewModelScope.launch {
            try {
                val item = withContext(Dispatchers.IO) { selected.detail(anime.url).anime }
                featuredInfo[anime.url] = item
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                featuredRequests.remove(anime.url)
            }
        }
    }

    fun changeQuery(value: String) {
        query = value
        shown = 48
        searchJob?.cancel()
        malJob?.cancel()
        supplementalSearchJob?.cancel()
        searchEpoch++
        if (media == "movies") {
            searchTerm = value
            return
        }
        searchJob = viewModelScope.launch {
            delay(300)
            searchTerm = value
            if (media == "series" || (media == "anime" && selectedGenre.isNotBlank())) {
                searchRemote(false)
            } else if (media == "anime") {
                loadMalCatalogue()
            }
        }
    }

    private fun loadMalCatalogue() {
        malJob?.cancel()
        val term = searchTerm
        malJob = viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                if (term.isBlank()) {
                    val current = AnimeSeasons.current()
                    listOf(current, AnimeSeasons.next(current)).flatMap { season ->
                        runCatching { AnimeSeasons.load(season) }.getOrElse { AnimeSeasons.cached(season) }
                    }
                } else {
                    runCatching { AnimeSeasons.search(term) }.getOrDefault(emptyList())
                }
            }
            if (media == "anime" && route == "search" && selectedGenre.isBlank() && searchTerm == term) {
                malSearch = term to items
                checkSupplementalSearch()
            }
        }
    }

    private fun checkSupplementalSearch() {
        supplementalSearchJob?.cancel()
        val term = searchTerm
        if (media != "anime" || route != "search" || selectedGenre.isNotBlank() ||
            term.trim().length < 3 || malSearch.first != term) return
        val items = AnimeSeasons.combine(catalog, malSearch.second, term).filter(AnimeSeasons::isSeasonItem)
        supplementalSearchTerm = term
        supplementalIds = emptySet()
        franchiseSearchParents = emptyMap()
        val primary = catalog
        supplementalSearchJob = viewModelScope.launch {
            val slots = Semaphore(2)
            items.map { item ->
                async {
                    val id = SupplementalAnimeIds.malId(item.url) ?: return@async
                    val result = slots.withPermit {
                        try {
                            SeasonEnglishTitle.displayTitle(item)
                            runInterruptible(Dispatchers.IO) {
                                val canonical = AnimeSeasons.match(item, primary)
                                if (canonical != null) return@runInterruptible canonical
                                val parent = runCatching { AnimeFranchise.parent(item) }.getOrNull()
                                val linked = parent?.let { original ->
                                    val slug = AnimePlaybackCatalogue.canonicalSlug(original.url)
                                    primary.firstOrNull { candidate ->
                                        slug != null && ContentIds.seriesKey(candidate.url).substringAfterLast('/') == slug
                                    } ?: AnimeSeasons.match(original, primary)
                                }
                                if (linked != null) {
                                    AnimeFranchise.rememberParent(item, linked)
                                    return@runInterruptible linked
                                }
                                if (AnimePlaybackCatalogue.supplementalDetail(item) == null) return@runInterruptible null
                                if (parent != null) AnimeFranchise.rememberParent(item, parent)
                                parent ?: item
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (result != null && media == "anime" && route == "search" && searchTerm == term &&
                        selectedGenre.isBlank()) {
                        supplementalIds = supplementalIds + id + listOfNotNull(SupplementalAnimeIds.malId(result.url))
                        if (result.url != item.url) {
                            franchiseSearchParents = franchiseSearchParents + (id to result)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private fun loadCatalog(force: Boolean) {
        if (media == "anime") loadComingAnimeForSearch()
        if (media == "movies") {
            loadMovieIndex(force)
            return
        }
        if (media == "anime" && selectedGenre.isBlank()) {
            catalogNext = ""
            animeIndexJob?.cancel()
            searchLoading = true
            searchError = false
            animeIndexJob = viewModelScope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { site.catalog(force) } }
                if (media == "anime" && route == "search" && selectedGenre.isBlank()) {
                    result.onSuccess { catalog = it }.onFailure { searchError = catalog.isEmpty() }
                    searchLoading = false
                    checkSupplementalSearch()
                }
            }
            loadMalCatalogue()
        } else {
            animeIndexJob?.cancel()
            searchRemote(false)
        }
    }

    private data class MovieIndex(val items: List<Anime>, val next: String, val pages: Set<String>)
    private val movieIndexes = mutableMapOf<String, MovieIndex>()
    private var movieIndexEpoch = 0
    private var movieIndexJob: Job? = null

    private val moviePages = mutableSetOf<String>()
    private var movieGenre: String? = null

    private fun loadMovieIndex(force: Boolean = false, append: Boolean = false) {
        if (append && (searchLoading || catalogNext.isBlank())) return
        movieIndexJob?.cancel()
        val genre = selectedGenre
        val selected = source
        val request = ++movieIndexEpoch
        val next = if (append) catalogNext else ""
        if (!append) {
            moviePages.clear()
            catalogNext = ""
            if (movieGenre != genre) catalog = emptyList()
            movieGenre = genre
            if (!force) movieIndexes[genre]?.let {
                catalog = it.items
                catalogNext = it.next
                moviePages.addAll(it.pages)
                searchLoading = false
                searchError = false
                return
            }
        }
        searchLoading = true
        searchError = false
        movieIndexJob = viewModelScope.launch {
            val disk = MovieIndexStore(app, genre)
            try {
                if (!append && !force) {
                    val stored = withContext(Dispatchers.IO) { disk.read() }
                    if (stored != null && stored.second && request == movieIndexEpoch) {
                        catalog = stored.first
                        movieIndexes[genre] = MovieIndex(catalog, "", emptySet())
                        return@launch
                    }
                }
                val page = fetchMoviePage(next, moviePages) { selected.browse("", next, genre) }
                if (request != movieIndexEpoch || media != "movies") return@launch
                val previous = if (append) catalog else emptyList()
                val updated = withContext(Dispatchers.Default) {
                    (previous + page.items).distinctBy { ContentIds.seriesKey(it.url).ifBlank { it.url } }
                }
                if (request != movieIndexEpoch || media != "movies") return@launch
                moviePages.add(next)
                catalog = updated
                // A page can overlap completely with the preceding one and still have a successor.
                catalogNext = page.nextUrl
                movieIndexes[genre] = MovieIndex(updated, catalogNext, moviePages.toSet())
                if (catalogNext.isBlank()) {
                    withContext(Dispatchers.IO) { disk.write(updated) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (request == movieIndexEpoch) searchError = true
            } finally {
                if (request == movieIndexEpoch) searchLoading = false
            }
        }
    }

    fun retrySearch() {
        if (media == "movies") loadMovieIndex(force = true, append = catalogNext.isNotBlank())
        else refresh()
    }

    fun moreCatalog() {
        when {
            media == "movies" && shown >= matches.size -> loadMovieIndex(append = true)
            media == "movies" || (media == "anime" && selectedGenre.isBlank()) || shown < catalog.size -> shown += 48
            else -> searchRemote(true)
        }
    }

    private fun searchRemote(append: Boolean) {
        if (append && (searchLoading || catalogNext.isBlank())) return
        val request = ++searchEpoch
        val sourceId = media
        val selected = source
        val term = query
        val genre = selectedGenre
        val next = if (append) catalogNext else ""
        searchLoading = true
        searchError = false
        if (!append) {
            catalog = emptyList()
            catalogNext = ""
        }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { selected.browse(term, next, genre) }
                if (request == searchEpoch && media == sourceId && route == "search") {
                    catalog = (if (append) catalog + page.items else page.items).distinctBy {
                        ContentIds.seriesKey(it.url)
                    }
                    catalogNext = page.nextUrl
                    shown = if (append) catalog.size else minOf(48, catalog.size)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (request == searchEpoch) searchError = true
            } finally {
                if (request == searchEpoch) searchLoading = false
            }
        }
    }

    fun openLibrary(value: String, seriesCollections: Boolean = false, localCollections: Boolean = false) {
        recordTvPage("listAll")
        kind = value
        remoteSeriesCollections = seriesCollections
        forceLocalCollections = localCollections
        navigate("listAll")
    }

    fun openSeriesLibrary(value: String) {
        if (media != "series") navigate("series")
        openLibrary(value, seriesCollections = value == "collections")
    }

    fun openWatchedHistory(catalog: String) {
        if (media != catalog) navigate(if (catalog == "series") "series" else "home")
        feed = "watched"
        navigate("discover")
    }

    fun openAniWorldLibrary(value: String) {
        if (media != "anime") {
            media = "anime"
            kind = "watchlist"
            collection = null
            collections = emptyList()
            feed = "calendar"
            val cachedCal = calendarCache["anime"]
            calendar = cachedCal?.second ?: emptyMap()
            calendarAt = cachedCal?.first ?: 0L
            calendarSelectedDay = ""
            movieIndexJob?.cancel()
            movieIndexEpoch++
            searchLoading = false
            searchError = false
            shown = 48
            home = null
            catalog = emptyList()
            query = savedQueries[media].orEmpty()
            searchTerm = query
            selectedGenre = savedGenres[media].orEmpty()
            genres = emptyList()
            catalogNext = ""
            detail = null
            seasons = emptyList()
            heroIndex = 0
        }
        openLibrary(value)
    }

    fun openLocalLibrary(value: String? = null) {
        recordTvPage(if (value == null) "localLibrary" else "localListAll")
        val localScope = localScopeFor(media)
        localWatchlistItems = Library(app, localScope, false).all()
        localFollowedItems = Library(app, localScope, true).all()
        if (value == null) {
            navigate("localLibrary")
        } else {
            kind = value
            libraryItems = if (value == "subscribed") localFollowedItems else localWatchlistItems
            nextPage = ""
            navigate("localListAll")
        }
    }

    private fun loadFavorites() {
        kind = "watchlist"
        libraryItems = emptyList()
        followedItems = emptyList()
        nextPage = ""
        val localScope = localScopeFor(media)
        localWatchlistItems = Library(app, localScope, false).all()
        localFollowedItems = Library(app, localScope, true).all()
        if (accountActive) {
            val catalog = media
            val seriesAccount = (app as CinekanoApp).seriesAccount
            load({
                if (catalog == "series") {
                    seriesAccount.listItems("watchlist") to seriesAccount.listItems("subscribed")
                } else {
                    site.accountList("watchlist", "", null).items to
                        site.accountList("subscribed", "", null).items
                }
            }) { (watchlist, followed) ->
                libraryItems = watchlist + localWatchlistItems.filter(AnimeSeasons::isSeasonItem)
                followedItems = followed + localFollowedItems.filter(AnimeSeasons::isSeasonItem)
                homeWatchlist = libraryItems
                homeSubscriptions = followedItems
            }
        } else {
            libraryItems = localWatchlistItems
            followedItems = localFollowedItems
            homeWatchlist = localWatchlistItems
            homeSubscriptions = localFollowedItems
        }
    }

    private fun loadLibrary() {
        libraryItems = emptyList()
        collections = emptyList()
        nextPage = ""
        val catalog = media
        val selectedKind = kind
        if (selectedKind == "collections") {
            val local = localCollections().all().map { it.copy(id = -it.id) }
            collections = local
            if (accountActive && !forceLocalCollections) {
                load({
                    try {
                        accountCollections(catalog) to true
                    } catch (_: IOException) {
                        emptyList<AnimeCollection>() to false
                    }
                }) { (remote, loaded) ->
                    collections = local + remote
                    if (!loaded) notice = tr("Kontosammlungen gerade nicht erreichbar.", "Account collections are unavailable.")
                }
            }
        } else if (accountActive) {
            load({ accountPage(catalog, selectedKind) }) {
                libraryItems = it.items
                nextPage = it.nextUrl
            }
        } else {
            libraryItems = Library(app, scope, selectedKind == "subscribed").all()
        }
    }

    private fun accountCollections(catalog: String): List<AnimeCollection> =
        if (catalog == "series") (app as CinekanoApp).seriesAccount.collections() else site.collections()

    fun moreLibrary() {
        val next = nextPage
        if (next.isBlank()) return
        val catalog = media
        val selectedKind = kind
        val remoteCollection = collection?.id?.takeIf { route == "collection" && catalog == "series" && it > 0 }
        mutate(block = {
            if (catalog == "series" && remoteCollection != null) {
                (app as CinekanoApp).seriesAccount.collectionItems(remoteCollection, next)
            } else {
                accountPage(catalog, selectedKind, next)
            }
        }) { page ->
            libraryItems = (libraryItems + page.items).distinctBy { ContentIds.seriesKey(it.url) }
            nextPage = page.nextUrl
        }
    }

    fun openCollection(value: AnimeCollection) {
        recordTvPage("collection")
        collection = value
        route = "collection"
        nextPage = ""
        if (value.id < 0) {
            libraryItems = localCollections().items(-value.id)
            return
        }
        if (!accountActive) {
            navigate("library")
            return
        }
        val catalog = media
        load({
            if (catalog == "series") (app as CinekanoApp).seriesAccount.collectionItems(value.id)
            else site.collectionItems(value.id)
        }) {
            libraryItems = it.items
            nextPage = it.nextUrl
        }
    }

    fun openCalendarSeries(requestedUrl: String, title: String) {
        val direct = requestedUrl.takeIf { it.isNotBlank() && source.url(it).isNotBlank() }
        if (direct != null) {
            openDetail(direct)
            return
        }
        val cleanTitle = normalizeCalendarLookupTitle(title)
        if (cleanTitle.isBlank()) return
        val sourceId = media
        val current = source
        val cachedPool = home?.shelves?.flatMap { it.items }.orEmpty() + catalog
        findCalendarSeriesMatch(cachedPool, cleanTitle)?.let { match ->
            openDetail(match.url)
            return
        }
        val page = epoch
        busy = true
        viewModelScope.launch {
            try {
                val pool =
                    withContext(Dispatchers.IO) {
                        when (sourceId) {
                            "anime" -> site.catalog(false)
                            else -> current.browse(title.trim(), "").items
                        }
                    }
                if (sourceId != media || page != epoch) return@launch
                busy = false
                val match = findCalendarSeriesMatch(pool, cleanTitle)
                if (match != null && match.url.isNotBlank()) {
                    openDetail(match.url)
                } else {
                    notice = tr("Titel wird bald verfügbar sein.", "This title will be available soon.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (sourceId == media && page == epoch) {
                    busy = false
                    notice = message(error)
                }
            }
        }
    }

    private fun findCalendarSeriesMatch(pool: List<Anime>, normalizedQuery: String): Anime? {
        if (normalizedQuery.isBlank()) return null
        return pool.firstOrNull { normalizeCalendarLookupTitle(it.title) == normalizedQuery }
            ?: pool.firstOrNull {
                val candidate = normalizeCalendarLookupTitle(it.title)
                candidate.isNotBlank() && (candidate.contains(normalizedQuery) || normalizedQuery.contains(candidate))
            }
    }

    private fun normalizeCalendarLookupTitle(raw: String): String =
        raw.replace(Regex("\\b(?:Staffel|Season|Folge|Episode)\\s*\\d+.*", RegexOption.IGNORE_CASE), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9äöüß]+"), " ")
            .trim()

    fun openDetail(requested: String) {
        if (media == "anime" && requested.startsWith("https://myanimelist.net/anime/")) {
            val parent = AnimeFranchise.cachedParent(requested)
            if (parent != null && parent.url != requested) {
                if (AnimeSeasons.isSeasonItem(parent)) openSeasonalAnime(parent) else openDetail(parent.url)
                return
            }
            val local = localScopeFor(media)
            val item = (listOfNotNull(openedMalItem) + seasonShelf.orEmpty() + malSearch.second + franchiseSearchParents.values + Library(app, local).all() + Library(app, local, true).all())
                .firstOrNull { it.url == requested }
            if (item != null) openSeasonalAnime(item)
            return
        }
        if (requested.isBlank() || source.url(requested).isBlank()) return
        if (route != "detail") {
            origin = route
            detailListsChanged = false
        }
        route = "detail"
        seasonScreen = null
        detail = null
        seasons = emptyList()
        seasonEpoch++
        pendingSeason = ""
        val selected = source
        val playbackNamespace = playbackScope(media)
        val routeFromSeason = detailUrl.startsWith("https://myanimelist.net/anime/")
        val movie = media == "movies"
        load({
            val root = ContentIds.rootUrl(selected.url(requested))
            var target = if (movie) root else PlaybackStore.seasonUrl(selected.url(requested))
            if (target.isBlank()) {
                target = PlaybackStore(app, playbackNamespace).selectedSeason(root).ifBlank {
                    if (movie) root else "$root/staffel-1"
                }
            }
            target = selected.url(target)
            val result = try {
                selected.detail(target)
            } catch (error: IOException) {
                if (target == root) throw error
                val fallback = selected.detail(root)
                target = fallback.seasons.firstOrNull { !it.url.endsWith("/staffel-0") }?.url ?: root
                fallback
            }
            // A standalone upcoming season can omit navigation to the released seasons.
            val complete = if (!movie && routeFromSeason && target != root && result.seasons.size <= 1) {
                val earlier = runCatching { selected.detail(root).seasons }.getOrDefault(emptyList())
                result.copy(seasons = (earlier + result.seasons).distinctBy { it.url })
            } else result
            target to complete
        }) { (url, data) ->
            applyDetail(url, data)
            loadMembership(data.anime)
        }
    }

    private fun applyDetail(url: String, data: Detail) {
        detailUrl = url
        val catalogEntry = if (media == "anime") seasonalMatches[ContentIds.seriesKey(data.anime.url)] ?: (if (origin == "search") matches else catalog).firstOrNull {
            ContentIds.seriesKey(it.url) == ContentIds.seriesKey(data.anime.url)
        } else null
        detail = if (catalogEntry != null) {
            val names = listOf(data.anime.aliases, catalogEntry.title, catalogEntry.aliases)
                .filter(String::isNotBlank).distinct()
            data.copy(anime = data.anime.copy(
                aliases = names.joinToString("|"),
                poster = data.anime.poster.ifBlank { catalogEntry.poster },
                description = data.anime.description.ifBlank { catalogEntry.description },
                listedYear = data.anime.listedYear.takeIf { it > 0 } ?: catalogEntry.listedYear,
                listedEpisodes = data.anime.listedEpisodes.takeIf { it > 0 } ?: catalogEntry.listedEpisodes,
                listedRating = data.anime.listedRating.ifBlank { catalogEntry.listedRating },
            ))
        } else data
        detailCache[url] = data
        PlaybackStore(app, playbackScope(media)).selectSeason(data.anime.url, url)
        seasons =
            (seasons +
                data.seasons +
                listOfNotNull(
                    if (PlaybackStore.seasonUrl(url).isNotBlank()) {
                        Link(tr("Staffel ", "Season ") + url.substringAfterLast("staffel-"), url)
                    } else {
                        null
                    }
                ))
                .distinctBy { it.url }
                .sortedBy { it.url.substringAfterLast("staffel-", "0").toIntOrNull() ?: 0 }
        revision++
    }

    var seasonScreen by mutableStateOf<Link?>(null)
        private set

    val episodeSummaries = mutableStateMapOf<String, String>()

    suspend fun loadEpisodeSummary(url: String) {
        if (url.isBlank() || episodeSummaries.containsKey(url)) return
        val selected = source
        if (selected.url(url).isBlank()) {
            episodeSummaries[url] = ""
            return
        }
        val synopsis = try {
            withContext(Dispatchers.IO) { selected.episode(url).description }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ""
        }
        if (episodeSummaries.size >= 200) episodeSummaries.keys.firstOrNull()?.let(episodeSummaries::remove)
        episodeSummaries[url] = synopsis
    }

    var extraSeason by mutableStateOf<List<AnimeFranchise.Edition>?>(null)
        private set

    fun openExtras(
        entries: List<AnimeFranchise.Edition>,
        heading: String = tr("Filme, Specials und Bonusfolgen", "Movies, specials and bonus episodes"),
    ) {
        if (route != "detail" || entries.isEmpty()) return
        pendingSeason = ""
        extraSeason = entries
        seasonScreen = Link(heading, "extras")
    }

    fun openSeason(season: Link) {
        if (route != "detail" || seasons.none { it.url == season.url }) return
        extraSeason = null
        seasonScreen = season
        switchSeason(season.url)
    }

    fun switchSeason(target: String) {
        if (target == detailUrl) {
            seasonEpoch++
            pendingSeason = ""
            return
        }
        if (target == pendingSeason || detail == null) return
        val cached = detailCache[target]
        if (cached != null) {
            seasonEpoch++
            pendingSeason = ""
            applyDetail(target, cached)
            return
        }
        val request = ++seasonEpoch
        val page = epoch
        val realm = scope
        val selected = source
        val sourceId = media
        pendingSeason = target
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { selected.detail(target) }
                if (page == epoch && request == seasonEpoch && sourceId == media && realm == scope) {
                    pendingSeason = ""
                    applyDetail(target, result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (page == epoch && request == seasonEpoch) {
                    pendingSeason = ""
                    seasonScreen = null
                    dialog = PhoneDialog.Info(
                        tr("Staffel nicht verfügbar", "Season unavailable"),
                        message(error),
                    )
                }
            }
        }
    }

    private fun loadMembership(anime: Anime) {
        if (AnimeSeasons.isSeasonItem(anime)) {
            watchlisted = Library(app, localScopeFor(media)).contains(anime.url)
            following = Library(app, localScopeFor(media), true).contains(anime.url)
            return
        }
        watchlisted = Library(app, scope).contains(anime.url)
        following = Library(app, scope, true).contains(anime.url)
        if (!accountActive) return
        val catalog = media
        mutate(block = {
            if (catalog == "series") (app as CinekanoApp).seriesAccount.membership(anime)
            else site.membership(anime)
        }) {
            watchlisted = it.watchlisted
            following = it.subscribed
        }
    }

    fun toggle(follow: Boolean) {
        if (follow && media == "movies") return
        val anime = detail?.anime ?: return
        detailListsChanged = true
        if (accountActive && !AnimeSeasons.isSeasonItem(anime)) {
            val inboxRealm = notificationScope()
            val catalog = media
            mutate(block = {
                if (catalog == "series") (app as CinekanoApp).seriesAccount.toggleSeries(anime, follow)
                else site.toggleSeries(anime, follow)
            }) { on ->
                if (follow) {
                    following = on
                    SubscriptionFeed(app, inboxRealm).reset(anime.url)
                    checkFeed(true)
                } else {
                    watchlisted = on
                }
                loadHomeLists()
            }
        } else {
            val local = Library(app, localScopeFor(media), follow)
            local.toggle(anime)
            if (follow) {
                following = local.contains(anime.url)
                SubscriptionFeed(app, notificationScope()).reset(anime.url)
                if (!AnimeSeasons.isSeasonItem(anime) && (media == "anime" || media == "series")) checkFeed(true)
            } else {
                watchlisted = local.contains(anime.url)
            }
            loadHomeLists()
            revision++
        }
    }

    fun login(email: String, password: CharArray) {
        if (actionBusy) {
            password.fill('\u0000')
            return
        }
        loginFailure = null
        mutate(
            allowRealmChange = true,
            onFailure = { error ->
                loginFailure = if (error is SiteClient.InvalidCredentials) {
                    tr("E-Mail-Adresse oder Passwort ist falsch.", "Email address or password is incorrect.")
                } else {
                    tr(
                        "AniWorld konnte die Anmeldung nicht bestätigen. Bitte versuche es erneut.",
                        "AniWorld could not confirm the sign-in. Please try again.",
                    )
                }
            },
            block = { site.login(email.trim(), password) },
        ) {
            loadHomeLists()
            navigate("account")
            checkFeed(true)
        }
    }

    fun logout() {
        dialog = PhoneDialog.Confirm(
            tr("Abmelden?", "Sign out?"),
            tr(
                "Deine Listen bleiben in deinem AniWorld-Konto erhalten.",
                "Your lists remain in your AniWorld account.",
            ),
        ) {
            mutate(
                allowRealmChange = true,
                block = {
                    try {
                        site.logout()
                    } catch (_: IOException) {
                    }
                    true
                },
            ) {
                clearPrivate()
                navigate("account")
                checkFeed(true)
            }
        }
    }

    fun changeLanguage(index: Int) {
        AppLanguage.select(AppLanguage.codes.getOrNull(index) ?: return)
        prefs().edit().putString("language", AppLanguage.code).apply()
        site.language(if (en) "en" else "de")
        catalog = emptyList()
        home = null
        calendarCache.clear()
        calendar = emptyMap()
        calendarAt = 0L
        revision++
        navigate(route)
    }

    fun editCollection(existing: AnimeCollection?) {
        if (!canEditCollections) return
        if (existing == null) {
            dialog = PhoneDialog.EditCollection(
                null,
                null,
                (dialog as? PhoneDialog.CollectionPicker)?.anime,
            )
        } else if (existing.id < 0) {
            dialog = PhoneDialog.EditCollection(existing, localCollections().details(kotlin.math.abs(existing.id)))
        } else if (accountAnime) {
            mutate(block = { site.collectionDetails(existing.id) }) {
                dialog = PhoneDialog.EditCollection(existing, it)
            }
        }
    }

    fun dismissCollectionEditor() {
        if (actionBusy) return
        val editor = dialog as? PhoneDialog.EditCollection ?: return
        dialog = null
        editor.initial?.let { chooseCollections(it) }
    }

    fun saveCollection(
        existing: AnimeCollection?,
        title: String,
        description: String,
        public: Boolean,
    ) {
        val editor = dialog as? PhoneDialog.EditCollection ?: return
        val initial = editor.initial
        if (title.length < 2) {
            dialog = editor.copy(error = tr("Bitte mindestens zwei Zeichen eingeben.", "Enter at least two characters."))
            return
        }
        fun done() {
            homeCollectionRevision++
            dialog = null
            if (initial == null) {
                openLibrary("collections")
            } else {
                val currentEpoch = epoch
                viewModelScope.launch {
                    kotlinx.coroutines.yield()
                    if (currentEpoch == epoch && dialog == null) chooseCollections(initial)
                }
            }
        }
        if (existing?.id?.let { it < 0 } == true || (existing == null && !accountActive)) {
            localCollections().save(existing?.id?.let { -it }, title, description, initial)
            done()
            return
        }
        val catalog = media
        val seriesAccount = (app as CinekanoApp).seriesAccount
        var createdId = editor.createdId
        mutate(
            onFailure = {
                if (dialog == editor) dialog = editor.copy(
                    createdId = createdId,
                    error = tr("Die Kontoaktion konnte nicht bestätigt werden. Prüfe deine Verbindung und die Sammlung im Konto.",
                        "The account change could not be confirmed. Check your connection and the collection in your account."),
                )
            },
            block = {
                if (catalog == "series") {
                    if (initial == null) seriesAccount.createCollection(title, description)
                    else seriesAccount.setCollection(initial, newTitle = title)
                } else {
                    val id = existing?.id ?: createdId ?: site.createCollection(title, description).id.also {
                        createdId = it
                    }
                    val details = site.collectionDetails(id)
                    if (existing != null || details.isPublic != public) {
                        site.editCollection(id, title, description, public)
                    }
                    if (initial != null && id !in site.collectionsFor(initial.seriesId)) {
                        site.collectionMembership(id, initial.seriesId, true)
                    }
                }
            },
        ) { if (dialog == editor) done() }
    }

    fun deleteCollection(existing: AnimeCollection) {
        if (existing.id < 0) {
            dialog = PhoneDialog.Confirm(
                tr("Sammlung löschen?", "Delete collection?"),
                tr("Nur diese lokale Sammlung wird entfernt.", "Only this local collection will be deleted."),
            ) {
                localCollections().delete(kotlin.math.abs(existing.id))
                homeCollectionRevision++
                openLibrary("collections")
            }
            return
        }
        if (!accountAnime) return
        dialog = PhoneDialog.Confirm(
            tr("Sammlung löschen?", "Delete collection?"),
            tr("Die Sammlung wird aus deinem Konto entfernt.", "The collection will be removed from your account."),
        ) {
            mutate(
                block = {
                    site.deleteCollection(existing.id)
                    true
                }
            ) {
                openLibrary("collections")
            }
        }
    }

    fun chooseCollections(anime: Anime) {
        val store = localCollections()
        val local = store.all().map { it.copy(id = -it.id) }
        val checked = store.selected(anime).map { -it }.toSet()
        dialog = PhoneDialog.CollectionPicker(anime, local, checked)
        if (!accountActive) return
        val catalog = media
        val seriesAccount = (app as CinekanoApp).seriesAccount
        mutate(block = {
            val remote = accountCollections(catalog)
            val selected = if (catalog == "series") seriesAccount.collectionsFor(anime) else site.collectionsFor(anime.seriesId)
            remote to selected
        }) { (all, selected) ->
            if ((dialog as? PhoneDialog.CollectionPicker)?.anime == anime) {
                dialog = PhoneDialog.CollectionPicker(anime, local + all, checked + selected)
            }
        }
    }

    fun collectionMembership(picker: PhoneDialog.CollectionPicker, id: Long, on: Boolean) {
        detailListsChanged = true
        val updated = picker.copy(checked = if (on) picker.checked + id else picker.checked - id)
        if (id < 0) {
            localCollections().membership(-id, picker.anime, on)
            homeCollectionRevision++
            dialog = updated
            return
        }
        if (!accountActive) return
        val catalog = media
        mutate(block = {
            if (catalog == "series") (app as CinekanoApp).seriesAccount.setCollection(picker.anime, id, on)
            else site.collectionMembership(id, picker.anime.seriesId, on)
        }) {
            if (dialog == picker) dialog = updated
        }
    }

    fun resume() {
        if (activeProfile == null) return
        if (renderedRealm != (app as CinekanoApp).accountScopeSnapshot()) {
            if (media != "anime") {
                renderedRealm = (app as CinekanoApp).accountScopeSnapshot()
                history = emptyList()
                detailCache.clear()
                revision++
                return
            }
            val target = route
            val requested = detailUrl
            clearPrivate()
            if (target == "detail") openDetail(requested)
            else navigate(if (target == "collection") "library" else target)
        } else {
            revision++
            if (media == "anime" && route == "home" && home != null) loadHistory()
            if (route in listOf("home", "movies", "series")) loadHomeLists()
        }
        checkFeed(false)
    }

    fun openNotifications(inDialog: Boolean) {
        if (!inDialog) {
            navigate("notifications")
            return
        }
        dialog = PhoneDialog.Notifications
        readNotificationInbox()
        checkFeed(false)
    }

    private fun readNotificationInbox() {
        val inbox = SubscriptionFeed(app, notificationScope())
        notifications = inbox.notices()
        inbox.read()
        revision++
    }

    fun clearNotifications() {
        if (activeProfile == null) return
        SubscriptionFeed(app, notificationScope()).clearNotices()
        notifications = emptyList()
        revision++
    }

    fun checkFeed(force: Boolean) {
        if (activeProfile == null) return
        if (feedJob?.isActive == true) {
            if (force) feedRefreshQueued = true
            return
        }
        if (!force && feedAt > 0 && SystemClock.elapsedRealtime() - feedAt < 600000) return

        val profile = activeProfileId
        val account = accountSnapshot()
        val seriesAccount = (app as CinekanoApp).seriesAccount
        val readSeriesAccount = seriesSignedIn
        feedJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val feed = SubscriptionFeed(app, notificationScope(profile))
                    val localAnime = Library(app, ProfileStore.scope(profile, "guest"), true).all()
                    val accountAnime = mutableListOf<Anime>()
                    if (site.signedIn()) {
                        try {
                            var next: String? = null
                            val visited = mutableSetOf<String>()
                            do {
                                ensureActive()
                                val page = site.accountList("subscribed", "", next)
                                accountAnime += page.items
                                next = page.nextUrl.takeIf { it.isNotBlank() && visited.add(it) }
                            } while (next != null && visited.size < 50 && account == accountSnapshot())
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // A failed account page must not prevent checks for local subscriptions.
                        }
                    }
                    val anime = localAnime + accountAnime.takeIf { account == accountSnapshot() }.orEmpty()
                    if (anime.isNotEmpty()) {
                        try {
                            val calendar = site.calendar()
                            ensureActive()
                            val currentAnime = if (account == accountSnapshot()) anime else localAnime
                            feed.scan(currentAnime, calendar)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Continue with the series catalogue if the anime calendar is unavailable.
                        }
                    }

                    ensureActive()
                    val localSeries = Library(app, ProfileStore.scope(profile, "local_series"), true).all()
                    val connectedSeries = if (readSeriesAccount) {
                        try {
                            seriesAccount.listItems("subscribed")
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            emptyList()
                        }
                    } else emptyList()
                    val series = localSeries + connectedSeries
                    if (series.isNotEmpty()) {
                        try {
                            val calendar = gateways.source("series").calendar()
                            ensureActive()
                            val currentSeries = if (seriesSignedIn) series else localSeries
                            feed.scan(currentSeries, calendar)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Leave existing notices available while the series calendar is unavailable.
                        }
                    }
                }
            } finally {
                if (isActive && profile == activeProfileId) {
                    feedJob = null
                    feedAt = SystemClock.elapsedRealtime()
                    if (route == "notifications" || dialog == PhoneDialog.Notifications) {
                        readNotificationInbox()
                    } else {
                        revision++
                    }
                    if (feedRefreshQueued) {
                        feedRefreshQueued = false
                        checkFeed(true)
                    }
                }
            }
        }
    }

    fun accountSnapshot() = (app as CinekanoApp).accountScopeSnapshot()

    suspend fun comments(seriesId: Long, episodeId: Long, page: Int) =
        withContext(Dispatchers.IO) { site.comments(seriesId, episodeId, page) }

    suspend fun comment(episodeId: Long, text: String, hide: Boolean, realm: String) =
        withContext(Dispatchers.IO) { site.postComment(episodeId, text, hide, realm) }

    fun cachedTranslatedComments(
        comments: List<app.cinekano.core.Models.Comment>,
        targetEnglish: Boolean,
    ): Map<Long, String> = CommentTranslator.cachedFor(comments, targetEnglish)

    suspend fun translateComments(
        comments: List<app.cinekano.core.Models.Comment>,
        targetEnglish: Boolean,
    ): Map<Long, String> = CommentTranslator.translateMissing(comments, targetEnglish)

    fun continueEntries() = PlaybackStore(app, playbackScope()).latestBySeries().take(12)

    fun removeContinueEntry(entry: PlaybackStore.Entry) {
        val label = displayTitle(entry.series, entry.seriesTitle.ifBlank { entry.title })
        val realm = playbackScope()
        dialog = PhoneDialog.Confirm(
            tr("Aus Weiterschauen entfernen?", "Remove from Continue watching?"),
            tr(
                "„$label“ wird aus „Weiterschauen“ entfernt.",
                "\"$label\" will be removed from Continue watching.",
            ),
        ) {
            PlaybackStore(app, realm).hideFromContinue(entry.episode)
            revision++
        }
    }

    fun removeLibraryItemWithConfirm(
        item: Anime,
        follow: Boolean,
        afterRemove: (() -> Unit)? = null,
    ) {
        if (follow && media == "movies") return
        val label = displayTitle(item)
        val localScope = localScopeFor(media)
        val title =
            if (follow) tr("Aus Abos entfernen?", "Remove from subscriptions?")
            else tr("Aus Watchlist entfernen?", "Remove from watchlist?")
        val body =
            if (follow) {
                tr(
                    "„$label“ wird aus deinen lokalen Abos entfernt.",
                    "\"$label\" will be removed from your local subscriptions.",
                )
            } else {
                tr(
                    "„$label“ wird aus deiner lokalen Watchlist entfernt.",
                    "\"$label\" will be removed from your local watchlist.",
                )
            }
        dialog = PhoneDialog.Confirm(title, body) {
            val local = Library(app, localScope, follow)
            if (local.contains(item.url)) {
                local.toggle(item)
            }
            val key = ContentIds.seriesKey(item.url)
            localWatchlistItems = Library(app, localScope, false).all()
            localFollowedItems =
                if (media == "movies") emptyList() else Library(app, localScope, true).all()
            if (!accountActive) {
                if (follow) {
                    followedItems = localFollowedItems
                    homeSubscriptions = localFollowedItems
                } else {
                    libraryItems = localWatchlistItems
                    homeWatchlist = localWatchlistItems
                }
            }
            if (route == "localListAll" || (route == "listAll" && !accountActive)) {
                libraryItems = if (kind == "subscribed") localFollowedItems else localWatchlistItems
            }
            if (follow) {
                SubscriptionFeed(app, notificationScope()).reset(item.url)
                if (detailUrl.isNotBlank() && ContentIds.seriesKey(detailUrl) == key) {
                    following = local.contains(item.url)
                }
            } else if (detailUrl.isNotBlank() && ContentIds.seriesKey(detailUrl) == key) {
                watchlisted = local.contains(item.url)
            }
            revision++
            afterRemove?.invoke()
        }
    }

    fun lastEpisode() =
        detail?.let { data ->
            PlaybackStore(app, playbackScope()).last(data.anime.url)?.takeUnless { last ->
                data.episodes.any {
                    it.url.isNotBlank() &&
                        ContentIds.episodeKey(it.url) == ContentIds.episodeKey(last.episode) &&
                        !it.available
                }
            }
        }

    fun toggleWatched(episode: Episode) {
        if (!episode.available || media == "movies") return
        PlaybackStore(app, playbackScope()).toggleWatched(episode.url)
        revision++
    }

    fun episodeWatched(episode: Episode): Boolean {
        @Suppress("UNUSED_VARIABLE")
        val playbackRevision = revision
        return episode.available && PlaybackStore(app, playbackScope()).watched(episode.url)
    }

    suspend fun titleFullyWatched(data: Detail, seasonList: List<Link>): Boolean {
        val store = PlaybackStore(app, playbackScope())
        if (media == "movies") return store.movieCompleted(data.anime.url)

        fun seasonWatched(season: Detail): Boolean =
            season.episodes.isNotEmpty() && season.episodes.all { it.available && store.watched(it.url) }

        if (!seasonWatched(data)) return false
        val selected = source
        val activeSeason = detailUrl
        val titleKey = ContentIds.seriesKey(data.anime.url)
        val page = epoch
        for (link in seasonList) {
            val url = selected.url(link.url)
            if (url == activeSeason) continue
            if (url.isBlank() || ContentIds.seriesKey(url) != titleKey) return false
            val season = detailCache[url] ?: try {
                withContext(Dispatchers.IO) { selected.detail(url) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                return false
            }
            if (page != epoch || ContentIds.seriesKey(season.anime.url) != titleKey) return false
            detailCache[url] = season
            if (!seasonWatched(season)) return false
        }
        return true
    }

    fun episodeStatus(episode: Episode): String {
        @Suppress("UNUSED_VARIABLE")
        val observed = revision
        return when {
            !episode.available -> tr("Noch nicht verfügbar", "Not available yet")
            episodeWatched(episode) -> tr("✓ Angesehen", "✓ Watched")
            else -> tr("Nicht angesehen", "Not watched")
        }
    }
}
