package app.cinekano.core

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.CalendarEpisode
import app.cinekano.core.Models.Collection
import app.cinekano.core.Models.CollectionDetails
import app.cinekano.core.Models.Comment
import app.cinekano.core.Models.CommentsPage
import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.EpisodePage
import app.cinekano.core.Models.Home
import app.cinekano.core.Models.Link
import app.cinekano.core.Models.Media
import app.cinekano.core.Models.Membership
import app.cinekano.core.Models.Provider
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.TreeMap
import java.util.UUID

/** Session-bound AniWorld data client. No password or cookies are written to disk. */
class SiteClient(
    private val transport: HttpTransport = HttpTransport(),
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val publicMirrors = listOf("https://aniworld.cc", "https://186.2.175.111")
    @Volatile private var primaryRetryAt = Long.MIN_VALUE

    class InvalidCredentials : IOException()

    data class Response(
        val url: String,
        val html: String,
        val status: Int,
        val publicOrigin: String = SiteParser.BASE,
    )

    @Volatile
    private var sessionChanged: () -> Unit = {}
    private var sessionIssuedAt: Long = 0L

    @Volatile
    private var cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)

    @Volatile
    private var signedIn: Boolean = false

    @Volatile
    private var csrf: String = ""

    @Volatile
    private var profile: String = ""

    @Volatile
    private var language: String = "de"

    @Volatile
    private var catalog: List<Anime>? = null

    @Volatile
    private var home: Home? = null

    @Volatile
    private var homeAt: Long = 0L

    @Volatile
    private var catalogAt: Long = 0L

    @Volatile
    private var homeStale: Boolean = false

    @Volatile
    private var catalogStale: Boolean = false

    private var genreIndex: Map<String, List<Anime>>? = null

    fun signedIn(): Boolean = signedIn
    fun homeStale(): Boolean = homeStale
    fun cachedCatalogue(): List<Anime> = catalog.orEmpty()
    fun catalogStale(): Boolean = catalogStale

    @Synchronized
    fun accountScope(): String {
        if (!signedIn) return "guest"
        return try {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest(profile.toByteArray(StandardCharsets.UTF_8))
            buildString {
                for (i in 0 until 10) append(String.format(Locale.ROOT, "%02x", bytes[i]))
            }
        } catch (_: Exception) {
            "account"
        }
    }

    fun language(value: String) {
        val lang = if (value == "en") "en" else "de"
        if (lang != language) {
            language = lang
            homeAt = 0L
            catalogAt = 0L
        }
    }

    @Throws(IOException::class)
    fun home(force: Boolean = false): Home {
        val cached = home
        if (!force && cached != null && fresh(homeAt, 300_000L)) return cached
        return try {
            val next = SiteParser.home(get("${SiteParser.BASE}/").html)
            if (next.shelves.isEmpty()) {
                throw IOException("Die Startseite konnte nicht gelesen werden. Bitte später erneut versuchen.")
            }
            home = next
            homeAt = clock()
            homeStale = false
            next
        } catch (error: IOException) {
            if (cached != null) {
                homeStale = true
                cached
            } else {
                throw error
            }
        }
    }

    @Throws(IOException::class)
    fun catalog(force: Boolean = false): List<Anime> {
        val cached = catalog
        if (!force && cached != null && fresh(catalogAt, 21_600_000L)) return cached
        return try {
            val next = SiteParser.catalog(get("${SiteParser.BASE}/animes").html)
            if (next.isEmpty()) {
                throw IOException("Der Katalog konnte nicht geladen werden. Deine gespeicherten Daten bleiben erhalten.")
            }
            catalog = next
            catalogAt = clock()
            catalogStale = false
            next
        } catch (error: IOException) {
            if (cached != null) {
                catalogStale = true
                cached
            } else {
                throw error
            }
        }
    }

    @Synchronized
    @Throws(IOException::class)
    fun genres(): List<Link> {
        val parsed = GenreIndex.parse(
            get("${SiteParser.BASE}/animes?by=genre").html,
            SiteParser.BASE,
            SiteParser::siteUrl
        )
        genreIndex = parsed
        return GenreIndex.options(parsed)
    }

    @Synchronized
    @Throws(IOException::class)
    fun browseGenre(query: String, genre: String): AccountPage {
        if (genreIndex == null) genres()
        return GenreIndex.search(genreIndex.orEmpty(), genre, query)
    }

    private fun fresh(at: Long, ttl: Long): Boolean {
        val age = clock() - at
        return at > 0L && age in 0 until ttl
    }

    @Throws(IOException::class)
    fun suggestTitles(query: String): List<Anime> {
        val term = query.trim().take(150)
        if (term.isBlank()) return emptyList()
        val document = get("${SiteParser.BASE}/api/search/suggest?term=${enc(term)}").html
        val entries = JsonParser.parseString(document).asJsonObject.getAsJsonArray("shows") ?: return emptyList()
        return entries.mapNotNull { value ->
            if (!value.isJsonObject) return@mapNotNull null
            val row = value.asJsonObject
            val url = SiteParser.seriesKey(SiteParser.siteUrl(string(row, "url")))
            val title = string(row, "name").trim()
            if (url.isBlank() || title.isBlank()) return@mapNotNull null
            Anime(url, title, "", "", "", "", listedYear = string(row, "year").toIntOrNull() ?: 0)
        }.distinctBy { it.url }
    }

    @Throws(IOException::class)
    fun cover(anime: Anime): String {
        if (anime.poster.isNotBlank()) return anime.poster
        try {
            val result = JsonParser.parseString(
                get("${SiteParser.BASE}/api/search/suggest?term=${enc(anime.title)}").html
            ).asJsonObject
            for (value in result.getAsJsonArray("shows")) {
                val item = value.asJsonObject
                if (SiteParser.seriesKey(SiteParser.siteUrl(string(item, "url"))) == SiteParser.seriesKey(anime.url)) {
                    val poster = string(item, "poster")
                    if (posterFileRegex.matches(poster)) {
                        return "${SiteParser.BASE}/media/images/channel/desktop/$poster"
                    }
                    val safe = SiteParser.siteUrl(poster)
                    if (safe.isNotBlank()) return safe
                }
            }
        } catch (_: RuntimeException) {
        }
        return detail(anime.url).anime.poster
    }

    @Throws(IOException::class)
    fun detail(url: String): Detail {
        val response = get(url)
        val parsed = SiteParser.detail(response.html, response.url)
        if (parsed.anime.title.isBlank()) {
            throw IOException("Diese Serie konnte nicht gelesen werden.")
        }
        return parsed
    }

    @Throws(IOException::class)
    fun episode(url: String): EpisodePage {
        val response = get(url)
        return SiteParser.episode(response.html, response.url)
    }

    @Synchronized
    @Throws(IOException::class)
    fun login(email: String, password: CharArray) {
        cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
        signedIn = false
        profile = ""
        csrf = ""
        home = null
        homeAt = 0L
        try {
            val form = SiteParser.loginForm(get("${SiteParser.BASE}/login").html)
            val body = "_token=${enc(form.token)}&email=${enc(email)}&password=${enc(String(password))}"
            val result = siteRequest(
                form.action, body, ajax = false, write = false,
                referer = "${SiteParser.BASE}/login", loginSubmission = true,
            )
            if (SiteParser.loginRejectedCredentials(result.html)) throw InvalidCredentials()
            val account = get("${SiteParser.BASE}/account")
            if (!SiteParser.authenticated(account.html) || account.url.contains("/login")) {
                throw IOException("Die Anmeldung wurde nicht bestätigt.")
            }
            profile = SiteParser.accountProfile(account.html).ifBlank { UUID.randomUUID().toString() }
            signedIn = true
            sessionIssuedAt = System.currentTimeMillis()
            homeAt = 0L
        } catch (_: IllegalArgumentException) {
            throw IOException("Das Anmeldeformular konnte nicht gelesen werden.")
        } finally {
            password.fill('\u0000')
            if (!signedIn) {
                cookies.cookieStore.removeAll()
                csrf = ""
            }
            sessionChanged()
        }
    }

    @Synchronized
    @Throws(IOException::class)
    fun logout() {
        try {
            if (signedIn) {
                ensureCsrf()
                siteRequest(
                    "${SiteParser.BASE}/logout",
                    "_token=${enc(csrf)}",
                    ajax = false,
                    write = false,
                    referer = "${SiteParser.BASE}/account"
                )
            }
        } finally {
            cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
            signedIn = false
            csrf = ""
            profile = ""
            home = null
            homeAt = 0L
            sessionChanged()
        }
    }

    @Throws(IOException::class)
    fun accountList(kind: String, query: String?, nextUrl: String?): AccountPage {
        requireLogin()
        val suffix = when (kind) {
            "subscribed" -> "subscribed"
            "watch-history" -> "watch-history"
            else -> "watchlist"
        }
        var url = "${SiteParser.BASE}/account/$suffix?per=50&q=${enc(query.orEmpty())}"
        if (!nextUrl.isNullOrBlank()) {
            val safe = SiteParser.siteUrl(nextUrl)
            if (safe.isBlank() || URI.create(safe).path != "/account/$suffix") {
                throw IOException("Ungültige nächste Listenseite.")
            }
            url = safe
        }
        val response = authorized(url)
        return accountTitles(SiteParser.accountList(response.html, url))
    }

    private fun accountTitles(page: AccountPage): AccountPage {
        if (page.items.isEmpty()) return page
        val names = HashMap<String, Anime>()
        try {
            for (anime in catalog()) names[SiteParser.seriesKey(anime.url)] = anime
        } catch (_: IOException) {
        }
        val items = page.items.map { raw ->
            val known = names[SiteParser.seriesKey(raw.url)]
            var title = known?.title ?: raw.title
            if (title.isBlank()) {
                val path = URI.create(SiteParser.seriesKey(raw.url)).path.orEmpty()
                title = path.substringAfterLast('/').replace('-', ' ')
            }
            val poster = if (raw.poster.isBlank() && known != null) known.poster else raw.poster
            Anime(
                url = raw.url,
                title = title,
                poster = poster,
                backdrop = raw.backdrop,
                description = raw.description,
                label = raw.label,
                aliases = known?.aliases ?: title,
                seriesId = raw.seriesId,
                portraitBackdrop = raw.portraitBackdrop
            )
        }
        return AccountPage(items, page.nextUrl)
    }

    @Throws(IOException::class)
    fun membership(anime: Anime): Membership {
        val key = SiteParser.seriesKey(anime.url)
        return Membership(
            watchlisted = containsOnServer("watchlist", key),
            subscribed = containsOnServer("subscribed", key)
        )
    }

    @Throws(IOException::class)
    fun toggleSeries(anime: Anime, subscription: Boolean): Boolean {
        requireLogin()
        if (anime.seriesId <= 0) throw IOException("Die Serienkennung fehlt. Bitte die Serie neu laden.")
        ensureCsrf()
        val path = "/series/${anime.seriesId}" + if (subscription) "/favorite/toggle" else "/watch-later/toggle"
        val obj = jsonObject(siteRequest("${SiteParser.BASE}$path", "", ajax = true, write = true, referer = anime.url))
        val active = booleanValue(obj.get("active"))
        if (active != null) return active
        return containsOnServer(if (subscription) "subscribed" else "watchlist", SiteParser.seriesKey(anime.url))
    }

    @Throws(IOException::class)
    private fun containsOnServer(kind: String, key: String): Boolean {
        var url = "${SiteParser.BASE}/account/$kind?per=250"
        for (page in 0 until 50) {
            val response = authorized(url)
            val list = SiteParser.accountList(response.html, url)
            if (list.items.any { SiteParser.seriesKey(it.url) == key }) return true
            if (list.nextUrl.isBlank()) return false
            url = list.nextUrl
        }
        throw IOException("Die Liste ist zu groß. Bitte erneut laden.")
    }

    @Throws(IOException::class)
    fun collections(): List<Collection> {
        requireLogin()
        val response = authorized("${SiteParser.BASE}/api/collections/my?term=")
        return try {
            val array = JsonParser.parseString(response.html).asJsonArray
            array.map { item ->
                val obj = item.asJsonObject
                Collection(
                    id = obj.get("id").asLong,
                    title = obj.get("title").asString,
                    count = obj.get("items_count").asInt
                )
            }
        } catch (_: RuntimeException) {
            throw IOException("Die Sammlungen konnten nicht gelesen werden.")
        }
    }

    @Throws(IOException::class)
    fun collectionsFor(seriesId: Long): Set<Long> {
        requireLogin()
        val obj = jsonObject(authorized("${SiteParser.BASE}/api/collections/for-series/$seriesId"))
        return try {
            obj.getAsJsonArray("collection_ids").map { it.asLong }.toSet()
        } catch (_: RuntimeException) {
            throw IOException("Die Zuordnung konnte nicht gelesen werden.")
        }
    }

    @Throws(IOException::class)
    fun collectionMembership(collectionId: Long, seriesId: Long, on: Boolean) {
        requireLogin()
        ensureCsrf()
        if (collectionId <= 0 || seriesId <= 0) throw IOException("Ungültige Sammlung.")
        val body = Gson().toJson(mapOf("collection_id" to collectionId, "series_id" to seriesId, "on" to on))
        val result = jsonObject(
            siteRequest(
                "${SiteParser.BASE}/api/collections/toggle",
                body,
                ajax = true,
                write = true,
                referer = "${SiteParser.BASE}/account/collections"
            )
        )
        if (!result.has("ok") || !result.get("ok").asBoolean) {
            throw IOException("Die Sammlung wurde nicht bestätigt.")
        }
    }

    @Throws(IOException::class)
    fun collectionItems(id: Long): AccountPage {
        requireLogin()
        if (id <= 0) throw IOException("Ungültige Sammlung.")
        val url = "${SiteParser.BASE}/account/collections/$id"
        return accountTitles(SiteParser.accountList(authorized(url).html, url))
    }

    @Throws(IOException::class)
    fun createCollection(title: String, description: String): Collection {
        requireLogin()
        validateCollection(title, description)
        val previous = collections().map { it.id }.toSet()
        authorized("${SiteParser.BASE}/account/collections")
        ensureCsrf()
        siteRequest(
            "${SiteParser.BASE}/account/collections",
            "_token=${enc(csrf)}&title=${enc(title.trim())}&description=${enc(description.trim())}",
            ajax = false,
            write = true,
            referer = "${SiteParser.BASE}/account/collections"
        )
        return collections().firstOrNull { it.id !in previous && it.title == title.trim() }
            ?: throw IOException("Die neue Sammlung wurde nicht eindeutig bestätigt. Bitte die Liste neu laden.")
    }

    @Throws(IOException::class)
    fun collectionDetails(id: Long): CollectionDetails {
        val html = authorized("${SiteParser.BASE}/account/collections/$id").html
        val form = collectionForm(html, id, deletion = false)
        val title = form.selectFirst("input[name=title]")
        val description = form.selectFirst("textarea[name=description],input[name=description]")
        val visibility = form.selectFirst("input[name=is_public]")
        return CollectionDetails(
            id = id,
            title = title?.`val`().orEmpty(),
            description = description?.`val`().orEmpty(),
            isPublic = visibility != null && visibility.hasAttr("checked")
        )
    }

    @Throws(IOException::class)
    fun editCollection(id: Long, title: String, description: String, isPublic: Boolean) {
        validateCollection(title, description)
        val url = "${SiteParser.BASE}/account/collections/$id"
        val html = authorized(url).html
        val form = collectionForm(html, id, deletion = false)
        val body = "${formFields(form)}&title=${enc(title.trim())}&description=${enc(description.trim())}&is_public=${if (isPublic) "1" else "0"}"
        siteRequest(url, body, ajax = false, write = true, referer = url)
        val check = collectionDetails(id)
        if (check.title != title.trim() || check.description != description.trim() || check.isPublic != isPublic) {
            throw IOException("Die Änderung wurde nicht eindeutig bestätigt. Bitte die Sammlung neu laden.")
        }
    }

    @Throws(IOException::class)
    fun deleteCollection(id: Long) {
        val url = "${SiteParser.BASE}/account/collections/$id"
        val html = authorized(url).html
        val form = collectionForm(html, id, deletion = true)
        siteRequest(url, formFields(form), ajax = false, write = true, referer = url)
        if (collections().any { it.id == id }) {
            throw IOException("Das Entfernen wurde nicht bestätigt. Bitte die Liste neu laden.")
        }
    }

    @Throws(IOException::class)
    fun calendar(): Map<String, List<CalendarEpisode>> {
        val response = get("${SiteParser.BASE}/api/calendar")
        return try {
            val data = JsonParser.parseString(response.html).asJsonObject
            val days = TreeMap<String, List<CalendarEpisode>>()
            for ((dayKey, element) in data.entrySet()) {
                val entries = element.asJsonArray.map { value ->
                    val e = value.asJsonObject
                    val rawUrl = string(e, "url")
                        .ifBlank { string(e, "episode_url") }
                        .ifBlank { string(e, "episodeUrl") }
                        .ifBlank { string(e, "series_url") }
                        .ifBlank { string(e, "seriesUrl") }
                        .ifBlank { string(e, "link") }
                        .ifBlank { string(e, "href") }
                        .ifBlank {
                            val slug = string(e, "series_slug").ifBlank { string(e, "slug") }
                            if (slug.isNotBlank()) "${SiteParser.BASE}/anime/stream/$slug" else ""
                        }
                    val url = SiteParser.siteUrl(rawUrl)
                    val posterRaw = if (e.has("cover_url")) string(e, "cover_url") else string(e, "poster")
                    CalendarEpisode(
                        date = dayKey,
                        time = string(e, "time"),
                        title = string(e, "title"),
                        url = url,
                        poster = SiteParser.siteUrl(posterRaw),
                        language = string(e, "language").ifBlank { string(e, "language_id") },
                        trackKey = CatalogMarkup.calendarTrack(e),
                        released = e.has("released") && e.get("released").asBoolean
                    )
                }
                days[dayKey] = entries
            }
            days
        } catch (_: RuntimeException) {
            throw IOException("Der Kalender konnte nicht gelesen werden.")
        }
    }

    @Throws(IOException::class)
    fun markSeen(page: EpisodePage) {
        markSeen(page, accountScope())
    }

    @Synchronized
    @Throws(IOException::class)
    fun markSeen(page: EpisodePage, expectedScope: String) {
        requireLogin()
        if (accountScope() != expectedScope || page.seriesId <= 0 || page.episodeId <= 0) return
        ensureCsrf()
        val body = Gson().toJson(
            mapOf(
                "series_id" to page.seriesId,
                "episode_id" to page.episodeId,
                "season_no" to page.seasonNumber,
                "episode_no" to page.episodeNumber,
                "seen" to true
            )
        )
        jsonObject(
            siteRequest("${SiteParser.BASE}/api/episodes/watched", body, ajax = true, write = true, referer = "${SiteParser.BASE}/")
        )
    }

    @Throws(IOException::class)
    private fun jsonObject(response: Response): JsonObject {
        return try {
            JsonParser.parseString(response.html).asJsonObject
        } catch (_: RuntimeException) {
            throw IOException("Unerwartete Antwort. Bitte die Daten neu laden.")
        }
    }

    @Throws(IOException::class)
    private fun requireLogin() {
        if (!signedIn) throw IOException("Bitte melde dich mit deinem AniWorld-Konto an.")
    }

    @Throws(IOException::class)
    private fun ensureCsrf() {
        if (csrf.isBlank()) authorized("${SiteParser.BASE}/account")
        if (csrf.isBlank()) throw IOException("Die Sitzung muss neu angemeldet werden.")
    }

    @Throws(IOException::class)
    private fun authorized(url: String): Response {
        requireLogin()
        val response = get(url)
        val loginForm = response.html.trim().startsWith("<") &&
            Jsoup.parse(response.html).selectFirst("form[action='/login'],form[action='https://aniworld.to/login']") != null
        if (URI.create(response.url).path == "/login" || loginForm) {
            signedIn = false
            sessionChanged()
            throw IOException("Deine Sitzung ist abgelaufen. Bitte erneut anmelden.")
        }
        return response
    }

    @Throws(IOException::class)
    fun get(url: String): Response {
        val uri = HttpTransport.https(url)
        val public = uri.host == "aniworld.to" && uri.normalize().rawPath == uri.rawPath &&
            (uri.path in listOf("/", "/animes", "/api/calendar", "/api/search/suggest") ||
                uri.path.startsWith("/anime/"))
        if (!public || clock() >= primaryRetryAt) {
            try {
                return siteRequest(url, null, ajax = false, write = false, referer = "${SiteParser.BASE}/")
            } catch (error: IOException) {
                if (!public || !error.unavailable()) throw error
                primaryRetryAt = clock() + 120_000
            }
        }
        // No account cookies, CSRF token or login requests on alternate origins.
        val suffix = uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "")
        for (mirror in publicMirrors) {
            val response = try {
                transport.send(mirror + suffix, "GET", null, mapOf("Accept-Language" to language), null)
            } catch (error: IOException) {
                if (!error.unavailable()) throw error
                continue
            }
            if (response.status in 500..599 || response.status == 408) continue
            if (response.status != 200 || StreamResolver.challenge(response.body)) {
                throw IOException("Katalog momentan nicht verfügbar (${response.status}).")
            }
            return Response(url, response.body.replace("$mirror/", "${SiteParser.BASE}/"), 200, mirror)
        }
        throw ServiceUnavailable()
    }

    @Throws(IOException::class)
    private fun siteRequest(
        initial: String,
        initialBody: String?,
        ajax: Boolean,
        write: Boolean,
        referer: String,
        loginSubmission: Boolean = false,
    ): Response {
        var current = initial
        var body = initialBody
        val session = cookies
        for (hops in 0 until 6) {
            if (SiteParser.siteUrl(current).isBlank()) {
                throw IOException("Fremde AniWorld-Weiterleitung abgelehnt.")
            }
            val headers = HashMap<String, String>()
            headers["Accept-Language"] = if (language == "en") "en-US,en;q=0.9" else "de-DE,de;q=0.9"
            headers["Referer"] = referer
            if (ajax) {
                headers["Accept"] = "application/json"
                headers["X-Requested-With"] = "XMLHttpRequest"
                if (csrf.isNotBlank()) headers["X-CSRF-TOKEN"] = csrf
            }
            if (body != null) {
                headers["Origin"] = SiteParser.BASE
                headers["Content-Type"] = if (write && body.startsWith("{")) {
                    "application/json"
                } else {
                    "application/x-www-form-urlencoded; charset=UTF-8"
                }
            }
            val response = transport.send(
                current,
                if (body == null) "GET" else "POST",
                body,
                headers,
                session
            )
            if (session !== cookies) {
                throw IOException("Das Konto wurde gewechselt. Bitte die Daten neu laden.")
            }
            if (response.status in 300..399) {
                val location = response.location ?: throw IOException("Ungültige Weiterleitung.")
                if (body != null && (response.status == 307 || response.status == 308)) {
                    throw IOException("Diese Anmeldeweiterleitung wird nicht unterstützt.")
                }
                current = URI.create(current).resolve(location).toString()
                body = null
                continue
            }
            if (loginSubmission && body != null && response.status == 401 &&
                !StreamResolver.challenge(response.body)
            ) throw InvalidCredentials()
            if (response.status == 401 || response.status == 419) {
                signedIn = false
                throw IOException("Die Sitzung ist abgelaufen. Bitte erneut anmelden.")
            }
            if (response.status == 403 || StreamResolver.challenge(response.body)) {
                throw IOException("Die Website verlangt gerade eine zusätzliche Prüfung. Bitte später erneut versuchen.")
            }
            if (response.status == 429) {
                throw IOException("Zu viele Anfragen. Bitte etwas warten.")
            }
            if (response.status in 500..599 || response.status == 408) throw ServiceUnavailable()
            if (response.status >= 400 && !(response.status == 422 && !write)) {
                throw IOException("Die Website ist gerade nicht erreichbar (${response.status}).")
            }
            val token = if (response.type.lowercase(Locale.ROOT).contains("html")) {
                SiteParser.csrf(response.body)
            } else {
                ""
            }
            if (token.isNotBlank()) csrf = token
            if (signedIn) sessionChanged()
            return Response(current, response.body, response.status)
        }
        throw IOException("Zu viele Weiterleitungen.")
    }

    @Throws(IOException::class)
    fun comments(seriesId: Long, episodeId: Long, page: Int): CommentsPage {
        if (seriesId <= 0 && episodeId <= 0) throw IOException("Kommentare noch nicht verfügbar.")
        val target = if (episodeId > 0) "/api/episodes/$episodeId" else "/api/series/$seriesId"
        val response = get("${SiteParser.BASE}$target/comments?sort=newest&page=${maxOf(1, page)}")
        return try {
            val data = JsonParser.parseString(response.html).asJsonObject
            val comments = data.getAsJsonArray("data").map { value ->
                val item = value.asJsonObject
                val user = if (item.has("user") && item.get("user").isJsonObject) {
                    item.getAsJsonObject("user")
                } else {
                    JsonObject()
                }
                val author = string(user, "username").ifBlank { string(user, "name") }
                val body = Jsoup.parse(string(item, "body")).text()
                val spoiler = booleanValue(item.get("spoiler")) ?: booleanValue(item.get("spoiler_requested")) ?: false
                Comment(item.get("id").asLong, author, body, spoiler)
            }
            val current = if (data.has("current_page")) data.get("current_page").asInt else page
            val last = if (data.has("last_page")) data.get("last_page").asInt else page
            CommentsPage(comments, if (current < last) current + 1 else 0)
        } catch (_: RuntimeException) {
            throw IOException("Kommentare konnten nicht gelesen werden.")
        }
    }

    @Synchronized
    @Throws(IOException::class)
    fun postComment(episodeId: Long, text: String?, spoiler: Boolean, expectedScope: String) {
        requireLogin()
        if (accountScope() != expectedScope) throw IOException("Das Konto wurde gewechselt.")
        if (episodeId <= 0 || text == null || text.trim().isBlank() || text.length > 5000) {
            throw IOException("Kommentar ungültig (maximal 5000 Zeichen).")
        }
        ensureCsrf()
        val body = Gson().toJson(mapOf("body" to text.trim(), "spoiler" to spoiler))
        jsonObject(
            siteRequest(
                "${SiteParser.BASE}/api/episodes/$episodeId/comments",
                body,
                ajax = true,
                write = true,
                referer = "${SiteParser.BASE}/"
            )
        )
    }

    fun onSessionChanged(listener: (() -> Unit)?) {
        sessionChanged = listener ?: {}
    }

    @Synchronized
    @Throws(IOException::class)
    fun validateSession() {
        if (signedIn) authorized("${SiteParser.BASE}/account")
    }

    /** Sensitive runtime data. The Android layer encrypts this snapshot; never log it. */
    @Synchronized
    fun exportSession(): String {
        if (!signedIn) return ""
        val now = System.currentTimeMillis()
        val limit = sessionIssuedAt + 30L * 86_400_000L
        if (limit <= now) return ""
        val state = JsonObject().apply {
            addProperty("issued", sessionIssuedAt)
            addProperty("profile", profile)
            addProperty("csrf", csrf)
        }
        val list = JsonArray()
        synchronized(cookies) {
            for (cookie in cookies.cookieStore.cookies) {
                val domain = cookie.domain
                if (
                    domain != null &&
                    !domain.equals("aniworld.to", ignoreCase = true) &&
                    !domain.equals(".aniworld.to", ignoreCase = true)
                ) {
                    continue
                }
                if (cookie.hasExpired()) continue
                val value = JsonObject().apply {
                    addProperty("name", cookie.name)
                    addProperty("value", cookie.value)
                    addProperty("domain", domain ?: "aniworld.to")
                    addProperty("path", cookie.path ?: "/")
                    addProperty("httpOnly", cookie.isHttpOnly)
                    addProperty(
                        "expiry",
                        if (cookie.maxAge < 0) limit else minOf(limit, now + cookie.maxAge * 1000L)
                    )
                }
                list.add(value)
            }
        }
        state.add("cookies", list)
        return if (list.isEmpty) "" else state.toString()
    }

    @Synchronized
    fun resetSession() {
        cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
        signedIn = false
        profile = ""
        csrf = ""
        sessionIssuedAt = 0L
        home = null
        homeAt = 0L
    }

    @Synchronized
    fun restoreSession(value: String?): Boolean {
        if (value.isNullOrBlank() || value.length > 65536) return false
        return try {
            val state = JsonParser.parseString(value).asJsonObject
            val now = System.currentTimeMillis()
            val issued = state.get("issued").asLong
            if (issued > now || now - issued > 30L * 86_400_000L) return false
            val restored = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
            val list = state.getAsJsonArray("cookies")
            if (list.size() > 100) return false
            for (entry in list) {
                val c = entry.asJsonObject
                val domain = string(c, "domain")
                val expiry = c.get("expiry").asLong
                if (
                    (!domain.equals("aniworld.to", ignoreCase = true) &&
                        !domain.equals(".aniworld.to", ignoreCase = true)) ||
                    expiry <= now
                ) {
                    continue
                }
                val path = string(c, "path")
                val cookie = HttpCookie(string(c, "name"), string(c, "value")).apply {
                    this.domain = domain
                    this.path = if (path.startsWith("/")) path else "/"
                    secure = true
                    isHttpOnly = c.has("httpOnly") && c.get("httpOnly").asBoolean
                    maxAge = maxOf(1L, (minOf(expiry, issued + 30L * 86_400_000L) - now) / 1000L)
                }
                restored.cookieStore.add(URI.create(SiteParser.BASE), cookie)
            }
            if (restored.cookieStore.cookies.isEmpty()) return false
            val restoredProfile = string(state, "profile")
            val token = string(state, "csrf")
            if (restoredProfile.isBlank() || restoredProfile.length > 1000 || token.length > 4096) {
                return false
            }
            cookies = restored
            profile = restoredProfile
            csrf = token
            sessionIssuedAt = issued
            signedIn = true
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    @Throws(IOException::class)
    fun resolve(provider: Provider): Media = throw IOException("Playback service is not configured.")

    companion object {
        private val posterFileRegex = Regex("[A-Za-z0-9._-]+")

        private fun booleanValue(value: JsonElement?): Boolean? {
            if (value == null || !value.isJsonPrimitive) return null
            return when (value.asString.lowercase(Locale.ROOT)) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
        }

        @Throws(IOException::class)
        private fun validateCollection(title: String?, description: String?) {
            if (
                title == null ||
                title.trim().isEmpty() ||
                title.length > 160 ||
                description == null ||
                description.length > 500
            ) {
                throw IOException("Name: 1–160 Zeichen; Beschreibung: höchstens 500 Zeichen.")
            }
        }

        @Throws(IOException::class)
        private fun collectionForm(html: String, id: Long, deletion: Boolean): Element {
            for (form in Jsoup.parse(html).select("form[action]")) {
                if (SiteParser.siteUrl(form.attr("action")) != "${SiteParser.BASE}/account/collections/$id") {
                    continue
                }
                val method = form.selectFirst("input[name=_method]")
                val override = method?.`val`()?.uppercase(Locale.ROOT).orEmpty()
                val matches = if (deletion) {
                    override == "DELETE"
                } else {
                    (override == "PUT" || override == "PATCH") && form.selectFirst("input[name=title]") != null
                }
                if (matches) return form
            }
            throw IOException("Dieses Sammlungsformular konnte nicht sicher gelesen werden.")
        }

        @Throws(IOException::class)
        private fun formFields(form: Element): String {
            val token = form.selectFirst("input[name=_token]")
            val method = form.selectFirst("input[name=_method]")
            if (token == null || token.`val`().isBlank() || method == null) {
                throw IOException("Das Formular muss neu geladen werden.")
            }
            return "_token=${enc(token.`val`())}&_method=${enc(method.`val`())}"
        }

        private fun string(obj: JsonObject, key: String): String {
            val element = obj.get(key)
            return if (element == null || element.isJsonNull) "" else element.asString
        }

        @Throws(IOException::class)
        fun readLimited(input: InputStream, max: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var count: Int
            while (input.read(buffer).also { count = it } != -1) {
                if (out.size() + count > max) throw IOException("Antwort ist zu groß.")
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        }

        private fun enc(value: String): String =
            URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    }
}
