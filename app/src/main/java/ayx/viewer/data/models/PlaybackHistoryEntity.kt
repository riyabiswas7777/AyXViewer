package ayx.viewer.data.models

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "playback_history",
    indices = [Index(value = ["lastPlayedAt"])],
)
data class PlaybackHistoryEntity(
    @PrimaryKey val videoId: String,
    val sourceId: String,
    val originalUrl: String,
    val mediaUrl: String?,
    val thumbnailUrl: String?,
    val title: String?,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastPlayedAt: Long = System.currentTimeMillis(),
)
