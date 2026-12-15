package de.defcell.cinekano

import android.app.Application
import android.os.Bundle
import de.defcell.cinekano.core.*
import de.defcell.cinekano.core.Models.*
import java.net.CookieManager
import java.util.concurrent.atomic.AtomicInteger
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowLooper

/** Synthetic transport only; never signs in or mutates a real account. */
internal class PhoneFixture {
    val calls = AtomicInteger()
    val site =
        SiteClient(
            object : HttpTransport() {
                override fun send(
                    url: String,
                    method: String,
                    body: String?,
                    headers: MutableMap<String, String>,
                    jar: CookieManager?,
                ): Response {
                    calls.incrementAndGet()
                    val html =
                        when {
                            url.contains("/staffel-") ->
                                """<h1 class='series-hero__title'>Ocean Adventure</h1><p data-desc-text>A long description for the anime</p><nav id='season-nav'><a href='/anime/ocean/staffel-1'>1</a><a href='/anime/ocean/staffel-1'>Staffel 1</a><a href='/anime/ocean/staffel-2'>2</a></nav><table><tr class='episode-row' onclick="window.location='/anime/ocean/staffel-1/episode-1'"><th class='episode-number-cell'>1</th><td><strong class='episode-title-ger'>The Beginning</strong></td></tr></table>"""
                            url.contains("/api/search/suggest") -> "{\"shows\":[]}"
                            url.contains("/ajax") -> "[]"
                            else -> "<h1>Ocean Adventure</h1>"
                        }
                    return Response(
                        url,
                        200,
                        if (html.startsWith("[")) "application/json" else "text/html",
                        html,
                        null,
                    )
                }
            },
            System::currentTimeMillis,
        )
    val anime =
        Anime(
            SiteParser.BASE + "/anime/ocean",
            "Ocean Adventure",
            "",
            "",
            "A synthetic anime",
            "Action",
        )

    init {
        fun field(name: String, value: Any) {
            val f = SiteClient::class.java.getDeclaredField(name)
            f.isAccessible = true
            f.set(site, value)
        }
        field("language", "de")
        field("home", Home(listOf(anime), listOf(Shelf("Angesagt", listOf(anime)))))
        field("homeAt", System.currentTimeMillis())
        field("catalog", listOf(anime))
        field("catalogAt", System.currentTimeMillis())
    }

    fun install(app: Application) {
        PhoneMetadata.enabled = false
        val f = CinekanoApp::class.java.getDeclaredField("site")
        f.isAccessible = true
        f.set(app, site)
        val external =
            object : HttpTransport() {
                override fun send(
                    url: String,
                    method: String,
                    body: String?,
                    headers: MutableMap<String, String>,
                    jar: CookieManager?,
                ): Response {
                    if (url.contains("/sammlungen"))
                        return Response(
                            url,
                            200,
                            "text/html",
                            """<article class="collection-tile"><a href="/sammlung/ocean-1">Ocean Picks</a><a href="/user/demo">Demo</a></article>""",
                            null,
                        )
                    if (url.contains("/sammlung/")) {
                        val prefix = if (url.contains("series.example")) "serie" else "anime"
                        return Response(
                            url,
                            200,
                            "text/html",
                            """<div><a class="show-card" href="/$prefix/ocean"><img alt="Ocean"></a></div>""",
                            null,
                        )
                    }
                    val html =
                        if (url.contains("series.example"))
                            """<h1>Ocean Series</h1><a href='/serie/ocean'><img src='/poster.webp'><h3>Ocean Series</h3></a><a href='/serie/ocean/staffel-1'>1</a><table><tr class='episode-row' onclick="window.location='/serie/ocean/staffel-1/episode-1'"><th>1</th><td class='episode-title-ger'>Arrival</td></tr></table>"""
                        else
                            """<h1>Ocean Film</h1><a href='/films/42-ocean.html'><img src='/poster.webp'><h3 class='poster__title'>Ocean Film</h3></a><div class='tabs-block__content'><iframe data-src='https://video.example/e/demo'></iframe></div>"""
                    return Response(url, 200, "text/html", html, null)
                }
            }
        val gateway =
            CatalogGateway(
                site,
                listOf(
                    CatalogConfig("series", "https://series.example/", setOf("series.example")),
                    CatalogConfig("movies", "https://movies.example/", setOf("movies.example")),
                ),
                external,
            )
        for ((name, value) in listOf("gateway" to gateway, "gatewaySite" to site)) {
            CinekanoApp::class.java.getDeclaredField(name).apply {
                isAccessible = true
                set(app, value)
            }
        }
        app.getSharedPreferences("preferences", 0).edit().putString("language", "de").commit()
    }
}

