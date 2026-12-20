package app.cinekano

import android.content.SharedPreferences
import app.cinekano.core.HttpTransport
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

internal object AnimeIntroTimes {
    data class Marker(val type: String, val startMs: Long, val endMs: Long) {
        val deadline get() = minOf(endMs, startMs + 10_000)
    }

    private val transport = HttpTransport()

    suspend fun find(
        prefs: SharedPreferences, slug: String, titles: List<String>, season: Int, episode: Int, length: Long,
    ): List<Marker> = withTimeoutOrNull(25_000) {
        runInterruptible(Dispatchers.IO) {
            val key = "${slug}_s$season"
            val queries = queries(titles, season)
            val id = prefs.getInt(key, 0).takeIf { it > 0 }
                ?: (queries.firstNotNullOfOrNull(::aniList) ?: queries.firstNotNullOfOrNull(::jikan))
                    ?.also { prefs.edit().putInt(key, it).apply() }
                ?: return@runInterruptible emptyList()
            val url = "https://api.aniskip.com/v2/skip-times/$id/$episode?types=op&types=ed&episodeLength=${length / 1000.0}"
            markers(json(url), length)
        }
    }.orEmpty()

    internal fun queries(titles: List<String>, season: Int): List<String> =
        titles.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(4)
            .map { if (season > 1) "$it Season $season" else it }

    internal fun markers(data: JsonObject?, length: Long): List<Marker> {
        val results = data?.get("results")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return results.mapNotNull { item ->
            runCatching {
                val entry = item.asJsonObject
                val type = entry["skipType"].asString
                if (type != "op" && type != "ed") return@mapNotNull null
                val interval = entry.getAsJsonObject("interval")
                val start = interval["startTime"].asDouble
                val end = interval["endTime"].asDouble
                if (!start.isFinite() || !end.isFinite() || start < 0 || end <= start || end * 1000 > length + 1)
                    return@mapNotNull null
                Marker(type, (start * 1000).toLong(), minOf(length, (end * 1000).toLong()))
                    .takeIf { it.startMs < it.endMs }
            }.getOrNull()
        }.distinctBy { it.type }.sortedBy { it.startMs }
    }

    private fun aniList(query: String): Int? {
        val body = JsonObject().apply {
            addProperty("query", "query(\$query:String!){Media(search:\$query,type:ANIME){idMal}}")
            add("variables", JsonObject().apply { addProperty("query", query) })
        }
        return json("https://graphql.anilist.co", body)?.get("data")?.takeIf { it.isJsonObject }
            ?.asJsonObject?.get("Media")?.takeIf { it.isJsonObject }?.asJsonObject?.get("idMal")
            ?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()?.takeIf { it > 0 }
    }

    private fun jikan(query: String): Int? =
        json("https://api.jikan.moe/v4/anime?q=${HttpTransport.encodeQuery(query)}&limit=1")
            ?.get("data")?.takeIf { it.isJsonArray }?.asJsonArray?.firstOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject?.get("mal_id")?.takeIf { it.isJsonPrimitive }
            ?.asString?.toIntOrNull()?.takeIf { it > 0 }

    private fun json(url: String, body: JsonObject? = null): JsonObject? {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        return try {
            val headers = mapOf("Accept" to "application/json", "Content-Type" to "application/json")
            val r = transport.send(url, if (body == null) "GET" else "POST", body?.toString(), headers, null)
            if (r.status == 200) JsonParser.parseString(r.body).asJsonObject else null
        } catch (_: IOException) { null } catch (_: RuntimeException) { null }
    }
}
