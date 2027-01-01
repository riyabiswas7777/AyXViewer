package ayx.viewer.data.models

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "video_metadata",
    indices = [
        Index(value = ["sourceId"]),
        Index(value = ["sortOrder"]),
    ],
)
data class VideoMetadataEntity(
    @PrimaryKey val videoId: String,
    val sourceId: String,
    val sourceName: String,
    val originalUrl: String,
    val mediaUrl: String,
    val thumbnailUrl: String?,
    val title: String?,
    val durationMs: Long = 0L,
    val sortOrder: Int = 0,
    val fetchedAt: Long = System.currentTimeMillis(),
)
