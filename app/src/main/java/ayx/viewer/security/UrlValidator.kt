package ayx.viewer.security

import java.net.URI
import java.util.Locale

/**
 * Pure-JVM HTTPS URL validator and normalizer.
 * Upgrades http:// to https:// and rejects non-web or malformed schemes
 * (file://, content://, javascript:, data:, intent://, blob:, etc.).
 */
object UrlValidator {

    private val DIRECT_MEDIA_EXTENSIONS = setOf(
        "mp4", "m3u8", "webm", "mkv", "mov", "m4v", "ts",
    )

    private val ALLOWED_DOWNLOAD_EXTENSIONS = DIRECT_MEDIA_EXTENSIONS + setOf(
        "gif", "jpg", "jpeg", "png", "webp",
    )

    fun normalizeHttpsUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.length > 4096) return null
        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.contains("://") -> return null
            trimmed.contains(":") && !trimmed.contains("/") -> return null
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> return null
        }
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https") return null
        if (host.isBlank() || !host.contains(".") || uri.userInfo != null) return null
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        val pathPart = uri.rawPath.orEmpty()
        val queryPart = uri.rawQuery?.let { "?$it" }.orEmpty()
        val fragPart = uri.rawFragment?.let { "#$it" }.orEmpty()
        return "https://$host$portPart$pathPart$queryPart$fragPart"
    }

    fun isSafeWebUrl(url: String?): Boolean = normalizeHttpsUrl(url) != null

    /** Canonical deduplication key: HTTPS scheme, lowercase host, fragment removed, bare trailing slash stripped. */
    fun canonicalKey(url: String): String {
        val safe = normalizeHttpsUrl(url) ?: return url.trim()
        val uri = runCatching { URI(safe) }.getOrNull() ?: return safe
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty().removePrefix("www.")
        val portPart = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
        val rawPath = uri.rawPath.orEmpty().let { p ->
            if (p.length > 1 && p.endsWith("/")) p.dropLast(1) else if (p == "/") "" else p
        }
        val queryPart = uri.rawQuery?.let { "?$it" }.orEmpty()
        return "https://$host$portPart$rawPath$queryPart"
    }

    fun extractHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val safe = normalizeHttpsUrl(url) ?: return ""
        val host = runCatching { URI(safe).host }.getOrNull().orEmpty()
        return host.lowercase(Locale.ROOT).removePrefix("www.")
    }

    /**
     * Strict same-site navigation guard for the in-app WebView:
     * keeps browsing locked to the selected source domain and its subdomains,
     * blocking cross-domain redirect hijacks (e.g. betting/spam landing pages).
     */
    fun isSameRootDomain(url: String?, allowedHost: String): Boolean {
        val targetHost = extractHost(url)
        val root = allowedHost.lowercase(Locale.ROOT).removePrefix("www.").trimEnd('.')
        if (targetHost.isBlank() || root.isBlank()) return false
        return targetHost == root || targetHost.endsWith(".$root")
    }

    fun isDirectVideoUrl(url: String?): Boolean {
        val safe = normalizeHttpsUrl(url) ?: return false
        val path = runCatching { URI(safe).rawPath }.getOrNull().orEmpty().lowercase(Locale.ROOT)
        val ext = path.substringAfterLast('.', "")
        return ext in DIRECT_MEDIA_EXTENSIONS
    }

    fun faviconUrlFor(url: String): String {
        val host = extractHost(url)
        return if (host.isNotBlank()) "https://$host/favicon.ico" else ""
    }

    fun safeFileName(url: String, contentDisposition: String?, mimeType: String?): String {
        val fromDisp = contentDisposition
            ?.let { Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
        val fromUrl = runCatching { URI(url).rawPath?.substringAfterLast('/') }.getOrNull()
        val raw = fromDisp?.takeIf { it.isNotBlank() } ?: fromUrl.orEmpty()
        val base = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_', '.').take(80)
        if (base.isBlank()) {
            val ext = when {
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
