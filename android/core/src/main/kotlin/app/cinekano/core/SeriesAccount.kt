package app.cinekano.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.jsoup.Jsoup
import java.io.IOException
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.URI

/** Sign-in session scoped to the origin that issued the login form. */
class SeriesAccount(private val transport: HttpTransport = HttpTransport()) {
    private val origins = listOf("https://serienstream.to", "https://serienstream.cx")
    private var jar = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
    private var origin: String? = null

    class InvalidCredentials : IOException()

    @Synchronized
    fun login(email: String, password: CharArray) {
        try {
            val (host, cookies, form) = loadLogin()
            val token = form.selectFirst("input[name=_token]")?.valueOrThrow()
                ?: throw IOException("Login token unavailable.")
            val body = "_token=${encode(token)}&email=${encode(email)}&password=${encode(String(password))}"
            val result = request(host, "/login", cookies, body, "/login")
            if (SiteParser.loginRejectedCredentials(result.body) || result.status == 401) {
                throw InvalidCredentials()
            }
            if (!verified(host, cookies)) throw IOException("Sign-in could not be verified.")
            jar = cookies
            origin = host
        } finally {
            password.fill('\u0000')
        }
    }

    private fun loadLogin(): Triple<String, CookieManager, org.jsoup.nodes.Element> {
        var failure: IOException? = null
        for (host in origins) {
            val cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
            try {
                val response = request(host, "/login", cookies)
                val form = Jsoup.parse(response.body, response.url)
                    .selectFirst("form:has(input[name=email]):has(input[name=password])")
                    ?.takeIf { it.absUrl("action") == "$host/login" && it.attr("method").equals("post", true) }
                    ?: throw IOException("Login form unavailable.")
                return Triple(host, cookies, form)
            } catch (error: IOException) {
                if (Thread.currentThread().isInterrupted) throw error
                failure = error
            }
        }
        throw IOException("Series sign-in unavailable.", failure)
    }

    @Synchronized
    fun verify(): Boolean {
        val host = origin ?: return false
        if (verified(host, jar)) return true
        clear()
        return false
    }

    private fun verified(host: String, cookies: CookieManager): Boolean {
        val response = request(host, "/account", cookies)
        if (URI.create(response.url).path == "/login") return false
        if (response.status != 200) throw IOException("Account page unavailable.")
        val account = Jsoup.parse(response.body, response.url)
        return URI.create(response.url).path.trimEnd('/') == "/account" &&
            account.selectFirst("form:has(input[name=email]):has(input[name=password])") == null &&
            cookies.cookieStore.cookies.any { it.name == "laravel_session" && !it.hasExpired() }
    }

    @Synchronized
    fun logout() {
        val host = origin ?: return
        try {
            val response = request(host, "/account", jar)
            val account = Jsoup.parse(response.body, response.url)
            val form = account.select("form").firstOrNull {
                it.absUrl("action") == "$host/logout" && it.attr("method").equals("post", true)
            }
            val token = form?.selectFirst("input[name=_token]")?.`val`()
                ?.takeIf { it.isNotBlank() } ?: SiteParser.csrf(response.body)
            if (token.isNotBlank() && URI.create(response.url).path != "/login") {
                request(host, "/logout", jar, "_token=${encode(token)}", "/account")
            }
        } finally {
            clear()
        }
    }

    @Synchronized
    fun accountList(kind: String, next: String? = null): Models.AccountPage {
        val path = when (kind) {
            "watchlist", "subscribed", "watch-history" -> "/account/$kind"
            else -> throw IOException("Unknown account list.")
        }
        return readAccountPage(path, next)
    }

    @Synchronized
    fun listItems(kind: String): List<Models.Anime> {
        val items = LinkedHashMap<String, Models.Anime>()
        val visited = mutableSetOf<String>()
        var next: String? = null
        repeat(50) {
            val page = accountList(kind, next)
            page.items.forEach { items.putIfAbsent(ContentIds.seriesKey(it.url), it) }
            next = page.nextUrl
            if (next.isNullOrBlank() || !visited.add(next!!)) return items.values.toList()
        }
        return items.values.toList()
    }

