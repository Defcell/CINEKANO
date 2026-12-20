package app.cinekano

import android.content.Context
import app.cinekano.core.ContentIds
import org.json.JSONException
import org.json.JSONObject
import java.util.regex.Pattern

internal class PlaybackStore(context: Context, scope: String) {
    data class Entry(
        val episode: String,
        val title: String,
        val poster: String,
        val series: String,
        val track: String,
        val provider: String,
        val position: Long,
        val duration: Long,
        val updated: Long,
        val seriesTitle: String = "",
    )

    private val prefs = context.getSharedPreferences("playback_$scope", Context.MODE_PRIVATE)
    private val seriesPrefs = context.getSharedPreferences("viewing_$scope", Context.MODE_PRIVATE)

    fun get(episode: String, track: String): Entry? {
        for (e in all()) {
            if (ContentIds.episodeKey(e.episode) == ContentIds.episodeKey(episode) && e.track == track) {
                return e
            }
        }
        val old = last(ContentIds.seriesKey(episode))
        return if (old != null && ContentIds.episodeKey(old.episode) == ContentIds.episodeKey(episode) && old.track == track) {
            old
        } else {
            null
        }
    }

    fun resumeEntry(episode: String, track: String): Entry? {
        val key = ContentIds.episodeKey(episode)
        return get(episode, track) ?: all().firstOrNull { ContentIds.episodeKey(it.episode) == key }
    }

    fun save(e: Entry) {
        if (e.position < 1000 || e.episode.isBlank()) return
        try {
            val o = JSONObject()
                .put("episode", e.episode)
                .put("title", e.title)
                .put("poster", e.poster)
                .put("series", e.series)
                .put("track", e.track)
                .put("provider", e.provider)
                .put("seriesTitle", e.seriesTitle)
                .put("position", e.position)
                .put("duration", e.duration)
                .put("updated", System.currentTimeMillis())
            prefs.edit().putString("${ContentIds.episodeKey(e.episode)}#${e.track}", o.toString()).apply()
            val key = ContentIds.seriesKey(e.episode)
            val metadata = seriesPrefs.edit()
                .putString("last/$key", o.toString())
                .putBoolean("started/${ContentIds.episodeKey(e.episode)}", true)
                .remove("hidden-from-continue/$key")
            metadata.apply()
            selectSeason(key, seasonUrl(e.episode))
            val entries = all()
            if (entries.size > 40) {
                val edit = prefs.edit()
                for (old in entries.subList(40, entries.size)) {
                    edit.remove("${ContentIds.episodeKey(old.episode)}#${old.track}")
                }
                edit.apply()
            }
        } catch (_: JSONException) {
        }
    }

    fun selectSeason(series: String, url: String) {
        val value = seasonUrl(url)
        if (value.isNotBlank()) {
            seriesPrefs.edit().putString("season/${ContentIds.seriesKey(series)}", value).apply()
        }
    }

    fun selectedSeason(series: String): String =
        seriesPrefs.getString("season/${ContentIds.seriesKey(series)}", "").orEmpty()

    fun started(episode: String): Boolean =
        seriesPrefs.getBoolean("started/${ContentIds.episodeKey(episode)}", false) ||
            all().any { ContentIds.episodeKey(it.episode) == ContentIds.episodeKey(episode) }

    fun seen(episode: String): Boolean =
        seriesPrefs.getBoolean("seen/${ContentIds.episodeKey(episode)}", false)

    fun toggleWatched(episode: String) {
        val key = ContentIds.episodeKey(episode)
        if (key.isBlank()) return
        synchronized(viewingLock) {
            seriesPrefs.edit().putLong("watched-ms/$key", if (watched(episode)) 0L else 90_000L).apply()
        }
    }

    fun watched(episode: String): Boolean =
        seriesPrefs.getLong("watched-ms/${ContentIds.episodeKey(episode)}", 0) >= 90_000

    fun movieCompleted(movie: String): Boolean =
        seriesPrefs.getBoolean("movie-completed/${ContentIds.seriesKey(movie)}", false)

