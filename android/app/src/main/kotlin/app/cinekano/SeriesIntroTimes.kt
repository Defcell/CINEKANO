package app.cinekano

import android.content.SharedPreferences
import app.cinekano.core.HttpTransport
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

internal object SeriesIntroTimes {
    private val transport = HttpTransport()
    private val imdbPattern = Regex("tt[0-9]{7,}")
    private val yearSuffix = Regex("""\s+\(?(19\d{2}|20\d{2})\)?$""")

    suspend fun find(
        prefs: SharedPreferences, slug: String, titles: List<String>, season: Int, episode: Int, length: Long,
    ): List<AnimeIntroTimes.Marker> = withTimeoutOrNull(25_000) {
        runInterruptible(Dispatchers.IO) {
            if (slug.isBlank() || season < 0 || episode < 1 || length <= 0) return@runInterruptible emptyList()
            val key = "imdb_$slug"
            val id = prefs.getString(key, null)?.takeIf(imdbPattern::matches)
                ?: resolve(slug, titles)?.also { prefs.edit().putString(key, it).apply() }
                ?: return@runInterruptible emptyList()
            val url = "https://api.introdb.app/segments?imdb_id=$id&season=$season&episode=$episode"
            val data = json(url)?.objectOrNull() ?: return@runInterruptible emptyList()
            if (data["imdb_id"]?.text()?.let { it != id } == true ||
                data["season"]?.text()?.let { it.toIntOrNull() != season } == true ||
                data["episode"]?.text()?.let { it.toIntOrNull() != episode } == true
            ) return@runInterruptible emptyList()
            markers(data, length)
        }
    }.orEmpty()

    private fun normalized(name: String) = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() }

    private fun resolve(slug: String, titles: List<String>): String? {
        val names = (listOf(slug.replace('-', ' ').replace('_', ' ')) + titles)
            .map { it.trim() }.filter { it.isNotBlank() }.distinctBy(::normalized).take(4)
        val year = names.firstNotNullOfOrNull { yearSuffix.find(it)?.groupValues?.get(1) }
        val candidates = names.map { it.replace(yearSuffix, "") }.filter { it.isNotBlank() }.distinctBy(::normalized)
        val accepted = candidates.map(::normalized).filter { it.isNotBlank() }.toSet()
        fun match(show: JsonObject?): String? {
            val name = show?.get("name")?.text() ?: return null
            if (normalized(name) !in accepted) return null
            if (year != null && show["premiered"]?.text()?.take(4) != year) return null
            return show["externals"]?.objectOrNull()?.get("imdb")?.text()?.takeIf(imdbPattern::matches)
        }
        for (name in candidates) {
            val query = HttpTransport.encodeQuery(name)
            match(json("https://api.tvmaze.com/singlesearch/shows?q=$query")?.objectOrNull())?.let { return it }
            val results = json("https://api.tvmaze.com/search/shows?q=$query") ?: continue
            if (results.isJsonArray) results.asJsonArray.firstNotNullOfOrNull {
                match(it.objectOrNull()?.get("show")?.objectOrNull())
            }?.let { return it }
        }
        return null
    }

    internal fun markers(data: JsonObject, length: Long): List<AnimeIntroTimes.Marker> =
        listOf("intro" to "op", "outro" to "ed").mapNotNull { (name, type) ->
            val segment = data[name]?.objectOrNull() ?: return@mapNotNull null
            fun seconds(key: String) = listOf("${key}_sec", key).firstNotNullOfOrNull {
                segment[it]?.text()?.toDoubleOrNull()?.takeIf(Double::isFinite)
            }
            val start = seconds("start") ?: return@mapNotNull null
            val end = seconds("end") ?: return@mapNotNull null
            if (start < 0 || end <= start || end * 1000 > length + 1) return@mapNotNull null
            AnimeIntroTimes.Marker(type, (start * 1000).toLong(), minOf(length, (end * 1000).toLong()))
                .takeIf { it.startMs < it.endMs }
        }.sortedBy { it.startMs }

    private fun JsonElement.objectOrNull() = if (isJsonObject) asJsonObject else null
    private fun JsonElement.text() = if (isJsonPrimitive) asString else null

    private fun json(url: String): JsonElement? {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        return try {
            val response = transport.send(url, "GET", null, mapOf("Accept" to "application/json"), null)
            if (response.status == 200) JsonParser.parseString(response.body) else null
        } catch (_: IOException) { null } catch (_: RuntimeException) { null }
    }
}
