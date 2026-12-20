package app.cinekano

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.CatalogSource
import app.cinekano.core.ContentIds
import app.cinekano.core.DirectMetadataClient
import app.cinekano.core.HttpTransport
import app.cinekano.core.Models.Anime
import app.cinekano.core.SiteClient
import app.cinekano.core.SiteParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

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
                val compatible =
                    if (raw.startsWith("${SiteParser.BASE}/media/")) SiteParser.compatibleArtworkUrl(raw)
                    else raw
                val preferred =
                    if (compatible.startsWith("https://image.tmdb.org/t/p/")) {
                        compatible.replace(
                            Regex("/t/p/(?:w[0-9]+|original)/"),
                            when {
                                size >= 1000 -> "/t/p/original/"
                                else -> "/t/p/w780/"
                            },
                        )
                    } else {
                        compatible
                    }
                val uri =
                    try {
                        HttpTransport.https(preferred)
                    } catch (_: Exception) {
                        return@withContext null
                    }
                val url = uri.toString()
                val local =
                    try {
                        InetAddress.getAllByName(uri.host).any {
                            it.isAnyLocalAddress ||
                                it.isLoopbackAddress ||
                                it.isLinkLocalAddress ||
                                it.isSiteLocalAddress ||
                                it.isMulticastAddress
                        }
                    } catch (_: IOException) {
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
                    connection.setRequestProperty("User-Agent", "cinekano/${BuildConfig.VERSION_NAME} Android")
                    if (connection.responseCode != 200) return@withContext null
                    val bytes = connection.inputStream.use {
                        SiteClient.readLimited(it, if (size >= 1000) 16 * 1024 * 1024 else 6 * 1024 * 1024)
                    }
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    if (options.outWidth <= 0 || options.outHeight <= 0) return@withContext null
                    options.inSampleSize = 1
                    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > size * 2) {
                        options.inSampleSize *= 2
                    }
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
    context: Context,
    url: String,
    anime: Anime?,
    source: CatalogSource?,
    site: SiteClient?,
): String {
    return if (url.isNotBlank()) {
        url
    } else if (anime != null && (source != null || site != null)) {
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("public_covers", 0)
            val key = ContentIds.seriesKey(anime.url)
            if (key.isBlank()) return@withContext ""
            val lock = PhoneArtwork.metadataLocks.computeIfAbsent(key) { Mutex() }
            lock.withLock {
                prefs.getString(key, "").orEmpty().ifBlank {
                    PhoneArtwork.covers.withPermit {
                        try {
                            val cover =
                                if (source != null && source.id() != "anime") {
                                    source.detail(anime.url).anime.poster
                                } else {
                                    site?.cover(anime).orEmpty()
                                }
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
    } else {
        ""
    }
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
    media: String = source?.id().orEmpty(),
    en: Boolean = false,
    anchor: CoverAnchor? = null,
    placeholder: Bitmap? = null,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, url, fallbackUrl, anime?.url, size, media, en) {
        val candidates = linkedSetOf<String>()
        if (url.isNotBlank()) candidates.add(url)
        if (fallbackUrl.isNotBlank()) candidates.add(fallbackUrl)

        var loaded = candidates.firstNotNullOfOrNull { PhoneArtwork.load(it, size) }
        // Keep a small catalogue poster visible until a sharper version is ready.
        if (loaded != null && size < 1000 && loaded.width < size &&
            fallbackUrl != url && fallbackUrl.startsWith("https://image.tmdb.org/t/p/")
        ) {
            val preview = loaded
            value = preview
            PhoneArtwork.load(fallbackUrl, size)?.let { poster ->
                if (poster.width > preview.width && poster.height > preview.height) loaded = poster
            }
        }

        if (loaded == null && anime != null && media.isNotBlank() && PhoneMetadata.enabled) {
            val meta = PhoneMetadata.load(
                anime = anime,
                media = media,
                en = en,
                mode = if (size >= 1000) DirectMetadataClient.Mode.HERO else DirectMetadataClient.Mode.CARD,
            )
            if (meta != null) {
                val metaUrls = if (size >= 1000) {
                    listOf(meta.backdrop, meta.poster)
                } else {
                    listOf(meta.poster, meta.backdrop)
                }
                loaded = metaUrls
                    .filter { it.isNotBlank() && it !in candidates }
                    .distinct()
                    .firstNotNullOfOrNull { PhoneArtwork.load(it, size) }
            }
        }

        if (loaded == null) {
            val resolved = resolveCover(context, url, anime, source, site)
            val rest = sequenceOf(resolved, anime?.poster.orEmpty(), anime?.backdrop.orEmpty())
                .filter { it.isNotBlank() && it !in candidates }
                .distinct()
            loaded = rest.firstNotNullOfOrNull { PhoneArtwork.load(it, size) }

            if (loaded == null && resolved.isNotBlank() && anime != null && site != null && media == "anime") {
                val detailCover = runCatching {
                    withContext(Dispatchers.IO) { site.detail(anime.url).anime.poster }
                }.getOrElse { if (it is CancellationException) throw it else "" }
                if (detailCover.isNotBlank() && detailCover != resolved) {
                    loaded = PhoneArtwork.load(detailCover, size)
                }
            }
        }

        value = loaded
    }
    val image = bitmap ?: placeholder
    val frame = if (anchor == null) modifier else {
        androidx.compose.runtime.SideEffect { anchor.bitmap = image }
        modifier.coverSource(anchor)
    }
    if (image != null) {
        Image(image.asImageBitmap(), description, frame, contentScale = contentScale, filterQuality = FilterQuality.Medium)
    } else {
        Box(frame.background(Panel))
    }
}

@Composable
internal fun Glyph(name: String, tint: Color, description: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap = remember(name, tint) {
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
    val tv = tvUi
    // Tie the bitmap to its URL so a previous title cannot leave its logo behind.
    val image = key(logo) {
        val bitmap by produceState<Bitmap?>(null) {
            if (logo.isNotBlank()) value = PhoneArtwork.load(logo, 700)
        }
        bitmap
    }
    if (image != null) {
        Image(
            image.asImageBitmap(),
            title,
            Modifier.fillMaxWidth(if (tv) 0.9f else 0.82f).height(if (tv) 88.dp else 96.dp),
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium,
            alignment = if (tv) Alignment.CenterStart else Alignment.Center,
        )
    } else {
        Text(
            title,
            fontSize = if (tv) 34.sp else 32.sp,
            fontWeight = FontWeight.Bold,
            textAlign = if (tv) TextAlign.Start else TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
