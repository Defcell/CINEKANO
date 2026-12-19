package app.cinekano

import app.cinekano.core.HttpTransport
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

internal object AnimeIntroTimes {
    data class Marker(val startMs: Long, val endMs: Long)

    private val transport = HttpTransport()
    private val titleIds = object : LinkedHashMap<Pair<String, Int>, Int>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, Int>, Int>?): Boolean =
            size > 32
    }

    fun find(title: String, season: Int, episode: Int, durationMs: Long): Marker? {
        if (season < 1 || episode < 1 || durationMs <= 0 || title.isBlank()) return null
        return try {
            val id = titleId(title, season) ?: return null
            val results = json("https://api.aniskip.com/v2/skip-times/$id/$episode?types=op&episodeLength=0")
                ?.getAsJsonArray("results") ?: return null
            val durationSeconds = durationMs / 1_000.0
            results.mapNotNull { item ->
                val result = item.asJsonObject
                if (result["skipType"]?.asString != "op") return@mapNotNull null
                val reportedLength = result["episodeLength"]?.asDouble ?: return@mapNotNull null
                if (!reportedLength.isFinite() || reportedLength <= 0 ||
                    abs(reportedLength - durationSeconds) > 8.0
                ) return@mapNotNull null
                val interval = result.getAsJsonObject("interval") ?: return@mapNotNull null
                val start = interval["startTime"]?.asDouble ?: return@mapNotNull null
                val end = interval["endTime"]?.asDouble ?: return@mapNotNull null
                if (!start.isFinite() || !end.isFinite() || start < 0 || end <= start || end >= durationSeconds) {
                    return@mapNotNull null
                }
                Marker((start * 1_000).roundToLong(), (end * 1_000).roundToLong())
            }.distinct().singleOrNull()
        } catch (_: Exception) {
            null
        }
    }

    private fun titleId(title: String, season: Int): Int? {
        val lookup = normalize(title) to season
        synchronized(titleIds) { titleIds[lookup] }?.let { return it }

        val seasonalNames = if (season == 1) setOf(lookup.first) else setOf(
            normalize("$title Season $season"),
            normalize("$title ${ordinal(season)} Season"),
        )
        val search = HttpTransport.encodeQuery(if (season == 1) title else "$title Season $season")
        val response = json(
            "https://kitsu.app/api/edge/anime?filter%5Btext%5D=$search&page%5Blimit%5D=20&include=mappings",
        ) ?: return null
        val mappings = response.getAsJsonArray("included")?.mapNotNull { item ->
            val mapping = item.asJsonObject
            val attributes = mapping.getAsJsonObject("attributes") ?: return@mapNotNull null
            if (attributes["externalSite"]?.asString != "myanimelist/anime") return@mapNotNull null
            val id = attributes["externalId"]?.asString?.toIntOrNull()?.takeIf { it > 0 }
                ?: return@mapNotNull null
            mapping["id"].asString to id
        }?.toMap().orEmpty()

        val candidates = response.getAsJsonArray("data")?.filter { item ->
            val attributes = item.asJsonObject.getAsJsonObject("attributes") ?: return@filter false
            val titles = attributes.getAsJsonObject("titles")?.entrySet().orEmpty()
            normalize(attributes["canonicalTitle"]?.asString.orEmpty()) in seasonalNames ||
                titles.any { (_, value) -> value.isJsonPrimitive && normalize(value.asString) in seasonalNames }
        }.orEmpty()
        val candidate = candidates.singleOrNull()?.asJsonObject ?: return null
        val relationships = candidate.getAsJsonObject("relationships") ?: return null
        val matches = relationships.getAsJsonObject("mappings")?.getAsJsonArray("data")
            ?.mapNotNull { mappings[it.asJsonObject["id"].asString] }
            ?.distinct().orEmpty()
        val id = matches.singleOrNull() ?: return null
        synchronized(titleIds) { titleIds[lookup] = id }
        return id
    }

    private fun ordinal(number: Int): String {
        val suffix = if (number % 100 in 11..13) "th" else when (number % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
        return "$number$suffix"
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()

    private fun json(url: String): JsonObject? {
        val response = transport.send(url, "GET", null, mapOf("Accept" to "application/json"), null)
        if (response.status != 200) return null
        return JsonParser.parseString(response.body).asJsonObject
    }
}
