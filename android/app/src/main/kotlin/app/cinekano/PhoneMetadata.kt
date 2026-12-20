package app.cinekano

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.google.gson.Gson
import app.cinekano.core.DirectMetadataClient
import app.cinekano.core.HttpTransport
import app.cinekano.core.MetadataClient
import app.cinekano.core.MetadataTransport
import app.cinekano.core.Models.Anime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal object PhoneMetadata {
    private const val HIT_TTL_MS = 15L * 24L * 60L * 60L * 1000L
    private const val MISS_TTL_MS = 6L * 60L * 60L * 1000L

    private data class CachedEntry(
        val artwork: MetadataClient.Artwork?,
        val storedAt: Long = System.currentTimeMillis(),
    )

    private fun secretOrEmpty(value: String): String =
        value.trim().takeUnless { it.isEmpty() || it.endsWith("_DEFAULT_VALUE") }.orEmpty()

    private val tmdbKey: String
        get() = secretOrEmpty(BuildConfig.CINEKANO_TMDB_KEY)

    private val watchmodeKey: String
        get() = secretOrEmpty(BuildConfig.CINEKANO_WATCHMODE_KEY)

    private val configured: Boolean get() =
        BuildConfig.METADATA_ENDPOINT.isNotBlank() ||
            tmdbKey.isNotBlank() ||
            watchmodeKey.isNotBlank()

    internal var enabled = true

    @Volatile
    private var prefs: SharedPreferences? = null
    private val gson = Gson()
    private val cardSlots = Semaphore(2)
    private val titleSlots = Semaphore(2)
    private val inflightLocks = Array(128) { Mutex() }
    private lateinit var limits: SharedPreferences
    private val transport = MetadataTransport(
        HttpTransport(),
        readPause = { host -> limits.getLong(host, 0L) },
        savePause = { host, until -> limits.edit().putLong(host, until).apply() },
    )
    private val cache =
        object : LinkedHashMap<String, CachedEntry>(128, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, CachedEntry>?,
            ) = size > 256
        }

    fun init(context: Context) {
        if (prefs == null) {
            limits = context.applicationContext.getSharedPreferences("metadata_limits", Context.MODE_PRIVATE)
            prefs = context.applicationContext.getSharedPreferences("metadata_cache", Context.MODE_PRIVATE)
        }
    }

    private fun isFresh(entry: CachedEntry, mode: DirectMetadataClient.Mode): Boolean {
        val age = System.currentTimeMillis() - entry.storedAt
        val ttl = when {
            mode != DirectMetadataClient.Mode.CARD && entry.artwork?.logo.isNullOrBlank() -> 30 * 60_000L
            entry.artwork != null && hasUsefulData(entry.artwork) -> HIT_TTL_MS
            else -> MISS_TTL_MS
        }
        return age in 0..ttl
    }

    private fun hasUsefulData(artwork: MetadataClient.Artwork): Boolean =
        artwork.backdrop.isNotBlank() ||
            artwork.poster.isNotBlank() ||
            artwork.logo.isNotBlank() ||
            artwork.overview.isNotBlank() ||
            artwork.genres.isNotEmpty() ||
            artwork.sources.isNotEmpty() ||
            artwork.title.isNotBlank()

    private fun readDisk(key: String, mode: DirectMetadataClient.Mode): CachedEntry? {
        val store = prefs ?: return null
        val raw = store.getString(key, null) ?: return null
        return try {
            gson.fromJson(raw, CachedEntry::class.java)?.takeIf { isFresh(it, mode) }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeDisk(key: String, entry: CachedEntry) {
        val store = prefs ?: return
        try {
            val edit = store.edit()
            val all = store.all
            if (all.size >= 400 && key !in all) {
                // Prune a batch of the oldest entries instead of deleting the entire cache.
                all.entries.sortedBy { (_, raw) ->
                    (raw as? String)?.substringAfterLast("\"storedAt\":", "")
                        ?.substringBefore('}')?.toLongOrNull() ?: 0L
                }.take(40).forEach { edit.remove(it.key) }
            }
            edit.putString(key, gson.toJson(entry)).apply()
        } catch (_: Exception) {
        }
    }

    suspend fun load(
        anime: Anime,
        media: String,
        en: Boolean,
        customTitle: String = "",
        mode: DirectMetadataClient.Mode = DirectMetadataClient.Mode.HERO,
    ): MetadataClient.Artwork? {
        if (!enabled || anime.title.isBlank() || (!configured && mode == DirectMetadataClient.Mode.CARD)) return null
        val titleKey = "${anime.url}#$media#$en#$customTitle"
        fun keyFor(kind: DirectMetadataClient.Mode) = "v4#$configured#${kind.name}#$titleKey"
        val key = keyFor(mode)
        val reusable = when (mode) {
            DirectMetadataClient.Mode.DETAIL -> emptyList()
            DirectMetadataClient.Mode.HERO -> listOf(DirectMetadataClient.Mode.DETAIL)
            DirectMetadataClient.Mode.CARD -> listOf(DirectMetadataClient.Mode.DETAIL, DirectMetadataClient.Mode.HERO)
        }
        fun cached(kind: DirectMetadataClient.Mode): CachedEntry? {
            val id = keyFor(kind)
            synchronized(cache) { cache[id]?.takeIf { isFresh(it, kind) } }?.let { return it }
            return readDisk(id, kind)?.also { synchronized(cache) { cache[id] = it } }
        }
        val lock = inflightLocks[(titleKey.hashCode() and Int.MAX_VALUE) % inflightLocks.size]
        return lock.withLock {
            withContext(Dispatchers.IO) {
                for (kind in reusable) {
                    val richer = cached(kind)?.artwork ?: continue
                    if (mode == DirectMetadataClient.Mode.CARD || richer.logo.isNotBlank()) {
                        return@withContext richer
                    }
                }
                cached(mode)?.let { return@withContext it.artwork }
                val slots = if (mode == DirectMetadataClient.Mode.CARD) cardSlots else titleSlots
                slots.withPermit {
                    try {
                        val names = (listOf(anime.title) + listOfNotNull(customTitle.takeIf { configured }) + anime.aliases.split("|", ";", " / "))
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .distinct()
                            .take(4)
                        val year = Regex("\\b(?:19|20)\\d{2}\\b").find(anime.label)?.value?.toIntOrNull() ?: 0
                        val type = if (media == "movies") "movie" else "tv"
                        val artwork = if (BuildConfig.METADATA_ENDPOINT.isNotBlank()) {
                            MetadataClient(BuildConfig.METADATA_ENDPOINT, transport)
                                .lookup(names, type, year, en)
                        } else {
                            DirectMetadataClient(
                                tmdbKey,
                                watchmodeKey,
                                transport,
                            ).lookup(names, type, year, en, mode, allowDifferentYear = media == "anime")
                        }
                        val valid = artwork.takeIf(::hasUsefulData)
                        // A rate-limited lookup is not evidence that the title is missing.
                        if (valid == null && limits.all.values.any { it is Long && it > System.currentTimeMillis() }) {
                            return@withPermit null
                        }
                        val entry = CachedEntry(valid)
                        synchronized(cache) { cache[key] = entry }
                        writeDisk(key, entry)
                        valid
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    } catch (_: LinkageError) {
                        null
                    }
                }
            }
        }
    }
}

@Composable
internal fun heroMetadata(
    anime: Anime,
    media: String,
    en: Boolean,
    customTitle: String = "",
): MetadataClient.Artwork? {
    val result by produceState<MetadataClient.Artwork?>(null, anime.url, media, en, customTitle) {
        value = PhoneMetadata.load(anime, media, en, customTitle, DirectMetadataClient.Mode.HERO)
    }
    return result
}

@Composable
internal fun detailMetadata(
    anime: Anime,
    media: String,
    en: Boolean,
    customTitle: String = "",
): MetadataClient.Artwork? {
    val result by produceState<MetadataClient.Artwork?>(null, anime.url, media, en, customTitle) {
        value = PhoneMetadata.load(anime, media, en, customTitle, DirectMetadataClient.Mode.DETAIL)
    }
    return result
}

@Composable
internal fun cardMetadata(
    anime: Anime,
    media: String,
    en: Boolean,
    customTitle: String = "",
): MetadataClient.Artwork? {
    val result by produceState<MetadataClient.Artwork?>(null, anime.url, media, en, customTitle) {
        value = PhoneMetadata.load(anime, media, en, customTitle, DirectMetadataClient.Mode.CARD)
    }
    return result
}

internal fun metadataBadgeLabel(artwork: MetadataClient.Artwork?): String {
    if (artwork == null) return ""
    val parts = buildList {
        if (artwork.year > 0) add(artwork.year.toString())
        if (artwork.rating.isNotBlank()) add("★ ${artwork.rating}")
        if (artwork.runtimeMinutes > 0) add("${artwork.runtimeMinutes} min")
        artwork.genres.firstOrNull()?.let { add(it) }
    }
    return parts.joinToString(" · ")
}

internal fun heroMetadataLabel(
    categoryLabel: String,
    artwork: MetadataClient.Artwork?,
    fallbackLabel: String,
): String {
    val parts = LinkedHashSet<String>()
    if (categoryLabel.isNotBlank()) parts += categoryLabel
    val fallbackYear = Regex("\\b(?:19|20)\\d{2}\\b").find(fallbackLabel)?.value.orEmpty()
    val year = artwork?.year?.takeIf { it > 0 }?.toString() ?: fallbackYear
    if (year.isNotBlank()) parts += year
    if (artwork != null && artwork.rating.isNotBlank()) parts += "★ ${artwork.rating}"
    if (artwork != null && artwork.runtimeMinutes > 0) parts += "${artwork.runtimeMinutes} min"
    val genres =
        if (artwork != null && artwork.genres.isNotEmpty()) {
            artwork.genres.take(2)
        } else {
            fallbackLabel
                .split("·", ",")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != year && !Regex("^\\d+$").matches(it) }
                .take(2)
        }
    parts.addAll(genres)
    return parts.joinToString(" · ")
}

internal fun PhoneModel.mediaBadgeLabel(): String =
    when (media) {
        "movies" -> tr("FILM", "MOVIE")
        "series" -> tr("SERIE", "SERIES")
        else -> "ANIME"
    }

@Composable
internal fun catalogueDisplayTitle(model: PhoneModel, item: Anime): String {
    val own = model.customTitle(item.url)
    if (own.isNotBlank()) return own
    if (!tvUi && !model.en && model.media == "anime") return item.title
    val metadata = cardMetadata(item, model.media, model.en, own)
    return model.displayTitle(item.url, metadata?.title.orEmpty().ifBlank { item.title })
}
