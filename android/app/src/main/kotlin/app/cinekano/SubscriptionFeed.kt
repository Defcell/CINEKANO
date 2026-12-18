package app.cinekano

import android.content.Context
import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.CalendarEpisode
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate

/** In-app inbox; checked on launch/return and refresh, no background polling service. */
internal class SubscriptionFeed(c: Context, scope: String) {
    data class Notice(
        val id: String,
        val title: String,
        val episode: String,
        val poster: String,
        val unread: Boolean,
    )

    private val prefs = c.getSharedPreferences("episodes_inbox_$scope", Context.MODE_PRIVATE)

    fun notices(): List<Notice> {
        val result = ArrayList<Notice>()
        try {
            val a = JSONArray(prefs.getString("notices", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                result.add(
                    Notice(
                        id = o.getString("id"),
                        title = o.getString("title"),
                        episode = o.getString("episode"),
                        poster = o.optString("poster"),
                        unread = o.optBoolean("unread"),
                    )
                )
            }
        } catch (_: JSONException) {
        }
        return result
    }

    fun unread(): Int = notices().count { it.unread }

    fun read() = synchronized(prefs) {
        try {
            val a = JSONArray(prefs.getString("notices", "[]"))
            for (i in 0 until a.length()) {
                a.getJSONObject(i).put("unread", false)
            }
            prefs.edit().putString("notices", a.toString()).apply()
        } catch (_: JSONException) {
        }
    }

    fun clearNotices() = synchronized(prefs) {
        prefs.edit().remove("notices").apply()
    }

    fun reset(series: String) = synchronized(prefs) {
        prefs.edit().remove("known/${ContentIds.seriesKey(series)}").apply()
    }

    fun scan(following: List<Anime>, calendar: Map<String, List<CalendarEpisode>>) = synchronized(prefs) {
        val inbox = LinkedHashMap<String, Notice>()
        for (n in notices()) inbox[n.id] = n
        val previousIds = inbox.keys.toHashSet()
        val edit = prefs.edit()
        val today = LocalDate.now().toString()
        for (anime in following) {
            val root = ContentIds.seriesKey(anime.url)
            val key = "known/$root"
            val initialized = prefs.contains(key)
            val known = HashSet<String>(prefs.getStringSet(key, emptySet()).orEmpty())
            for ((dayKey, episodes) in calendar) {
                if (dayKey <= today) {
                    for (episode in episodes) {
                        if (episode.released && root == ContentIds.seriesKey(episode.url)) {
                            val id = episode.url
                            val poster = episode.poster.ifBlank { anime.poster }
                            val existing = inbox[id]
                            if (existing != null && poster.isNotBlank() && existing.poster.isBlank()) {
                                inbox[id] = existing.copy(poster = poster)
                            } else if (existing == null && id !in known && initialized) {
                                inbox[id] = Notice(id, anime.title, episode.url, poster, true)
                            }
                            known.add(id)
                        }
                    }
                }
            }
            edit.putStringSet(key, known)
        }
        val sorted = ArrayList<Notice>()
        for (n in inbox.values) if (n.id !in previousIds) sorted.add(0, n)
        for (n in inbox.values) if (n.id in previousIds) sorted.add(n)
        try {
            val a = JSONArray()
            for (n in sorted.take(100)) {
                a.put(
                    JSONObject()
                        .put("id", n.id)
                        .put("title", n.title)
                        .put("episode", n.episode)
                        .put("poster", n.poster)
                        .put("unread", n.unread)
                )
            }
            edit.putString("notices", a.toString())
        } catch (_: JSONException) {
        }
        edit.apply()
    }
}
