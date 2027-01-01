package ayx.viewer.data.models

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Permanent Room record representing a liked video's exact identity and playback info.
 */
@Entity(
    tableName = "liked_videos",
    indices = [
        Index(value = ["sourceId"]),
        Index(value = ["likedAt"]),
    ],
)
data class LikedVideo(
    @PrimaryKey val videoId: String,
    val sourceId: String,
    val originalUrl: String,
    val mediaUrl: String?,
    val thumbnailUrl: String?,
    val title: String?,
    val likedAt: Long,
)
