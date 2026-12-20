package app.cinekano

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import kotlin.math.roundToInt

/** A TV-only focus target above the WebView. Only a physical OK press sends a tap. */
internal class TvVerificationPointer(
    private val page: WebView,
    private val onBottom: () -> Unit,
) : View(page.context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var px = 0f
    private var py = 0f
    private var confirmKey: Int? = null
    private var scrollPending = false
    private var generation = 0

    init {
        id = generateViewId()
        isFocusable = true
        isFocusableInTouchMode = true
        visibility = INVISIBLE
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        px = if (oldw == 0) w / 2f else px * w / oldw
        py = if (oldh == 0) h / 2f else py * h / oldh
    }

    fun reset() {
        generation++
        scrollPending = false
        confirmKey = null
        px = width / 2f
        py = height / 2f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!isFocused) return
        paint.style = Paint.Style.STROKE
        paint.color = Color.BLACK
        paint.strokeWidth = 4f * density
        canvas.drawCircle(px, py, 8f * density, paint)
        paint.color = if (confirmKey == null) Color.WHITE else Color.YELLOW
        paint.strokeWidth = 2f * density
        canvas.drawCircle(px, py, 8f * density, paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(px, py, 2f * density, paint)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val step = density * when {
            event.repeatCount == 0 -> 6f
            event.repeatCount < 6 -> 10f
            else -> 18f
        }
        val right = (width - 1).coerceAtLeast(0).toFloat()
        val bottom = (height - 1).coerceAtLeast(0).toFloat()
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> px = (px - step).coerceAtLeast(0f)
            KeyEvent.KEYCODE_DPAD_RIGHT -> px = (px + step).coerceAtMost(right)
            KeyEvent.KEYCODE_DPAD_UP -> if (py <= 0f) scrollEdge(-1) else py = (py - step).coerceAtLeast(0f)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (py >= bottom) scrollEdge(1) else py = (py + step).coerceAtMost(bottom)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (event.repeatCount == 0 && !scrollPending) confirmKey = keyCode
            else -> return super.onKeyDown(keyCode, event)
        }
        invalidate()
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                val tap = confirmKey == keyCode && !event.isCanceled && !scrollPending && isFocused
                confirmKey = null
                invalidate()
                if (tap) {
                    val now = SystemClock.uptimeMillis()
                    fun send(action: Int) {
                        val touch = MotionEvent.obtain(now, SystemClock.uptimeMillis(), action, px, py, 0)
                        try {
                            touch.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                            page.dispatchTouchEvent(touch)
                        } finally {
                            touch.recycle()
                        }
                    }
                    send(MotionEvent.ACTION_DOWN)
                    send(MotionEvent.ACTION_UP)
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return true
            else -> return super.onKeyUp(keyCode, event)
        }
    }

    private fun scrollEdge(direction: Int) {
        if (scrollPending) return
        scrollPending = true
        val request = generation
        // The site's modal scrolls independently of the WebView. Move only its scroll
        // containers, without inspecting or interacting with any verification frames.
        page.evaluateJavascript(
            """(function() {
                const modal = document.getElementById('playerPrepareModal');
                if (!modal) return false;
                for (const el of [modal.querySelector('.modal-body'), modal]) {
                    if (!el || el.clientHeight === 0 || el.scrollHeight <= el.clientHeight) continue;
                    const before = el.scrollTop;
                    el.scrollTop += ${direction * 36};
                    if (el.scrollTop !== before) return true;
                }
                return false;
            })()""".trimIndent(),
        ) { moved ->
            if (request != generation) return@evaluateJavascript
            scrollPending = false
            if (!isFocused || !isShown || moved == "true") return@evaluateJavascript
            if (page.canScrollVertically(direction)) {
                page.scrollBy(0, (direction * 36 * density).roundToInt())
            } else if (direction > 0 && py >= height - 1f) {
                onBottom()
            }
        }
    }
}
