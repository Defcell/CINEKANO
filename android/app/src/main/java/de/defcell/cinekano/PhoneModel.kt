package de.defcell.cinekano

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.defcell.cinekano.core.ContentIds
import de.defcell.cinekano.core.Models.*
import de.defcell.cinekano.core.Models.Collection as AnimeCollection
import de.defcell.cinekano.core.SiteParser
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal sealed interface PhoneDialog {
    data class EditTitle(val url: String, val original: String) : PhoneDialog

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
    ) : PhoneDialog

    data class CollectionPicker(
        val anime: Anime,
        val collections: List<AnimeCollection>,
        val checked: Set<Long>,
    ) : PhoneDialog
}

/** Retained state and existing data contracts; never retains a password in saved state. */
internal object PhoneAccountActions {
    val mutex = Mutex()
}

internal class PhoneModel(app: Application) : AndroidViewModel(app) {
    val site = (app as CinekanoApp).site
    private val gateways
        get() = (app as CinekanoApp).catalogs()

    private val source
        get() = gateways.source(media)

    private val localCollections = CollectionStore(app)
    val canEditCollections
        get() = media == "series" || accountAnime

    private val communityModels = mutableMapOf<String, CommunityModel>()
    val community
        get() =
            communityModels.getOrPut(media) {
                CommunityModel(
                    media,
                    localCollections,
                    gateways.publicCollections(media),
                    viewModelScope,
                )
            }

    fun browseCommunity(saved: Boolean = false) {
        if (media == "movies") return
        community.browse(saved)
        navigate("community")
    }

    internal data class HomeCollection(val key: String, val title: String, val ownId: Long? = null,
        val publicEntry: de.defcell.cinekano.core.PublicCollections.Entry? = null)

    private var homeCollectionRevision by mutableIntStateOf(0)
    private fun collectionFlagKey(kind: String): String {
        val scope = if (media == "anime" && accountAnime) accountSnapshot() else "local"
        return "tv_collections_${media}_${scope}_$kind"
    }

    private fun collectionFlags(kind: String): Set<String> {
        val revision = homeCollectionRevision
        return prefs.getStringSet(collectionFlagKey(kind), emptySet()).orEmpty()
    }

    private fun toggleCollectionFlag(kind: String, key: String) {
        val flags = collectionFlags(kind)
        prefs.edit().putStringSet(collectionFlagKey(kind),
            if (key in flags) flags - key else flags + key).apply()
        homeCollectionRevision++
    }

    fun ownCollectionFavorite(id: Long) = "own:$id" in collectionFlags("favorites")
    fun toggleOwnCollectionFavorite(id: Long) {
        val key = "own:$id"
        if (ownCollectionFavorite(id) && key in collectionFlags("home")) toggleCollectionFlag("home", key)
        toggleCollectionFlag("favorites", key)
    }

    fun homeCollectionPinned(key: String) = key in collectionFlags("home")
    fun toggleHomeCollection(key: String) = toggleCollectionFlag("home", key)

    suspend fun favoriteHomeCollections(catalog: String, ownFavorites: Set<String>): List<HomeCollection> =
        withContext(Dispatchers.IO) {
            val own = when {
                catalog == "series" -> localCollections.all()
                catalog == "anime" && accountAnime && ownFavorites.isNotEmpty() -> site.collections()
                else -> emptyList()
            }
            own.filter { "own:${it.id()}" in ownFavorites }
                .map { HomeCollection("own:${it.id()}", it.title(), ownId = it.id()) } +
                localCollections.saved(catalog).map { HomeCollection(it.url(), it.title(), publicEntry = it) }
        }

    fun ownHomeFavorites() = collectionFlags("favorites")

    suspend fun homeCollectionTitles(catalog: String, entry: HomeCollection): List<Anime> =
        withContext(Dispatchers.IO) {
            when {
                entry.publicEntry != null -> gateways.publicCollections(catalog).items(entry.publicEntry, "").items()
                entry.ownId == null -> emptyList()
                catalog == "series" -> localCollections.items(entry.ownId)
                catalog == "anime" && accountAnime -> site.collectionItems(entry.ownId).items()
                else -> emptyList()
            }
        }

    private var titlesRevision by mutableIntStateOf(0)

