package app.cinekano

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerController
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import app.cinekano.core.HttpTransport
import app.cinekano.core.Models.Provider
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

/** Ephemeral, user-operated verification. No CAPTCHA solving and no JavaScript bridge. */
internal class StreamVerificationDialog(
    private val activity: Activity,
    private val episode: String,
    private val offer: Provider,
    private val sourceUrl: (String) -> Boolean,
    private val english: Boolean,
    private val success: (Result) -> Unit,
    private val cancel: () -> Unit,
    private val error: () -> Unit,
) {
    data class Result(
        val providerUrl: String,
        val sourceOrigin: String,
        val cookies: String,
    )

    private val tv = isTvDevice(activity)
    private val brand = PhoneBrand.read(activity)
    private val dialog: AlertDialog
    private val browser: WebView
    private val pointer: TvVerificationPointer?
    private val main = Handler(Looper.getMainLooper())
    private val contentRoot: LinearLayout
    private val status: TextView
    private val loading: ProgressBar
    private val done: Button
    private var readyResult: Result? = null
    private var returnToActionsOnBack = false
    private var rendererGone = false
    private val captured = AtomicBoolean()
    private val loadTimeout = Runnable { failed(english) }
    private val waitingHint = Runnable {
        if (!closed && shown && readyResult == null) {
            status.text = if (english) {
                "Still waiting for the verification result. If the page stays blank, select Reload."
            } else {
                "Das Ergebnis der Prüfung steht noch aus. Bleibt die Seite leer, wähle Neu laden."
            }
        }
    }

    @Volatile
    private var closed = false

    @Volatile
    private var bootstrapped = false

    private var shown = false
    private var started = 0L
    private var origin: String

    init {
        try {
            HttpTransport.https(episode)
        } catch (_: IOException) {
            throw IllegalArgumentException("Invalid verification address")
        }
        if (!sourceUrl(episode)) throw IllegalArgumentException("Untrusted verification origin")
        origin = URI.create(episode).resolve("/").toString()

        val root = LinearLayout(activity).apply {
            contentRoot = this
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            orientation = LinearLayout.VERTICAL
            val inset = dp(if (tv) 14f else 16f)
            setPadding(inset, inset, inset, inset)
            background = GradientDrawable().apply {
                setColor(if (tv) Color.BLACK else 0xff111318.toInt())
                cornerRadius = dp(24f).toFloat()
                setStroke(dp(1f), if (tv) 0x40ffffff else 0x1fffffff)
            }
            clipToOutline = true
        }
        val heading = text(if (english) "Quick verification" else "Kurze Bestätigung", if (tv) 17f else 18f)
        heading.setTypeface(heading.typeface, Typeface.BOLD)
        root.addView(heading)

        status = text(
            if (english) "Complete the verification below to continue."
            else "Bestätige die Prüfung unten, um fortzufahren.",
            13f,
        ).apply {
            setTextColor(0xffaaaab0.toInt())
            setPadding(0, dp(4f), 0, dp(12f))
        }
        root.addView(status)

        val content = FrameLayout(activity).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(0xff141414.toInt())
            }
            clipToOutline = true
        }
        root.addView(content, LinearLayout.LayoutParams(-1, dp(160f), 1f))

        browser = WebView(activity).apply {
            id = View.generateViewId()
            if (tv) {
                isFocusableInTouchMode = false
                isFocusable = false
            }
            setBackgroundColor(0xff141414.toInt())
            alpha = 0f
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_UP && shown && alpha == 1f && readyResult == null) {
                    scheduleWaitingHint()
                }
                false
            }
        }
        content.addView(browser, FrameLayout.LayoutParams(-1, -1))

        loading = ProgressBar(activity).apply {
            indeterminateTintList = ColorStateList.valueOf(brand.accent)
        }
        content.addView(loading, FrameLayout.LayoutParams(dp(32f), dp(32f), Gravity.CENTER))

        browser.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            safeBrowsingEnabled = true
            mediaPlaybackRequiresUserGesture = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(!tv)
            builtInZoomControls = !tv
            displayZoomControls = false
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser, false)
        ServiceWorkerController.getInstance().serviceWorkerWebSettings.blockNetworkLoads = true

        browser.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                request.deny()
            }

            override fun onConsoleMessage(message: ConsoleMessage): Boolean = true

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?,
            ): Boolean = false
        }
        browser.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url.toString()
                if (capture(u)) return true
                return !allowed(u)
            }

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val u = request.url.toString()
                return if (capture(u) || !allowed(u)) {
                    WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                } else {
                    null
                }
            }

            override fun onLoadResource(view: WebView, url: String) {
                capture(url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (closed || captured.get()) return
                if (sourceUrl(url)) {
                    origin = URI.create(url).resolve("/").toString()
                    started = SystemClock.elapsedRealtime()
                    prepare(english)
                } else if (captchaHost(url)) {
                    showChallenge()
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    Log.w(LOG_TAG, "Verification navigation error ${error.errorCode}")
                    failed(english)
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse,
            ) {
                if (request.isForMainFrame) {
                    Log.w(LOG_TAG, "Verification page HTTP ${errorResponse.statusCode}")
                }
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
                handler.cancel()
                failed(english)
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                rendererGone = true
                close()
                error()
                return true
            }
        }

        val buttons = LinearLayout(activity).apply {
            setPadding(0, dp(if (tv) 10f else 16f), 0, 0)
        }
        done = actionButton(if (english) "Done" else "Fertig", primary = true).apply {
            isEnabled = false
            alpha = .5f
            setOnClickListener {
                readyResult?.let(::finishVerification)
            }
        }
        pointer = if (tv) TvVerificationPointer(browser) {
            if (done.isEnabled) done.requestFocus()
            else status.text = if (english) "Waiting for verification. Press Back for the buttons."
                else "Bestätigung steht noch aus. Zurück führt zu den Schaltflächen."
        }.also { content.addView(it, FrameLayout.LayoutParams(-1, -1)) } else null
        val retry = actionButton(if (english) "Reload" else "Neu laden", primary = false).apply {
            setOnClickListener {
                pointer?.reset()
                pointer?.visibility = View.INVISIBLE
                browser.stopLoading()
                main.removeCallbacks(waitingHint)
                bootstrapped = false
                readyResult = null
                done.isEnabled = false
                done.alpha = .5f
                status.text = if (english) "Loading verification…" else "Bestätigung wird geladen …"
                captured.set(false)
                browser.alpha = 0f
                loading.visibility = View.VISIBLE
                loadVerificationPage()
            }
        }
        val dismiss = actionButton(if (english) "Cancel" else "Abbrechen", primary = false)
        buttons.addView(dismiss, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(10f) })
        buttons.addView(retry, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8f) })
        buttons.addView(done, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(buttons)
        if (pointer != null) {
            pointer.nextFocusDownId = done.id
            retry.nextFocusUpId = pointer.id
            dismiss.nextFocusUpId = pointer.id
            dismiss.nextFocusRightId = retry.id
            retry.nextFocusLeftId = dismiss.id
            retry.nextFocusRightId = done.id
            done.nextFocusLeftId = retry.id
            done.nextFocusUpId = pointer.id
            pointer.onFocusChangeListener = View.OnFocusChangeListener { view, focused ->
                view.invalidate()
                content.foreground = if (focused) GradientDrawable().apply {
                    cornerRadius = dp(12f).toFloat()
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(2f), brand.accent)
                } else null
            }
        }

        dialog = AlertDialog.Builder(activity).create().apply {
            setView(root, 0, 0, 0, 0)
            setCanceledOnTouchOutside(false)
            setOnCancelListener {
                if (!closed) {
                    close()
                    cancel()
                }
            }
            setOnDismissListener { close() }
        }
        dismiss.setOnClickListener { dialog.cancel() }
        if (tv) {
            dialog.setOnKeyListener { _, key, event ->
                if (key != KeyEvent.KEYCODE_BACK) return@setOnKeyListener false
                when (event.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (event.repeatCount == 0) returnToActionsOnBack = pointer?.hasFocus() == true
                        returnToActionsOnBack
                    }
                    KeyEvent.ACTION_UP -> {
                        if (!returnToActionsOnBack) return@setOnKeyListener false
                        returnToActionsOnBack = false
                        if (!event.isCanceled) (if (done.isEnabled) done else retry).requestFocus()
                        true
                    }
                    else -> false
                }
            }
        }
        dialog.show()
        dialog.window?.let { window ->
            window.setBackgroundDrawableResource(android.R.color.transparent)
            window.addFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            )
            window.setDimAmount(0f)
            val hidden = window.attributes
            hidden.alpha = 0f
            window.attributes = hidden
            val metrics = activity.resources.displayMetrics
            val configuration = activity.resources.configuration
            val windowWidth = min(metrics.widthPixels, dp(configuration.screenWidthDp.toFloat()))
            val windowHeight = min(metrics.heightPixels, dp(configuration.screenHeightDp.toFloat()))
            window.setLayout(
                min(windowWidth - dp(16f), dp(if (tv) 640f else 560f)),
                min(windowHeight - dp(24f), dp(if (tv) 540f else 690f)),
            )
        }
        loadVerificationPage()
    }

    private fun loadVerificationPage() {
        main.removeCallbacks(loadTimeout)
        main.postDelayed(loadTimeout, 45_000)
        browser.loadUrl(episode)
    }

    private fun scheduleWaitingHint() {
        main.removeCallbacks(waitingHint)
        main.postDelayed(waitingHint, 25_000)
    }

    private fun prepare(en: Boolean) {
        if (closed || captured.get()) return
        val css =
            "html,body{background:#141414!important;margin:0!important;}body>*{visibility:hidden!important}#playerPrepareModal,#playerPrepareModal *{visibility:visible!important}#playerPrepareModal{position:fixed!important;inset:0!important;width:100%!important;height:100%!important;padding:0!important;background:#141414!important}#playerPrepareModal .modal-dialog{margin:0!important;max-width:100%!important}#playerPrepareModal .modal-content{background:#141414!important;color:#f5f5f7!important;border:0!important;box-shadow:none!important}#playerPrepareModal .modal-body{padding:4px!important;max-height:85vh!important;overflow:auto!important}#playerPrepareModal .modal-header,.modal-backdrop{display:none!important}#player-iframe{position:fixed!important;left:-10000px!important;width:1px!important;height:1px!important}#playerPrepareModal button{border-radius:16px!important;background:#fb7185!important;color:black!important}"
        val script =
            "(function(){var gate=document.getElementById('episode-redirect-gate-root'),modal=document.getElementById('playerPrepareModal'),frame=document.getElementById('player-iframe');if(!gate||!modal||!frame){if(document.querySelector('#challenge-form')||(/just a moment|einen moment/i.test(document.title)&&document.querySelector('script[src*=\"challenge-platform\"]')))return 'challenge';return 'wait';}if(gate.dataset.episodeRedirectGateInit!=='1')return 'wait';var style=document.getElementById('cinekano-verification-style');if(!style){style=document.createElement('style');style.id='cinekano-verification-style';var nonce=document.querySelector('meta[property=\"csp-nonce\"]');if(nonce)style.nonce=nonce.nonce||nonce.getAttribute('nonce')||'';style.textContent=" +
                JSONObject.quote(css) +
                ";document.head.appendChild(style);}if(!window.__cinekanoVerificationStarted){var buttons=Array.from(document.querySelectorAll('[data-play-url]'));var selected=buttons.find(b=>b.getAttribute('data-link-id')===" +
                JSONObject.quote(offer.linkId) +
                ");if(!selected)selected=buttons.find(b=>b.getAttribute('data-provider-name')===" +
                JSONObject.quote(offer.name) +
                "&&b.getAttribute('data-language-label')===" +
                JSONObject.quote(offer.language) +
                ");if(!selected)return 'missing';var target=new URL(selected.getAttribute('data-play-url'),location.href);if(target.origin!==location.origin)return 'missing';window.__cinekanoVerificationStarted=true;frame.src=target.href;}return modal.classList.contains('show')?((gate.dataset.turnstileSitekey||gate.dataset.altchaChallengeUrl)?'visible':'missing'):'waiting';})()"
        bootstrapped = true
        browser.evaluateJavascript(script) { value ->
            if (closed || captured.get()) return@evaluateJavascript
            if ("\"visible\"" == value || "\"challenge\"" == value) {
                showChallenge()
                return@evaluateJavascript
            }
            if ("\"missing\"" == value || SystemClock.elapsedRealtime() - started > 45000) {
                failed(en)
                return@evaluateJavascript
            }
            main.postDelayed({ prepare(en) }, 300)
        }
    }

    private fun showChallenge() {
        main.removeCallbacks(loadTimeout)
        val wasShown = shown
        shown = true
        contentRoot.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        dialog.window?.let { window ->
            window.clearFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            )
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.6f)
            val visible = window.attributes
            visible.alpha = 1f
            window.attributes = visible
        }
        browser.alpha = 1f
        if (readyResult == null) {
            status.text = when {
                tv && english -> "Move with the D-pad, press OK to click. Hold ↑ or ↓ at the edge to scroll."
                tv -> "Pfeiltasten bewegen den Zeiger, OK klickt. Am Rand ↑ oder ↓ zum Scrollen halten."
                english -> "Complete the verification below to continue."
                else -> "Bestätige die Prüfung unten, um fortzufahren."
            }
            scheduleWaitingHint()
        }
        loading.visibility = View.GONE
        if (pointer != null) {
            if (pointer.visibility != View.VISIBLE) {
                pointer.visibility = View.VISIBLE
                pointer.requestFocus()
            }
        } else if (!wasShown) browser.requestFocus()
    }

    private fun capture(url: String): Boolean {
        if (closed || !bootstrapped || sourceUrl(url) || captchaHost(url) || !providerEmbed(url)) {
            return false
        }
        if (!captured.compareAndSet(false, true)) return true
        main.post {
            if (closed) return@post
            main.removeCallbacks(loadTimeout)
            main.removeCallbacks(waitingHint)
            val cookies = CookieManager.getInstance().getCookie(origin).orEmpty()
            val result = Result(url, origin, cookies)
            if (!shown) {
                finishVerification(result)
            } else {
                readyResult = result
                done.isEnabled = true
                done.alpha = 1f
                status.text = when {
                    tv && english -> "Verified. Hold ↓ to the end of the page, then press OK on Done."
                    tv -> "Bestätigt. Halte ↓ bis zum Seitenende und drücke bei Fertig auf OK."
                    english -> "Verification complete. Select Done."
                    else -> "Bestätigung abgeschlossen. Wähle Fertig."
                }
            }
        }
        return true
    }

    private fun finishVerification(result: Result) {
        if (closed) return
        close()
        success(result)
    }

    private fun allowed(url: String): Boolean =
        url == "about:blank" ||
            url.startsWith("data:") ||
            url.startsWith("blob:") ||
            sourceUrl(url) ||
            captchaHost(url)

    private fun failed(en: Boolean) {
        main.post {
            if (closed || readyResult != null) return@post
            main.removeCallbacks(loadTimeout)
            main.removeCallbacks(waitingHint)
            if (!shown) {
                close()
                error()
                return@post
            }
            loading.visibility = View.GONE
            status.text = if (en) {
                "Verification could not load. Reload or return to the episode."
            } else {
                "Die Bestätigung konnte nicht geladen werden. Lade sie neu oder gehe zur Folge zurück."
            }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        pointer?.reset()
        main.removeCallbacksAndMessages(null)
        if (!rendererGone) {
            browser.stopLoading()
            browser.webViewClient = WebViewClient()
            browser.loadUrl("about:blank")
        }
        (browser.parent as? ViewGroup)?.removeView(browser)
        browser.destroy()
        if (dialog.isShowing) dialog.dismiss()
    }

    private fun actionButton(label: String, primary: Boolean): Button = Button(activity).apply {
        id = View.generateViewId()
        text = label
        isAllCaps = false
        minHeight = dp(48f)
        textSize = 14f
        setTypeface(typeface, if (primary) Typeface.BOLD else Typeface.NORMAL)
        setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
        if (tv) {
            applyTvButtonMotion()
        } else {
            setTextColor(if (primary) Color.BLACK else Color.WHITE)
            backgroundTintList = null
            val surface = GradientDrawable().apply {
                cornerRadius = dp(14f).toFloat()
                setColor(if (primary) brand.accent else 0x0affffff)
                if (!primary) setStroke(dp(1f), 0x29ffffff)
            }
            background = RippleDrawable(
                ColorStateList.valueOf(if (primary) 0x26000000 else 0x26ffffff),
                surface,
                null,
            )
        }
    }

    private fun text(value: String, sp: Float) = TextView(activity).apply {
        text = value
        textSize = sp
        setTextColor(Color.WHITE)
    }

    private fun dp(v: Float): Int = (v * activity.resources.displayMetrics.density).roundToInt()

    companion object {
        private const val LOG_TAG = "CinekanoVerification"

        fun providerEmbed(raw: String): Boolean {
            return try {
                val u = HttpTransport.https(raw)
                val host = u.host ?: return false
                if (Regex("[0-9.]+").matches(host) || host.contains(":")) return false
                Regex("/e/[A-Za-z0-9_-]+/?|/embed-[A-Za-z0-9_-]+\\.html").matches(u.path ?: "")
            } catch (_: Exception) {
                false
            }
        }

        private fun captchaHost(url: String): Boolean {
            return try {
                HttpTransport.https(url).host.equals("challenges.cloudflare.com", ignoreCase = true)
            } catch (_: Exception) {
                false
            }
        }
    }
}
