package app.cinekano.core

import app.cinekano.core.Models.Anime
import java.text.Normalizer
import java.util.Locale

object SiteParser {
    const val BASE = "cinekano-local://catalog"
    fun seriesKey(value: String?): String =
        value?.takeIf { it.startsWith("$BASE/anime/") }?.substringBefore("/staffel-").orEmpty()

    fun search(items: List<Anime>, query: String): List<Anime> {
        val normalized = Normalizer.normalize(query, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .trim()
        if (normalized.isEmpty()) return emptyList()
        return items.filter { anime ->
            Normalizer.normalize("${anime.title} ${anime.aliases}", Normalizer.Form.NFKC)
                .lowercase(Locale.ROOT)
                .contains(normalized)
        }
    }

}
