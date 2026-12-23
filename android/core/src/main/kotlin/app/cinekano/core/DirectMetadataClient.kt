package app.cinekano.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/** Metadata lookup. Account cookies and stream addresses are never sent. */
class DirectMetadataClient(
    private val tmdb: String,
    private val watchmode: String,
    private val transport: HttpTransport
) {
    enum class Mode {
        CARD,
        HERO,
        DETAIL
    }

    @Throws(IOException::class)
    private fun get(base: String, path: String, values: Map<String, String>): JsonObject {
        val query = values.entries.joinToString("&") { (k, v) ->
            "${HttpTransport.encodeQuery(k)}=${HttpTransport.encodeQuery(v)}"
        }
        val response = transport.send(
            "$base$path?$query",
            "GET",
            null,
            mapOf("Accept" to "application/json"),
            null
        )
        if (response.status != 200) throw IOException("Metadata temporarily unavailable")
        return try {
            JsonParser.parseString(response.body).asJsonObject
        } catch (_: RuntimeException) {
            throw IOException("Invalid metadata response")
        }
    }

    @Throws(IOException::class)
    private fun search(path: String, values: Map<String, String>): JsonObject =
        get("https://api.themoviedb.org/3", path, values + ("api_key" to tmdb))

    @Throws(IOException::class)
    private fun watch(path: String, values: Map<String, String>): JsonObject =
        get("https://api.watchmode.com/v1", path, values + ("apiKey" to watchmode))

    @Throws(IOException::class)
    fun lookup(
        names: List<String>,
        type: String,
        year: Int,
        english: Boolean
    ): MetadataClient.Artwork = lookup(names, type, year, english, Mode.HERO)

    @JvmOverloads
    @Throws(IOException::class)
    fun lookup(
        names: List<String>,
        type: String,
        year: Int,
        english: Boolean,
        mode: Mode,
        allowDifferentYear: Boolean = false,
    ): MetadataClient.Artwork {
        if (names.isEmpty() || type !in setOf("tv", "movie")) {
            return MetadataClient.Artwork("", "")
        }

        val resolvedYear = if (year > 0) year else extractYear(names)
        val searchNames = buildSearchNames(names)
        if (searchNames.isEmpty()) return MetadataClient.Artwork("", "")
        val wanted = searchNames.map(::normalized).filter { it.isNotBlank() }.toSet()
        if (tmdb.isBlank() && watchmode.isBlank()) {
            return if (mode == Mode.CARD) MetadataClient.Artwork("", "")
                else imdb(searchNames, type, resolvedYear)
        }
        val language = if (english) "en-US" else "de-DE"

        val candidates = LinkedHashMap<String, JsonObject>()
        if (tmdb.isNotBlank()) {
            try {
                val yearFallback = LinkedHashMap<String, JsonObject>()
                for (name in searchNames.take(4)) {
                    val data = search(
                        "/search/$type",
                        mapOf("query" to name, "language" to language, "include_adult" to "false")
                    )
                    collectTmdbCandidates(data, type, resolvedYear, wanted, candidates)
                    if (candidates.isNotEmpty()) break
                    if (allowDifferentYear && resolvedYear > 0) {
                        collectTmdbCandidates(data, type, resolvedYear, wanted, yearFallback, ignoreYear = true)
                    }
                }
                if (candidates.isEmpty() && yearFallback.size == 1) candidates.putAll(yearFallback)
                // A localized result may omit the exact alias used by the catalogue.
                if (candidates.isEmpty()) {
                    val alternate = if (english) "de-DE" else "en-US"
                    val data = search("/search/$type", mapOf(
                        "query" to searchNames.first(), "language" to alternate, "include_adult" to "false",
                    ))
                    collectTmdbCandidates(data, type, resolvedYear, wanted, candidates)
                }
            } catch (_: IOException) {
            } catch (_: RuntimeException) {
            }
        }

        val needsWatchmodeDisambiguation = mode == Mode.HERO && candidates.size > 1
        val shouldRunWatchmode = watchmode.isNotBlank() && (
            mode == Mode.DETAIL ||
                candidates.isEmpty() ||
                needsWatchmodeDisambiguation
            )

        var watchDetail: JsonObject? = null
        val watchTitles = LinkedHashMap<String, String>()
        if (shouldRunWatchmode) {
            try {
                if (candidates.size == 1 && mode == Mode.DETAIL) {
                    val tmdbId = candidates.keys.first()
                    val field = if (type == "movie") "tmdb_movie_id" else "tmdb_tv_id"
                    val results = watch(
                        "/search/",
                        mapOf("search_field" to field, "search_value" to tmdbId)
                    )
                    val firstId = array(results, "title_results")
                        .firstOrNull()
                        ?.asJsonObject
                        ?.let { text(it, "id") }
                        .orEmpty()
                    if (digitsRegex.matches(firstId)) {
                        watchDetail = watch(
                            "/title/$firstId/details/",
                            mapOf("append_to_response" to "sources")
                        )
                    }
                }
                if (watchDetail == null) {
                    val confirmed = LinkedHashSet<String>()
                    val watchMatches = LinkedHashMap<String, JsonObject>()
                    for (name in searchNames.take(3)) {
                        val results = watch(
                            "/search/",
                            mapOf("search_field" to "name", "search_value" to name)
                        )
                        var checked = 0
                        for (value in array(results, "title_results")) {
                            val item = value.asJsonObject
                            val itemName = normalized(text(item, "name"))
                            if (itemName.isBlank() || (itemName !in wanted && normalized(name) != itemName)) continue
                            val movie = text(item, "type") == "movie"
                            if (movie != (type == "movie")) continue
                            val releaseYear = text(item, "year")
                            if (resolvedYear > 0 && fourDigitRegex.matches(releaseYear) && abs(releaseYear.toInt() - resolvedYear) > 1) {
                                continue
                            }
                            if (++checked > 3) break
                            val id = text(item, "id")
                            if (!digitsRegex.matches(id)) continue
                            var shared = text(item, "tmdb_id")
                            var detail: JsonObject? = null
                            if (shared.isBlank() || candidates.isEmpty() || mode == Mode.DETAIL) {
                                detail = watch(
                                    "/title/$id/details/",
                                    if (mode == Mode.DETAIL) mapOf("append_to_response" to "sources") else emptyMap()
                                )
                                if (shared.isBlank()) shared = text(detail, "tmdb_id")
                            }
                            if (shared.isNotBlank()) {
                                confirmed.add(shared)
                                watchTitles.putIfAbsent(shared, text(item, "name"))
                            }
                            if (detail != null) watchMatches[id] = detail
                        }
                        if (confirmed.any { it in candidates }) break
                        if (candidates.isEmpty() && watchMatches.isNotEmpty()) break
                    }
                    if (confirmed.any { it in candidates }) {
                        candidates.keys.retainAll(confirmed)
                        val chosenTmdbId = candidates.keys.firstOrNull()
                        if (chosenTmdbId != null) {
                            watchDetail = watchMatches.values.firstOrNull { text(it, "tmdb_id") == chosenTmdbId }
                        }
                    }
                    if (watchDetail == null && candidates.isEmpty() && watchMatches.isNotEmpty()) {
                        watchDetail = selectBestWatchMatch(watchMatches.values.toList(), resolvedYear)
                    }
                }
            } catch (_: IOException) {
            } catch (_: RuntimeException) {
            }
        }

        // An exact Watchmode match can supply a TMDB ID even when name search missed it.
        val tmdbMatch = selectBestTmdbCandidate(candidates.values.toList(), type, resolvedYear, wanted)
            ?: watchDetail?.takeIf { tmdb.isNotBlank() }
                ?.let { text(it, "tmdb_id") }?.takeIf(digitsRegex::matches)
                ?.let { sharedId -> JsonObject().apply { addProperty("id", sharedId) } }
        if (tmdbMatch == null) {
            val result = watchDetail ?: return if (mode == Mode.CARD) MetadataClient.Artwork("", "")
                else imdb(searchNames, type, resolvedYear)
            return artworkFromWatchmode(result, watchTitles, english)
        }

        val id = text(tmdbMatch, "id")
        if (!digitsRegex.matches(id)) {
            val result = watchDetail ?: return if (mode == Mode.CARD) MetadataClient.Artwork("", "")
                else imdb(searchNames, type, resolvedYear)
            return artworkFromWatchmode(result, watchTitles, english)
        }

        var detailObj: JsonObject? = null
        var picturesObj: JsonObject? = null
        try {
            val params =
                if (mode == Mode.CARD) mapOf("language" to language)
                else mapOf(
                    "language" to language,
                    "append_to_response" to "images",
                    "include_image_language" to listOf("en", "de", text(tmdbMatch, "original_language"), "null")
                        .filter { it.isNotBlank() }.distinct().joinToString(","),
                )
            detailObj = search("/$type/$id", params)
            picturesObj = objectOrNull(detailObj, "images")
        } catch (_: IOException) {
        } catch (_: RuntimeException) {
        }

        if (detailObj == null && candidates.isEmpty() && watchDetail != null) {
            return artworkFromWatchmode(watchDetail, watchTitles, english)
        }
        val primary = detailObj ?: tmdbMatch
        var backdrop = image(text(primary, "backdrop_path"), "original")
        val poster = image(text(primary, "poster_path"), "w780")
            .ifBlank { image(text(tmdbMatch, "poster_path"), "w780") }
            .ifBlank { watchDetail?.let { watchImage(text(it, "poster")) }.orEmpty() }
        var logo = picturesObj?.let { bestLogo(it, english, text(primary, "original_language")) }.orEmpty()
        if (mode != Mode.CARD && logo.isBlank()) {
            try {
                logo = bestLogo(search("/$type/$id/images", emptyMap()), english, text(primary, "original_language"))
            } catch (_: IOException) {
                // Keep the title and artwork even if the image service is unavailable.
            }
        }

        if (picturesObj != null) {
            for (value in array(picturesObj, "backdrops")) {
                val item = value.asJsonObject
                if (text(item, "iso_639_1").isBlank()) {
                    backdrop = image(text(item, "file_path"), "original")
                    break
                }
                if (backdrop.isBlank()) backdrop = image(text(item, "file_path"), "original")
            }
        }

        if (backdrop.isBlank() && watchDetail != null) {
            backdrop = watchImage(text(watchDetail, "backdrop"))
                .ifBlank { watchImage(text(watchDetail, "poster")) }
        }

        val tmdbTitle = text(primary, if (type == "movie") "title" else "name")
            .ifBlank { text(tmdbMatch, if (type == "movie") "title" else "name") }
        val title = tmdbTitle
            .ifBlank { watchDetail?.let { text(it, "title") }.orEmpty() }
            .ifBlank { watchTitles[id].orEmpty() }

        val overview = text(primary, "overview")
            .ifBlank { text(tmdbMatch, "overview") }
            .ifBlank { watchDetail?.let { text(it, "plot_overview") }.orEmpty() }

        val date = text(primary, if (type == "movie") "release_date" else "first_air_date")
            .ifBlank { text(tmdbMatch, if (type == "movie") "release_date" else "first_air_date") }
        val parsedYear = if (yearPrefixRegex.matches(date)) date.substring(0, 4).toIntOrNull() ?: 0 else 0
        val finalYear = if (parsedYear > 0) parsedYear else watchDetail?.let { number(it, "year").toInt() } ?: 0

        val tmdbVote = number(primary, "vote_average").takeIf { it > 0 } ?: number(tmdbMatch, "vote_average")
        val watchVote = watchDetail?.let { number(it, "user_rating") } ?: 0.0
        val ratingValue = if (tmdbVote > 0.0) tmdbVote else watchVote
        val rating = if (ratingValue > 0.0) String.format(Locale.US, "%.1f", ratingValue) else ""

        val tmdbGenres = array(primary, "genres").mapNotNull {
            if (it.isJsonObject) text(it.asJsonObject, "name").takeIf(String::isNotBlank) else null
        }
        val watchGenres = watchDetail?.let { wd ->
            array(wd, "genre_names").mapNotNull {
                if (it.isJsonPrimitive) it.asString.trim().takeIf(String::isNotBlank) else null
            }
        }.orEmpty()
        val genres = (tmdbGenres + watchGenres).distinct().take(6)

        val tmdbRuntime = if (type == "movie") {
            number(primary, "runtime").toInt()
        } else {
            array(primary, "episode_run_time").firstNotNullOfOrNull {
                if (it.isJsonPrimitive) it.asString.toIntOrNull()?.takeIf { minutes -> minutes > 0 } else null
            } ?: objectOrNull(primary, "last_episode_to_air")?.let { number(it, "runtime").toInt() } ?: 0
        }
        val runtimeMinutes = if (tmdbRuntime > 0) {
            tmdbRuntime
        } else {
            watchDetail?.let { number(it, "runtime_minutes").toInt() } ?: 0
        }

        val watchmodeId = watchDetail?.let { text(it, "id") }.orEmpty()
        val sources = watchDetail?.let { extractWatchSources(it, english) }.orEmpty()

        return MetadataClient.Artwork(
            backdrop = backdrop,
            logo = logo,
            title = title,
            poster = poster,
            overview = overview,
            year = finalYear,
            rating = rating,
            genres = genres,
            runtimeMinutes = runtimeMinutes,
            tmdbId = id,
            watchmodeId = watchmodeId,
            sources = sources,
            episodeTotal = number(primary, "number_of_episodes").toInt()
        )
    }

    // Public builds have no private API keys. Only use unambiguous title + type matches.
    private fun imdb(names: List<String>, type: String, year: Int): MetadataClient.Artwork {
        for (name in names.take(2)) {
            val prefix = normalized(name).firstOrNull { it in 'a'..'z' || it.isDigit() } ?: continue
            val term = HttpTransport.encodeQuery(name.lowercase(Locale.ROOT)).replace("+", "%20")
            val result = transport.send("https://v3.sg.media-imdb.com/suggestion/$prefix/$term.json",
                "GET", null, mapOf("Accept" to "application/json"), null)
            if (result.status != 200) continue
            val data = JsonParser.parseString(result.body).asJsonObject
            val match = array(data, "d").filter { it.isJsonObject }.map { it.asJsonObject }.singleOrNull {
                val kind = text(it, "qid")
                val correctType = if (type == "movie") kind in setOf("movie", "tvMovie")
                    else kind in setOf("tvSeries", "tvMiniSeries")
                correctType && text(it, "id").startsWith("tt") &&
                    (year == 0 || number(it, "y").toInt() == year) &&
                    listOf("l", "s_title").any { field -> normalized(text(it, field)) == normalized(name) }
            } ?: continue
            val image = objectOrNull(match, "i")?.let { text(it, "imageUrl") }.orEmpty()
                .takeIf { it.startsWith("https://m.media-amazon.com/images/") }.orEmpty()
            return MetadataClient.Artwork("", "", title = text(match, "l"), poster = image,
                year = number(match, "y").toInt())
        }
        return MetadataClient.Artwork("", "")
    }

    private fun artworkFromWatchmode(
        result: JsonObject,
        watchTitles: Map<String, String>,
        english: Boolean
    ): MetadataClient.Artwork {
        val poster = watchImage(text(result, "poster"))
        val backdrop = watchImage(text(result, "backdrop")).ifBlank { poster }
        val tmdbId = text(result, "tmdb_id")
        val title = text(result, "title").ifBlank { watchTitles[tmdbId].orEmpty() }
        val overview = text(result, "plot_overview")
        val year = number(result, "year").toInt()
        val vote = number(result, "user_rating")
        val rating = if (vote > 0.0) String.format(Locale.US, "%.1f", vote) else ""
        val genres = array(result, "genre_names").mapNotNull {
            if (it.isJsonPrimitive) it.asString.trim().takeIf(String::isNotBlank) else null
        }.distinct().take(6)
        val runtime = number(result, "runtime_minutes").toInt()
        val sources = extractWatchSources(result, english)
        return MetadataClient.Artwork(
            backdrop = backdrop,
            logo = "",
            title = title,
            poster = poster,
            overview = overview,
            year = year,
            rating = rating,
            genres = genres,
            runtimeMinutes = runtime,
            tmdbId = tmdbId,
            watchmodeId = text(result, "id"),
            sources = sources
        )
    }

    companion object {
        private val combiningMarksRegex = Regex("\\p{M}")
        private val nonAlphaNumRegex = Regex("[^\\p{L}\\p{N}]")
        private val imagePathRegex = Regex("/[A-Za-z0-9._-]+")
        private val yearPrefixRegex = Regex("\\d{4}.*")
        private val fourDigitRegex = Regex("\\d{4}")
        private val digitsRegex = Regex("\\d+")
        private val trailingYearRegex = Regex("\\s*[\\(\\[]\\s*(?:19|20)\\d{2}\\s*[\\)\\]]\\s*$")
        private val embeddedYearRegex = Regex("[\\(\\[\\s]((?:19|20)\\d{2})[\\)\\]\\s]?")
        private val suffixNoiseRegex = Regex("\\s*(?:[-–:]\\s*)?(?:Staffel|Season)\\s+\\d+.*$", RegexOption.IGNORE_CASE)

        private fun extractYear(names: List<String>): Int {
            for (name in names) {
                val match = embeddedYearRegex.find(name)
                if (match != null) {
                    val value = match.groupValues[1].toIntOrNull() ?: 0
                    if (value in 1900..2100) return value
                }
            }
            return 0
        }

        private fun buildSearchNames(names: List<String>): List<String> {
            val out = LinkedHashSet<String>()
            for (raw in names) {
                val trimmed = raw.trim()
                if (trimmed.isBlank()) continue
                val noYear = trimmed.replace(trailingYearRegex, "").trim()
                val noSeason = noYear.replace(suffixNoiseRegex, "").trim()
                if (noSeason.isNotBlank()) out.add(noSeason)
                if (noYear.isNotBlank()) out.add(noYear)
                out.add(trimmed)
            }
            return out.toList()
        }

        private fun collectTmdbCandidates(
            data: JsonObject,
            type: String,
            year: Int,
            wanted: Set<String>,
            candidates: MutableMap<String, JsonObject>,
            ignoreYear: Boolean = false,
        ) {
            val results = array(data, "results")
            for (value in results) {
                val item = value.asJsonObject
                val date = text(item, if (type == "movie") "release_date" else "first_air_date")
                if (!ignoreYear && year > 0 && yearPrefixRegex.matches(date) && abs(date.substring(0, 4).toInt() - year) > 1) {
                    continue
                }
                if (listOf("title", "name", "original_title", "original_name").any {
                        normalized(text(item, it)) in wanted
                    }
                ) {
                    val id = text(item, "id")
                    if (id.isNotBlank()) candidates[id] = item
                }
            }
        }

        private fun selectBestTmdbCandidate(
            list: List<JsonObject>,
            type: String,
            year: Int,
            wanted: Set<String>
        ): JsonObject? {
            if (list.isEmpty()) return null
            if (list.size == 1) return list.first()
            return list.maxByOrNull { item ->
                var score = 0.0
                val date = text(item, if (type == "movie") "release_date" else "first_air_date")
                val itemYear = if (yearPrefixRegex.matches(date)) date.substring(0, 4).toIntOrNull() ?: 0 else 0
                if (year > 0 && itemYear == year) score += 200.0
                else if (year > 0 && itemYear > 0 && abs(itemYear - year) == 1) score += 80.0
                if (listOf("title", "name").any { normalized(text(item, it)) in wanted }) score += 50.0
                score += number(item, "popularity").coerceAtMost(100.0)
                score += (number(item, "vote_count") / 100.0).coerceAtMost(50.0)
                score
            }
        }

        private fun selectBestWatchMatch(list: List<JsonObject>, year: Int): JsonObject? {
            if (list.isEmpty()) return null
            if (list.size == 1) return list.first()
            return list.maxByOrNull { item ->
                var score = 0.0
                val itemYear = number(item, "year").toInt()
                if (year > 0 && itemYear == year) score += 100.0
                if (text(item, "backdrop").isNotBlank()) score += 20.0
                if (text(item, "poster").isNotBlank()) score += 10.0
                score += number(item, "user_rating")
                score
            }
        }

        private fun extractWatchSources(detail: JsonObject, english: Boolean): List<String> {
            val preferredRegions = if (english) setOf("US", "GB", "CA") else setOf("DE", "AT", "CH")
            val allSources = array(detail, "sources").mapNotNull {
                if (it.isJsonObject) it.asJsonObject else null
            }
            if (allSources.isEmpty()) return emptyList()
            val regional = allSources.filter { text(it, "region").uppercase(Locale.ROOT) in preferredRegions }
            val chosen = if (regional.isNotEmpty()) regional else allSources
            return chosen
                .sortedBy {
                    when (text(it, "type").lowercase(Locale.ROOT)) {
                        "sub" -> 0
                        "free" -> 1
                        "rent" -> 2
                        "buy" -> 3
                        else -> 4
                    }
                }
                .mapNotNull { text(it, "name").trim().takeIf(String::isNotBlank) }
                .distinct()
                .take(8)
        }

        private fun text(obj: JsonObject, key: String): String {
            val value = obj.get(key)
            return if (value == null || value.isJsonNull || !value.isJsonPrimitive) "" else value.asString
        }

        private fun number(obj: JsonObject, key: String): Double {
            val value = obj.get(key)
            return if (value == null || value.isJsonNull || !value.isJsonPrimitive) {
                0.0
            } else {
                try {
                    value.asDouble
                } catch (_: RuntimeException) {
                    0.0
                }
            }
        }

        private fun objectOrNull(obj: JsonObject, key: String): JsonObject? {
            val value = obj.get(key)
            return if (value != null && value.isJsonObject) value.asJsonObject else null
        }

        private fun normalized(value: String): String =
            Normalizer.normalize(value, Normalizer.Form.NFKD)
                .replace(combiningMarksRegex, "")
                .lowercase(Locale.ROOT)
                .replace(nonAlphaNumRegex, "")

        private fun array(data: JsonObject, key: String): JsonArray =
            if (data.has(key) && data.get(key).isJsonArray) data.getAsJsonArray(key) else JsonArray()

        private fun bestLogo(images: JsonObject, english: Boolean, original: String): String {
            val languages = listOf(if (english) "en" else "de", "en", "de", "", original).distinct()
            return array(images, "logos").mapNotNull { value ->
                if (!value.isJsonObject) return@mapNotNull null
                val item = value.asJsonObject
                val rank = languages.indexOf(text(item, "iso_639_1"))
                val path = text(item, "file_path")
                if (rank < 0 || !imagePathRegex.matches(path)) return@mapNotNull null
                // TMDB serves raster versions of SVG logos under the matching PNG path.
                val raster = when (path.substringAfterLast('.')) {
                    "png", "webp" -> path
                    "svg" -> path.removeSuffix(".svg") + ".png"
                    else -> return@mapNotNull null
                }
                (rank * 2 + if (path.endsWith(".svg")) 1 else 0) to raster
            }.minByOrNull { it.first }?.let { image(it.second, "w500") }.orEmpty()
        }

        private fun image(path: String, size: String): String =
            if (imagePathRegex.matches(path)) "https://image.tmdb.org/t/p/$size$path" else ""

        private fun watchImage(value: String): String =
            try {
                val uri = HttpTransport.https(value)
                val host = uri.host.orEmpty().lowercase(Locale.ROOT)
                when {
                    host == "image.tmdb.org" && uri.path.startsWith("/t/p/") && uri.query == null -> uri.toString()
                    host == "cdn.watchmode.com" && uri.userInfo == null -> uri.toString()
                    else -> ""
                }
            } catch (_: IOException) {
                ""
            }
    }
}
