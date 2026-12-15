package app.cinekano.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.URI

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
        val sources: List<String> = emptyList()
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
