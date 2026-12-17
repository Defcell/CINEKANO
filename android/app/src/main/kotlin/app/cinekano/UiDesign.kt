package app.cinekano

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import app.cinekano.core.SiteClient
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object UiDesign {
    private var cached: DesignProject? = null
    private var serialized = ""
    private var owner = ""
    private var assetEnabled: Boolean? = null

    fun invalidate() {
        cached = null
    }

    fun enabled(c: Context): Boolean {
        if (BuildConfig.STUDIO) return true
        if (assetEnabled == null) {
            assetEnabled = try {
                c.assets.open("design.json").use { true }
            } catch (_: Exception) {
                false
            }
        }
        return assetEnabled == true
    }

    fun project(c: Context): DesignProject {
        val raw = if (BuildConfig.STUDIO) c.getSharedPreferences("design_project", 0).getString("json", "").orEmpty() else ""
        if (cached == null || owner != c.packageName || serialized != raw) {
            owner = c.packageName
            serialized = raw
            cached = if (BuildConfig.STUDIO) {
                DesignProject.load(c)
            } else {
                try {
                    c.assets.open("design.json").use { input ->
                        DesignProject.parse(String(SiteClient.readLimited(input, 256000), StandardCharsets.UTF_8))
                    }
                } catch (_: Exception) {
                    DesignProject.defaults()
                }
            }
        }
        return cached!!
    }

    fun tv(c: Context): Boolean =
        if (BuildConfig.STUDIO) c.getSharedPreferences("studio", 0).getString("profile", "phone") == "tv"
        else isTvDevice(c)

    fun profile(c: Context): String = if (tv(c)) "tv" else "phone"

    fun number(c: Context, key: String, fallback: Double): Double {
        if (!enabled(c)) return fallback
        val n = project(c).profile(profile(c))?.optJSONObject("metrics")?.optDouble(key, fallback) ?: fallback
        var lo = 0.0
        var hi = 1000.0
        when (key) {
            "fontScale" -> {
                lo = 0.65
                hi = 1.7
            }
            "cornerScale" -> hi = 2.5
            "margin" -> {
                lo = 4.0
                hi = 64.0
            }
            "heroHeight" -> {
                lo = 240.0
                hi = 800.0
            }
            "columns" -> {
                lo = 2.0
                hi = 6.0
            }
            "navHeight" -> {
                lo = 56.0
                hi = 120.0
            }
        }
        return if (n.isFinite()) max(lo, min(hi, n)) else fallback
    }

    fun palette(a: Activity) {
        MainActivity.BG = 0xff000000.toInt()
        MainActivity.PANEL = 0xff141414.toInt()
        MainActivity.WHITE = 0xfff5f5f7.toInt()
        MainActivity.MUTED = 0xffaaaab0.toInt()
        MainActivity.ACCENT = 0xfffb7185.toInt()
        MainActivity.PURPLE = 0xff831843.toInt()
    }

    fun color(obj: JSONObject, key: String, fallback: Int): Int {
        return try {
            val s = obj.optString(key)
            if (Regex("#[a-fA-F0-9]{6}").matches(s)) Color.parseColor(s) else fallback
        } catch (_: Exception) {
            fallback
        }
    }

    fun title(c: Context, page: String, fallback: String): String {
        if (!enabled(c)) return fallback
        return project(c).page(page)?.optString("title", fallback) ?: fallback
    }

    fun <T : View> mark(view: T, key: String): T {
        view.setTag(R.id.studio_key, key)
        val context = view.context
        if (enabled(context)) {
            val elements = project(context).profile(profile(context))?.optJSONObject("elements")
            val options = elements?.optJSONObject(key)
            if (options != null) {
                if (view is TextView) {
                    if (view !is EditText && options.has("text")) {
                        view.text = options.optString("text")
                    }
                    if (options.has("fontSize")) {
                        view.textSize = (max(8.0, min(64.0, options.optDouble("fontSize", 14.0))) * number(context, "fontScale", 1.0)).toFloat()
                    }
                    if (options.has("color")) {
                        view.setTextColor(color(options, "color", MainActivity.WHITE))
                    }
                }
                view.visibility = if (options.optBoolean("visible", true)) View.VISIBLE else View.GONE
                if (options.has("padding")) {
                    val p = dp(context, max(0, min(64, options.optInt("padding"))).toDouble())
                    view.setPadding(p, p, p, p)
                }
                if (options.has("background")) {
                    val bg = GradientDrawable().apply {
                        setColor(color(options, "background", MainActivity.PANEL))
                        cornerRadius = dp(context, max(0, min(80, options.optInt("radius", 18))).toDouble()).toFloat()
                    }
                    view.background = bg
                }
                if (options.has("radius")) {
                    val radius = dp(context, max(0, min(80, options.optInt("radius"))).toDouble())
                    view.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            outline.setRoundRect(0, 0, v.width, v.height, radius.toFloat())
                        }
                    }
                    view.clipToOutline = true
                }
                val attachment = object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        val lp = v.layoutParams
                        if (lp != null) {
                            if (options.has("width")) {
                                lp.width = dp(context, max(24, min(1000, options.optInt("width"))).toDouble())
                                if (lp is LinearLayout.LayoutParams) lp.weight = 0f
                            }
                            if (options.has("height")) {
                                lp.height = dp(context, max(24, min(1000, options.optInt("height"))).toDouble())
                            }
                            if (lp is ViewGroup.MarginLayoutParams) {
                                if (options.has("top")) {
                                    lp.topMargin = dp(context, max(-160, min(160, options.optInt("top"))).toDouble())
                                }
                                if (options.has("left")) {
                                    lp.leftMargin = dp(context, max(-160, min(160, options.optInt("left"))).toDouble())
                                }
                            }
                            v.layoutParams = lp
                        }
                        v.removeOnAttachStateChangeListener(this)
                    }

                    override fun onViewDetachedFromWindow(v: View) = Unit
                }
                view.addOnAttachStateChangeListener(attachment)
                if (view.isAttachedToWindow) attachment.onViewAttachedToWindow(view)
            }
        }
        return view
    }

    fun activity(c: Context): Activity? {
        var current: Context? = c
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun dp(c: Context, value: Double): Int = (value * c.resources.displayMetrics.density).roundToInt()
}
