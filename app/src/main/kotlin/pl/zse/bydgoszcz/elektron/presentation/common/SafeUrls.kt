package pl.zse.bydgoszcz.elektron.presentation.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Bezpieczne otwieranie linków.
 *
 * - [isWebUrl]: tylko http/https — nigdy "javascript:", "intent:", "file:" itp. (linki
 *   pochodzą z RSS, archiwum strony i pushy; nie ufamy im na ślepo).
 * - [isSchoolUrl]: dodatkowo tylko domeny szkoły po HTTPS (bez userInfo, niestandardowych portów
 *   ani obejścia `\@`). Tak sprawdzamy linki przychodzące z intentu do ElektronActivity.
 */
object SafeUrls {

    private val SCHOOL_HOSTS = listOf("zse.bydgoszcz.pl", "zse.edu.bydgoszcz.pl")

    /**
     * Parsuje URL zgodnie ze standardem WHATWG/OkHttp (spójnym z przeglądarkami), odrzuca userInfo
     * oraz ukośniki zwrotne w części autoryzacji (np. `https://evil.com\@zse.bydgoszcz.pl/`).
     */
    private fun parseHttpUrl(url: String?): HttpUrl? {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Odrzuć backslash przed pierwszym '/' po schemacie (rozbieżność Uri vs WHATWG URL).
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return null
        val afterScheme = raw.substring(schemeEnd + 3)
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if ('\\' in authority) return null
        val parsed = raw.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "https" && parsed.scheme != "http") return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        if (parsed.host.isBlank()) return null
        return parsed
    }

    /** Adres http(s) z hostem, sparsowany raz — albo null, gdy link jest niebezpieczny. */
    private fun webUri(url: String?): Uri? = parseHttpUrl(url)?.let { Uri.parse(it.toString()) }

    fun isWebUrl(url: String?): Boolean = parseHttpUrl(url) != null

    fun isSchoolUrl(url: String?): Boolean {
        val parsed = parseHttpUrl(url) ?: return false
        if (parsed.scheme != "https" || parsed.port != 443) return false
        val host = parsed.host.lowercase()
        return SCHOOL_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    /** Obrazek tylko z serwerów szkoły (miniatury z bazy, archiwum i pushy), inaczej null. */
    fun schoolImage(url: String?): String? = url?.takeIf(::isSchoolUrl)

    /** Otwiera link w przeglądarce, jeśli to bezpieczny adres http(s). Zwraca, czy się udało. */
    fun open(context: Context, url: String?): Boolean {
        val uri = webUri(url)
        if (uri == null) {
            Log.w(TAG, "Odrzucono niebezpieczny link")
            return false
        }
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri)
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Brak przeglądarki dla hosta ${uri.host ?: "?"}")
            false
        }
    }

    private const val TAG = "SafeUrls"
}
