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
import java.io.File
import java.lang.ref.WeakReference
import java.security.MessageDigest
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** Bounded asynchronous artwork with shared cache and cancellation, no browser. */
internal object PhoneArtwork {
    private val budget = (Runtime.getRuntime().maxMemory() / 8).coerceIn(12L shl 20, 40L shl 20).toInt()
    private val cache = object : LruCache<String, Bitmap>(budget) {
        override fun sizeOf(key: String, image: Bitmap) = image.allocationByteCount
    }
    private val recentCards = LruCache<String, WeakReference<Bitmap>>(512)
    private val transfers = Semaphore(3)
    private val requestLocks = Array(48) { Mutex() }
    private val diskLock = Mutex()
    val metadataLocks = ConcurrentHashMap<String, Mutex>()
    val covers = Semaphore(3)

    private val tmdbSize = Regex("/t/p/(?:w[0-9]+|original)/")
    private val smallSeasonCover = Regex(
        """https://cdn[.]myanimelist[.]net/(?:r/[0-9]+x[0-9]+/)?(images/anime/[0-9]+/[0-9]+)[.](jpg|webp)(?:[?][^#]*)?""",
    )

    fun largeSeasonCover(url: String): String? = smallSeasonCover.matchEntire(url)?.let { image ->
        "https://cdn.myanimelist.net/${image.groupValues[1]}l.${image.groupValues[2]}"
    }

    private fun preferredUrl(raw: String, size: Int): String {
        val compatible = if (raw.startsWith("${SiteParser.BASE}/media/")) SiteParser.compatibleArtworkUrl(raw) else raw
        return if (compatible.startsWith("https://image.tmdb.org/t/p/")) {
            compatible.replace(tmdbSize, when {
                size >= 1000 -> "/t/p/original/"
                size <= 500 -> "/t/p/w500/"
                else -> "/t/p/w780/"
            })
        } else compatible
    }

    private fun cacheKey(raw: String, size: Int) = "${preferredUrl(raw, size)}#$size"

    fun cached(raw: String, size: Int): Bitmap? =
        if (raw.isBlank()) null else cache.get(cacheKey(raw, size))

    fun remembered(slot: String) = recentCards.get(slot)?.get()
    fun remember(slot: String, bitmap: Bitmap) { recentCards.put(slot, WeakReference(bitmap)) }

