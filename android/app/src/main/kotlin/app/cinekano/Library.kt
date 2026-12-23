package app.cinekano

import android.content.Context
import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import org.json.JSONException
import org.json.JSONObject

internal class Library(
    context: Context,
    scope: String = "guest",
    follows: Boolean = false,
) {
    private val preferences = context.getSharedPreferences(
        if (scope == "guest") (if (follows) "following" else "library")
        else "${if (follows) "following" else "library"}_$scope",
        Context.MODE_PRIVATE,
    )

    fun set(anime: Anime, on: Boolean) {
        if (contains(anime.url) != on) toggle(anime)
    }

    private fun key(url: String): String = if (url.startsWith("https://myanimelist.net/anime/")) {
        "mal:" + url.substringAfter("/anime/").substringBefore('/')
    } else ContentIds.seriesKey(url)

    fun contains(url: String): Boolean = preferences.contains(key(url))

    fun toggle(anime: Anime) {
        val k = key(anime.url)
        if (k.isBlank()) return
        if (contains(anime.url)) {
            preferences.edit().remove(k).apply()
            return
        }
        try {
            val json = JSONObject()
                .put("url", if (AnimeSeasons.isSeasonItem(anime)) anime.url else ContentIds.rootUrl(anime.url))
                .put("listedYear", anime.listedYear)
                .put("listedEpisodes", anime.listedEpisodes)
                .put("listedRating", anime.listedRating)
                .put("title", anime.title)
                .put("poster", anime.poster)
                .put("backdrop", anime.backdrop)
                .put("description", anime.description)
                .put("label", anime.label)
                .put("aliases", anime.aliases)
                .put("seriesId", anime.seriesId)
            preferences.edit().putString(k, json.toString()).apply()
        } catch (_: JSONException) {
        }
    }

    fun all(): List<Anime> {
        val items = ArrayList<Anime>()
        for (value in preferences.all.values) {
            try {
                val j = JSONObject(value.toString())
                items.add(
                    Anime(
                        url = j.getString("url"),
                        title = j.getString("title"),
                        poster = j.optString("poster"),
                        backdrop = j.optString("backdrop"),
                        description = j.optString("description"),
                        label = j.optString("label"),
                        aliases = j.optString("aliases"),
                        seriesId = j.optLong("seriesId"),
                        listedYear = j.optInt("listedYear"),
                        listedEpisodes = j.optInt("listedEpisodes"),
                        listedRating = j.optString("listedRating"),
                    )
                )
            } catch (_: JSONException) {
            }
        }
        return items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }
}
