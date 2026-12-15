package de.defcell.cinekano

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.defcell.cinekano.core.CatalogSource
import de.defcell.cinekano.core.ContentIds
import de.defcell.cinekano.core.HttpTransport
import de.defcell.cinekano.core.Models.Anime
import de.defcell.cinekano.core.SiteClient
import de.defcell.cinekano.core.SiteParser
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** Bounded asynchronous artwork with shared cache and cancellation, no browser. */
internal object PhoneArtwork {
    private val cache =
        object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: String, image: Bitmap) = image.allocationByteCount
        }
    private val transfers = Semaphore(3)
    val metadataLocks = ConcurrentHashMap<String, Mutex>()
    val covers = Semaphore(3)

    suspend fun load(raw: String, size: Int): Bitmap? =
        transfers.withPermit {
            withContext(Dispatchers.IO) {
                val compatible = if (raw.startsWith(SiteParser.BASE + "/media/"))
                    SiteParser.compatibleArtworkUrl(raw) else raw
                val preferred = if (compatible.startsWith("https://image.tmdb.org/t/p/"))
                    compatible.replace(Regex("/t/p/(?:w[0-9]+|original)/"), if (size >= 1000) "/t/p/original/" else "/t/p/w780/")
                else compatible
                val uri =
                    try {
                        HttpTransport.https(preferred)
                    } catch (_: Exception) {
                        return@withContext null
                    }
                val url = uri.toString()
                val local =
                    try {
                        java.net.InetAddress.getAllByName(uri.host).any {
                            it.isAnyLocalAddress ||
                                it.isLoopbackAddress ||
                                it.isLinkLocalAddress ||
                                it.isSiteLocalAddress ||
                                it.isMulticastAddress
                        }
                    } catch (_: java.io.IOException) {
                        return@withContext null
                    }
                if (local) return@withContext null
                val key = "$url#$size"
                cache.get(key)?.let {
                    return@withContext it
                }
                var connection: HttpURLConnection? = null
                try {
                    connection = URL(url).openConnection() as HttpURLConnection
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 12000
                    connection.readTimeout = 15000
                    connection.setRequestProperty(
                        "User-Agent",
                        "cinekano/${BuildConfig.VERSION_NAME} Android",
                    )
                    if (connection.responseCode != 200) return@withContext null
                    val bytes =
                        connection.inputStream.use { SiteClient.readLimited(it, if (size >= 1000) 16 * 1024 * 1024 else 6 * 1024 * 1024) }
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    if (options.outWidth <= 0 || options.outHeight <= 0) return@withContext null
                    options.inSampleSize = 1
                    while (
                        maxOf(options.outWidth, options.outHeight) / options.inSampleSize > size * 2
                    ) options.inSampleSize *= 2
                    options.inJustDecodeBounds = false
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.also {
                        cache.put(key, it)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                } finally {
                    connection?.disconnect()
                }
            }
        }
}

private suspend fun resolveCover(
    context: android.content.Context,
    url: String,
    anime: Anime?,
    source: CatalogSource?,
    site: SiteClient?,
): String {
    val actual =
        if (url.isNotBlank()) url
        else if (anime != null && (source != null || site != null))
            withContext(Dispatchers.IO) {
                val prefs = context.getSharedPreferences("public_covers", 0)
                val key = ContentIds.seriesKey(anime.url())
                if (key.isBlank()) return@withContext ""
                val lock = PhoneArtwork.metadataLocks.computeIfAbsent(key) { Mutex() }
                lock.withLock {
                    prefs.getString(key, "")!!.ifBlank {
                        PhoneArtwork.covers.withPermit {
                            try {
                                val cover =
                                    if (source != null && source.id() != "anime")
                                        source.detail(anime.url()).anime().poster()
                                    else site?.cover(anime).orEmpty()
                                if (cover.isNotBlank()) prefs.edit().putString(key, cover).apply()
                                cover
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                ""
                            }
                        }
                    }
                }
            }
        else ""
    return actual
}

@Composable
internal fun Artwork(
    url: String,
    description: String?,
    modifier: Modifier = Modifier,
    size: Int = 480,
    anime: Anime? = null,
    site: SiteClient? = null,
    source: CatalogSource? = null,
    fallbackUrl: String = "",
) {
    val context = LocalContext.current
    val bitmap by
        produceState<Bitmap?>(null, url, fallbackUrl, anime?.url(), size, source?.id()) {
            val actual = resolveCover(context, url, anime, source, site)
            value = sequenceOf(actual, fallbackUrl, anime?.poster().orEmpty(), anime?.backdrop().orEmpty())
                .filter { it.isNotBlank() }.distinct()
                .firstNotNullOfOrNull { PhoneArtwork.load(it, size) }
            if (value == null && actual.isNotBlank() && anime != null && site != null && source?.id() == "anime") {
                val detailCover = runCatching { withContext(Dispatchers.IO) { site.detail(anime.url()).anime().poster() } }
                    .getOrElse { if (it is CancellationException) throw it else "" }
                if (detailCover.isNotBlank() && detailCover != actual) value = PhoneArtwork.load(detailCover, size)
            }
        }
    val image = bitmap
    if (image != null)
        Image(image.asImageBitmap(), description, modifier, contentScale = ContentScale.Crop)
    else androidx.compose.foundation.layout.Box(modifier.background(Panel))
}

@Composable
internal fun Glyph(name: String, tint: Color, description: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap =
        remember(name, tint) {
            Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888).also { image ->
                val drawable = AppIcon(context, name, tint.toArgb())
                drawable.setBounds(0, 0, 72, 72)
                drawable.draw(Canvas(image))
            }
        }
    Image(bitmap.asImageBitmap(), description, modifier)
}

@Composable
internal fun HeroTitle(title: String, logo: String) {
    val bitmap by
        produceState<Bitmap?>(null, logo) {
            if (logo.isNotBlank()) value = PhoneArtwork.load(logo, 700)
        }
    val image = bitmap
    if (image != null)
        Image(
            image.asImageBitmap(),
            title,
            Modifier.fillMaxWidth(.82f).height(96.dp),
            contentScale = ContentScale.Fit,
            alignment = androidx.compose.ui.Alignment.Center,
        )
    else
        androidx.compose.material3.Text(
            title,
            fontSize = 32.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
}
