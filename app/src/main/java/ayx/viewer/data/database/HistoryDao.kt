package ayx.viewer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ayx.viewer.data.models.BrowsingHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {

    @Query("SELECT * FROM browsing_history ORDER BY visitedAt DESC")
    fun observeAll(): Flow<List<BrowsingHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BrowsingHistoryEntity)

    @Query("DELETE FROM browsing_history")
    suspend fun deleteAll()
}
