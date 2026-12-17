package app.cinekano.core

import java.net.URI
import java.util.Locale

data class CatalogConfig(
    val id: String,
    val origin: String,
    val hosts: Set<String>
) {
    private val normalizedHosts: Set<String> = hosts.toSet()

    fun url(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return try {
            val resolved = HttpTransport.https(URI.create(origin).resolve(value).toString())
            val host = resolved.host.lowercase(Locale.ROOT)
            if (id == "series" && host == "s.to") {
                val query = if (resolved.rawQuery == null) "" else "?${resolved.rawQuery}"
                URI.create(origin).resolve("${resolved.rawPath}$query").toString()
            } else if (host in normalizedHosts) {
                resolved.toString()
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }
}
