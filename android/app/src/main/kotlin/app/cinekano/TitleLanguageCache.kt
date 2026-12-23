package app.cinekano

import android.content.Context
import app.cinekano.core.ContentIds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Device-local display hints. Playback never reads this cache. */
internal object TitleLanguageCache {
    private val changes = MutableStateFlow(0)
    val revision = changes.asStateFlow()
    private val saveLock = Any()
    private val queries = Array(32) { Mutex() }
    private val attempted = object : LinkedHashMap<String, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 512
    }
    private val validCode = Regex("[a-z]{2,3}(?:-[a-zA-Z0-9]{2,8})?")

    internal fun key(media: String, url: String): String? =
        ContentIds.seriesKey(url).takeIf { it.isNotBlank() && media in setOf("anime", "series", "movies") }
            ?.let { "$media|$it" }

    private fun storage(context: Context) =
        context.applicationContext.getSharedPreferences("title_language_flags_v1", Context.MODE_PRIVATE)

    internal fun decode(raw: String): Pair<List<String>, List<String>>? = runCatching {
        val payload = JSONObject(raw)
        fun codes(field: String): List<String> {
            val array = payload.optJSONArray(field) ?: return emptyList()
            return (0 until minOf(array.length(), 64)).map { array.optString(it) }.filter(validCode::matches).distinct()
        }
        (codes("dub") to codes("sub")).takeIf { it.first.isNotEmpty() || it.second.isNotEmpty() }
    }.getOrNull()

    fun read(context: Context, media: String, url: String): Pair<List<String>, List<String>>? {
        val key = key(media, url) ?: return null
        return storage(context).getString(key, null)?.let(::decode)
    }

    fun markOpened(context: Context, media: String, url: String) {
        val key = key(media, url) ?: return
        synchronized(saveLock) {
            val prefs = storage(context)
            if (prefs.contains(key)) return
            val edit = prefs.edit()
            val all = prefs.all
            if (all.size >= 512) all.entries.sortedBy { (_, value) ->
                runCatching { JSONObject(value as String).optLong("time") }.getOrDefault(0)
            }.take(32).forEach { edit.remove(it.key) }
            edit.putString(key, JSONObject().put("time", System.currentTimeMillis()).toString()).apply()
        }
    }

    fun merge(
        context: Context, media: String, url: String, options: Pair<List<String>, List<String>>,
        supplemental: Boolean = false,
    ) {
        val key = key(media, url) ?: return
        val incoming = options.first.filter(validCode::matches) to options.second.filter(validCode::matches)
        if (incoming.first.isEmpty() && incoming.second.isEmpty()) return
        synchronized(saveLock) {
            val prefs = storage(context)
            val record = prefs.getString(key, null) ?: return
            val previous = decode(record)
            val dub = (previous?.first.orEmpty() + incoming.first).distinct().take(64)
            val sub = (previous?.second.orEmpty() + incoming.second).distinct().take(64)
            val covered = complete(record)
            if (previous == (dub to sub) && (!supplemental || covered)) return
            val edit = prefs.edit()
            edit.putString(key, JSONObject().put("dub", JSONArray(dub)).put("sub", JSONArray(sub))
                .put("time", System.currentTimeMillis()).put("supplemental", supplemental || covered)
                .toString()).apply()
            changes.update { it + 1 }
        }
    }

    private fun complete(record: String?) =
        record != null && runCatching { JSONObject(record).optBoolean("supplemental") }.getOrDefault(false)

    suspend fun loadIfMissing(
        context: Context, media: String, url: String,
        load: suspend () -> Pair<Pair<List<String>, List<String>>, Boolean>,
    ) {
        val key = key(media, url) ?: return
        queries[(key.hashCode() and Int.MAX_VALUE) % queries.size].withLock {
            val record = storage(context).getString(key, null)
            if (if (media == "anime") complete(record) else read(context, media, url) != null) return@withLock
            val now = System.nanoTime()
            if (media == "anime" && synchronized(attempted) {
                attempted[key]?.let { now - it < 5L * 60 * 1_000_000_000 } == true
            }) return@withLock
            val (options, supplemental) = load()
            if (media == "anime" && !supplemental) synchronized(attempted) { attempted[key] = now }
            merge(context, media, url, options, supplemental)
        }
    }
}
