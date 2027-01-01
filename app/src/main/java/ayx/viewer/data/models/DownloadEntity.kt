package ayx.viewer.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey

object DownloadStatus {
    const val PENDING = "PENDING"
    const val RUNNING = "RUNNING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val downloadId: Long,
    val fileName: String,
    val sourceUrl: String,
    val sourceName: String,
    val localPath: String,
    val mimeType: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val progress: Int = 0,
    val status: String = DownloadStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
)
