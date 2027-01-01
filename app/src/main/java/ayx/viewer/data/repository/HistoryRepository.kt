package ayx.viewer.data.repository

import ayx.viewer.data.database.HistoryDao
import ayx.viewer.data.models.BrowsingHistoryEntity
import ayx.viewer.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class HistoryRepository(
    private val dao: HistoryDao,
) {
    fun observeAll(): Flow<List<BrowsingHistoryEntity>> = dao.observeAll()

    suspend fun recordVisit(
        sourceId: String,
        sourceName: String,
        url: String,
        title: String,
        error: String? = null,
    ) = withContext(Dispatchers.IO) {
        val safeUrl = UrlValidator.normalizeHttpsUrl(url) ?: return@withContext
        dao.upsert(
            BrowsingHistoryEntity(
                sourceId = sourceId,
                sourceName = sourceName,
                lastUrl = safeUrl,
                lastTitle = title.trim().take(160),
                visitedAt = System.currentTimeMillis(),
                lastError = error?.take(200),
            ),
        )
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
    }
}
