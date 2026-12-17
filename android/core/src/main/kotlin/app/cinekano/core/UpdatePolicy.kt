package app.cinekano.core

import java.net.URI

/** Fail closed: unrelated browser-app releases can never become native updates. */
object UpdatePolicy {
    private val shaRegex = Regex("^[a-fA-F0-9]{64}$")
    private val repoRegex = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")

    data class Candidate(
        val variant: String,
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val minSdk: Int,
        val url: String,
        val sha256: String,
        val size: Long,
        val notes: String
    )

    fun valid(
        repository: String,
        candidate: Candidate?,
        variant: String,
        packageName: String,
        installed: Long,
        sdk: Int
    ): Boolean {
        if (candidate == null) return false
        val floorSdk = if (variant == "tv") 25 else 26
        return variant == candidate.variant &&
            packageName == candidate.packageName &&
            candidate.versionCode > installed &&
            candidate.minSdk <= sdk &&
            candidate.minSdk >= floorSdk &&
            candidate.versionName.isNotBlank() &&
            candidate.size in 1 until 350_000_000L &&
            shaRegex.matches(candidate.sha256) &&
            assetUrl(repository, candidate.url)
    }

    fun assetUrl(repository: String?, value: String): Boolean {
        return try {
            if (repository == null || !repoRegex.matches(repository)) return false
            val uri = URI.create(value)
            uri.scheme == "https" &&
                uri.host == "github.com" &&
                uri.port == -1 &&
                uri.userInfo == null &&
                uri.query == null &&
                uri.fragment == null &&
                uri.path.startsWith("/$repository/releases/download/") &&
                uri.path.endsWith(".apk") &&
                !uri.path.contains("/../")
        } catch (_: Exception) {
            false
        }
    }

    fun downloadHost(value: String): Boolean {
        return try {
            val uri = URI.create(value)
            val host = uri.host
            uri.scheme == "https" &&
                uri.userInfo == null &&
                (uri.port == -1 || uri.port == 443) &&
                (host == "github.com" ||
                    host == "release-assets.githubusercontent.com" ||
                    host == "objects.githubusercontent.com" ||
                    host == "github-releases.githubusercontent.com")
        } catch (_: Exception) {
            false
        }
    }
}
