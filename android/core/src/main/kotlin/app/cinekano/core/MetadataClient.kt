package app.cinekano.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.URI
import java.net.CookieManager
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask

/** Optional public artwork service. No account data, provider URLs or API keys. */
class MetadataClient(
    private val endpoint: String,
    private val transport: HttpTransport
) {
    data class Artwork(
        val backdrop: String,
        val logo: String,
        val title: String = "",
        val poster: String = "",
        val overview: String = "",
        val year: Int = 0,
        val rating: String = "",
        val genres: List<String> = emptyList(),
        val runtimeMinutes: Int = 0,
        val tmdbId: String = "",
        val watchmodeId: String = "",
        val sources: List<String> = emptyList(),
        val episodeTotal: Int = 0
    )

    @Throws(IOException::class)
    fun lookup(names: List<String>, type: String, year: Int, english: Boolean): Artwork {
        if (endpoint.isBlank() || names.isEmpty() || names[0].isBlank()) return Artwork("", "")
        HttpTransport.https(endpoint)
        val query = buildString {
            append("?title=").append(HttpTransport.encodeQuery(names[0]))
            append("&type=").append(type)
            append("&year=").append(year)
            append("&language=").append(if (english) "en-US" else "de-DE")
            for (alias in names.drop(1).take(2)) {
                append("&alias=").append(HttpTransport.encodeQuery(alias))
            }
        }
        val response = transport.send(
            endpoint + query,
            "GET",
            null,
            mapOf("Accept" to "application/json"),
            null
        )
        if (response.status != 200) throw IOException("Artwork unavailable")
        return try {
            val data = JsonParser.parseString(response.body).asJsonObject
            Artwork(image(data, "backdrop"), image(data, "logo"))
        } catch (_: RuntimeException) {
            throw IOException("Artwork response invalid")
        }
    }

    companion object {
        private fun image(data: JsonObject, key: String): String {
            return try {
                val u = HttpTransport.https(data.get(key).asString)
                if (u.host == "image.tmdb.org" && u.path.startsWith("/t/p/") && u.query == null) {
                    u.toString()
                } else {
                    ""
                }
            } catch (_: Exception) {
                ""
            }
        }
    }
}

/** Shared only by metadata clients. Never coalesce account, catalogue or playback traffic. */
class MetadataTransport(
    private val network: HttpTransport,
    private val readPause: (String) -> Long,
    private val savePause: (String, Long) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) : HttpTransport() {
    private val pending = ConcurrentHashMap<String, FutureTask<Response>>()

    private fun pauseUntil(header: String?): Long {
        val time = now()
        val seconds = header?.trim()?.toLongOrNull()
        if (seconds != null && seconds > 0 && seconds <= (Long.MAX_VALUE - time) / 1000) {
            return time + seconds * 1000
        }
        val date = header?.let {
            runCatching { ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
                .getOrNull()
        }
        return date?.takeIf { it > time } ?: (time + 15 * 60_000L)
    }

    override fun send(url: String, method: String, body: String?, headers: Map<String, String>, jar: CookieManager?): Response {
        require(method == "GET" && body == null && jar == null)
        val host = https(url).host.lowercase(java.util.Locale.ROOT)
        val task = FutureTask {
            if (readPause(host) > now()) throw IOException("Metadata temporarily paused")
            val result = network.send(url, method, body, headers, null)
            if (result.status == 429) {
                val until = pauseUntil(result.retryAfter)
                synchronized(this) { savePause(host, maxOf(until, readPause(host))) }
            }
            result
        }
        val shared = pending.putIfAbsent(url, task) ?: task
        try {
            if (shared === task) task.run()
            return shared.get()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw java.io.InterruptedIOException()
        } catch (e: ExecutionException) {
            throw IOException("Metadata request failed", e.cause)
        } finally {
            if (shared === task) pending.remove(url, task)
        }
    }
}
