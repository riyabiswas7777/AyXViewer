package ayx.viewer.data.repository

import ayx.viewer.data.database.VideoMetadataDao
import ayx.viewer.data.models.VideoMetadataEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class VideoRepository(private val dao: VideoMetadataDao) {

    fun observeVideosForSource(sourceId: String): Flow<List<VideoMetadataEntity>> =
        dao.observeBySource(sourceId)

    suspend fun getById(videoId: String): VideoMetadataEntity? = withContext(Dispatchers.IO) {
        dao.getById(videoId)
    }

    suspend fun replaceSourceVideos(sourceId: String, items: List<VideoMetadataEntity>) =
        withContext(Dispatchers.IO) {
            dao.deleteBySource(sourceId)
            if (items.isNotEmpty()) dao.upsertAll(items)
        }

    suspend fun addDirectVideo(item: VideoMetadataEntity) = withContext(Dispatchers.IO) {
        dao.upsert(item)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
    }
}
