package ayx.viewer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import ayx.viewer.data.models.LikedVideo
import kotlinx.coroutines.flow.Flow

@Dao
interface LikedVideoDao {

    @Query("SELECT * FROM liked_videos ORDER BY likedAt DESC")
    fun observeAll(): Flow<List<LikedVideo>>

    @Query("SELECT videoId FROM liked_videos")
    fun observeLikedIds(): Flow<List<String>>

    @Query("SELECT * FROM liked_videos WHERE videoId = :videoId LIMIT 1")
    suspend fun findById(videoId: String): LikedVideo?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LikedVideo)

    @Query("DELETE FROM liked_videos WHERE videoId = :videoId")
    suspend fun deleteById(videoId: String)

    @Query("DELETE FROM liked_videos")
    suspend fun deleteAll()

    /**
     * Atomic Room transaction prevents duplicates and guarantees consistent
     * toggle semantics under rapid taps or concurrent scrolls.
     * Returns true when inserted (liked), false when deleted (unliked).
     */
    @Transaction
    suspend fun toggleLikeAtomic(video: LikedVideo): Boolean {
        val existing = findById(video.videoId)
        return if (existing != null) {
            deleteById(video.videoId)
            false
        } else {
            insert(video)
            true
        }
    }
}
