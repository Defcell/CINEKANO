package app.cinekano

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import kotlin.math.roundToInt

/** Resolution-independent icons, drawn as native paths. */
internal class AppIcon(context: Context, private val name: String, color: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val size = (24f * context.resources.displayMetrics.density).roundToInt()

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        val p = Path()
        when (name) {
            "bell" -> {
                p.moveTo(5f, 17f)
                p.lineTo(7f, 14f)
                p.lineTo(7f, 9f)
                p.cubicTo(7f, 2f, 17f, 2f, 17f, 9f)
                p.lineTo(17f, 14f)
                p.lineTo(19f, 17f)
                p.close()
                p.moveTo(10f, 21f)
                p.lineTo(14f, 21f)
            }
            "palette" -> {
                canvas.drawCircle(12f, 12f, 9f, paint)
                canvas.drawCircle(8f, 9f, 1f, paint)
                canvas.drawCircle(15f, 8f, 1f, paint)
                canvas.drawCircle(7f, 15f, 1f, paint)
                p.moveTo(15f, 21f)
                p.lineTo(13f, 16f)
                p.lineTo(18f, 13f)
            }
            "brand" -> {
                p.moveTo(5f, 3f)
                p.lineTo(5f, 21f)
                p.moveTo(19f, 3f)
                p.lineTo(10f, 12f)
                p.lineTo(20f, 21f)
            }
            "movies" -> {
                canvas.drawRoundRect(3f, 5f, 21f, 21f, 2f, 2f, paint)
                p.moveTo(3f, 10f)
                p.lineTo(21f, 10f)
                p.moveTo(7f, 5f)
                p.lineTo(11f, 10f)
                p.moveTo(14f, 5f)
                p.lineTo(18f, 10f)
            }
            "series" -> {
                canvas.drawRoundRect(3f, 5f, 21f, 18f, 2f, 2f, paint)
                p.moveTo(8f, 22f)
                p.lineTo(16f, 22f)
                p.moveTo(12f, 18f)
                p.lineTo(12f, 22f)
            }
            "settings" -> {
                canvas.drawCircle(12f, 12f, 4f, paint)
                canvas.drawCircle(12f, 12f, 9f, paint)
                p.moveTo(12f, 1f)
                p.lineTo(12f, 4f)
                p.moveTo(12f, 20f)
                p.lineTo(12f, 23f)
                p.moveTo(1f, 12f)
                p.lineTo(4f, 12f)
                p.moveTo(20f, 12f)
                p.lineTo(23f, 12f)
            }
            "home" -> {
                p.moveTo(3f, 10f)
                p.lineTo(12f, 3f)
                p.lineTo(21f, 10f)
                p.lineTo(21f, 21f)
                p.lineTo(15f, 21f)
                p.lineTo(15f, 14f)
                p.lineTo(9f, 14f)
                p.lineTo(9f, 21f)
                p.lineTo(3f, 21f)
                p.close()
            }
            "search" -> {
                canvas.drawCircle(10.5f, 10.5f, 6.5f, paint)
                p.moveTo(15.5f, 15.5f)
                p.lineTo(21f, 21f)
            }
            "library" -> {
                p.moveTo(5f, 3f)
                p.lineTo(19f, 3f)
                p.lineTo(19f, 21f)
                p.lineTo(12f, 16f)
                p.lineTo(5f, 21f)
                p.close()
            }
            "account" -> {
                canvas.drawCircle(12f, 7.5f, 4f, paint)
                p.moveTo(4f, 21f)
                p.cubicTo(4f, 13f, 20f, 13f, 20f, 21f)
            }
            "previous" -> {
                p.moveTo(15f, 5f)
                p.lineTo(8f, 12f)
                p.lineTo(15f, 19f)
            }
            "next" -> {
                p.moveTo(9f, 5f)
                p.lineTo(16f, 12f)
                p.lineTo(9f, 19f)
            }
            "back" -> {
                p.moveTo(14f, 5f)
                p.lineTo(7f, 12f)
                p.lineTo(14f, 19f)
                p.moveTo(7f, 12f)
                p.lineTo(21f, 12f)
            }
            "pause" -> {
                p.addRect(6f, 4f, 9f, 20f, Path.Direction.CW)
                p.addRect(15f, 4f, 18f, 20f, Path.Direction.CW)
            }
            "info" -> {
                canvas.drawCircle(12f, 12f, 9f, paint)
                canvas.drawCircle(12f, 7f, 0.7f, paint)
                p.moveTo(12f, 11f)
                p.lineTo(12f, 17f)
            }
            "play" -> {
                p.moveTo(8f, 4f)
                p.lineTo(20f, 12f)
                p.lineTo(8f, 20f)
                p.close()
            }
            "refresh" -> {
                canvas.drawArc(4f, 4f, 20f, 20f, 35f, 300f, false, paint)
                p.moveTo(20f, 4f)
                p.lineTo(20f, 10f)
                p.lineTo(14f, 10f)
            }
            "calendar" -> {
                canvas.drawRoundRect(3f, 5f, 21f, 21f, 3f, 3f, paint)
                p.moveTo(3f, 10f)
                p.lineTo(21f, 10f)
                p.moveTo(8f, 3f)
                p.lineTo(8f, 7f)
                p.moveTo(16f, 3f)
                p.lineTo(16f, 7f)
            }
            "check" -> {
                p.moveTo(4f, 12f)
                p.lineTo(9f, 17f)
                p.lineTo(20f, 6f)
            }
            "plus" -> {
                p.moveTo(12f, 4f)
                p.lineTo(12f, 20f)
                p.moveTo(4f, 12f)
                p.lineTo(20f, 12f)
            }
            "fullscreen" -> {
                p.moveTo(9f, 3f)
                p.lineTo(3f, 3f)
                p.lineTo(3f, 9f)
                p.moveTo(15f, 3f)
                p.lineTo(21f, 3f)
                p.lineTo(21f, 9f)
                p.moveTo(3f, 15f)
                p.lineTo(3f, 21f)
                p.lineTo(9f, 21f)
                p.moveTo(15f, 21f)
                p.lineTo(21f, 21f)
                p.lineTo(21f, 15f)
            }
            "collapse" -> {
                p.moveTo(3f, 9f)
                p.lineTo(9f, 9f)
                p.lineTo(9f, 3f)
                p.moveTo(21f, 9f)
                p.lineTo(15f, 9f)
                p.lineTo(15f, 3f)
                p.moveTo(3f, 15f)
                p.lineTo(9f, 15f)
                p.lineTo(9f, 21f)
                p.moveTo(21f, 15f)
                p.lineTo(15f, 15f)
                p.lineTo(15f, 21f)
            }
            "pip" -> {
                canvas.drawRoundRect(2f, 4f, 22f, 20f, 2f, 2f, paint)
                canvas.drawRoundRect(12f, 12f, 19f, 17f, 1f, 1f, paint)
            }
            "source" -> {
                canvas.drawRoundRect(3f, 4f, 21f, 20f, 3f, 3f, paint)
                p.moveTo(7f, 9f)
                p.lineTo(17f, 9f)
                p.moveTo(7f, 15f)
                p.lineTo(17f, 15f)
                canvas.drawCircle(10f, 9f, 2f, paint)
                canvas.drawCircle(14f, 15f, 2f, paint)
            }
            else -> {
                p.moveTo(9f, 5f)
                p.lineTo(16f, 12f)
                p.lineTo(9f, 19f)
            }
        }
        canvas.drawPath(p, paint)
        canvas.restore()
    }

    override fun getIntrinsicWidth(): Int = size

    override fun getIntrinsicHeight(): Int = size

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
