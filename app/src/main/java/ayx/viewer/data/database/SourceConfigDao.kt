package ayx.viewer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import ayx.viewer.data.models.SourceConfigEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceConfigDao {

    @Query("SELECT * FROM source_configs ORDER BY rowid ASC")
    fun observeAll(): Flow<List<SourceConfigEntity>>

    @Query("SELECT * FROM source_configs WHERE sourceId = :sourceId LIMIT 1")
    suspend fun getById(sourceId: String): SourceConfigEntity?

    @Query("SELECT COUNT(*) FROM source_configs")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<SourceConfigEntity>)

    @Query("DELETE FROM source_configs WHERE sourceId NOT IN (:keepIds)")
    suspend fun deleteExcept(keepIds: List<String>)

    @Query("UPDATE source_configs SET apiEndpointUrl = :endpointUrl, supportsOfficialFeed = :hasFeed, lastError = NULL WHERE sourceId = :sourceId")
    suspend fun updateEndpoint(sourceId: String, endpointUrl: String?, hasFeed: Boolean)

    @Query("UPDATE source_configs SET lastVisitedAt = :visitedAt, lastError = :error WHERE sourceId = :sourceId")
    suspend fun updateVisit(sourceId: String, visitedAt: Long, error: String?)

    @Query("UPDATE source_configs SET isDefault = 0")
    suspend fun clearDefault()

    @Query("UPDATE source_configs SET isDefault = 1 WHERE sourceId = :sourceId")
    suspend fun markDefault(sourceId: String)

    @Transaction
    suspend fun setDefaultSource(sourceId: String) {
        clearDefault()
        markDefault(sourceId)
    }

    @Query("UPDATE source_configs SET lastVisitedAt = 0, lastError = NULL")
    suspend fun clearHistoryMeta()
}
