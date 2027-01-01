package ayx.viewer.data.repository

import ayx.viewer.data.database.PlaybackHistoryDao
import ayx.viewer.data.models.PlaybackHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class PlaybackHistoryRepository(private val dao: PlaybackHistoryDao) {

    fun observeRecent(): Flow<List<PlaybackHistoryEntity>> = dao.observeRecent()

    suspend fun getSavedPosition(videoId: String): Long = withContext(Dispatchers.IO) {
        dao.getByVideoId(videoId)?.positionMs ?: 0L
    }

    suspend fun saveProgress(
        videoId: String,
        sourceId: String,
        originalUrl: String,
        mediaUrl: String?,
        thumbnailUrl: String?,
        title: String?,
        positionMs: Long,
        durationMs: Long,
    ) = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext
        dao.upsert(
            PlaybackHistoryEntity(
                videoId = videoId,
                sourceId = sourceId,
                originalUrl = originalUrl,
                mediaUrl = mediaUrl,
                thumbnailUrl = thumbnailUrl,
                title = title,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                lastPlayedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
    }
}