    fun customTitle(url: String): String {
        val revision = titlesRevision
        return CustomTitles.get(app, url)
    }

    fun displayTitle(url: String, original: String): String =
        if (tvUi) customTitle(url).ifBlank { original } else original

    fun displayTitle(item: Anime): String = displayTitle(item.url(), item.title())

    fun saveCustomTitle(url: String, name: String) {
        CustomTitles.set(app, url, name)
        titlesRevision++
        dialog = null
    }

    fun artworkSource() = source

    val preferredTrack
        get() = prefs.getString("track", "de") ?: "de"

    val rootRoute
        get() = if (media == "anime") "home" else media

    var phoneBrand by mutableStateOf(PhoneBrand.read(app))
        private set

    fun changePhoneBrand(brand: PhoneBrand) {
        brand.save(app)
        phoneBrand = brand
    }

    private val prefs = app.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    var en by
        mutableStateOf(
            prefs.getString(
                "language",
                if (java.util.Locale.getDefault().language == "de") "de" else "en",
            ) == "en"
        )
        private set

    var route by mutableStateOf("home")
        private set

    var media by mutableStateOf("anime")
        private set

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
    private var searchJob: Job? = null
    val matches by derivedStateOf {
        if (media == "series" || searchTerm.isBlank()) catalog
        else SiteParser.search(catalog, searchTerm)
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
                if (media == id)
                    notice =
                        tr("Genres gerade nicht verfügbar.", "Genres are currently unavailable.")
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

    var actionBusy by mutableStateOf(false)
        private set

    var calendar by mutableStateOf<Map<String, List<CalendarEpisode>>>(emptyMap())
        private set

    var dialog by mutableStateOf<PhoneDialog?>(null)
    var revision by mutableIntStateOf(0)
        private set

    var autoUpdates by mutableStateOf(prefs.getBoolean("autoDownloadUpdates", false))
        private set

    var notifications by mutableStateOf<List<SubscriptionFeed.Notice>>(emptyList())
        private set

    var started = false
    private var renderedRealm = (app as CinekanoApp).accountScopeSnapshot()
    private var epoch = 0
    private var seasonEpoch = 0
    private var feedAt = 0L
    private var feedBusy = false
    private val actions = PhoneAccountActions.mutex
    private val detailCache =
        object : LinkedHashMap<String, Detail>(16, .75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Detail>?) =
                size > 16
        }
    val signedIn
        get() = (app as CinekanoApp).accountScopeSnapshot() != "guest"

    val accountAnime
        get() = media == "anime" && signedIn

    val scope
        get() =
            if (media == "anime") (app as CinekanoApp).accountScopeSnapshot() else "local_$media"

    val app: Application
        get() = getApplication()

    fun tr(de: String, english: String) = if (en) english else de

    init {
        site.language(if (en) "en" else "de")
    }

    fun restore(state: Bundle?) {
        if (state == null) {
            navigate("home")
            return
        }
        media = state.getString("media", "anime")
        origin = state.getString("origin", "home")
        query = state.getString("query", "")
        searchTerm = query
        kind = state.getString("kind", "watchlist")
        val target = state.getString("route", "home")
        when (target) {
            "community" -> browseCommunity(state.getBoolean("savedOnly"))
            "shelf" -> navigate(rootRoute)
            "detail" -> {
                openDetail(state.getString("detail", ""))
                val seasonUrl = state.getString("seasonScreen")
                if (seasonUrl != null)
                    seasonScreen = Link(state.getString("seasonTitle", ""), seasonUrl)
            }
            "collection" -> {
                val id = state.getLong("collectionId", 0)
                if (id > 0)
                    openCollection(AnimeCollection(id, state.getString("collectionTitle", ""), 0))
                else navigate("library")
            }
            else -> navigate(target)
        }
    }

    fun save(out: Bundle) {
        out.putString("route", route)
        out.putString("media", media)
        out.putString("origin", origin)
        out.putString("detail", seasonScreen?.url() ?: detailUrl)
        seasonScreen?.let {
            out.putString("seasonScreen", it.url())
            out.putString("seasonTitle", it.title())
        }
        out.putString("query", query)
        out.putString("kind", kind)
        if (route == "community") out.putBoolean("savedOnly", community.savedOnly)
        collection?.let {
            out.putLong("collectionId", it.id())
            out.putString("collectionTitle", it.title())
        }
    }

