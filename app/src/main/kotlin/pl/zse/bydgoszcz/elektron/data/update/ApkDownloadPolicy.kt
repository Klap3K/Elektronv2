package pl.zse.bydgoszcz.elektron.data.update

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

/** Local limits remain authoritative even when release metadata is incorrect. */
internal object ApkDownloadPolicy {
    const val MAX_BYTES = 256L * 1024 * 1024
    private val ALLOWED_CDN_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    fun isReleaseAsset(value: String): Boolean {
        val url = value.toHttpUrlOrNull() ?: return false
        return url.scheme == "https" && url.host == "github.com" && url.port == 443 &&
            url.username.isEmpty() && url.password.isEmpty() && url.query == null && url.fragment == null &&
            url.pathSegments.size == 6 &&
            url.pathSegments.take(4) == listOf("Klap3K", "Elektronv2", "releases", "download") &&
            url.pathSegments[4].isNotBlank() && url.pathSegments.last().endsWith(".apk", ignoreCase = true)
    }

    fun isAllowedRedirectTarget(url: HttpUrl): Boolean =
        url.scheme == "https" && url.port == 443 && url.username.isEmpty() && url.password.isEmpty() &&
            url.host.lowercase() in ALLOWED_CDN_HOSTS

    fun checkSize(bytes: Long, expected: Long = 0) {
        if (bytes > MAX_BYTES || (expected > 0 && bytes > expected)) {
            throw IOException("Plik aktualizacji przekracza dozwolony rozmiar.")
        }
    }
}
