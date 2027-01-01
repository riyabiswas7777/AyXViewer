package ayx.viewer.data.repository

import ayx.viewer.data.models.VideoSource
import ayx.viewer.security.UrlValidator

/**
 * Centralized repository containing the 14 configured adult short-video sources.
 * All URLs use HTTPS and can be managed from a single location.
 */
object SourceRepository {

    val sources: List<VideoSource> = listOf(
        source("tik_porn", "Tik.Porn", "https://tik.porn/"),
        source("xxxfollow", "XXXFollow", "https://www.xxxfollow.com/"),
        source("nuditok", "NudiTok", "https://nuditok.com/"),
        source("xfree", "XFree", "https://www.xfree.com/"),
        source("porntok", "PornTok", "https://porntok.io/"),
        source("xxxtik", "XXXTik", "https://xxxtik.com/"),
        source("fikfap", "FikFap", "https://fikfap.com/"),
        source("fyptt", "FYPTT", "https://fyptt.to/"),
        source("ogfap", "OGFap", "https://ogfap.com/"),
        source("pin_porn", "Pin.Porn", "https://pin.porn/"),
        source("shorts_xxx", "Shorts.XXX", "https://www.shorts.xxx/"),
        source("reddxxx", "ReddXXX", "https://reddxxx.com/"),
        source("onlyscroll", "OnlyScroll", "https://onlyscroll.com/"),
        source("reelsmunkey", "ReelsMunkey", "https://reelsmunkey.com/"),
    )

    private fun source(id: String, name: String, url: String): VideoSource {
        val safeUrl = UrlValidator.normalizeHttpsUrl(url) ?: url
        return VideoSource(
            id = id,
            name = name,
            url = safeUrl,
            host = UrlValidator.extractHost(safeUrl),
            faviconUrl = UrlValidator.faviconUrlFor(safeUrl),
            isActive = true,
        )
    }

    fun getById(id: String): VideoSource =
        sources.firstOrNull { it.id == id } ?: sources.first()

    /** Matches an arbitrary HTTPS page URL back to one of the 14 sources, or null if custom. */
    fun findForUrl(url: String?): VideoSource? {
        val host = UrlValidator.extractHost(url)
        if (host.isBlank()) return null
        return sources.firstOrNull { src ->
            host == src.host || host.endsWith(".${src.host}")
        }
    }

    fun displayNameForUrl(url: String?): String {
        val matched = findForUrl(url)
        if (matched != null) return matched.name
        val host = UrlValidator.extractHost(url)
        return host.ifBlank { "Web Source" }
    }

    fun filter(query: String): List<VideoSource> {
        val q = query.trim()
        if (q.isEmpty()) return sources
        return sources.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.host.contains(q, ignoreCase = true)
        }
    }
}
