package app.cinekano.core

import java.io.IOException
import java.net.CookieManager
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/** Small bounded HTTPS transport. Redirects are handled explicitly by the caller. */
open class HttpTransport {
    data class Response(
        val url: String,
        val status: Int,
        val type: String,
        val body: String,
        val location: String?,
        val retryAfter: String? = null,
    )

    open fun send(
        url: String,
        method: String,
        body: String?,
        headers: Map<String, String>,
        jar: CookieManager?
    ): Response {
        val uri = https(url)
        for (address in InetAddress.getAllByName(uri.host)) {
            if (
                address.isAnyLocalAddress ||
                address.isLoopbackAddress ||
                address.isLinkLocalAddress ||
                address.isSiteLocalAddress ||
                address.isMulticastAddress
            ) {
                throw IOException("Lokales Weiterleitungsziel abgelehnt.")
            }
        }
        val connection = uri.toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.instanceFollowRedirects = false
        connection.requestMethod = method
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty(
            "Accept",
            "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8"
        )
        for ((key, value) in headers) {
            if (!value.contains('\r') && !value.contains('\n')) {
                connection.setRequestProperty(key, value)
            }
        }
        if (jar != null) {
            synchronized(jar) {
                for ((key, values) in jar.get(uri, emptyMap())) {
                    connection.setRequestProperty(key, values.joinToString("; "))
                }
            }
        }
        return try {
            if (body != null) {
                connection.doOutput = true
                val bytes = body.toByteArray(StandardCharsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                try {
                    connection.outputStream.use { it.write(bytes) }
                } finally {
                    bytes.fill(0)
                }
            }
            val status = connection.responseCode
            if (jar != null) {
                synchronized(jar) {
                    jar.put(uri, connection.headerFields)
                }
            }
            val rawType = connection.contentType ?: ""
            val lowerType = rawType.lowercase(Locale.ROOT)
            if (
                status < 300 &&
                (lowerType.startsWith("video/") ||
                    lowerType.contains("mpegurl") ||
                    lowerType.contains("dash+xml"))
            ) {
                return Response(url, status, lowerType, "", null)
            }
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val content = if (stream != null) {
                stream.use { String(SiteClient.readLimited(it, 4 * 1024 * 1024), StandardCharsets.UTF_8) }
            } else {
                ""
            }
            Response(url, status, rawType, content, connection.getHeaderField("Location"), connection.getHeaderField("Retry-After"))
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun encodeQuery(value: String): String =
            URLEncoder.encode(value, StandardCharsets.UTF_8.name())

        @Throws(IOException::class)
        fun https(value: String): URI {
            return try {
                val uri = URI.create(value)
                val host = uri.host
                if (
                    !"https".equals(uri.scheme, ignoreCase = true) ||
                    host == null ||
                    uri.rawUserInfo != null ||
                    (uri.port != -1 && uri.port != 443) ||
                    host.equals("localhost", ignoreCase = true) ||
                    host.endsWith(".local", ignoreCase = true)
                ) {
                    throw IllegalArgumentException()
                }
                uri
            } catch (_: IllegalArgumentException) {
                throw IOException("Unsichere Zieladresse abgelehnt.")
            }
        }
    }
}
