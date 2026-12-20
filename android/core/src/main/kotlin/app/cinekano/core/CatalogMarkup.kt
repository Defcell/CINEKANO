package app.cinekano.core

import app.cinekano.core.Models.Anime
import com.google.gson.JsonObject
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.time.LocalDate
import java.util.Locale

internal object CatalogMarkup {
    private val seriesPathRegex = Regex("/serie/[^/]+/?")
    private val yearRegex = Regex("\\b(?:19|20)\\d{2}\\b")
    private val nextTextRegex = Regex("(?i).*(weiter|next|→|»).*")

    private val trackPattern = Regex("[a-z]{2}(?:[+][a-z]{2})?")

    fun calendarTrack(entry: JsonObject): String {
        fun JsonObject.code(key: String) = get(key)?.takeIf { it.isJsonPrimitive }
            ?.asString?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val key = entry.get("track")?.takeIf { it.isJsonObject }?.asJsonObject?.code("key").orEmpty()
        if (trackPattern.matches(key)) return key
        val audio = entry.code("audio_lang")
        val sub = entry.code("subtitle_lang")
        val combined = if (sub.isBlank()) audio else "$audio+$sub"
        return combined.takeIf(trackPattern::matches).orEmpty()
    }

    fun text(element: Element, selector: String): String =
        element.selectFirst(selector)?.text()?.trim().orEmpty()

    fun image(element: Element): String {
        val img = element.selectFirst("img[data-src],img[src]") ?: return ""
        val value = if (img.hasAttr("data-src")) img.attr("data-src") else img.attr("src")
        return asset(img.baseUri(), value)
    }

    fun asset(base: String, raw: String?): String {
        return try {
            if (raw.isNullOrBlank()) "" else HttpTransport.https(URI.create(base).resolve(raw).toString()).toString()
        } catch (_: Exception) {
            ""
        }
    }

    fun meta(doc: Document, name: String): String =
        doc.selectFirst("meta[property='$name'],meta[name='$name']")?.attr("content").orEmpty()

    fun container(anchor: Element): Element {
        var cursor: Element? = anchor
        for (i in 0 until 4) {
            if (cursor == null) break
            val isCard = cursor == anchor || cursor.classNames().any { name ->
                name == "card" ||
                    name == "poster" ||
                    name == "top" ||
                    name.startsWith("card-mini") ||
                    name.startsWith("home-hero") ||
                    name == "show-card" ||
                    name == "cover-card"
            }
            if (isCard && cursor.selectFirst("img") != null) return cursor
            cursor = cursor.parent()
        }
        return anchor
    }

    fun title(anchor: Element): String {
        var title = text(
            anchor,
            ".poster__title,.top__title,.slide__title,.show-title,.home-hero-title,h2,h3,h4,h5,h6"
        )
        if (title.isBlank()) title = anchor.attr("title")
        if (title.isBlank()) title = anchor.text()
        if (title.isBlank()) {
            title = anchor.selectFirst("img[alt]")?.attr("alt").orEmpty()
        }
        return title
    }

    fun cards(
        element: Element, http: CatalogHttp, kind: String, allowEpisodeLinks: Boolean = false,
    ): List<Anime> {
        val all = LinkedHashMap<String, Anime>()
        val area = if (kind == "movies") element.selectFirst("#dle-content") ?: element else element
        val selector = if (kind == "movies") "a[href*='/films/']" else "a[href*='/serie/']"
        for (anchor in area.select(selector)) {
            val url = http.url(anchor.absUrl("href"))
            val id = ContentIds.seriesKey(url)
            if (id.isBlank()) continue
            if (kind == "series" && !seriesPathRegex.matches(URI.create(if (allowEpisodeLinks) ContentIds.rootUrl(url) else url).path ?: "")) continue
            val box = container(anchor)
            var cardTitle = title(anchor)
            if (cardTitle.isBlank()) {
                cardTitle = text(box, ".poster__title,.show-title,h2,h3,h4,h5,h6")
            }
            if (cardTitle.isBlank()) continue
            val image = image(box)
            val previous = all[id]
            if (previous != null) {
                if (!image.contains("/channel/") || previous.poster.contains("/channel/")) continue
                cardTitle = previous.title
            }
            val yearMatch = yearRegex.find(text(box, ".poster__subtitle,.poster__year,.year"))
            val label = yearMatch?.value.orEmpty()
            all[id] = Anime(
                url = ContentIds.rootUrl(url),
                title = cardTitle,
                poster = image,
                backdrop = previous?.backdrop ?: image,
                description = "",
                label = label,
                aliases = cardTitle,
                seriesId = 0L
            )
        }
        return all.values.toList()
    }