    private fun message(e: Exception): String =
        if (en) "The request could not be completed. Check your connection or sign in again."
        else e.message ?: "Die Verbindung wurde unterbrochen."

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
                        notice =
                            tr("Deine Anmeldung hat sich geändert.", "Your sign-in has changed.")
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

    fun <T> mutate(allowRealmChange: Boolean = false, block: () -> T, done: (T) -> Unit) {
        if (actionBusy) return
        actionBusy = true
        val page = epoch
        val realm = (app as CinekanoApp).accountScopeSnapshot()
        viewModelScope.launch {
            try {
                val result =
                    actions.withLock {
                        withContext(Dispatchers.IO) {
                            if (
                                !allowRealmChange &&
                                    realm != (app as CinekanoApp).accountScopeSnapshot()
                            )
                                throw IOException("Das Konto wurde gewechselt.")
                            block()
                        }
                    }
                if (allowRealmChange && realm != (app as CinekanoApp).accountScopeSnapshot())
                    clearPrivate()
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
                if (page == epoch) notice = message(error)
            } finally {
                actionBusy = false
            }
        }
    }

    private fun clearPrivate() {
        renderedRealm = (app as CinekanoApp).accountScopeSnapshot()
        history = emptyList()
        followedItems = emptyList()
        libraryItems = emptyList()
        collections = emptyList()
        notifications = emptyList()
        collection = null
        nextPage = ""
        watchlisted = false
        following = false
        detailCache.clear()
        detail = null
        revision++
    }

    fun navigate(destination: String?) {
        val dest =
            when (destination) {
                null,
                "anime" -> "home"
                "settings" -> "account"
                else -> destination
            }
        epoch++
        seasonEpoch++
        searchEpoch++
        searchJob?.cancel()
        pendingSeason = ""
        busy = false
        failure = null
        dialog = null
        savedQueries[media] = query
        val previousMedia = media
        if (dest == "home") media = "anime"
        else if (dest == "movies" || dest == "series") media = dest
        if (previousMedia != media) {
            kind = "watchlist"
            collection = null
            collections = emptyList()
            feed = "recommendations"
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
                when (feed) {
                    "favorites" -> loadFavorites()
                    "watched" -> loadHistory()
                    else -> loadHome(false)
                }
            "search" -> {
                loadCatalog(false)
                loadGenres()
            }
            "library" -> loadFavorites()
            "listAll" -> loadLibrary()
            "collection" -> collection?.let { openCollection(it) }
            "calendar" -> load({ site.calendar() }) { calendar = it }
            "notifications" -> {
                notifications = SubscriptionFeed(app, scope).notices()
                SubscriptionFeed(app, scope).read()
                revision++
            }
        }
    }

