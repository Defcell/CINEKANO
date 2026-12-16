package app.cinekano

import android.content.Context
import app.cinekano.core.ContentIds

internal object CustomTitles {
    private const val STORE = "custom_titles"
    private const val ANIME = "https://aniworld.to/anime/"

    // Catalogue, account and playback links can use either AniWorld route.
    private fun keys(url: String): List<String> {
        val key = ContentIds.seriesKey(url)
        if (key.isEmpty()) return emptyList()
        if (!key.startsWith(ANIME)) return listOf(key)
        val slug = key.removePrefix(ANIME).removePrefix("stream/")
        return listOf("${ANIME}stream/$slug", "$ANIME$slug")
    }

    fun get(context: Context, url: String): String {
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        return keys(url).firstNotNullOfOrNull { key ->
            prefs.getString(key, null)?.takeIf(String::isNotBlank)
        }.orEmpty()
    }

    fun set(context: Context, url: String, name: String) {
        val keys = keys(url)
        val primary = keys.firstOrNull() ?: return
        val editor = context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
        keys.forEach { editor.remove(it) }
        if (name.isNotBlank()) editor.putString(primary, name.trim())
        editor.apply()
    }
}
