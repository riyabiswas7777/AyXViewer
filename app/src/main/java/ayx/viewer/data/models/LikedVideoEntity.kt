package ayx.viewer.data.models

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "liked_videos",
    indices = [Index(value = ["canonicalUrl"], unique = true)],
)
data class LikedVideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val canonicalUrl: String,
    val originalUrl: String,
    val sourceName: String,
    val title: String,
    val thumbnailPath: String?,
    val likedAt: Long = System.currentTimeMillis(),
)
