package app.cinekano

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.math.roundToInt

internal object PlaybackPreviewFrames {
    private val worker = Executors.newSingleThreadExecutor()
    private const val maximumFiles = 96

    private fun file(context: Context, scope: String, episode: String): File {
        val key = MessageDigest.getInstance("SHA-256")
            .digest("$scope\n$episode".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(context.cacheDir, "playback-previews/$key.jpg")
    }

    fun read(context: Context, scope: String, episode: String): Bitmap? =
        BitmapFactory.decodeFile(file(context, scope, episode).absolutePath)

    fun capture(context: Context, scope: String, episode: String, surface: View?) {
        if (scope.isBlank() || episode.isBlank() || surface == null ||
            surface.width < 2 || surface.height < 2 || !surface.isShown
        ) return
        val destination = file(context, scope, episode)
        val scale = minOf(1f, 360f / maxOf(surface.width, surface.height))
        val width = (surface.width * scale).roundToInt().coerceAtLeast(1)
        val height = (surface.height * scale).roundToInt().coerceAtLeast(1)
        when (surface) {
            is TextureView -> surface.getBitmap(width, height)?.let { cache(destination, it) }
            is SurfaceView -> {
                if (!surface.holder.surface.isValid) return
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                try {
                    PixelCopy.request(surface, bitmap, { result ->
                        if (result == PixelCopy.SUCCESS) cache(destination, bitmap)
                        else bitmap.recycle()
                    }, Handler(Looper.getMainLooper()))
                } catch (_: IllegalArgumentException) {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun cache(destination: File, bitmap: Bitmap) {
        worker.execute {
            try {
                val dir = destination.parentFile ?: return@execute
                dir.mkdirs()
                val pending = File(dir, "${destination.name}.tmp")
                pending.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                if (!pending.renameTo(destination)) pending.delete()
                dir.listFiles()?.filter { it.extension == "jpg" }
                    ?.sortedByDescending { it.lastModified() }
                    ?.drop(maximumFiles)?.forEach { it.delete() }
            } catch (_: java.io.IOException) {
                // A missing frame can use the normal catalog artwork.
            } finally {
                bitmap.recycle()
            }
        }
    }
}
