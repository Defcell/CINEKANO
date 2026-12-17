package app.cinekano

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

/** Portable design only: no account, cookies, passwords, watch history or executable code. */
internal class DesignProject(val data: JSONObject) {

    fun save(c: Context) {
        c.getSharedPreferences("design_project", 0).edit().putString("json", data.toString()).apply()
    }

    fun export(): String = try {
        data.toString(2)
    } catch (_: JSONException) {
        data.toString()
    }

    fun profile(name: String): JSONObject? = data.optJSONObject("profiles")?.optJSONObject(name)

    fun pages(): JSONArray? = data.optJSONArray("pages")

    fun page(id: String): JSONObject? {
        val all = pages() ?: return null
        for (i in 0 until all.length()) {
            val candidate = all.optJSONObject(i)
            if (candidate?.optString("id") == id) return candidate
        }
        return null
    }

    @Throws(JSONException::class)
    fun addPage(title: String): JSONObject {
        val allPages = pages() ?: throw JSONException("Seiten fehlen")
        if (allPages.length() >= 40) throw JSONException("Maximal 40 Seiten")
        val page = JSONObject()
            .put("id", "page_" + UUID.randomUUID().toString().substring(0, 8))
            .put("title", title)
            .put("blocks", JSONArray())
        allPages.put(page)
        return page
    }

    @Throws(JSONException::class)
    fun addBlock(pageId: String, type: String, text: String, target: String): JSONObject {
        val blocks = page(pageId)?.getJSONArray("blocks") ?: throw JSONException("Seite fehlt")
        if (blocks.length() >= 80) throw JSONException("Maximal 80 Elemente")
        val block = JSONObject()
            .put("id", UUID.randomUUID().toString())
            .put("type", type)
            .put("text", text)
            .put("target", target)
            .put("size", if (type == "heading") 26 else 15)
            .put("height", if (type == "spacer") 24 else 52)
        blocks.put(block)
        return block
    }

    @Throws(JSONException::class)
    fun moveBlock(pageId: String, index: Int, delta: Int) {
        val blocks = page(pageId)?.getJSONArray("blocks") ?: return
        val to = index + delta
        if (to < 0 || to >= blocks.length()) return
        val a = blocks.get(index)
        val b = blocks.get(to)
        blocks.put(index, b)
        blocks.put(to, a)
    }

    @Throws(JSONException::class)
    fun removePage(id: String) {
        if (id in listOf("anime", "movies", "series", "settings")) {
            throw JSONException("Standardseiten bleiben erhalten")
        }
        val allPages = pages() ?: return
        for (i in 0 until allPages.length()) {
            if (allPages.getJSONObject(i).getString("id") == id) {
                allPages.remove(i)
                break
            }
        }
        for (i in 0 until allPages.length()) {
            val blocks = allPages.getJSONObject(i).getJSONArray("blocks")
            for (j in 0 until blocks.length()) {
                if (blocks.getJSONObject(j).optString("target") == id) {
                    blocks.getJSONObject(j).put("target", "anime")
                }
            }
        }
    }

