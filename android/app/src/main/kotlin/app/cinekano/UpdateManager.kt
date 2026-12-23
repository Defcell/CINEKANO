package app.cinekano

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

internal sealed interface UpdateDialogState {
    data object Checking : UpdateDialogState

    data object NotConfigured : UpdateDialogState

    data object UpToDate : UpdateDialogState

    data class Downloading(
        val version: String,
        val notes: String,
        val percent: Int,
    ) : UpdateDialogState

    data class Error(
        val message: String,
        val duringDownload: Boolean = false,
    ) : UpdateDialogState

    data class InstallPermission(val openSettingsFailed: Boolean = false) : UpdateDialogState
}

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
    private var activeCancellation: AtomicBoolean? = null
    private var pending: File? = null
    private var candidate: Candidate? = null
    private var waitingPermission = false

    var uiState by mutableStateOf<UpdateDialogState?>(null)
        private set

    fun configured(): Boolean = repository.isNotBlank()

    fun dismissUi() {
        if (uiState is UpdateDialogState.Downloading) {
            cancelDownload()
        } else {
            uiState = null
        }
    }

    fun cancelDownload() {
        activeCancellation?.set(true)
        uiState = null
    }

    fun check(manual: Boolean) {
        if (!configured()) {
            if (manual) uiState = UpdateDialogState.NotConfigured
            return
        }
        if (busy) {
            return
        }
        val last = activity.getPreferences(0).getLong("updateChecked", 0)
        if (!manual && System.currentTimeMillis() - last < 12L * 60 * 60 * 1000L) return
        busy = true
        if (manual) uiState = UpdateDialogState.Checking
        worker.execute {
            try {
                val update = findUpdate()
                activity.getPreferences(0).edit().putLong("updateChecked", System.currentTimeMillis()).apply()
                main.post {
                    busy = false
                    if (!alive()) return@post
                    if (update != null) {
                        download(update)
                    } else if (manual) {
                        uiState = UpdateDialogState.UpToDate
                    }
                }
            } catch (_: Exception) {
                main.post {
                    busy = false
                    if (alive() && manual) {
                        uiState =
                            UpdateDialogState.Error(
                                message = "Updates konnten gerade nicht geprüft werden.",
                                duringDownload = false,
                            )
                    }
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

    private fun download(c: Candidate) {
        if (busy) return
        busy = true
        candidate = c
        val cancelled = AtomicBoolean()
        activeCancellation = cancelled
        uiState = UpdateDialogState.Downloading(c.versionName, c.notes, 0)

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
                                val percent = (total * 100 / c.size).toInt().coerceIn(0, 100)
                                if (percent != previous) {
                                    previous = percent
                                    main.post {
                                        if (alive() && !cancelled.get()) {
                                            uiState = UpdateDialogState.Downloading(c.versionName, c.notes, percent)
                                        }
                                    }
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
                    activeCancellation = null
                    if (uiState is UpdateDialogState.Downloading) uiState = null
                    if (alive() && !cancelled.get()) {
                        install()
                    } else {
                        pending = null
                        ready.delete()
                    }
                }
            } catch (e: Exception) {
                part.delete()
                main.post {
                    busy = false
                    activeCancellation = null
                    if (alive() && !cancelled.get()) {
                        uiState =
                            UpdateDialogState.Error(
                                message = e.uiMessageOr("Der Update-Dienst ist gerade nicht erreichbar. Bitte versuche es erneut."),
                                duringDownload = true,
                            )
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    @Throws(Exception::class)
    private fun validateApk(file: File, c: Candidate?) {
        if (c == null) throw IOException("Update fehlt.")
        val pm = activity.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        // Android 9 and 10 read the certificates of an archive only when GET_SIGNATURES is set,
        // otherwise signingInfo stays null and every update is rejected (Fire OS 7, Android TV 9/10).
        val apk = pm.getPackageArchiveInfo(file.absolutePath, flags or PackageManager.GET_SIGNATURES)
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

    private fun openInstallSettings() {
        if (Build.VERSION.SDK_INT < 26) return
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
            uiState = UpdateDialogState.InstallPermission(openSettingsFailed = true)
        }
    }

    private fun install() {
        val apk = pending
        if (apk == null || !apk.exists()) return
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            uiState = UpdateDialogState.InstallPermission(openSettingsFailed = false)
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
            uiState = null
        } catch (_: Exception) {
            uiState =
                UpdateDialogState.Error(
                    message = "Die Installation konnte nicht geöffnet werden.",
                    duringDownload = true,
                )
        }
    }

    fun resumeInstall() {
        if (waitingPermission) {
            waitingPermission = false
            if (Build.VERSION.SDK_INT < 26 || activity.packageManager.canRequestPackageInstalls()) {
                install()
            } else {
                uiState = UpdateDialogState.InstallPermission(openSettingsFailed = false)
            }
        }
    }

    @Composable
    fun DialogContent(en: Boolean) {
        val state = uiState ?: return
        fun tr(de: String, english: String) = AppLanguage.text(de, english)

        when (state) {
            UpdateDialogState.Checking -> {
                CinekanoDialogShell(
                    title = tr("Nach Updates suchen", "Checking for updates"),
                    subtitle = tr("Aktuelle Version: ${BuildConfig.VERSION_NAME}", "Current version: ${BuildConfig.VERSION_NAME}"),
                    icon = Icons.Rounded.SystemUpdate,
                    onDismiss = ::dismissUi,
                    buttons = {
                        ModernDialogSecondaryButton(tr("Im Hintergrund", "Hide"), onClick = ::dismissUi)
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = Ocean,
                            strokeWidth = 3.dp,
                        )
                        Text(
                            text = tr("Verbindung zum Update-Kanal wird hergestellt...", "Connecting to release feed..."),
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 14.sp,
                        )
                    }
                }
            }

            UpdateDialogState.NotConfigured -> {
                CinekanoDialogShell(
                    title = tr("Updates", "Updates"),
                    subtitle = tr("Version ${BuildConfig.VERSION_NAME}", "Version ${BuildConfig.VERSION_NAME}"),
                    icon = Icons.Rounded.SystemUpdate,
                    onDismiss = ::dismissUi,
                    buttons = { ModernDialogPrimaryButton("OK", focusOnOpen = true, onClick = ::dismissUi) },
                ) {
                    Text(
                        text =
                            tr(
                                "Der Update-Kanal ist in dieser Ausgabe noch nicht aktiviert.",
                                "The update channel is not enabled in this build yet.",
                            ),
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }

            UpdateDialogState.UpToDate -> {
                CinekanoDialogShell(
                    title = tr("Alles aktuell", "Up to date"),
                    subtitle = tr("Version ${BuildConfig.VERSION_NAME}", "Version ${BuildConfig.VERSION_NAME}"),
                    icon = Icons.Rounded.CheckCircle,
                    onDismiss = ::dismissUi,
                    buttons = {
                        ModernDialogSecondaryButton(tr("Erneut prüfen", "Check again")) {
                            check(true)
                        }
                        ModernDialogPrimaryButton("OK", focusOnOpen = true, onClick = ::dismissUi)
                    },
                ) {
                    Surface(
                        color = Ocean.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Ocean.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text =
                                tr(
                                    "Du nutzt bereits die neueste verfügbare Ausgabe von CINEKANO.",
                                    "You are already using the latest available edition of CINEKANO.",
                                ),
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            is UpdateDialogState.Downloading -> {
                val versionLabel =
                    if (state.version.isNotBlank()) "v${state.version}" else tr("Neue Version", "New version")
                CinekanoDialogShell(
                    title = tr("Update wird geladen", "Downloading update"),
                    subtitle = "$versionLabel · ${state.percent}%",
                    icon = Icons.Rounded.SystemUpdate,
                    dismissible = false,
                    onDismiss = ::cancelDownload,
                    buttons = {
                        ModernDialogSecondaryButton(
                            label = tr("Abbrechen", "Cancel"),
                            onClick = ::cancelDownload,
                        )
                    },
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text =
                                tr(
                                    "Das Paket wird vor der Installation kryptografisch geprüft.",
                                    "The package is verified before installation.",
                                ),
                            color = Muted,
                            fontSize = 13.sp,
                        )
                        LinearProgressIndicator(
                            progress = { (state.percent / 100f).coerceIn(0f, 1f) },
                            modifier =
                                Modifier.fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50)),
                            color = Ocean,
                            trackColor = Color.White.copy(alpha = 0.1f),
                        )
                        if (state.notes.isNotBlank()) {
                            Surface(
                                color = Color.White.copy(alpha = 0.04f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = state.notes,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .heightIn(max = 180.dp)
                                            .verticalScroll(rememberScrollState())
                                            .padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            is UpdateDialogState.Error -> {
                val errorTint = MaterialTheme.colorScheme.error
                CinekanoDialogShell(
                    title =
                        if (state.duringDownload) tr("Update nicht installiert", "Update not installed")
                        else tr("Prüfung fehlgeschlagen", "Check failed"),
                    icon = Icons.Rounded.ErrorOutline,
                    iconTint = errorTint,
                    onDismiss = ::dismissUi,
                    buttons = {
                        ModernDialogSecondaryButton(tr("Schließen", "Close"), onClick = ::dismissUi)
                        ModernDialogPrimaryButton(tr("Erneut versuchen", "Try again"), focusOnOpen = true) {
                            uiState = null
                            check(true)
                        }
                    },
                ) {
                    Text(
                        text =
                            if (en && !state.duringDownload) tr("Prüfung fehlgeschlagen", "Check failed")
                            else if (en) tr("Update nicht installiert", "Update not installed")
                            else state.message,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }

            is UpdateDialogState.InstallPermission -> {
                CinekanoDialogShell(
                    title = tr("Berechtigung erforderlich", "Permission required"),
                    subtitle = tr("App-Installation erlauben", "Allow app installation"),
                    icon = Icons.Rounded.Security,
                    onDismiss = ::dismissUi,
                    buttons = {
                        ModernDialogSecondaryButton(tr("Später", "Later"), onClick = ::dismissUi)
                        if (!state.openSettingsFailed) {
                            ModernDialogPrimaryButton(tr("Einstellungen öffnen", "Open settings"), focusOnOpen = true) {
                                openInstallSettings()
                            }
                        }
                    },
                ) {
                    Text(
                        text =
                            tr(
                                "Erlaube CINEKANO in den Geräte-Einstellungen die Installation unbekannter Apps, um das heruntergeladene Update abzuschließen.",
                                "Allow CINEKANO to install unknown apps in device settings to finish installing the downloaded update.",
                            ),
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
        }
    }

    private fun alive(): Boolean = !closed && !activity.isFinishing && !activity.isDestroyed

    fun close() {
        closed = true
        activeCancellation?.set(true)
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