internal fun awaitPhone(predicate: () -> Boolean) {
    repeat(150) {
        ShadowLooper.idleMainLooper()
        if (predicate()) return
        Thread.sleep(10)
    }
    assertTrue("Async result missing", predicate())
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = CinekanoApp::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@LooperMode(LooperMode.Mode.PAUSED)
class PhoneModelTest {
    private lateinit var fixture: PhoneFixture
    private lateinit var m: PhoneModel

    @Before
    fun setup() {
        fixture = PhoneFixture()
        val app = RuntimeEnvironment.getApplication()
        fixture.install(app)
        m = PhoneModel(app)
    }

    @Test
    fun movieSearchIncludesTitlesFromLaterCataloguePagesWithoutMoreButton() {
        val transport =
            object : HttpTransport() {
                override fun send(
                    url: String,
                    method: String,
                    body: String?,
                    headers: MutableMap<String, String>,
                    jar: CookieManager?,
                ): Response {
                    val second = url.contains("page/2")
                    val html =
                        "<div id='dle-content'><a class='poster' href='/films/" +
                            (if (second) "99-second" else "42-first") +
                            ".html'><h3 class='poster__title'>" +
                            (if (second) "Hidden Second" else "First Film") +
                            "</h3></a></div>" +
                            if (second) ""
                            else
                                "<div class='pagination__btn-loader'><a href='/films/page/2/'>More</a></div>"
                    return Response(url, 200, "text/html", html, null)
                }
            }
        val gateway =
            CatalogGateway(
                fixture.site,
                listOf(CatalogConfig("movies", "https://movies.example/", setOf("movies.example"))),
                transport,
            )
        CinekanoApp::class.java.getDeclaredField("gateway").apply {
            isAccessible = true
            set(m.app, gateway)
        }
        m.navigate("movies")
        awaitPhone { !m.busy }
        m.navigate("search")
        awaitPhone { !m.searchLoading }
        assertEquals(2, m.catalog.size)
        m.changeQuery("Hidden")
        awaitPhone { m.matches.size == 1 }
        assertEquals("Hidden Second", m.matches.single().title())
    }

    @Test
    fun repeatedMoviePageDoesNotReplaceCompleteCache() {
        val store = MovieIndexStore(m.app, "")
        val saved = Anime("https://movies.example/films/80-saved.html", "Saved", "", "", "", "")
        store.write(listOf(saved))
        val transport =
            object : HttpTransport() {
                override fun send(
                    url: String,
                    method: String,
                    body: String?,
                    headers: MutableMap<String, String>,
                    jar: CookieManager?,
                ): Response {
                    val html =
                        """<div id='dle-content'><a class='poster' href='/films/1-other.html'><h3 class='poster__title'>Incomplete</h3></a></div><div class='pagination__btn-loader'><a href='/films/page/2/'>More</a></div>"""
                    return Response(url, 200, "text/html", html, null)
                }
            }
        val gateway =
            CatalogGateway(
                fixture.site,
                listOf(CatalogConfig("movies", "https://movies.example/", setOf("movies.example"))),
                transport,
            )
        CinekanoApp::class.java.getDeclaredField("gateway").apply {
            isAccessible = true
            set(m.app, gateway)
        }
        m.navigate("movies")
        awaitPhone { !m.busy }
        m.navigate("search")
        awaitPhone { !m.searchLoading }
        m.refresh()
        awaitPhone { !m.searchLoading }
        assertTrue(m.searchError)
        assertEquals("Saved", m.catalog.single().title())
        assertEquals("Saved", store.read()!!.first.single().title())
    }

    @Test
    fun localListsAndContinuationUseTheSameR5Storage() {
        Library(m.app, "guest").set(fixture.anime, true)
        m.navigate("library")
        assertEquals("Ocean Adventure", m.libraryItems.single().title())
        m.openDetail(fixture.anime.url())
        awaitPhone { m.detail != null }
        m.toggle(true)
        assertTrue(Library(m.app, "guest", true).contains(fixture.anime.url()))
        m.navigate("movies")
        m.navigate("library")
        assertTrue(m.libraryItems.isEmpty())
        assertFalse(m.accountAnime)
        m.navigate("home")
        awaitPhone { !m.busy }
        assertEquals("Ocean Adventure", m.home!!.featured().single().title())
    }

    @Test
    fun seasonSelectionIsDeduplicatedAndDoesNotReloadCurrentSeason() {
        m.openDetail(fixture.anime.url())
        awaitPhone { m.detail != null }
        assertTrue(m.detailUrl.endsWith("staffel-1"))
        assertEquals(2, m.seasons.size)
        val calls = fixture.calls.get()
        val detail = m.detail
        m.switchSeason(m.detailUrl)
        ShadowLooper.idleMainLooper()
        assertEquals(calls, fixture.calls.get())
        assertSame(detail, m.detail)
        m.switchSeason(fixture.anime.url() + "/staffel-2")
        assertFalse(m.busy)
        assertNotNull(m.detail)
        awaitPhone { m.detailUrl.endsWith("staffel-2") }
        m.switchSeason(fixture.anime.url() + "/staffel-1")
        assertTrue(m.detailUrl.endsWith("staffel-1"))
        assertFalse(m.busy)
        m.switchSeason(fixture.anime.url() + "/staffel-2")
        val next = PhoneModel(m.app)
        next.openDetail(fixture.anime.url())
        awaitPhone { next.detail != null }
        assertTrue(next.detailUrl.endsWith("staffel-2"))
    }

    @Test
    fun routeAndQuerySurviveActivityStateRestoreWithoutPasswords() {
        m.navigate("movies")
        m.navigate("search")
        m.query = "saved query"
        val state = Bundle()
        m.save(state)
        val next = PhoneModel(m.app)
        next.restore(state)
        assertEquals("movies", next.media)
        assertEquals("search", next.route)
        assertEquals("saved query", next.query)
        assertFalse(state.keySet().any { it.contains("password", true) })
    }

    @Test
    fun mutationsAreSerializedAcrossTwoScreensSharingTheAccount() {
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val secondStarted = java.util.concurrent.atomic.AtomicBoolean(false)
        val finished = java.util.concurrent.atomic.AtomicInteger()
        val other = PhoneModel(m.app)
        m.mutate(
            block = {
                entered.countDown()
                release.await(3, java.util.concurrent.TimeUnit.SECONDS)
                true
            }
        ) {
            finished.incrementAndGet()
        }
        awaitPhone { entered.count == 0L }
        other.mutate(
            block = {
                secondStarted.set(true)
                true
            }
        ) {
            finished.incrementAndGet()
        }
        try {
            Thread.sleep(150)
            assertFalse(secondStarted.get())
        } finally {
            release.countDown()
        }
        awaitPhone { finished.get() == 2 }
        assertTrue(secondStarted.get())
    }

    @Test
    fun externalListsAndProgressSurviveAnimeAccountChanges() {
        m.navigate("movies")
        awaitPhone { !m.busy }
        m.openDetail("https://movies.example/films/42-ocean.html")
        awaitPhone { m.detail != null }
        m.toggle(false)
        assertTrue(
            Library(m.app, "local_movies").contains("https://movies.example/films/42-ocean.html")
        )
        PlaybackStore(m.app, "local_movies")
            .save(
                PlaybackStore.Entry(
                    "https://movies.example/films/42-ocean.html",
                    "Ocean Film",
                    "",
                    "https://movies.example/films/42-ocean.html",
                    "de",
                    "",
                    5000,
                    100000,
                    1,
                )
            )
        CinekanoApp::class.java.getDeclaredField("currentScope").apply {
            isAccessible = true
            set(m.app, "account-demo")
        }
        m.resume()
        assertEquals("movies", m.media)
        assertNotNull(m.detail)
        assertEquals("local_movies", m.scope)
        assertTrue(m.watchlisted)
        assertEquals(1, m.continueEntries().size)
        assertTrue(Library(m.app, "account-demo").all().isEmpty())
    }

    @Test
    fun backgroundRefreshKeepsSettingsOpen() {
        m.navigate("account")
        m.reloadAll()
        awaitPhone { !m.refreshing }
        assertEquals("account", m.route)
        assertNotNull(m.home)
    }

    @Test
    fun brandPaletteOverridesOldSavedPalette() {
        m.app.getSharedPreferences("preferences", 0).edit().putInt("palette", 4).commit()
        assertEquals(1, Appearance.PALETTES.size)
        assertEquals("CINEKANO", Appearance.current(m.app).name())
        assertEquals(0xfffb7185.toInt(), Appearance.current(m.app).primary())
    }

    @Test
    fun ownSeriesCollectionsSurviveRestartAndDoNotTouchAnime() {
        val series = Anime("https://series.example/serie/ocean/staffel-2", "Ocean", "", "", "", "")
        m.navigate("series")
        awaitPhone { !m.busy }
        m.chooseCollections(series)
        m.editCollection(null)
        m.saveCollection(null, "Abends", "Drama", false)
        val picker = m.dialog as PhoneDialog.CollectionPicker
        val list = picker.collections.single()
        assertTrue(list.id() in picker.checked)
        m.collectionMembership(picker, list.id(), true)
        val store = CollectionStore(m.app)
        assertEquals(1, store.items(list.id()).size)
        assertEquals("https://series.example/serie/ocean", store.items(list.id()).single().url())
        m.openLibrary("collections")
        m.editCollection(list)
        m.saveCollection(list, "Wochenende", "Neue Beschreibung", false)
        assertEquals("Wochenende", store.details(list.id()).title())
        assertFalse(store.details(list.id()).isPublic())
        m.openCollection(m.collections.single())
        m.chooseCollections(series)
        m.collectionMembership(m.dialog as PhoneDialog.CollectionPicker, list.id(), false)
        assertTrue(store.items(list.id()).isEmpty())
        m.deleteCollection(list)
        (m.dialog as PhoneDialog.Confirm).accept()
        assertTrue(store.all().isEmpty())
        assertEquals(0, fixture.calls.get())
    }

    @Test
    fun bookmarkIsPersistentAndScopedToProvider() {
        m.navigate("series")
        m.browseCommunity()
        awaitPhone { !m.community.loading }
        val entry = m.community.entries.single()
        m.community.toggle(entry)
        val other = PhoneModel(m.app)
        other.browseCommunity(true)
        assertTrue(other.community.saved.isEmpty())
        other.navigate("series")
        other.browseCommunity(true)
        assertEquals(entry, other.community.saved.single())
        other.community.open(entry)
        awaitPhone { !other.community.loading }
        assertEquals("Ocean", other.community.titles.single().title())
        other.community.toggle(entry)
        assertTrue(CollectionStore(m.app).saved("series").isEmpty())
        assertEquals(0, fixture.calls.get())
    }
}