    suspend fun load(context: Context, raw: String, size: Int): Bitmap? {
        val url = preferredUrl(raw, size)
        val key = "$url#$size"
        cache.get(key)?.let { return it }
        return requestLocks[(key.hashCode() and Int.MAX_VALUE) % requestLocks.size].withLock {
            cache.get(key)?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "public_artwork_v1")
                val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") {
                    "%02x".format(it.toInt() and 0xff)
                }
                val file = File(dir, "$hash.png")
                val fromDisk = if (file.isFile && System.currentTimeMillis() - file.lastModified() in 0..86_400_000L) {
                    BitmapFactory.decodeFile(file.path)
                } else null
                if (fromDisk != null) {
                    cache.put(key, fromDisk)
                    return@withContext fromDisk
                }
                val image = transfers.withPermit { download(url, size) } ?: return@withContext null
                cache.put(key, image)
                diskLock.withLock {
                    try {
                        dir.mkdirs()
                        val temp = File.createTempFile("poster-", ".tmp", dir)
                        try {
                            temp.outputStream().use { out -> image.compress(Bitmap.CompressFormat.PNG, 100, out) }
                            temp.renameTo(file)
                        } finally {
                            if (temp.exists()) temp.delete()
                        }
                        val files = dir.listFiles()?.filter { it.extension == "png" }?.sortedBy { it.lastModified() }.orEmpty()
                        var bytes = files.sumOf { it.length() }
                        for (old in files) {
                            if (bytes <= 40L * 1024 * 1024) break
                            val length = old.length()
                            if (old.delete()) bytes -= length
                        }
                    } catch (_: IOException) {
                        // The memory cache still works when storage is unavailable.
                    }
                }
                image
            }
        }
    }

    private fun download(url: String, size: Int): Bitmap? {
        val uri = try { HttpTransport.https(url) } catch (_: Exception) { return null }
        val local = try {
            InetAddress.getAllByName(uri.host).any {
                it.isAnyLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress ||
                    it.isSiteLocalAddress || it.isMulticastAddress
            }
        } catch (_: IOException) { return null }
        if (local) return null
        var connection: HttpURLConnection? = null
        try {
            connection = URL(uri.toString()).openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.setRequestProperty("User-Agent", "cinekano/${BuildConfig.VERSION_NAME} Android")
            if (connection.responseCode != 200) return null
            val bytes = connection.inputStream.use {
                SiteClient.readLimited(it, if (size >= 1000) 16 * 1024 * 1024 else 6 * 1024 * 1024)
            }
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            if (options.outWidth <= 0 || options.outHeight <= 0) return null
            options.inSampleSize = 1
            while (maxOf(options.outWidth, options.outHeight) / (options.inSampleSize * 2) >= size) {
                options.inSampleSize *= 2
            }
            options.inJustDecodeBounds = false
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            val longest = maxOf(decoded.width, decoded.height)
            if (longest <= size) return decoded
            return Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * size.toDouble() / longest).toInt().coerceAtLeast(1),
                (decoded.height * size.toDouble() / longest).toInt().coerceAtLeast(1),
                true,
            ).also { if (it !== decoded) decoded.recycle() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        } finally {
            connection?.disconnect()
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
    val slot = "$media|${anime?.url.orEmpty()}|$url|$size|$en"
    val initial = PhoneArtwork.remembered(slot)
        ?: PhoneArtwork.cached(url, size)
        ?: PhoneArtwork.cached(fallbackUrl, size)
    val bitmap = key(slot) {
        val current by produceState(initial, fallbackUrl) {
        val candidates = linkedSetOf<String>()
        if (url.isNotBlank()) candidates.add(url)
        if (fallbackUrl.isNotBlank()) candidates.add(fallbackUrl)

        var loaded = candidates.firstNotNullOfOrNull { PhoneArtwork.load(context, it, size) }
        // Keep a small catalogue poster visible while requesting a sharper copy.
        val preview = loaded
        if (preview != null && maxOf(preview.width, preview.height) < size) {
            val larger = PhoneArtwork.largeSeasonCover(url)
                ?: PhoneArtwork.largeSeasonCover(fallbackUrl)
            val alternatives = listOfNotNull(larger, fallbackUrl.takeIf {
                it != url && it.startsWith("https://image.tmdb.org/t/p/")
            }).distinct()
            if (alternatives.isNotEmpty()) value = preview
            for (alternative in alternatives) {
                val poster = PhoneArtwork.load(context, alternative, size) ?: continue
                val best = loaded ?: preview
                if (poster.width >= best.width && poster.height >= best.height &&
                    (poster.width > best.width || poster.height > best.height)) loaded = poster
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
                    .firstNotNullOfOrNull { PhoneArtwork.load(context, it, size) }
            }
        }

        if (loaded == null) {
            val resolved = resolveCover(context, url, anime, source, site)
            val rest = sequenceOf(resolved, anime?.poster.orEmpty(), anime?.backdrop.orEmpty())
                .filter { it.isNotBlank() && it !in candidates }
                .distinct()
            loaded = rest.firstNotNullOfOrNull { PhoneArtwork.load(context, it, size) }

            if (loaded == null && resolved.isNotBlank() && anime != null && site != null && media == "anime") {
                val detailCover = runCatching {
                    withContext(Dispatchers.IO) { site.detail(anime.url).anime.poster }
                }.getOrElse { if (it is CancellationException) throw it else "" }
                if (detailCover.isNotBlank() && detailCover != resolved) {
                    loaded = PhoneArtwork.load(context, detailCover, size)
                }
            }
        }

            if (loaded != null) {
                PhoneArtwork.remember(slot, loaded)
                value = loaded
            }
        }
        current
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
    val context = LocalContext.current
    // Tie the bitmap to its URL so a previous title cannot leave its logo behind.
    val image = key(logo) {
        val bitmap by produceState(PhoneArtwork.cached(logo, 700)) {
            if (logo.isNotBlank()) value = PhoneArtwork.load(context, logo, 700)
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