    @Synchronized
    fun collections(): List<Models.Collection> {
        val host = activeOrigin()
        val response = accountRequest(host, "/api/collections/my?term=")
        return try {
            JsonParser.parseString(response.body).asJsonArray.map { row ->
                val collection = row.asJsonObject
                Models.Collection(
                    collection.get("id").asLong,
                    collection.get("title").asString,
                    collection.get("items_count")?.asInt ?: 0,
                )
            }
        } catch (_: RuntimeException) {
            throw IOException("Series collections could not be read.")
        }
    }

    @Synchronized
    fun collectionItems(id: Long, next: String? = null): Models.AccountPage {
        if (id <= 0) throw IOException("Invalid collection.")
        return readAccountPage("/account/collections/$id", next)
    }

    @Synchronized
    fun membership(anime: Models.Anime): Models.Membership = Models.Membership(
        contains("watchlist", anime),
        contains("subscribed", anime),
    )

    @Synchronized
    fun toggleSeries(anime: Models.Anime, subscribed: Boolean): Boolean {
        val host = activeOrigin()
        val path = try { URI.create(ContentIds.rootUrl(anime.url)).path } catch (_: IllegalArgumentException) { "" }
        if (path == null || !Regex("/serie/[^/]+/?").matches(path)) throw IOException("Invalid series.")
        val detail = accountRequest(host, path)
        val document = Jsoup.parse(detail.body, detail.url)
        val operation = if (subscribed) "favorite" else "watch-later"
        val action = Regex("/series/(\\d+)/$operation/toggle")
        val id = document.select("[action],[data-url],[data-series-id]").firstNotNullOfOrNull { node ->
            action.find(node.attr("action"))?.groupValues?.get(1)?.toLongOrNull()
                ?: action.find(node.attr("data-url"))?.groupValues?.get(1)?.toLongOrNull()
                ?: node.attr("data-series-id").toLongOrNull()
        } ?: anime.seriesId.takeIf { it > 0 } ?: throw IOException("Series identifier unavailable.")
        val token = SiteParser.csrf(detail.body).ifBlank {
            throw IOException("Account token unavailable.")
        }
        val response = request(host, "/series/$id/$operation/toggle", jar,
            "_token=${encode(token)}", path, ajax = true)
        if (response.status !in 200..299 || URI.create(response.url).path == "/login") {
            throw IOException("The list change could not be confirmed.")
        }
        val active = try { JsonParser.parseString(response.body).asJsonObject.get("active") }
        catch (_: RuntimeException) { null }
        return active?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
            ?: contains(if (subscribed) "subscribed" else "watchlist", anime)
    }

    private fun contains(kind: String, anime: Models.Anime): Boolean {
        val key = ContentIds.seriesKey(anime.url)
        return listItems(kind).any { ContentIds.seriesKey(it.url) == key }
    }

    private fun readAccountPage(path: String, next: String?): Models.AccountPage {
        val host = activeOrigin()
        val target = if (next.isNullOrBlank()) "$path?per=50" else {
            val uri = URI.create(next)
            if (uri.scheme != "https" || uri.host != URI.create(host).host ||
                uri.path != path || uri.userInfo != null || uri.port !in listOf(-1, 443)
            ) throw IOException("Invalid account page.")
            path + (uri.rawQuery?.let { "?$it" } ?: "")
        }
        val response = accountRequest(host, target)
        val doc = Jsoup.parse(response.body, response.url)
        val content = doc.selectFirst("main,.account-content,#content") ?: doc.body()
        val config = CatalogConfig("series", "$host/", origins.map { URI.create(it).host }.toSet())
        val markup = CatalogHttp(config, transport)
        val items = CatalogMarkup.cards(content, markup, "series", allowEpisodeLinks = true)
        val candidate = CatalogMarkup.next(doc, markup)
        val nextPage = candidate.takeIf { it.isNotBlank() && URI.create(it).path == path }.orEmpty()
        return Models.AccountPage(items, nextPage)
    }

