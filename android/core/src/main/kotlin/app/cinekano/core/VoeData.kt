package app.cinekano.core

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import org.jsoup.Jsoup
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Base64

/** Reads known public player data formats; never evaluates JavaScript. */
object VoeData {
    private val directRegex = Regex("[\"']hls[\"']\\s*:\\s*[\"']([^\"']+)[\"']")
    private val oldVarRegex = Regex("var\\s+a168c\\s*=\\s*['\"]([^'\"]+)['\"]")
    private val junkTokens = listOf("@$", "^^", "~@", "%?", "*~", "!!", "#&")

    fun source(html: String): String? {
        for (block in Jsoup.parse(html).select("script[type=application/json]")) {
            try {
                val json = JsonParser.parseString(block.data())
                val items = ArrayList<JsonElement>()
                if (json.isJsonArray) json.asJsonArray.forEach { items.add(it) } else items.add(json)
                for (item in items) {
                    if (item.isJsonPrimitive && item.asJsonPrimitive.isString) {
                        val decoded = decode(item.asString)
                        if (decoded != null) return decoded
                    }
                }
            } catch (_: RuntimeException) {
                // Another JSON block is not necessarily player data.
            }
        }
        val old = oldVarRegex.find(html)
        if (old != null) {
            val decoded = decode(old.groupValues[1])
            if (decoded != null) return decoded
        }
        val plain = directRegex.find(html)
        return plain?.let { https(it.groupValues[1]) }
    }

    fun decode(value: String?): String? {
        if (value == null || value.length > 2 * 1024 * 1024) return null
        return try {
            val rot = buildString(value.length) {
                for (c in value) {
                    append(
                        when (c) {
                            in 'a'..'z' -> ('a'.code + (c - 'a' + 13) % 26).toChar()
                            in 'A'..'Z' -> ('A'.code + (c - 'A' + 13) % 26).toChar()
                            else -> c
                        }
                    )
                }
            }
            var cleaned = rot
            for (junk in junkTokens) cleaned = cleaned.replace(junk, "_")
            val first = String(
                Base64.getDecoder().decode(cleaned.replace("_", "")),
                StandardCharsets.UTF_8
            )
            val shifted = buildString(first.length) {
                for (c in first) append((c.code - 3).toChar())
            }
            val data = String(
                Base64.getDecoder().decode(shifted.reversed()),
                StandardCharsets.UTF_8
            )
            val obj = JsonParser.parseString(data).asJsonObject
            val src = obj.get("source")
            if (src != null && src.isJsonPrimitive) https(src.asString) else null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun https(url: String): String? =
        try {
            HttpTransport.https(url).toString()
        } catch (_: IOException) {
            null
        }
}
