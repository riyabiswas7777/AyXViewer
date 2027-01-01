package ayx.viewer.security

import android.net.Uri
import android.webkit.URLUtil
import java.util.Locale

/**
 * Validates and normalizes URLs so only safe HTTPS web URLs load in WebView or Media3.
 * Blocks file://, content://, javascript:, data:, intent://, blob:, and arbitrary custom schemes.
 */
object UrlValidator {

    private val DIRECT_MEDIA_EXTENSIONS = setOf(
        "mp4", "m3u8", "webm", "mkv", "mov", "m4v", "ts",
    )

    private val ALLOWED_DOWNLOAD_EXTENSIONS = DIRECT_MEDIA_EXTENSIONS + setOf(
        "gif", "jpg", "jpeg", "png", "webp",
    )

    /**
     * Upgrades http:// to https:// and rejects non-web or malformed URLs.
     * Returns null if the URL is unsafe or invalid.
     */
    fun normalizeHttpsUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.length > 4096) return null
        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.contains("://") -> return null // Reject non-HTTP(S) schemes
            trimmed.contains(":") && !trimmed.contains("/") -> return null // Reject javascript:, data:, etc.
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> return null
        }
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https") return null
        if (host.isBlank() || !host.contains(".") || host.contains("@")) return null
        return uri.buildUpon().scheme("https").build().toString()
    }

    /** True only when [url] has a valid https scheme and non-empty host. */
    fun isSafeWebUrl(url: String?): Boolean = normalizeHttpsUrl(url) != null

    /** Normalizes a URL for deduplication in Room (strips trailing slash on bare root & fragment). */
    fun canonicalKey(url: String): String {
        val safe = normalizeHttpsUrl(url) ?: return url.trim()
        val uri = Uri.parse(safe)
        val clean = uri.buildUpon().fragment(null).build().toString()
        return if (clean.endsWith("/") && uri.path == "/") clean.dropLast(1) else clean
    }

    /** Extracts a clean lowercase host without leading "www.". */
    fun extractHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val host = runCatching { Uri.parse(url).host }.getOrNull().orEmpty()
        return host.lowercase(Locale.ROOT).removePrefix("www.")
    }

    /** True if the URL path clearly points to a direct playable video stream. */
    fun isDirectVideoUrl(url: String?): Boolean {
        val safe = normalizeHttpsUrl(url) ?: return false
        val path = Uri.parse(safe).path.orEmpty().lowercase(Locale.ROOT)
        val ext = path.substringAfterLast('.', "")
        return ext in DIRECT_MEDIA_EXTENSIONS
    }

    /** Builds a safe HTTPS favicon URL derived from a host. */
    fun faviconUrlFor(url: String): String {
        val host = extractHost(url)
        return if (host.isNotBlank()) "https://$host/favicon.ico" else ""
    }

    /** Guesses a safe sanitized filename for DownloadManager. */
    fun safeFileName(url: String, contentDisposition: String?, mimeType: String?): String {
        val guessed = runCatching { URLUtil.guessFileName(url, contentDisposition, mimeType) }
            .getOrNull()
            .orEmpty()
        val base = guessed
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_', '.')
            .take(80)
        if (base.isBlank()) {
            val ext = when {
                mimeType?.contains("mp4", true) == true -> "mp4"
                mimeType?.contains("webm", true) == true -> "webm"
                mimeType?.contains("mpegurl", true) == true -> "m3u8"
                else -> "mp4"
            }
            return "ayx_media_${System.currentTimeMillis()}.$ext"
        }
        val ext = base.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return if (ext in ALLOWED_DOWNLOAD_EXTENSIONS) base else "$base.mp4"
    }
}
