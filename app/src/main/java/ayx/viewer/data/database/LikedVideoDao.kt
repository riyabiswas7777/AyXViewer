package ayx.viewer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ayx.viewer.data.models.LikedVideoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LikedVideoDao {

    @Query("SELECT * FROM liked_videos ORDER BY likedAt DESC")
    fun observeAll(): Flow<List<LikedVideoEntity>>

    @Query("SELECT canonicalUrl FROM liked_videos")
    fun observeCanonicalUrls(): Flow<List<String>>

    @Query("SELECT * FROM liked_videos WHERE canonicalUrl = :canonicalUrl LIMIT 1")
    suspend fun findByCanonicalUrl(canonicalUrl: String): LikedVideoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LikedVideoEntity): Long

    @Query("DELETE FROM liked_videos WHERE canonicalUrl = :canonicalUrl")
    suspend fun deleteByCanonicalUrl(canonicalUrl: String)

    @Query("DELETE FROM liked_videos WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM liked_videos")
    suspend fun deleteAll()
}
