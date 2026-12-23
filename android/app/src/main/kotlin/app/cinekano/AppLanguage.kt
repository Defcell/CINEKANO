package app.cinekano

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Catalogue requests still use the site's German or English interface. */
internal object AppLanguage {
    val codes = listOf("de", "en", "es", "fr", "it", "pt-BR")
    val names = listOf("Deutsch", "English", "Español", "Français", "Italiano", "Português (Brasil)")
    var code by mutableStateOf("en")
        private set
    val index get() = codes.indexOf(code)
    val locale get() = Locale.forLanguageTag(code)
    private var labels = emptyMap<String, List<String>>()
    private var templates = emptyList<Pair<String, List<String>>>()

    fun init(context: Context) {
        context.assets.open("ui-languages.tsv").bufferedReader().use { load(it.readLines()) }
        select(ProfileStore.preferences(context).getString("language", "en"))
    }

    internal fun load(rows: List<String>) {
        val entries = rows.map { it.split('\t') }.associate { it.first() to it.drop(1) }
        labels = entries.filterKeys { '%' !in it }
        templates = entries.filterKeys { '%' in it }.toList()
    }

    fun select(value: String?) {
        code = value?.takeIf { it in codes } ?: "en"
    }

    fun text(de: String, english: String): String {
        val column = index - 2
        if (column < 0) return if (column == -2) de else english
        labels[english]?.let { return it[column] }
        for ((key, translations) in templates) {
            val prefix = key.substringBefore('%')
            val suffix = key.substringAfter('%')
            if (english.length > prefix.length + suffix.length && english.startsWith(prefix) && english.endsWith(suffix)) {
                val value = english.substring(prefix.length, english.length - suffix.length)
                return translations[column].replace("%", value)
            }
        }
        return english
    }
}
