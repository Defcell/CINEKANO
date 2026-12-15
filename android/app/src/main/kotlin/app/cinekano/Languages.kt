package app.cinekano

internal object Languages {
    fun label(key: String, fallback: String, en: Boolean): String = when (key) {
        "de" -> "🇩🇪 " + if (en) "German · Dub" else "Deutsch · Dub"
        "en" -> "🇬🇧 " + if (en) "English · Dub" else "Englisch · Dub"
        "ja" -> "🇯🇵 " + if (en) "Japanese · Original" else "Japanisch · Original"
        "ja+de" -> "🇯🇵 🇩🇪 " + if (en) "Japanese · German subs" else "Japanisch · Deutsche Untertitel"
        "ja+en" -> "🇯🇵 🇬🇧 " + if (en) "Japanese · English subs" else "Japanisch · Englische Untertitel"
        else -> fallback
    }
}
