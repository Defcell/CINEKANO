package app.cinekano.core

import java.io.IOException
import java.io.InterruptedIOException
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.SocketTimeoutException
import java.net.URI

/** Isolated public session, bounded redirects and the catalogue's normal cookie initialization. */
internal class CatalogHttp(
    val config: CatalogConfig,
    val transport: HttpTransport
) {
    val cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)

    @Volatile
    private var origin: String = config.origin

    fun url(candidate: String?): String {
        val accepted = config.url(candidate)
        if (accepted.isBlank()) return ""
        val uri = URI.create(accepted)
        val query = if (uri.rawQuery == null) "" else "?${uri.rawQuery}"
        return URI.create(origin).resolve("${uri.rawPath}$query").toString()
    }

    @Synchronized
    @Throws(IOException::class)
    fun get(candidate: String?): HttpTransport.Response {
        val accepted = url(candidate)
        if (accepted.isBlank()) throw IOException("Ungültige Katalogadresse.")
        if (config.id != "series" || "serienstream.cx" !in config.hosts) {
            return fetch(accepted, initialized = false)
        }
        // Only public catalogue GETs can switch origins. Account traffic stays separate.
        val now = System.nanoTime()
        val primary = "https://186.2.175.5/"
        val alternate = "https://serienstream.cx/"
        val origins = listOf(primary, alternate, config.origin).distinct()
            .filter { URI.create(it).host in config.hosts }
        var error: IOException? = null
        for (candidateOrigin in origins) {
            if (candidateOrigin != origins.last() && (retryAfter[candidateOrigin] ?: Long.MIN_VALUE) > now) continue
            origin = candidateOrigin
            try {
                return fetch(accepted, initialized = false)
            } catch (failure: IOException) {
                if (!failure.unavailable() && failure !is javax.net.ssl.SSLException) throw failure
                retryAfter[candidateOrigin] = now + 120_000_000_000L
                error = failure
            }
        }
        throw error ?: IOException("Serienkatalog nicht erreichbar.")
    }

    private val retryAfter = mutableMapOf<String, Long>()

    fun acceptBrowserSession(from: String, header: String?) {
        if (header == null || header.length > 16384 || header.contains('\r') || header.contains('\n')) return
        val accepted = config.url(from)
        if (accepted.isBlank()) return
        val uri = URI.create(accepted).resolve("/")
        synchronized(cookies) {
            for (pair in header.split(';')) {
                val split = pair.indexOf('=')
                if (split < 1) continue
                try {
                    val cookie = HttpCookie(
                        pair.substring(0, split).trim(),
                        pair.substring(split + 1).trim()
                    ).apply {
                        domain = uri.host
                        path = "/"
                        secure = true
                        isHttpOnly = true
                        version = 0
                    }
                    cookies.cookieStore.get(uri).toList()
                        .filter { it.name == cookie.name }
                        .forEach { cookies.cookieStore.remove(uri, it) }
                    cookies.cookieStore.add(uri, cookie)
                } catch (_: IllegalArgumentException) {
                }
            }
        }
        origin = uri.toString()
    }

    @Throws(IOException::class)
    private fun fetch(candidate: String, initialized: Boolean): HttpTransport.Response {
        var current = url(candidate)
        if (current.isBlank()) throw IOException("Ungültige Katalogadresse.")
        for (hops in 0 until 6) {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val response = transport.send(current, "GET", null, emptyMap(), cookies)
            if (response.status in 300..399) {
                val next = response.location?.let {
                    config.url(URI.create(current).resolve(it).toString())
                }.orEmpty()
                if (next.isBlank()) throw IOException("Unerwartete Katalogweiterleitung.")
                current = next
                continue
            }
            val currentUri = URI.create(current)
            if (
                response.status == 204 &&
                initialized &&
                currentUri.path == "/index.php" &&
                currentUri.query == "yg=token"
            ) {
                return response
            }
            if (response.status in 500..599 || response.status == 408) throw ServiceUnavailable()
            if (response.status != 200) {
                throw IOException("Katalog gerade nicht erreichbar (${response.status}).")
            }
            origin = currentUri.resolve("/").toString()
            if (
                !initialized &&
                response.body.contains("/index.php?yg=token") &&
                response.body.contains("location.replace")
            ) {
                fetch("${origin}index.php?yg=token", initialized = true)
                return fetch(current, initialized = true)
            }
            if (StreamResolver.challenge(response.body)) {
                throw IOException("Der Katalog verlangt momentan eine zusätzliche Prüfung.")
            }
            return response
        }
        throw IOException("Zu viele Katalogweiterleitungen.")
    }
}

internal class ServiceUnavailable : IOException("Dienst vorübergehend nicht erreichbar.")

internal fun IOException.unavailable(): Boolean = !Thread.currentThread().isInterrupted &&
    (this is ServiceUnavailable || this is SocketTimeoutException || this is java.net.UnknownHostException ||
        this is java.net.SocketException || this is java.io.EOFException)
