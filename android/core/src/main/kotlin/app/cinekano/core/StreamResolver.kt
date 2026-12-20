package app.cinekano.core

import app.cinekano.core.Models.Media
import app.cinekano.core.Models.Provider
import org.jsoup.Jsoup
import java.io.IOException
import java.io.InterruptedIOException
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import java.util.Locale

/** Resolves the selected offer only. AniWorld cookies never enter the hoster session. */
class StreamResolver private constructor(
    private val transport: HttpTransport,
    private val siteCookies: CookieManager,
    ownHosts: Set<String>,
    private val origin: String,
    private val external: Boolean
) {
    class VerificationRequiredException :
        IOException("Die Quelle verlangt eine persönliche Bestätigung.")

    private val ownHosts: Set<String> = ownHosts.toSet()

    constructor(transport: HttpTransport, siteCookies: CookieManager) : this(
        transport = transport,
        siteCookies = siteCookies,
        ownHosts = setOf(URI.create(SiteParser.BASE).host),
        origin = "${SiteParser.BASE}/",
        external = false
    )

    constructor(
        transport: HttpTransport,
        cookies: CookieManager,
        ownHosts: Set<String>,
        origin: String
    ) : this(
        transport = transport,
        siteCookies = cookies,
        ownHosts = ownHosts,
        origin = origin,
        external = true
    )

    class ProviderResponseException(val status: Int, message: String) : IOException(message)

    @Throws(IOException::class)
    fun resolve(offer: Provider): Media {
        var current = offer.url
        HttpTransport.https(current)
        if (current.isBlank()) throw IOException("Ungültiger Anbieterlink.")
        if (!external && URI.create(current).host !in ownHosts) {
            throw IOException("Ungültiger Anbieterlink.")
        }
        var referer = origin
        val hoster = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
        val visited = HashSet<String>()
        for (hops in 0 until 8) {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            if (!visited.add(current)) throw IOException("Der Anbieter leitet im Kreis weiter.")
            val uri = HttpTransport.https(current)
            val own = uri.host.lowercase(Locale.ROOT) in ownHosts
            val response = transport.send(
                current,
                "GET",
                null,
                mapOf("Referer" to referer),
                if (own) siteCookies else hoster
            )
            if (response.status in 300..399) {
                val location = response.location ?: throw IOException("Anbieter-Weiterleitung fehlt.")
                referer = if (own) origin else current
                current = uri.resolve(location).toString()
                continue
            }
            if (response.status == 403 || challenge(response.body)) {
                throw ProviderResponseException(
                    response.status,
                    "Dieser Anbieter verlangt gerade eine zusätzliche Prüfung. Bitte später oder einen anderen Anbieter versuchen."
                )
            }
            if (response.status == 404 || response.status == 410) {
                throw IOException("Dieses Video ist beim Anbieter nicht mehr verfügbar.")
            }
            if (response.status == 429) {
                throw ProviderResponseException(429, "Der Anbieter begrenzt gerade Anfragen. Bitte später versuchen.")
            }
            if (response.status >= 400) {
                throw ProviderResponseException(response.status, "Der Anbieter ist gerade nicht erreichbar (${response.status}).")
            }
            val contentType = response.type.lowercase(Locale.ROOT)
            if (
                contentType.startsWith("video/") ||
                contentType.contains("mpegurl") ||
                contentType.contains("dash+xml")
            ) {
                return Media(current, referer, mime(contentType, current))
            }
            if (own && response.body.contains("frameBridge")) {
                throw VerificationRequiredException()
            }
            var source = VoeData.source(response.body) ?: SiteParser.media(response.body, current)
            if (source == null && offer.name.equals("Vidmoly", ignoreCase = true)) {
                source = vidmolyRegex.find(response.body)?.groupValues?.get(1)
            }
            if (source != null) {
                HttpTransport.https(source)
                return Media(source, current, mime("", source))
            }
            val jsRedirect = jsRedirectRegex.find(response.body)
            if (offer.name.equals("VOE", ignoreCase = true) && jsRedirect != null) {
                val next = jsRedirect.groupValues[1]
                HttpTransport.https(next)
                val oldPath = uri.path.orEmpty()
                val nextPath = URI.create(next).path.orEmpty()
                if (oldPath.startsWith("/e/") && oldPath != nextPath) {
                    throw IOException("Unerwartete VOE-Weiterleitung.")
                }
                referer = current
                current = next
                continue
            }
            throw IOException(
                if (offer.name.equals("Filemoon", ignoreCase = true)) {
                    "Filemoon verwendet hier ein neues Playerformat. Wähle bitte VOE oder Vidmoly."
                } else {
                    "Die native Quelle dieses Anbieters konnte nicht gelesen werden. Wähle einen anderen Anbieter."
                }
            )
        }
        throw IOException("Zu viele Anbieter-Weiterleitungen.")
    }

    companion object {
        private val vidmolyRegex = Regex("\\bfile\\s*:\\s*['\"](https://[^'\"]+\\.m3u8[^'\"]*)['\"]")
        private val jsRedirectRegex =
            Regex("(?:window\\.location(?:\\.href)?|location\\.href)\\s*=\\s*['\"](https://[^'\"<>\\s]+)['\"]")

        fun challenge(html: String): Boolean {
            if (!html.trim().startsWith("<")) return false
            val doc = Jsoup.parse(html)
            val title = doc.title().lowercase(Locale.ROOT)
            return title.contains("just a moment") ||
                title.contains("ddos-guard") ||
                doc.selectFirst("#challenge-form,.captcha-player,.g-recaptcha") != null
        }

        private fun mime(type: String, url: String): String {
            val lower = type.lowercase(Locale.ROOT)
            val path = URI.create(url).path.orEmpty().lowercase(Locale.ROOT)
            return when {
                lower.contains("mpegurl") || path.endsWith(".m3u8") -> "application/x-mpegURL"
                lower.contains("dash+xml") || path.endsWith(".mpd") -> "application/dash+xml"
                lower.startsWith("video/") -> lower
                else -> ""
            }
        }
    }
}
