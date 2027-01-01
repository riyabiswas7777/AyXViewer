package ayx.viewer.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "browsing_history")
data class BrowsingHistoryEntity(
    @PrimaryKey val sourceId: String,
    val sourceName: String,
    val lastUrl: String,
    val lastTitle: String,
    val visitedAt: Long = System.currentTimeMillis(),
    val lastError: String? = null,
)
