package ayx.viewer.data.repository

import ayx.viewer.data.database.LikedVideoDao
import ayx.viewer.data.models.LikedVideo
import ayx.viewer.data.models.VideoIdGenerator
import ayx.viewer.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Source-of-truth interface so Like transactions can be unit-tested cleanly on JVM
 * as well as executed atomically against Room on device.
 */
interface LikedStore {
    fun observeAll(): Flow<List<LikedVideo>>
    fun observeLikedIds(): Flow<Set<String>>
    suspend fun getByVideoId(videoId: String): LikedVideo?
    suspend fun toggleLikeAtomic(video: LikedVideo): Boolean
    suspend fun removeById(videoId: String)
    suspend fun clearAll()
}

class RoomLikedStore(private val dao: LikedVideoDao) : LikedStore {
    override fun observeAll(): Flow<List<LikedVideo>> = dao.observeAll()
    override fun observeLikedIds(): Flow<Set<String>> = dao.observeLikedIds().map { it.toSet() }
    override suspend fun getByVideoId(videoId: String): LikedVideo? = dao.findById(videoId)
    override suspend fun toggleLikeAtomic(video: LikedVideo): Boolean = dao.toggleLikeAtomic(video)
    override suspend fun removeById(videoId: String) = dao.deleteById(videoId)
    override suspend fun clearAll() = dao.deleteAll()
}

class LikedRepository(
    private val store: LikedStore,
) {
    fun observeAll(): Flow<List<LikedVideo>> = store.observeAll()

    fun observeLikedIds(): Flow<Set<String>> = store.observeLikedIds()

    suspend fun getByVideoId(videoId: String): LikedVideo? = withContext(Dispatchers.IO) {
        store.getByVideoId(videoId)
    }

    /**
     * Atomically toggles like for the EXACT permanent videoId.
     * Never shares mutable booleans or relies on feed index.
     * Returns true when saved (liked), false when removed (unliked).
     */
    suspend fun toggleLike(
        videoId: String? = null,
        sourceId: String,
        originalUrl: String,
        mediaUrl: String?,
        thumbnailUrl: String?,
        title: String?,
    ): Boolean = withContext(Dispatchers.IO) {
        val safeOriginal = UrlValidator.normalizeHttpsUrl(originalUrl) ?: return@withContext false
        val safeMedia = mediaUrl?.let { UrlValidator.normalizeHttpsUrl(it) }
        val safeThumb = thumbnailUrl?.let { UrlValidator.normalizeHttpsUrl(it) }
        val stableId = videoId?.takeIf { it.isNotBlank() }
            ?: VideoIdGenerator.create(sourceId, safeOriginal)
        val record = LikedVideo(
            videoId = stableId,
            sourceId = sourceId.ifBlank { "direct" },
            originalUrl = safeOriginal,
            mediaUrl = safeMedia,
            thumbnailUrl = safeThumb,
            title = title?.trim()?.take(180)?.ifBlank { null },
            likedAt = System.currentTimeMillis(),
        )
        store.toggleLikeAtomic(record)
    }

    suspend fun unlike(videoId: String) = withContext(Dispatchers.IO) {
        store.removeById(videoId)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        store.clearAll()
    }
}
