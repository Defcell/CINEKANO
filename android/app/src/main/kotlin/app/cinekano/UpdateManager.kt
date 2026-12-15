package app.cinekano

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import app.cinekano.core.SiteClient
import app.cinekano.core.UpdatePolicy
import app.cinekano.core.UpdatePolicy.Candidate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal class UpdateManager(private val activity: Activity) {
    private val isTv = isTvDevice(activity)
    private val variant = BuildConfig.FLAVOR
    private val repository =
        if (isTv && BuildConfig.UPDATE_REPOSITORY.isBlank()) "Defcell/CINEKANO"
        else BuildConfig.UPDATE_REPOSITORY
    private val feed = "https://api.github.com/repos/$repository/releases?per_page=30"

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var busy = false

    @Volatile
    private var closed = false
    private var activeDialog: Dialog? = null
    private var pending: File? = null
    private var candidate: Candidate? = null
    private var waitingPermission = false

    fun configured(): Boolean = repository.isNotBlank()

    fun check(manual: Boolean) {
        if (!configured()) {
            if (manual) {
                Dialogs.builder(activity)
                    .setTitle("Updates")
                    .setMessage("Der Update-Kanal ist noch nicht aktiviert. Deine Version: ${BuildConfig.VERSION_NAME}")
                    .setPositiveButton("OK", null)
                    .show()
            }
            return
        }
        if (busy) return
        val last = activity.getPreferences(0).getLong("updateChecked", 0)
        if (!manual && System.currentTimeMillis() - last < 12L * 60 * 60 * 1000L) return
        busy = true
        worker.execute {
            try {
                val update = findUpdate()
                activity.getPreferences(0).edit().putLong("updateChecked", System.currentTimeMillis()).apply()
                main.post {
                    busy = false
                    if (!alive()) return@post
                    if (update != null) {
                        val auto = !isTv && activity.getSharedPreferences("preferences", 0)
                            .getBoolean("autoDownloadUpdates", false)
                        if (auto) download(update, false) else offer(update)
                    } else if (manual) {
                        toast("Du hast die aktuelle native Ausgabe.")
                    }
                }
            } catch (_: Exception) {
                main.post {
                    busy = false
                    if (alive() && manual) toast("Updates konnten gerade nicht geprüft werden.")
                }
            }
        }
    }

    @Throws(Exception::class)
    private fun findUpdate(): Candidate? {
        val releases = JSONArray(String(fetch(feed, false, 1024 * 1024), StandardCharsets.UTF_8))
        var best: Candidate? = null
        for (i in 0 until releases.length()) {
            val release = releases.getJSONObject(i)
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
            val assets = release.getJSONArray("assets")
            var manifestAsset: JSONObject? = null
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                if (a.optString("name") == "cinekano-update.json") manifestAsset = a
            }
            if (manifestAsset == null || manifestAsset.optLong("size") > 65536) continue
            val manifestUrl = manifestAsset.optString("browser_download_url")
            if (!manifestUrl.startsWith("https://github.com/$repository/releases/download/")) continue
            val manifest = try {
                JSONObject(String(fetch(manifestUrl, true, 65536), StandardCharsets.UTF_8))
            } catch (_: IOException) {
                continue
            } catch (_: JSONException) {
                continue
            }
            if (manifest.optInt("schema") != 1 || manifest.optString("app") != "cinekano") continue
            val builds = manifest.optJSONArray("builds") ?: continue
            for (j in 0 until builds.length()) {
                val b = builds.getJSONObject(j)
                val c = Candidate(
                    b.optString("variant"),
                    b.optString("packageName"),
                    b.optLong("versionCode"),
                    b.optString("versionName"),
                    b.optInt("minSdk"),
                    b.optString("url"),
                    b.optString("sha256"),
                    b.optLong("size"),
                    manifest.optString("notes"),
                )
                if (!UpdatePolicy.valid(
                        repository,
                        c,
                        variant,
                        activity.packageName,
                        BuildConfig.VERSION_CODE.toLong(),
                        Build.VERSION.SDK_INT,
                    )
                ) continue
                var listed = false
                for (k in 0 until assets.length()) {
                    val asset = assets.getJSONObject(k)
                    if (c.url == asset.optString("browser_download_url") && c.size == asset.optLong("size")) {
                        val digest = asset.optString("digest")
                        listed = digest.isBlank() || digest.equals("sha256:${c.sha256}", ignoreCase = true)
                    }
                }
                if (listed && (best == null || c.versionCode > best.versionCode)) best = c
            }
        }
        return best
    }

    private fun offer(c: Candidate) {
        val noteSuffix = if (c.notes.isBlank()) "" else "\n\n${c.notes.take(1500)}"
        Dialogs.builder(activity)
            .setTitle("Update verfügbar")
            .setMessage("cinekano ${c.versionName} ist verfügbar.$noteSuffix")
            .setNegativeButton("Später", null)
            .setPositiveButton("Herunterladen") { _, _ -> download(c, !isTv) }
            .show()
    }

    private fun download(c: Candidate, installAfter: Boolean = true) {
        if (busy) return
        busy = true
        candidate = c
        val padding = (24 * activity.resources.displayMetrics.density).toInt()
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        val hint = TextView(activity).apply {
            text = "Das Paket wird vor der Installation geprüft."
            setTextColor(0xffaaaab0.toInt())
        }
        panel.addView(hint)
        val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(MainActivity.ACCENT)
        }
        panel.addView(progress, LinearLayout.LayoutParams(-1, padding * 2))
        val cancelled = AtomicBoolean()
        val dialog = Dialogs.builder(activity)
            .setTitle("Update wird geladen")
            .setView(panel)
            .setNegativeButton("Abbrechen") { _, _ -> cancelled.set(true) }
            .create()
        dialog.setOnCancelListener { cancelled.set(true) }
        dialog.show()
        activeDialog = dialog

        worker.execute {
            val part = File(activity.cacheDir, "native-update.part")
            val ready = File(activity.cacheDir, "native-update.apk")
            try {
                val connection = openDownload(c.url)
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                try {
                    connection.inputStream.use { input ->
                        FileOutputStream(part).use { out ->
                            val buffer = ByteArray(32768)
                            var length: Int
                            var previous = -1
                            while (input.read(buffer).also { length = it } != -1) {
                                if (cancelled.get() || closed || Thread.currentThread().isInterrupted) {
                                    throw IOException("Download abgebrochen.")
                                }
                                total += length
                                if (total > c.size) throw IOException("Ungültige Dateigröße.")
                                out.write(buffer, 0, length)
                                digest.update(buffer, 0, length)
                                val percent = (total * 100 / c.size).toInt()
                                if (percent != previous) {
                                    previous = percent
                                    main.post { if (alive()) progress.progress = percent }
                                }
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                if (total != c.size || !hex(digest.digest()).equals(c.sha256, ignoreCase = true)) {
                    throw IOException("Die Prüfsumme stimmt nicht überein.")
                }
                validateApk(part, c)
                if (ready.exists() && !ready.delete()) {
                    throw IOException("Altes Update konnte nicht ersetzt werden.")
                }
                if (!part.renameTo(ready)) throw IOException("Update konnte nicht gespeichert werden.")
                pending = ready
                main.post {
                    busy = false
                    dismissDownload()
                    if (alive()) {
                        if (installAfter) {
                            install()
                        } else {
                            Dialogs.builder(activity)
                                .setTitle("Update bereit")
                                .setMessage("cinekano ${c.versionName} wurde heruntergeladen und geprüft.")
                                .setNegativeButton("Später", null)
                                .setPositiveButton("Installieren") { _, _ -> install() }
                                .show()
                        }
                    }
                }
            } catch (e: Exception) {
                part.delete()
                main.post {
                    busy = false
                    dismissDownload()
                    if (alive() && !cancelled.get()) {
                        Dialogs.builder(activity)
                            .setTitle("Update nicht installiert")
                            .setMessage(e.message ?: "Der Download ist fehlgeschlagen.")
                            .setPositiveButton("OK", null)
                            .show()
                    }
                }
            }
        }
    }

    @Throws(Exception::class)
    private fun validateApk(file: File, c: Candidate?) {
        if (c == null) throw IOException("Update fehlt.")
        val pm = activity.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val apk = pm.getPackageArchiveInfo(file.absolutePath, flags)
        val own = pm.getPackageInfo(activity.packageName, flags)
        if (apk == null || activity.packageName != apk.packageName) {
            throw IOException("Das Update gehört zu einer anderen App.")
        }
        val version = if (Build.VERSION.SDK_INT >= 28) apk.longVersionCode else apk.versionCode.toLong()
        if (version != c.versionCode) throw IOException("Die Paketversion stimmt nicht überein.")
        val actual = if (Build.VERSION.SDK_INT >= 28) apk.signingInfo?.apkContentsSigners else apk.signatures
        val expected = if (Build.VERSION.SDK_INT >= 28) own.signingInfo?.apkContentsSigners else own.signatures
        if (actual == null || expected == null || actual.size != expected.size) {
            throw IOException("Die Signatur stimmt nicht überein.")
        }
        val expectedList = expected.asList()
        if (actual.any { it !in expectedList }) throw IOException("Die Signatur stimmt nicht überein.")
    }

    private fun install() {
        val apk = pending
        if (apk == null || !apk.exists()) return
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            waitingPermission = true
            try {
                activity.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}"),
                    )
                )
            } catch (_: ActivityNotFoundException) {
                waitingPermission = false
                toast("Erlaube cinekano in den Geräte-Einstellungen die Installation von Apps.")
            }
            return
        }
        try {
            // Revalidate immediately before handing the APK to Android's installer.
            validateApk(apk, candidate)
            val uri = Uri.parse("content://${activity.packageName}.updates/native-update.apk")
            val install = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            install.clipData = ClipData.newRawUri("cinekano Update", uri)
            activity.startActivity(install)
            pending = null
        } catch (_: Exception) {
            toast("Die Installation konnte nicht geöffnet werden.")
        }
    }

    fun resumeInstall() {
        if (waitingPermission) {
            waitingPermission = false
            if (Build.VERSION.SDK_INT < 26 || activity.packageManager.canRequestPackageInstalls()) install()
            else toast("Die Installation wurde nicht erlaubt.")
        }
    }

    private fun alive(): Boolean = !closed && !activity.isFinishing && !activity.isDestroyed

    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
    }

    private fun dismissDownload() {
        activeDialog?.let {
            try {
                it.dismiss()
            } catch (_: IllegalArgumentException) {
            }
            activeDialog = null
        }
    }

    fun close() {
        closed = true
        dismissDownload()
        worker.shutdownNow()
        main.removeCallbacksAndMessages(null)
    }

    companion object {
        @Throws(Exception::class)
        private fun fetch(url: String, asset: Boolean, max: Int): ByteArray {
            val c = if (asset) openDownload(url) else open(url)
            try {
                if (c.responseCode != 200) throw IOException("Update-Dienst nicht erreichbar.")
                return c.inputStream.use { SiteClient.readLimited(it, max) }
            } finally {
                c.disconnect()
            }
        }

        @Throws(Exception::class)
        private fun open(url: String): HttpURLConnection {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("User-Agent", "CINEKANO/${BuildConfig.VERSION_NAME}")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            return c
        }

        @Throws(Exception::class)
        private fun openDownload(initialUrl: String): HttpURLConnection {
            var url = initialUrl
            for (i in 0 until 6) {
                if (!UpdatePolicy.downloadHost(url)) throw IOException("Unbekannte Update-Adresse.")
                val c = open(url)
                val code = c.responseCode
                if (code == 200) return c
                if (code in 300..399) {
                    val location = c.getHeaderField("Location")
                    c.disconnect()
                    if (location == null) throw IOException("Ungültige Weiterleitung.")
                    url = URI.create(url).resolve(location).toString()
                    continue
                }
                c.disconnect()
                throw IOException("Download nicht verfügbar ($code).")
            }
            throw IOException("Zu viele Weiterleitungen.")
        }

        private fun hex(value: ByteArray): String = buildString {
            for (v in value) append(String.format(Locale.ROOT, "%02x", v.toInt() and 255))
        }
    }
}