    fun releasedAt(row: Element): String {
        val date = row.selectFirst("time[datetime],[itemprop=datePublished],.episode-date,.episode-air-date")
            ?: return ""
        val value = when {
            date.hasAttr("datetime") -> date.attr("datetime")
            date.hasAttr("content") -> date.attr("content")
            else -> date.text()
        }
        return try {
            LocalDate.parse(value.substring(0, 10)).toString()
        } catch (_: Exception) {
            if (value.length < 40) value else ""
        }
    }

    fun information(doc: Document): String {
        val values = LinkedHashSet<String>()
        val selector =
            "[itemprop=dateCreated],[itemprop=datePublished],[itemprop=genre],.pmovie__year,.pmovie__age,.show-year,.series-genres,.genre-badges,a[href*='/jahr/'],a[href*='/genre/'],.series-hero__meta"
        for (element in doc.select(selector)) {
            val value = element.text().trim()
            if (value.isNotBlank() && value.length < 180) values.add(value)
        }
        return values.joinToString(" · ")
    }

    fun next(doc: Document, http: CatalogHttp): String {
        var anchor = doc.selectFirst(
            "a[rel=next],.pagination__btn-loader a[href],.pnext a[href],.pagination a[aria-label*='Next'],.pagination a[aria-label*='Weiter']"
        )
        if (anchor == null) {
            val active = doc.selectFirst(".pagination .active,.navigation .current")
            val sibling = active?.nextElementSibling()
            if (sibling != null) {
                anchor = if (sibling.tagName() == "a") sibling else sibling.selectFirst("a[href]")
            }
        }
        if (anchor == null) {
            anchor = doc.select(".navigation a[href],.pagination a[href]")
                .firstOrNull { nextTextRegex.matches(it.text()) }
        }
        return if (anchor == null) "" else http.url(anchor.absUrl("href"))
    }

    fun episodeLanguages(row: Element, animeCatalog: Boolean): String {
        val cell = row.selectFirst(".episode-language-cell") ?: row
        val collected = ArrayList<Pair<List<String>, String>>()
        val pendingLangs = ArrayList<String>()

        fun flushPendingAs(mode: String) {
            if (pendingLangs.isEmpty()) return
            collected.add(pendingLangs.toList() to mode)
            pendingLangs.clear()
        }

        fun visit(node: org.jsoup.nodes.Node) {
            when (node) {
                is org.jsoup.nodes.TextNode -> {
                    val raw = node.text().trim()
                    if (raw.isEmpty()) return
                    for (word in raw.split(Regex("[\\s,/|·•]+"))) {
                        val lower = word.lowercase(Locale.ROOT)
                        if (lower.isEmpty()) continue
                        when {
                            lower.contains("sub") || lower.contains("untertitel") || lower == "omu" -> {
                                if (pendingLangs.isNotEmpty()) {
                                    flushPendingAs("sub")
                                } else if (collected.isNotEmpty() && collected.last().second.isEmpty()) {
                                    val prev = collected.removeAt(collected.lastIndex)
                                    collected.add(prev.first to "sub")
                                }
                            }
                            lower.contains("dub") || lower.contains("synchro") -> {
                                if (pendingLangs.isNotEmpty()) {
                                    flushPendingAs("dub")
                                } else if (collected.isNotEmpty() && collected.last().second.isEmpty()) {
                                    val prev = collected.removeAt(collected.lastIndex)
                                    collected.add(prev.first to "dub")
                                }
                            }
                            lower.contains("orig") || lower == "raw" -> {
                                if (pendingLangs.isNotEmpty()) {
                                    flushPendingAs("orig")
                                } else if (collected.isNotEmpty() && collected.last().second.isEmpty()) {
                                    val prev = collected.removeAt(collected.lastIndex)
                                    collected.add(prev.first to "orig")
                                } else {
                                    collected.add(listOf("ja") to "orig")
                                }
                            }
                            else -> {
                                val lang = detectLangToken(lower)
                                val mode = detectModeToken(lower)
                                if (lang.isNotEmpty()) {
                                    if (mode.isNotEmpty()) {
                                        collected.add(listOf(lang) to mode)
                                    } else {
                                        pendingLangs.add(lang)
                                    }
                                }
                            }
                        }
                    }
                }
                is Element -> {
                    val leafBadge = extractDirectBadge(node, animeCatalog)
                    if (leafBadge != null) {
                        val (langs, mode) = leafBadge
                        if (mode.isNotEmpty()) {
                            val combined = if (pendingLangs.isNotEmpty()) {
                                (pendingLangs + langs).distinct().also { pendingLangs.clear() }
                            } else {
                                langs
                            }
                            collected.add(combined to mode)
                        } else if (langs.isNotEmpty()) {
                            // If a flag-only icon appears right after another flag without text, keep accumulating
                            // (e.g. Japanese + German flags before "Sub"), unless same language repeats.
                            if (pendingLangs.isNotEmpty() && pendingLangs.last() == langs.first()) {
                                flushPendingAs("")
                            }
                            pendingLangs.addAll(langs)
                        }
                        return
                    }
                    for (child in node.childNodes()) {
                        visit(child)
                    }
                }
            }
        }

        for (child in cell.childNodes()) {
            visit(child)
        }
        if (pendingLangs.isNotEmpty()) {
            if (pendingLangs.size > 1 && pendingLangs.none { it == "ja" }) {
                for (lang in pendingLangs) {
                    collected.add(listOf(lang) to "")
                }
                pendingLangs.clear()
            } else {
                flushPendingAs("")
            }
        }

        val formatted = collected.mapNotNull { (langs, mode) ->
            formatCollectedLanguage(langs, mode, animeCatalog)
        }.distinct()

        if (formatted.isNotEmpty()) {
            return formatted.joinToString(" · ")
        }

        // Fallback if row uses class flags outside .episode-language-cell
        val fallback = ArrayList<String>()
        if (row.select(".svg-flag-german,[class*=flag-de],[class*=flag-ger]").isNotEmpty()) {
            fallback.add("🇩🇪 Dub")
        }
        if (row.select(".svg-flag-english,[class*=flag-en],[class*=flag-gb],[class*=flag-us]").isNotEmpty()) {
            fallback.add("🇬🇧 Dub")
        }
        if (row.select(".svg-flag-japanese,[class*=flag-ja],[class*=flag-jp]").isNotEmpty()) {
            fallback.add("🇯🇵 Original")
        }
        return fallback.joinToString(" · ")
    }

