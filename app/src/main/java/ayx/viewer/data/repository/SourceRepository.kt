package ayx.viewer.data.repository

import ayx.viewer.data.database.SourceConfigDao
import ayx.viewer.data.models.SourceConfigEntity
import ayx.viewer.data.sources.adapters.SourceAdapterRegistry
import ayx.viewer.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class SourceRepository(private val dao: SourceConfigDao) {

    val allStaticConfigs: List<SourceConfigEntity> =
        SourceAdapterRegistry.adapters.mapIndexed { idx, adapter ->
            SourceConfigEntity(
                sourceId = adapter.sourceId,
                name = adapter.sourceName,
                baseUrl = adapter.baseUrl,
                host = UrlValidator.extractHost(adapter.baseUrl),
                faviconUrl = UrlValidator.faviconUrlFor(adapter.baseUrl),
                apiEndpointUrl = null,
                isEnabled = true,
                isDefault = idx == 0,
                supportsOfficialFeed = adapter.supportsOfficialFeed,
            )
        }

    fun observeSources(): Flow<List<SourceConfigEntity>> = dao.observeAll()

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val keepIds = allStaticConfigs.map { it.sourceId }
        dao.deleteExcept(keepIds)
        dao.insertAllIgnore(allStaticConfigs)
    }

    suspend fun getById(sourceId: String): SourceConfigEntity? = withContext(Dispatchers.IO) {
        dao.getById(sourceId)
    }

    suspend fun setDefaultSource(sourceId: String) = withContext(Dispatchers.IO) {
        dao.setDefaultSource(sourceId)
    }

    suspend fun setApiEndpoint(sourceId: String, rawUrl: String?): Boolean = withContext(Dispatchers.IO) {
        if (rawUrl.isNullOrBlank()) {
            dao.updateEndpoint(sourceId, null, false)
            return@withContext true
        }
        val safe = UrlValidator.normalizeHttpsUrl(rawUrl) ?: return@withContext false
        dao.updateEndpoint(sourceId, safe, true)
        true
    }

    suspend fun recordVisit(sourceId: String, error: String?) = withContext(Dispatchers.IO) {
        dao.updateVisit(sourceId, System.currentTimeMillis(), error?.take(200))
    }

    suspend fun clearHistoryMeta() = withContext(Dispatchers.IO) {
        dao.clearHistoryMeta()
    }

    companion object {
        fun nameFor(sourceId: String): String =
            SourceAdapterRegistry.getById(sourceId)?.sourceName
                ?: if (sourceId == "direct") "Direct Stream" else sourceId
    }
}