    companion object {
        const val SCHEMA = "cinekano-design"

        fun defaults(): DesignProject {
            return try {
                val root = JSONObject()
                    .put("format", SCHEMA)
                    .put("schema", 1)
                    .put("name", "Mein cinekano Design")
                val profiles = JSONObject()
                for (profile in listOf("phone", "tv")) {
                    profiles.put(
                        profile,
                        JSONObject()
                            .put(
                                "colors",
                                JSONObject()
                                    .put("background", "#000000")
                                    .put("panel", "#141414")
                                    .put("primary", "#FB7185")
                                    .put("secondary", "#831843")
                                    .put("text", "#F5F5F7")
                                    .put("muted", "#AAAAB0")
                            )
                            .put(
                                "metrics",
                                JSONObject()
                                    .put("fontScale", 1)
                                    .put("cornerScale", 1)
                                    .put("margin", if (profile == "tv") 32 else 20)
                                    .put("heroHeight", if (profile == "tv") 360 else 540)
                                    .put("columns", 3)
                                    .put("navHeight", 72)
                            )
                            .put("elements", JSONObject())
                    )
                }
                root.put("profiles", profiles)
                val pages = JSONArray()
                for ((id, title) in listOf(
                    "anime" to "Anime",
                    "movies" to "Filme",
                    "series" to "Serien",
                    "settings" to "Einstellungen",
                )) {
                    pages.put(JSONObject().put("id", id).put("title", title).put("blocks", JSONArray()))
                }
                root.put("pages", pages)
                DesignProject(root)
            } catch (impossible: JSONException) {
                throw IllegalStateException(impossible)
            }
        }

        fun load(c: Context): DesignProject {
            return try {
                parse(c.getSharedPreferences("design_project", 0).getString("json", ""))
            } catch (_: Exception) {
                defaults()
            }
        }

        @Throws(JSONException::class)
        fun parse(text: String?): DesignProject {
            if (text == null || text.length > 256000) throw JSONException("Datei zu groß")
            val root = JSONObject(text)
            if (SCHEMA != root.optString("format") || root.optInt("schema") != 1) {
                throw JSONException("Kein cinekano Design")
            }
            val pages = root.getJSONArray("pages")
            if (pages.length() > 40) throw JSONException("Maximal 40 Seiten")
            val ids = HashSet<String>()
            var nodes = 0
            val validBlockTypes = setOf("heading", "text", "button", "spacer")
            val idPattern = Regex("[A-Za-z0-9_-]{1,60}")
            for (i in 0 until pages.length()) {
                val page = pages.getJSONObject(i)
                val id = page.getString("id")
                if (!idPattern.matches(id) || !ids.add(id) || page.optString("title").length > 100) {
                    throw JSONException("Ungültige Seite")
                }
                val blocks = page.getJSONArray("blocks")
                if (blocks.length() > 80) throw JSONException("Maximal 80 Elemente je Seite")
                for (j in 0 until blocks.length()) {
                    val block = blocks.getJSONObject(j)
                    if (block.optString("type") !in validBlockTypes || block.optString("text").length > 3000) {
                        throw JSONException("Ungültiges Element")
                    }
                    nodes++
                }
            }
            if (nodes > 400 || !ids.containsAll(listOf("anime", "movies", "series", "settings"))) {
                throw JSONException("Ungültige Seitenstruktur")
            }
            val colorPattern = Regex("#[A-Fa-f0-9]{6}")
            val profiles = root.getJSONObject("profiles")
            for (name in listOf("phone", "tv")) {
                val profile = profiles.getJSONObject(name)
                val colors = profile.getJSONObject("colors")
                val metrics = profile.getJSONObject("metrics")
                val elements = profile.getJSONObject("elements")
                for (key in listOf("background", "panel", "primary", "secondary", "text", "muted")) {
                    if (!colorPattern.matches(colors.getString(key))) {
                        throw JSONException("Ungültige Farbe")
                    }
                }
                if (elements.length() > 200) throw JSONException("Zu viele Anpassungen")
                val keys = metrics.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val n = metrics.getDouble(key)
                    if (!n.isFinite() || abs(n) > 2000) throw JSONException("Ungültiger Wert")
                }
            }
            val specialTargets = setOf("search", "library", "notifications")
            for (i in 0 until pages.length()) {
                val blocks = pages.getJSONObject(i).getJSONArray("blocks")
                for (j in 0 until blocks.length()) {
                    val block = blocks.getJSONObject(j)
                    val target = block.optString("target", "anime")
                    if (block.optString("type") == "button" && target !in ids && target !in specialTargets) {
                        throw JSONException("Button-Ziel fehlt")
                    }
                }
            }
            return DesignProject(root)
        }
    }
}