    private fun extractDirectBadge(element: Element, animeCatalog: Boolean): Pair<List<String>, String>? {
        // Only treat element as an atomic badge if it doesn't wrap multiple distinct child badge groups
        val subFlagElements = element.select("svg,img,i,[class*=flag],[title],[aria-label],[data-lang-key],[data-language-label]")
            .filter { it !== element }
        val distinctFlagElements = subFlagElements.filter { el ->
            val attrs = elementAttrBlob(el)
            detectLangTokens(attrs).isNotEmpty() || el.hasAttr("data-lang-key")
        }
        if (distinctFlagElements.size > 2) return null
        if (element.childrenSize() > 1 && element.selectFirst("span,a,div,li")?.childrenSize() ?: 0 > 0) {
            return null
        }

        val selfBlob = elementAttrBlob(element)
        val nestedBlob = distinctFlagElements.joinToString(" ") { elementAttrBlob(it) }
        val textBlob = element.text().trim()
        val combinedMeta = "$selfBlob $nestedBlob"
        val langs = detectLangTokens("$combinedMeta $textBlob").toMutableList()

        if (langs.isEmpty()) {
            val langKey = element.attr("data-lang-key").ifBlank {
                distinctFlagElements.firstNotNullOfOrNull { it.attr("data-lang-key").takeIf(String::isNotBlank) }.orEmpty()
            }
            when (langKey) {
                "1" -> return listOf("de") to "dub"
                "2" -> return if (animeCatalog) listOf("ja", "en") to "sub" else listOf("en") to "dub"
                "3" -> return (if (animeCatalog) listOf("ja", "de") else listOf("de")) to "sub"
            }
            return null
        }

        val mode = detectModeToken("$textBlob $combinedMeta")
        // If element contains child text nodes plus flag children and no explicit mode yet,
        // wait only if element is itself a bare icon (<svg>/<img>/<i>).
        if (mode.isEmpty() && distinctFlagElements.size <= 1 && element.tagName() !in setOf("svg", "img", "i", "use")) {
            return langs to ""
        }
        return langs to mode
    }

    private fun elementAttrBlob(element: Element): String {
        val parts = ArrayList<String>(9)
        parts.add(element.className())
        parts.add(element.attr("title"))
        parts.add(element.attr("aria-label"))
        parts.add(element.attr("data-language-label"))
        parts.add(element.attr("data-language"))
        parts.add(element.attr("data-lang"))
        parts.add(element.attr("data-original-title"))
        parts.add(element.attr("alt"))
        parts.add(element.attr("src"))
        parts.add(element.attr("href"))
        parts.add(element.attr("xlink:href"))
        return parts.filter { it.isNotBlank() }.joinToString(" ")
    }

