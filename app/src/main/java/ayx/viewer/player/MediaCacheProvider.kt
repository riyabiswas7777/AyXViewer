package ayx.viewer.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import ayx.viewer.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared LRU HTTP media cache (256 MB cap) for instant start and bounded lookahead.
 * Only preloads a small 1.5 MB head chunk of the single next video — never unlimited.
 */
@OptIn(UnstableApi::class)
object MediaCacheProvider {

    private const val MAX_CACHE_BYTES = 256L * 1024L * 1024L
    private const val PREFETCH_HEAD_BYTES = 1_536L * 1024L // 1.5 MB fast-start head

    @Volatile
    private var cache: SimpleCache? = null

    @Volatile
    private var dbProvider: StandaloneDatabaseProvider? = null

    fun getCache(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: run {
                val dir = File(context.applicationContext.cacheDir, "media_cache").apply { mkdirs() }
                val db = dbProvider ?: StandaloneDatabaseProvider(context.applicationContext).also { dbProvider = it }
                SimpleCache(dir, LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES), db).also { cache = it }
            }
        }
    }

    fun cacheDataSourceFactory(context: Context): CacheDataSource.Factory {
        val upstream = DefaultHttpDataSource.Factory()
            .setUserAgent("AyXViewer/1.0")
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(12_000)
            .setAllowCrossProtocolRedirects(false)
        return CacheDataSource.Factory()
            .setCache(getCache(context))
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** Bounded prefetch for ONLY the next video's initial chunk on Dispatchers.IO. */
    suspend fun prefetchNextHead(context: Context, rawUrl: String?) = withContext(Dispatchers.IO) {
        val safeUrl = UrlValidator.normalizeHttpsUrl(rawUrl) ?: return@withContext
        // Skip HLS playlists from raw byte-range prefetch to avoid wasting bandwidth
        if (safeUrl.contains(".m3u8", ignoreCase = true)) return@withContext
        runCatching {
            val ds = cacheDataSourceFactory(context).createDataSource()
            val spec = DataSpec(Uri.parse(safeUrl), 0L, PREFETCH_HEAD_BYTES)
            CacheWriter(ds, spec, null, null).cache()
        }
    }

    fun clearDiskCache(context: Context) {
        synchronized(this) {
            runCatching {
                cache?.release()
                cache = null
                File(context.applicationContext.cacheDir, "media_cache").deleteRecursively()
            }
        }
    }
}
