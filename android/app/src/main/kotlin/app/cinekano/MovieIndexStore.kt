package app.cinekano

import android.content.Context
import android.util.AtomicFile
import app.cinekano.core.Models.Anime
import app.cinekano.core.SiteClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/** Public metadata only; explicit JSON field names remain stable after release optimization. */
internal class MovieIndexStore(context: Context, genre: String) {
    private val file = AtomicFile(
        File(
            File(context.filesDir, "public_catalogues").apply { mkdirs() },
            MessageDigest.getInstance("SHA-256")
                .digest(genre.toByteArray())
                .joinToString("") { "%02x".format(it) } + ".json",
        )
    )

    fun read(): Pair<List<Anime>, Boolean>? = try {
        val snapshot = file.openRead().use {
            JSONObject(String(SiteClient.readLimited(it, 10 * 1024 * 1024), Charsets.UTF_8))
        }
        val array = snapshot.getJSONArray("items")
        require(array.length() <= 30000)
        val items = (0 until array.length()).map { index ->
            val a = array.getJSONObject(index)
            Anime(
                a.getString("url"),
                a.getString("title"),
                a.optString("poster"),
                a.optString("backdrop"),
                a.optString("description"),
                a.optString("label"),
                a.optString("aliases"),
                0,
                a.optString("portrait"),
            )
        }
        items to (System.currentTimeMillis() - snapshot.getLong("savedAt") in 0..21600000)
    } catch (_: Exception) {
        null
    }

    fun write(items: List<Anime>) {
        if (items.size > 30000) return
        val array = JSONArray()
        for (a in items) {
            array.put(
                JSONObject()
                    .put("url", a.url)
                    .put("title", a.title)
                    .put("poster", a.poster)
                    .put("backdrop", a.backdrop)
                    .put("description", a.description)
                    .put("label", a.label)
                    .put("aliases", a.aliases)
                    .put("portrait", a.portraitBackdrop)
            )
        }
        val data = JSONObject()
            .put("savedAt", System.currentTimeMillis())
            .put("items", array)
            .toString()
            .toByteArray(Charsets.UTF_8)
        if (data.size > 10 * 1024 * 1024) return
        var output: FileOutputStream? = null
        try {
            output = file.startWrite()
            output.write(data)
            file.finishWrite(output)
        } catch (_: Exception) {
            output?.let { file.failWrite(it) }
        }
    }
}
