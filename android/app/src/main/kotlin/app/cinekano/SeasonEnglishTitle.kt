package app.cinekano

import app.cinekano.core.Models.Anime
import app.cinekano.core.ContentIds
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URI

internal object SeasonEnglishTitle {
    private const val HIT_TTL_MS = 6 * 60 * 60 * 1000L
    private const val MISS_TTL_MS = 5 * 60 * 1000L
    private val slots = Semaphore(2)
    private data class Entry(val english: String?, val continuation: Boolean, val expires: Long) {
        fun display(): String? = english?.let { mainTitle(it, continuation) }
    }
    private val cache = LinkedHashMap<Int, Entry>()
    private val seasonRoots = mutableStateMapOf<Int, Anime>()
    private val checkedRoots = LinkedHashMap<Int, Long>()

    private val mainTitles = mapOf(
        "black-clover" to "Black Clover",
        "shangri-la-frontier" to "Shangri-La Frontier",
        "though-i-am-an-inept-villainess" to "Though I Am an Inept Villainess",
        "mashle-magic-and-muscles" to "Mashle: Magic and Muscles",
        "jojos-bizarre-adventure" to "JoJo’s Bizarre Adventure",
        "mushoku-tensei-jobless-reincarnation" to "Mushoku Tensei: Jobless Reincarnation",
    )
    private val seasonSuffix = Regex(
        """(?i)[\s:,(\-–]+(?:season\s+\d+|\d+(?:st|nd|rd|th)?\s+season|part\s+\d+|cour\s+\d+)\)?\s*$"""
    )

    private val continuationSlug = Regex("""(?:^|-)(?:season-\d+|\d+(?:st|nd|rd|th)-season)(?:-|$)""")
    private val alternateSeasonSuffix = Regex("""\s+(?:II|III|IV|V|VI|VII|VIII|IX|X|\((?:19|20)\d{2}\))$""")

    private fun id(item: Anime): Int? {
        val uri = runCatching { URI(item.url) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host != "myanimelist.net") return null
        return Regex("""^/anime/([1-9][0-9]*)(?:/|$)""").find(uri.path.orEmpty())
            ?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun cached(id: Int): Entry? = synchronized(cache) {
        cache[id]?.takeIf { it.expires > System.currentTimeMillis() }
    }

    internal fun mainTitle(english: String, continuation: Boolean = false): String {
        var title = english.trim()
        while (true) {
            var shortened = seasonSuffix.replace(title, "")
            if (continuation) shortened = alternateSeasonSuffix.replace(shortened, "")
            shortened = shortened.trimEnd(' ', ':', '-', '–')
            if (shortened.isBlank() || shortened == title) return title
            title = shortened
        }
    }

    private fun knownTitle(item: Anime): String? =
        AnimePlaybackCatalogue.canonicalSlug(item.url)?.let(mainTitles::get)

    fun cachedDisplayTitle(item: Anime): String? =
        knownTitle(item) ?: id(item)?.let { id ->
            val root = seasonRoots[id]
            root?.let(::knownTitle) ?: root?.let(this::id)?.let(::cached)?.display() ?: cached(id)?.display()
        }

    fun uniqueSeries(items: List<Anime>): List<Anime> =
        items.distinctBy { item ->
            val root = id(item)?.let { seasonRoots[it] } ?: item
            AnimePlaybackCatalogue.canonicalSlug(root.url)?.let { "aniworld:$it" }
                ?: ContentIds.seriesKey(root.url).ifBlank { root.url }
        }

    // Keep the full official English title as an alias when matching a specific season.
    fun matchAlias(item: Anime): String? = id(item)?.let(::cached)?.english

    suspend fun displayTitle(item: Anime): String? {
        knownTitle(item)?.let { return it }
        val id = id(item) ?: return null
        val own = loadEnglish(item)
        val isSeason = cached(id)?.continuation == true || mainTitle(item.title) != item.title.trim()
        if (!isSeason) return own
        val known = seasonRoots[id]
        val root = known ?: withContext(Dispatchers.IO) {
            if (synchronized(checkedRoots) { (checkedRoots[id] ?: 0L) > System.currentTimeMillis() }) {
                return@withContext null
            }
            val verified = runCatching { AnimeFranchise.parent(item, tvOnly = true) }.getOrNull()
            synchronized(checkedRoots) {
                if (checkedRoots.size >= 256) checkedRoots.remove(checkedRoots.keys.first())
                checkedRoots[id] = System.currentTimeMillis() + if (verified == null) MISS_TTL_MS else HIT_TTL_MS
            }
            verified
        }
        if (root == null) return own
        val rootTitle = knownTitle(root) ?: loadEnglish(root)
        if (seasonRoots.size >= 256 && id !in seasonRoots) seasonRoots.keys.firstOrNull()?.let(seasonRoots::remove)
        seasonRoots[id] = root
        return rootTitle ?: own
    }

    private suspend fun loadEnglish(item: Anime): String? {
        val id = id(item) ?: return null
        cached(id)?.let { return it.display() }
        return slots.withPermit {
            cached(id)?.let { return@withPermit it.display() }
            val result = withContext(Dispatchers.IO) {
                try {
                    val response = Jsoup.connect("https://api.ani.zip/mappings?mal_id=$id")
                        .ignoreContentType(true).timeout(3500).maxBodySize(3_000_000).execute()
                    val payload = JSONObject(response.body())
                    englishFromResponse(payload, id)?.let { english ->
                        english to isContinuation(payload)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                } ?: runCatching {
                    val document = Jsoup.connect("https://myanimelist.net/anime/$id")
                        .timeout(3200).maxBodySize(1_000_000).get()
                    val label = document.select(".spaceit_pad > .dark_text").firstOrNull { it.text() == "English:" }
                    label?.parent()?.text()?.removePrefix("English:")?.trim()?.takeIf(String::isNotBlank)
                        ?.let { it to false }
                }.getOrNull()
            }
            val entry = Entry(
                result?.first, result?.second == true,
                System.currentTimeMillis() + if (result == null) MISS_TTL_MS else HIT_TTL_MS,
            )
            synchronized(cache) {
                if (cache.size >= 256) cache.remove(cache.keys.first())
                cache[id] = entry
            }
            entry.display()
        }
    }

    internal fun isContinuation(data: JSONObject): Boolean =
        continuationSlug.containsMatchIn(data.optJSONObject("mappings")?.optString("animeplanet_id").orEmpty())

    internal fun englishFromResponse(data: JSONObject, malId: Int): String? {
        if (data.optJSONObject("mappings")?.optInt("mal_id") != malId) return null
        return data.optJSONObject("titles")?.optString("en")
            ?.trim()?.takeIf { it.isNotBlank() && it != "null" }
    }
}
