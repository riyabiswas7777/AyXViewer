package ayx.viewer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ayx.viewer.data.models.VideoMetadataEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoMetadataDao {

    @Query("SELECT * FROM video_metadata WHERE sourceId = :sourceId ORDER BY sortOrder ASC, fetchedAt DESC")
    fun observeBySource(sourceId: String): Flow<List<VideoMetadataEntity>>

    @Query("SELECT * FROM video_metadata WHERE videoId = :videoId LIMIT 1")
    suspend fun getById(videoId: String): VideoMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<VideoMetadataEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: VideoMetadataEntity)

    @Query("DELETE FROM video_metadata WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)

    @Query("DELETE FROM video_metadata")
    suspend fun deleteAll()
}
