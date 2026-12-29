package app.cinekano

import android.content.Context
import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Collection as TitleCollection
import app.cinekano.core.Models.CollectionDetails
import app.cinekano.core.PublicCollections.Entry
import org.json.JSONObject

/** Device-owned lists and bookmarks scoped per profile. Never shares the local account's storage or identifiers. */
internal class CollectionStore(
    context: Context,
    private val profileId: String,
    private val catalog: String = "series",
) {
    private val prefs = context.getSharedPreferences("${catalog}_collections_v1_p_$profileId", Context.MODE_PRIVATE)
    private val contextApp = context.applicationContext

    private fun data(id: Long) = JSONObject(requireNotNull(prefs.getString("list/$id", null)))

    private fun put(id: Long, value: JSONObject) {
        prefs.edit().putString("list/$id", value.toString()).apply()
    }

    fun all() =
        prefs.all.keys
            .filter { it.startsWith("list/") }
            .map { key ->
                val id = key.substringAfter('/').toLong()
                val value = data(id)
                TitleCollection(id, value.getString("name"), value.getJSONObject("items").length())
            }
            .sortedBy { it.title.lowercase() }

    fun details(id: Long) =
        data(id).let {
            CollectionDetails(id, it.getString("name"), it.optString("description"), false)
        }

    fun save(id: Long?, name: String, description: String, initial: Anime? = null): Long {
        require(name.isNotBlank())
        val key = id ?: (prefs.getLong("last", 0) + 1)
        val value = if (id == null) JSONObject().put("items", JSONObject()) else data(id)
        value.put("name", name.trim()).put("description", description.trim())
        if (initial != null) setTitle(value, initial, true)
        val edit = prefs.edit().putString("list/$key", value.toString())
        if (id == null) edit.putLong("last", key)
        edit.apply()
        return key
    }

    fun delete(id: Long) {
        prefs.edit().remove("list/$id").apply()
    }

    private fun setTitle(value: JSONObject, item: Anime, add: Boolean) {
        val key = ContentIds.seriesKey(item.url)
        val belongs = when (catalog) {
            "series" -> key.startsWith("series:")
            "movies" -> key.startsWith("movies:")
            "anime" -> key.startsWith("cinekano-local://catalog/anime/")
            else -> false
        }
        require(belongs)
        val items = value.getJSONObject("items")
        if (add) {
            items.put(
                key,
                JSONObject()
                    .put("url", ContentIds.rootUrl(item.url))
                    .put("title", item.title)
                    .put("poster", item.poster)
                    .put("backdrop", item.backdrop)
                    .put("description", item.description)
                    .put("label", item.label)
                    .put("aliases", item.aliases)
                    .put("portrait", item.portraitBackdrop),
            )
        } else {
            items.remove(key)
        }
    }

    fun membership(id: Long, item: Anime, add: Boolean) {
        val value = data(id)
        setTitle(value, item, add)
        put(id, value)
    }

    fun selected(item: Anime) =
        all()
            .filter { data(it.id).getJSONObject("items").has(ContentIds.seriesKey(item.url)) }
            .map { it.id }
            .toSet()

    fun items(id: Long): List<Anime> {
        val items = data(id).getJSONObject("items")
        return items
            .keys()
            .asSequence()
            .map { key ->
                val row = items.getJSONObject(key)
                Anime(
                    row.getString("url"),
                    row.getString("title"),
                    row.optString("poster"),
                    row.optString("backdrop"),
                    row.optString("description"),
                    row.optString("label"),
                    row.optString("aliases"),
                    0L,
                    row.optString("portrait"),
                )
            }
            .sortedBy { it.title.lowercase() }
            .toList()
    }

    private fun bookmarks(media: String): android.content.SharedPreferences {
        require(media == "series" || media == "anime")
        return contextApp.getSharedPreferences("community_favorites_p_${profileId}_$media", Context.MODE_PRIVATE)
    }

    fun favorite(media: String, entry: Entry, add: Boolean) {
        val edit = bookmarks(media).edit()
        if (add) {
            edit.putString(
                entry.url,
                JSONObject()
                    .put("title", entry.title)
                    .put("author", entry.author)
                    .put("count", entry.count)
                    .toString(),
            )
        } else {
            edit.remove(entry.url)
        }
        edit.apply()
    }

    fun saved(media: String) =
        bookmarks(media)
            .all
            .mapNotNull { (url, raw) ->
                runCatching {
                    val row = JSONObject(raw as String)
                    Entry(
                        url,
                        row.getString("title"),
                        row.optString("author"),
                        row.optString("count"),
                    )
                }.getOrNull()
            }
            .sortedBy { it.title.lowercase() }
}