    private fun detectLangTokens(blob: String): List<String> {
        val lower = blob.lowercase(Locale.ROOT)
        val result = ArrayList<String>()
        fun add(code: String) {
            if (code !in result) result.add(code)
        }
        if (Regex("(?:japanese|japanisch|\\bjap\\b|\\bjpn\\b|flag-ja|flag-jp|/jp\\b|/ja\\b|ja\\+)").containsMatchIn(lower)) {
            add("ja")
        }
        if (Regex("(?:german|deutsch|\\bgerdub\\b|\\bgersub\\b|\\bger\\b|flag-de|flag-ger|/de\\b|\\+de\\b|de-dub|de-sub)").containsMatchIn(lower)) {
            add("de")
        }
        if (Regex("(?:english|englisch|\\bengdub\\b|\\bengsub\\b|\\beng\\b|flag-en|flag-gb|flag-us|/en\\b|\\+en\\b|en-dub|en-sub)").containsMatchIn(lower)) {
            add("en")
        }
        if (Regex("(?:french|franz|flag-fr|\\bfrdub\\b|\\bfrsub\\b)").containsMatchIn(lower)) add("fr")
        if (Regex("(?:spanish|spanisch|flag-es|\\besdub\\b|\\bessub\\b)").containsMatchIn(lower)) add("es")
        if (Regex("(?:italian|italien|flag-it|\\bitdub\\b|\\bitsub\\b)").containsMatchIn(lower)) add("it")
        if (Regex("(?:korean|flag-kr|flag-ko|\\bkordub\\b|\\bkorsub\\b)").containsMatchIn(lower)) add("ko")
        if (Regex("(?:chinese|mandarin|flag-cn|flag-zh)").containsMatchIn(lower)) add("zh")
        if (Regex("(?:russian|russisch|flag-ru)").containsMatchIn(lower)) add("ru")
        if (Regex("(?:portugu|flag-pt)").containsMatchIn(lower)) add("pt")
        if (Regex("(?:turkish|türk|flag-tr)").containsMatchIn(lower)) add("tr")
        if (Regex("(?:polish|poln|flag-pl)").containsMatchIn(lower)) add("pl")
        if (Regex("(?:dutch|nieder|flag-nl)").containsMatchIn(lower)) add("nl")
        return result
    }

    private fun detectLangToken(token: String): String =
        detectLangTokens(token).firstOrNull().orEmpty()

    private fun detectModeToken(blob: String): String {
        val lower = blob.lowercase(Locale.ROOT)
        return when {
            lower.contains("sub") || lower.contains("untertitel") || Regex("\\bomu\\b").containsMatchIn(lower) -> "sub"
            lower.contains("orig") || Regex("\\braw\\b").containsMatchIn(lower) -> "orig"
            lower.contains("dub") || lower.contains("synchro") -> "dub"
            else -> ""
        }
    }

    private fun formatCollectedLanguage(langs: List<String>, mode: String, animeCatalog: Boolean): String? {
        if (langs.isEmpty()) return null
        val normalized = langs.distinct()
        val effectiveMode = when {
            mode.isNotEmpty() -> mode
            normalized == listOf("ja") -> "orig"
            else -> "dub"
        }
        return when (effectiveMode) {
            "orig" -> "${flagFor("ja")} Original".trim()
            "sub" -> {
                val primary = normalized.firstOrNull { it != "ja" } ?: normalized.first()
                val flag = flagFor(primary)
                if (flag.isNotEmpty()) "$flag Sub" else "Sub"
            }
            else -> {
                if (normalized == listOf("ja")) {
                    "${flagFor("ja")} Original".trim()
                } else {
                    val primary = normalized.firstOrNull { it != "ja" } ?: normalized.first()
                    val flag = flagFor(primary)
                    if (flag.isNotEmpty()) "$flag Dub" else "Dub"
                }
            }
        }
    }

    private fun flagFor(code: String): String = when (code) {
        "de" -> "🇩🇪"
        "en" -> "🇬🇧"
        "ja" -> "🇯🇵"
        "fr" -> "🇫🇷"
        "es" -> "🇪🇸"
        "it" -> "🇮🇹"
        "ko" -> "🇰🇷"
        "zh" -> "🇨🇳"
        "ru" -> "🇷🇺"
        "pt" -> "🇵🇹"
        "tr" -> "🇹🇷"
        "pl" -> "🇵🇱"
        "nl" -> "🇳🇱"
        else -> ""
    }
}