    fun recordViewing(
        url: String,
        elapsed: Long,
        movie: Boolean,
        segments: List<LongRange>,
        duration: Long,
        ended: Boolean,
    ) {
        val key = ContentIds.episodeKey(url)
        if (key.isBlank()) return
        synchronized(viewingLock) {
            if (!movie) {
                val pref = "watched-ms/$key"
                val previous = seriesPrefs.getLong(pref, 0)
                if (previous < 90_000 && elapsed > 0) {
                    seriesPrefs.edit().putLong(pref, (previous + elapsed).coerceAtMost(90_000)).apply()
                }
                return
            }
            if (duration <= 0 || movieCompleted(url) || (segments.isEmpty() && !ended)) return

            val pref = "movie-coverage/$key/$duration"
            val saved = seriesPrefs.getString(pref, "").orEmpty()
            val ranges = (saved.split(';').mapNotNull { range ->
                val first = range.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
                val last = range.substringAfter(':').toLongOrNull() ?: return@mapNotNull null
                first..last
            } + segments).sortedBy { it.first }
            val merged = ArrayList<LongRange>()
            for (range in ranges) {
                val last = merged.lastOrNull()
                if (last != null && range.first <= last.last) {
                    merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
                } else {
                    merged.add(range)
                }
            }

            val complete = ended && merged.singleOrNull()?.let {
                it.first <= 500 && it.last >= duration - 1_000
            } == true
            val edit = seriesPrefs.edit()
            if (complete) {
                edit.putBoolean("movie-completed/${ContentIds.seriesKey(url)}", true).remove(pref)
            } else {
                edit.putString(pref, merged.joinToString(";") { "${it.first}:${it.last}" })
            }
            edit.apply()
        }
    }

    fun last(series: String): Entry? {
        val key = ContentIds.seriesKey(series)
        try {
            val value = seriesPrefs.getString("last/$key", "").orEmpty()
            if (value.isNotBlank()) {
                val o = JSONObject(value)
                return Entry(
                    episode = o.getString("episode"),
                    title = o.getString("title"),
                    poster = o.optString("poster"),
                    series = o.optString("series"),
                    track = o.optString("track"),
                    provider = o.optString("provider"),
                    position = o.getLong("position"),
                    duration = o.optLong("duration"),
                    updated = o.optLong("updated"),
                    seriesTitle = o.optString("seriesTitle"),
                )
            }
        } catch (_: JSONException) {
        }
        return all().firstOrNull { ContentIds.seriesKey(it.episode) == key }
    }

    fun latestBySeries(): List<Entry> {
        val latest = LinkedHashMap<String, Entry>()
        for (key in seriesPrefs.all.keys) {
            if (key.startsWith("last/")) {
                val entry = last(key.substring(5))
                if (entry != null) latest[key.substring(5)] = entry
            }
        }
        for (entry in all()) {
            val k = ContentIds.seriesKey(entry.series.ifBlank { entry.episode })
            latest.putIfAbsent(k, entry)
        }
        return latest.filterKeys { !seriesPrefs.getBoolean("hidden-from-continue/$it", false) }
            .values.sortedByDescending { it.updated }
    }

    fun hideFromContinue(episodeUrl: String) {
        val key = ContentIds.seriesKey(episodeUrl)
        if (key.isNotBlank()) {
            seriesPrefs.edit().putBoolean("hidden-from-continue/$key", true).apply()
        }
    }

    fun all(): List<Entry> {
        val result = ArrayList<Entry>()
        for (value in prefs.all.values) {
            try {
                val o = JSONObject(value.toString())
                result.add(
                    Entry(
                        episode = o.getString("episode"),
                        title = o.getString("title"),
                        poster = o.optString("poster"),
                        series = o.optString("series"),
                        track = o.optString("track"),
                        provider = o.optString("provider"),
                        position = o.getLong("position"),
                        duration = o.optLong("duration"),
                        updated = o.optLong("updated"),
                        seriesTitle = o.optString("seriesTitle"),
                    )
                )
            } catch (_: JSONException) {
            }
        }
        return result.sortedByDescending { it.updated }
    }

    companion object {
        private val viewingLock = Any()
        private val SEASON_PATTERN = Pattern.compile("^(.*?/staffel-\\d+)")

        fun seasonUrl(url: String): String {
            val m = SEASON_PATTERN.matcher(url)
            return if (m.find()) m.group(1).orEmpty() else ""
        }
    }
}
