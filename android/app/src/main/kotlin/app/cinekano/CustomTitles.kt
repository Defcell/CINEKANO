package app.cinekano

import android.content.Context
import app.cinekano.core.ContentIds

internal object CustomTitles {
    private const val STORE = "custom_titles"
    private const val ANIME = "cinekano-local://catalog/anime/"

    // Catalogue, account and playback links can use either local route.
    private fun keys(url: String): List<String> {
        val key = ContentIds.seriesKey(url)
        if (key.isEmpty()) return emptyList()
        if (!key.startsWith(ANIME)) return listOf(key)
        val slug = key.removePrefix(ANIME).removePrefix("stream/")
        return listOf("${ANIME}stream/$slug", "$ANIME$slug")
    }

    fun get(context: Context, url: String): String {
        val profileId = ProfileStore.activeId(context)
        val storeName = if (profileId.isBlank()) STORE else "${STORE}_p_$profileId"
        val prefs = context.getSharedPreferences(storeName, Context.MODE_PRIVATE)
        return keys(url).firstNotNullOfOrNull { key ->
            prefs.getString(key, null)?.takeIf(String::isNotBlank)
        }.orEmpty()
    }
}
