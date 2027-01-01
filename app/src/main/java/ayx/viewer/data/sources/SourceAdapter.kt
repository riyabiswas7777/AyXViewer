package ayx.viewer.data.sources

import ayx.viewer.data.models.VideoMetadataEntity
import ayx.viewer.data.models.VideoIdGenerator
import ayx.viewer.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed class SourceFetchResult {
    data class Success(val items: List<VideoMetadataEntity>) : SourceFetchResult()
    data class Unsupported(val sourceId: String, val sourceName: String, val reason: String) : SourceFetchResult()
    data class Error(val sourceId: String, val sourceName: String, val message: String) : SourceFetchResult()
}

/**
 * Contract implemented by each of the 14 source adapters.
 * Adapters must ONLY consume officially accessible feeds or permitted HTTPS media endpoints.
 * Scraping, bypassing paywalls/access controls, or returning fake videos is strictly forbidden.
 */
interface SourceAdapter {
    val sourceId: String
    val sourceName: String
    val baseUrl: String
    val supportsOfficialFeed: Boolean get() = false

    suspend fun fetchVideos(customFeedUrl: String?, page: Int = 1): SourceFetchResult
}

/**
 * Base adapter implementing safe HTTPS JSON feed fetching when a user provides an official
 * or permitted JSON feed endpoint for a source; otherwise honestly reports Unsupported.
 */
abstract class BaseSourceAdapter(
    override val sourceId: String,
    override val sourceName: String,
    override val baseUrl: String,
) : SourceAdapter {

    override suspend fun fetchVideos(customFeedUrl: String?, page: Int): SourceFetchResult =
        withContext(Dispatchers.IO) {
            val endpoint = customFeedUrl?.takeIf { it.isNotBlank() }
                ?: return@withContext SourceFetchResult.Unsupported(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    reason = "No API key required. Auto feed for $sourceName is not active on the server yet — add a direct HTTPS video URL (.mp4 / .m3u8) or configure a permitted feed URL in Sources.",
                )

            val safeEndpoint = UrlValidator.normalizeHttpsUrl(endpoint)
                ?: return@withContext SourceFetchResult.Error(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    message = "Invalid feed URL. Only HTTPS endpoints are allowed.",
                )

            var httpCode = 0
            val body = runCatching {
                val sep = if (safeEndpoint.contains("?")) "&" else "?"
                val urlWithPage = if (page > 1 && !safeEndpoint.contains("page=")) {
                    "$safeEndpoint${sep}page=$page"
                } else {
                    safeEndpoint
                }
                val conn = (URL(urlWithPage).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    useCaches = false
                    connectTimeout = 8_000
                    readTimeout = 12_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "AyXViewer/1.0")
                }
                try {
                    httpCode = conn.responseCode
                    if (httpCode !in 200..299) {
                        error("HTTP $httpCode")
                    }
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { err ->
                if (httpCode == 404 || httpCode == 501) {
                    return@withContext SourceFetchResult.Unsupported(
                        sourceId = sourceId,
                        sourceName = sourceName,
                        reason = "No API key required. Server feed for $sourceName is not active yet — add a direct HTTPS video URL (.mp4 / .m3u8) or set a feed URL in Sources.",
                    )
                }
                return@withContext SourceFetchResult.Error(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    message = err.message ?: "Failed to reach feed endpoint.",
                )
            }

            val parsed = FeedJsonParser.parse(body, sourceId, sourceName)
            if (parsed.isEmpty()) {
                SourceFetchResult.Error(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    message = "Feed returned no valid HTTPS video items (expected mediaUrl + originalUrl).",
                )
            } else {
                SourceFetchResult.Success(parsed)
            }
        }
}

/**
 * Pure-JVM JSON feed parser supporting either `{ "items": [...] }`, `{ "videos": [...] }`,
 * or a bare JSON array `[...]`. Drops any item missing a valid HTTPS playable media URL.
 */
object FeedJsonParser {

    fun parse(rawJson: String, sourceId: String, sourceName: String): List<VideoMetadataEntity> {
        val arr = runCatching {
            val trimmed = rawJson.trim()
            when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("items")
                        ?: obj.optJSONArray("videos")
                        ?: obj.optJSONArray("data")
                        ?: JSONArray()
                }
                else -> JSONArray()
            }
        }.getOrElse { return emptyList() }

        val now = System.currentTimeMillis()
        val out = ArrayList<VideoMetadataEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val rawMedia = o.optString("mediaUrl").ifBlank { o.optString("video_url") }.ifBlank { o.optString("url") }
            val safeMedia = UrlValidator.normalizeHttpsUrl(rawMedia) ?: continue
            val rawOriginal = o.optString("originalUrl").ifBlank { o.optString("page_url") }.ifBlank { safeMedia }
            val safeOriginal = UrlValidator.normalizeHttpsUrl(rawOriginal) ?: safeMedia
            val rawThumb = o.optString("thumbnailUrl").ifBlank { o.optString("thumbnail") }.ifBlank { o.optString("poster") }
            val safeThumb = rawThumb.takeIf { it.isNotBlank() }?.let { UrlValidator.normalizeHttpsUrl(it) }
            val title = o.optString("title").trim().ifBlank { null }
            val durationMs = o.optLong("durationMs", 0L).takeIf { it > 0L }
                ?: (o.optLong("duration", 0L).coerceAtLeast(0L) * 1000L)
            val videoId = VideoIdGenerator.create(sourceId, safeOriginal)
            out.add(
                VideoMetadataEntity(
                    videoId = videoId,
                    sourceId = sourceId,
                    sourceName = sourceName,
                    originalUrl = safeOriginal,
                    mediaUrl = safeMedia,
                    thumbnailUrl = safeThumb,
                    title = title,
                    durationMs = durationMs,
                    sortOrder = i,
                    fetchedAt = now,
                ),
            )
        }
        return out
    }
}