    fun back(): Boolean {
        if (dialog != null) {
            dialog = null
            return true
        }
        if (route == "community") {
            if (!community.close()) navigate("library")
            return true
        }
        if (route == "detail") {
            if (seasonScreen != null) {
                seasonScreen = null
                pendingSeason = ""
                seasonEpoch++
                return true
            }
            if (origin == "collection" && collection != null) {
                openCollection(collection!!)
                return true
            }
            navigate(if (origin == "detail") "home" else origin)
            return true
        }
        if (route == "login") {
            navigate("account")
            return true
        }
        if (route == "listAll") {
            navigate("library")
            return true
        }
        if (route == "collection") {
            openLibrary("collections")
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
            "discover" -> selectFeed(feed)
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
                val result =
                    withContext(Dispatchers.IO) {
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
    var feed by mutableStateOf("recommendations")
        private set

    fun selectFeed(value: String) {
        feed = value
        navigate("discover")
    }

    var shelfIndex by mutableIntStateOf(0)
    var shelfTitle by mutableStateOf("")

    fun showShelf(index: Int, title: String) {
        shelfIndex = index
        shelfTitle = title
        navigate("shelf")
    }

    private fun loadHome(force: Boolean) {
        val selected = source
        load({ selected.home(force) }) {
            home = it
            it.featured().firstOrNull()?.let { item ->
                categoryArtwork[media] = item.backdrop().ifBlank { item.poster() }
            }
            if (media == "anime") loadHistory()
        }
    }

    private fun loadHistory() {
        history = emptyList()
        historyError = false
        if (!accountAnime) {
            historyLoading = false
            return
        }
        historyLoading = true
        val page = epoch
        val realm = (app as CinekanoApp).accountScopeSnapshot()
        viewModelScope.launch {
            try {
                val result =
                    withContext(Dispatchers.IO) { site.accountList("watch-history", "", null) }
                if (page == epoch && realm == (app as CinekanoApp).accountScopeSnapshot())
                    history = result.items().distinctBy { ContentIds.seriesKey(it.url()) }.take(12)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (page == epoch) historyError = true
            } finally {
                if (page == epoch) historyLoading = false
            }
        }
    }

    val featuredInfo = mutableStateMapOf<String, Anime>()
    private val featuredRequests = mutableSetOf<String>()

    fun prepareFeatured(anime: Anime) {
        if (!featuredRequests.add(anime.url())) return
        val selected = source
        viewModelScope.launch {
            try {
                val item = withContext(Dispatchers.IO) { selected.detail(anime.url()).anime() }
                featuredInfo[anime.url()] = item
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                featuredRequests.remove(anime.url())
            }
        }
    }

    fun changeQuery(value: String) {
        query = value
        shown = 48
        searchJob?.cancel()
        searchEpoch++
        if (media == "movies") {
            searchTerm = value
            return
        }
        searchJob =
            viewModelScope.launch {
                delay(300)
                searchTerm = value
                if (media == "series" || (media == "anime" && selectedGenre.isNotBlank()))
                    searchRemote(false)
            }
    }

    private fun loadCatalog(force: Boolean) {
        if (media == "movies") {
            loadMovieIndex(force)
            return
        }
        if (media == "anime" && selectedGenre.isBlank()) {
            catalogNext = ""
            load({ site.catalog(force) }) { catalog = it }
        } else searchRemote(false)
    }

    private val movieIndexes = mutableMapOf<String, List<Anime>>()
    private var movieIndexEpoch = 0
    private var movieIndexJob: Job? = null

    private fun loadMovieIndex(force: Boolean = false) {
        movieIndexJob?.cancel()
        val genre = selectedGenre
        val selected = source
        val request = ++movieIndexEpoch
        if (!force)
            movieIndexes[genre]?.let {
                catalog = it
                searchLoading = false
                searchError = false
                catalogNext = ""
                return
            }
        catalog = emptyList()
        catalogNext = ""
        searchLoading = true
        searchError = false
        movieIndexJob =
            viewModelScope.launch {
                val all = linkedMapOf<String, Anime>()
                val pages = mutableSetOf<String>()
                var next = ""
                val disk = MovieIndexStore(app, genre)
                val stored = withContext(Dispatchers.IO) { disk.read() }
                if (request != movieIndexEpoch || media != "movies") return@launch
                if (stored != null) {
                    catalog = stored.first
                    if (stored.second && !force) {
                        movieIndexes[genre] = stored.first
                        searchLoading = false
                        return@launch
                    }
                }
                try {
                    do {
                        val page = withContext(Dispatchers.IO) { selected.browse("", next, genre) }
                        check(page.items().isNotEmpty())
                        page.items().forEach { all[ContentIds.seriesKey(it.url())] = it }
                        next = page.nextUrl()
                        if (request != movieIndexEpoch || media != "movies") return@launch
                        check(next.isBlank() || pages.add(next))
                        if (stored == null) catalog = all.values.toList()
                    } while (next.isNotBlank())
                    check(all.isNotEmpty())
                    catalog = all.values.toList()
                    movieIndexes[genre] = all.values.toList()
                    withContext(Dispatchers.IO) { disk.write(all.values.toList()) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (request == movieIndexEpoch) searchError = true
                } finally {
                    if (request == movieIndexEpoch && media == "movies") searchLoading = false
                }
            }
    }

    fun moreCatalog() {
        if (
            media == "movies" ||
                (media == "anime" && selectedGenre.isBlank()) ||
                shown < catalog.size
        ) {
            shown += 48
        } else searchRemote(true)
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
                    catalog =
                        (if (append) catalog + page.items() else page.items()).distinctBy {
                            ContentIds.seriesKey(it.url())
                        }
                    catalogNext = page.nextUrl()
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

    fun openLibrary(value: String) {
        kind = value
        navigate("listAll")
    }

    private fun loadFavorites() {
        kind = "watchlist"
        libraryItems = emptyList()
        followedItems = emptyList()
        nextPage = ""
        if (accountAnime) {
            load({
                site.accountList("watchlist", "", null).items() to
                    site.accountList("subscribed", "", null).items()
            }) { (watchlist, followed) ->
                libraryItems = watchlist
                followedItems = followed
            }
        } else {
            libraryItems = Library(app, scope, false).all()
            followedItems = Library(app, scope, true).all()
        }
    }

    private fun loadLibrary() {
        libraryItems = emptyList()
        collections = emptyList()
        nextPage = ""
        if (media == "series" && kind == "collections") {
            collections = localCollections.all()
        } else if (accountAnime) {
            if (kind == "collections") load({ site.collections() }) { collections = it }
            else
                load({ site.accountList(kind, "", null) }) {
                    libraryItems = it.items()
                    nextPage = it.nextUrl()
                }
        } else if (kind != "collections")
            libraryItems = Library(app, scope, kind == "subscribed").all()
    }

    fun moreLibrary() {
        val next = nextPage
        if (next.isBlank()) return
        mutate(block = { site.accountList(kind, "", next) }) { page ->
            libraryItems = (libraryItems + page.items()).distinctBy { it.url() }
            nextPage = page.nextUrl()
        }
    }

    fun openCollection(value: AnimeCollection) {
        collection = value
        route = "collection"
        if (media == "series") {
            libraryItems = localCollections.items(value.id())
            nextPage = ""
            return
        }
        if (!accountAnime) {
            navigate("library")
            return
        }
        load({ site.collectionItems(value.id()) }) {
            libraryItems = it.items()
            nextPage = it.nextUrl()
        }
    }

    fun openDetail(requested: String) {
        if (requested.isBlank() || source.url(requested).isBlank()) return
        if (route != "detail") origin = route
        route = "detail"
        seasonScreen = null
        detail = null
        seasons = emptyList()
        seasonEpoch++
        pendingSeason = ""
        val selected = source
        val namespace = scope
        val movie = media == "movies"
        load({
            val root = ContentIds.rootUrl(selected.url(requested))
            var target = if (movie) root else PlaybackStore.seasonUrl(selected.url(requested))
            if (target.isBlank())
                target =
                    PlaybackStore(app, namespace).selectedSeason(root).ifBlank {
                        if (movie) root else "$root/staffel-1"
                    }
            target = selected.url(target)
            val result =
                try {
                    selected.detail(target)
                } catch (error: IOException) {
                    if (!target.endsWith("/staffel-1")) throw error
                    val fallback = selected.detail(root)
                    target = fallback.seasons().firstOrNull()?.url() ?: root
                    fallback
                }
            target to result
        }) { (url, data) ->
            applyDetail(url, data)
            loadMembership(data.anime())
        }
    }

    private fun applyDetail(url: String, data: Detail) {
        detailUrl = url
        detail = data
        detailCache[url] = data
        PlaybackStore(app, scope).selectSeason(data.anime().url(), url)
        seasons =
            (seasons +
                    data.seasons() +
                    listOfNotNull(
                        if (PlaybackStore.seasonUrl(url).isNotBlank())
                            Link(
                                tr("Staffel ", "Season ") + url.substringAfterLast("staffel-"),
                                url,
                            )
                        else null
                    ))
                .distinctBy { it.url() }
                .sortedBy { it.url().substringAfterLast("staffel-", "0").toIntOrNull() ?: 0 }
        revision++
    }

    var seasonScreen by mutableStateOf<Link?>(null)
        private set

    fun openSeason(season: Link) {
        if (route != "detail" || seasons.none { it.url() == season.url() }) return
        seasonScreen = season
        switchSeason(season.url())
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
                if (
                    page == epoch && request == seasonEpoch && sourceId == media && realm == scope
                ) {
                    pendingSeason = ""
                    applyDetail(target, result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (page == epoch && request == seasonEpoch) {
                    pendingSeason = ""
                    seasonScreen = null
                    dialog =
                        PhoneDialog.Info(
                            tr("Staffel nicht verfügbar", "Season unavailable"),
                            message(error),
                        )
                }
            }
        }
    }

    private fun loadMembership(anime: Anime) {
        watchlisted = Library(app, scope).contains(anime.url())
        following = Library(app, scope, true).contains(anime.url())
        if (!accountAnime) return
        mutate(block = { site.membership(anime) }) {
            watchlisted = it.watchlisted()
            following = it.subscribed()
        }
    }

    fun toggle(follow: Boolean) {
        val anime = detail?.anime() ?: return
        if (accountAnime)
            mutate(block = { site.toggleSeries(anime, follow) }) { on ->
                if (follow) {
                    following = on
                    Library(app, (app as CinekanoApp).accountScopeSnapshot(), true).set(anime, on)
                    SubscriptionFeed(app, (app as CinekanoApp).accountScopeSnapshot())
                        .reset(anime.url())
                    checkFeed(true)
                } else watchlisted = on
            }
        else {
            val local = Library(app, scope, follow)
            local.toggle(anime)
            if (follow) {
                following = local.contains(anime.url())
                SubscriptionFeed(app, scope).reset(anime.url())
                if (media == "anime") checkFeed(true)
            } else watchlisted = local.contains(anime.url())
            revision++
        }
    }

    fun login(email: String, password: CharArray) {
        mutate(
            true,
            {
                site.login(email.trim(), password)
                true
            },
        ) {
            clearPrivate()
            navigate("home")
            checkFeed(true)
        }
    }

    fun logout() {
        dialog =
            PhoneDialog.Confirm(
                tr("Abmelden?", "Sign out?"),
                tr(
                    "Deine Listen bleiben in deinem AniWorld-Konto erhalten.",
                    "Your lists remain in your AniWorld account.",
                ),
            ) {
                mutate(
                    true,
                    {
                        try {
                            site.logout()
                        } catch (_: IOException) {}
                        true
                    },
                ) {
                    clearPrivate()
                    navigate("account")
                }
            }
    }

    fun changeLanguage(index: Int) {
        en = index == 1
        prefs.edit().putString("language", if (en) "en" else "de").apply()
        site.language(if (en) "en" else "de")
        catalog = emptyList()
        home = null
        revision++
        navigate(route)
    }

    fun automaticUpdates(on: Boolean) {
        prefs.edit().putBoolean("autoDownloadUpdates", on).apply()
        autoUpdates = on
    }

    fun editCollection(existing: AnimeCollection?) {
        if (!canEditCollections) return
        if (existing == null)
            dialog =
                PhoneDialog.EditCollection(
                    null,
                    null,
                    (dialog as? PhoneDialog.CollectionPicker)?.anime,
                )
        else if (media == "series")
            dialog = PhoneDialog.EditCollection(existing, localCollections.details(existing.id()))
        else
            mutate(block = { site.collectionDetails(existing.id()) }) {
                dialog = PhoneDialog.EditCollection(existing, it)
            }
    }

    fun saveCollection(
        existing: AnimeCollection?,
        title: String,
        description: String,
        public: Boolean,
    ) {
        if (title.isBlank()) {
            notice = tr("Bitte einen Namen eingeben.", "Enter a name.")
            return
        }
        if (media == "series") {
            val initial = (dialog as? PhoneDialog.EditCollection)?.initial
            localCollections.save(existing?.id(), title, description, initial)
            dialog = null
            if (initial != null) chooseCollections(initial) else openLibrary("collections")
            return
        }
        if (!accountAnime) return
        mutate(
            block = {
                if (existing == null) {
                    val value = site.createCollection(title, description)
                    val details = site.collectionDetails(value.id())
                    if (details.isPublic() != public)
                        site.editCollection(value.id(), title, description, public)
                } else site.editCollection(existing.id(), title, description, public)
                true
            }
        ) {
            dialog = null
            openLibrary("collections")
        }
    }

    fun deleteCollection(existing: AnimeCollection) {
        if (media == "series") {
            dialog =
                PhoneDialog.Confirm(
                    tr("Sammlung löschen?", "Delete collection?"),
                    tr(
                        "Nur diese lokale Sammlung wird entfernt.",
                        "Only this local collection will be deleted.",
                    ),
                ) {
                    localCollections.delete(existing.id())
                    openLibrary("collections")
                }
            return
        }
        if (!accountAnime) return
        dialog =
            PhoneDialog.Confirm(
                tr("Sammlung löschen?", "Delete collection?"),
                tr(
                    "Die Sammlung wird aus deinem Konto entfernt.",
                    "The collection will be removed from your account.",
                ),
            ) {
                mutate(
                    block = {
                        site.deleteCollection(existing.id())
                        true
                    }
                ) {
                    openLibrary("collections")
                }
            }
    }

    fun chooseCollections(anime: Anime) {
        if (media == "series") {
            dialog =
                PhoneDialog.CollectionPicker(
                    anime,
                    localCollections.all(),
                    localCollections.selected(anime),
                )
            return
        }
        if (!accountAnime) return
        mutate(block = { site.collections() to site.collectionsFor(anime.seriesId()) }) {
            (all, selected) ->
            dialog =
                if (all.isEmpty())
                    PhoneDialog.Info(
                        tr("Sammlungen", "Collections"),
                        tr("Du hast noch keine Sammlungen.", "You do not have any collections yet."),
                    )
                else PhoneDialog.CollectionPicker(anime, all, selected)
        }
    }

    fun collectionMembership(picker: PhoneDialog.CollectionPicker, id: Long, on: Boolean) {
        if (media == "series") {
            localCollections.membership(id, picker.anime, on)
            chooseCollections(picker.anime)
            return
        }
        if (!accountAnime) return
        mutate(
            block = {
                site.collectionMembership(id, picker.anime.seriesId(), on)
                true
            }
        ) {
            dialog = picker.copy(checked = if (on) picker.checked + id else picker.checked - id)
        }
    }

    fun resume() {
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
        }
        checkFeed(false)
    }

    fun checkFeed(force: Boolean) {
        if (feedBusy || (!force && feedAt > 0 && SystemClock.elapsedRealtime() - feedAt < 600000))
            return
        feedBusy = true
        val realm = (app as CinekanoApp).accountScopeSnapshot()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val follows =
                        if (site.signedIn()) {
                            val all = mutableListOf<Anime>()
                            var next = ""
                            var count = 0
                            do {
                                val page = site.accountList("subscribed", "", next.ifBlank { null })
                                all += page.items()
                                next = page.nextUrl()
                                count++
                            } while (
                                next.isNotBlank() &&
                                    count < 20 &&
                                    realm == (app as CinekanoApp).accountScopeSnapshot()
                            )
                            all
                        } else Library(app, realm, true).all()
                    if (
                        follows.isNotEmpty() && realm == (app as CinekanoApp).accountScopeSnapshot()
                    )
                        SubscriptionFeed(app, realm).scan(follows, site.calendar())
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {} finally {
                feedBusy = false
                feedAt = SystemClock.elapsedRealtime()
                revision++
                if (
                    route == "notifications" && realm == (app as CinekanoApp).accountScopeSnapshot()
                ) {
                    notifications = SubscriptionFeed(app, scope).notices()
                    SubscriptionFeed(app, scope).read()
                }
            }
        }
    }

    fun accountSnapshot() = (app as CinekanoApp).accountScopeSnapshot()

    suspend fun comments(seriesId: Long, episodeId: Long, page: Int) =
        withContext(Dispatchers.IO) { site.comments(seriesId, episodeId, page) }

    suspend fun comment(episodeId: Long, text: String, hide: Boolean, realm: String) =
        withContext(Dispatchers.IO) { site.postComment(episodeId, text, hide, realm) }

    fun continueEntries() = PlaybackStore(app, scope).latestBySeries().take(12)

    fun lastEpisode() =
        detail?.let { data ->
            PlaybackStore(app, scope).last(data.anime().url())?.takeUnless { last ->
                data.episodes().any {
                    it.url().isNotBlank() &&
                        ContentIds.episodeKey(it.url()) == ContentIds.episodeKey(last.episode()) &&
                        !it.available()
                }
            }
        }

    fun episodeStatus(episode: Episode): String {
        val observed = revision
        val store = PlaybackStore(app, scope)
        return when {
            !episode.available() -> tr("Noch nicht verfügbar", "Not available yet")
            episode.seen() || store.seen(episode.url()) -> tr("✓ Gesehen", "✓ Watched")
            store.started(episode.url()) -> tr("◷ Begonnen", "◷ Started")
            else -> episode.languages()
        }
    }
}
