package app.cinekano

import android.content.Context
import app.cinekano.core.ContentIds

internal object CustomTitles {
    private const val STORE = "custom_titles"

    fun get(context: Context, url: String): String {
        val key = ContentIds.seriesKey(url)
        return if (key.isEmpty()) "" else {
            context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString(key, "").orEmpty()
        }
    }

    fun set(context: Context, url: String, name: String) {
        val key = ContentIds.seriesKey(url)
        if (key.isEmpty()) return
        val editor = context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
        if (name.isBlank()) editor.remove(key) else editor.putString(key, name.trim())
        editor.apply()
    }
}