    private fun activeOrigin(): String = origin ?: throw IOException("Sign-in required.")

    private fun accountRequest(host: String, path: String): HttpTransport.Response {
        val response = request(host, path, jar)
        if (response.status != 200 || URI.create(response.url).path == "/login") {
            throw IOException("Series account page unavailable. Check your sign-in.")
        }
        return response
    }

    private fun clear() {
        origin = null
        jar.cookieStore.removeAll()
    }

    private fun encode(value: String) = HttpTransport.encodeQuery(value)

    private fun org.jsoup.nodes.Element.valueOrThrow(): String =
        `val`().takeIf { it.isNotBlank() } ?: throw IOException("Missing login token.")

    private fun request(
        host: String,
        path: String,
        cookies: CookieManager,
        form: String? = null,
        referer: String = path,
        ajax: Boolean = false,
    ): HttpTransport.Response {
        val base = URI.create(host)
        var url = base.resolve(path)
        var body = form
        repeat(6) {
            if (url.scheme != "https" || url.host != base.host || url.userInfo != null ||
                url.port !in listOf(-1, 443)
            ) throw IOException("Unexpected account redirect.")
            val headers = buildMap {
                if (body != null) {
                    put("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    put("Origin", host)
                    put("Referer", "$host$referer")
                }
                if (ajax) {
                    put("Accept", "application/json")
                    put("X-Requested-With", "XMLHttpRequest")
                }
            }
            val response = transport.send(url.toString(), if (body == null) "GET" else "POST", body, headers, cookies)
            if (response.status !in 300..399) {
                if (StreamResolver.challenge(response.body)) throw IOException("Additional verification required.")
                return response
            }
            if (body != null && response.status !in listOf(301, 302, 303)) {
                throw IOException("Unsupported sign-in redirect.")
            }
            val location = response.location ?: throw IOException("Missing redirect location.")
            url = try {
                url.resolve(location)
            } catch (_: IllegalArgumentException) {
                throw IOException("Invalid account redirect.")
            }
            body = null
        }
        throw IOException("Too many account redirects.")
    }

    @Synchronized
    fun exportSession(): String {
        val host = origin ?: return ""
        val now = System.currentTimeMillis()
        val authority = URI.create(host).host
        val entries = JsonArray()
        for (cookie in jar.cookieStore.cookies) {
            if (cookie.hasExpired() || cookie.domain?.trimStart('.') != authority) continue
            val lifetime = if (cookie.maxAge < 0) 7200 else minOf(cookie.maxAge, 7200)
            entries.add(JsonObject().apply {
                addProperty("name", cookie.name)
                addProperty("value", cookie.value)
                addProperty("path", cookie.path ?: "/")
                addProperty("expires", now + lifetime * 1000)
            })
        }
        if (entries.isEmpty) return ""
        return JsonObject().apply {
            addProperty("origin", host)
            add("cookies", entries)
        }.toString()
    }

    @Synchronized
    fun restoreSession(snapshot: String): Boolean {
        if (snapshot.isBlank() || snapshot.length > 65536) return false
        return try {
            val state = JsonParser.parseString(snapshot).asJsonObject
            val host = state.get("origin").asString
            if (host !in origins) return false
            val uri = URI.create(host)
            val restored = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
            val entries = state.getAsJsonArray("cookies")
            if (entries.size() > 100) return false
            val now = System.currentTimeMillis()
            for (entry in entries) {
                val row = entry.asJsonObject
                val seconds = (row.get("expires").asLong - now) / 1000
                if (seconds !in 1..7200) continue
                val cookie = HttpCookie(row.get("name").asString, row.get("value").asString).apply {
                    domain = uri.host
                    path = row.get("path").asString
                    secure = true
                    version = 0
                    maxAge = seconds
                }
                restored.cookieStore.add(uri, cookie)
            }
            if (restored.cookieStore.cookies.none { it.name == "laravel_session" }) return false
            jar = restored
            origin = host
            true
        } catch (_: RuntimeException) {
            false
        }
    }
}
