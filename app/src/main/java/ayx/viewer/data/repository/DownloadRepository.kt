package ayx.viewer.data.repository

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import ayx.viewer.data.database.DownloadDao
import ayx.viewer.data.models.DownloadEntity
import ayx.viewer.data.models.DownloadStatus
import ayx.viewer.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadDao,
) {
    private val manager: DownloadManager?
        get() = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    fun observeAll(): Flow<List<DownloadEntity>> = dao.observeAll()

    /**
     * Enqueues a permitted HTTPS media download via Android DownloadManager.
     * Saves into app-specific external Downloads directory so no broad storage permission is needed.
     */
    suspend fun enqueueDownload(
        url: String,
        contentDisposition: String?,
        mimeType: String?,
        sourceName: String,
    ): Result<DownloadEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = UrlValidator.normalizeHttpsUrl(url)
                ?: throw IllegalArgumentException("Only valid HTTPS downloads are permitted.")
            val dm = manager ?: throw IllegalStateException("DownloadManager unavailable.")
            val fileName = UrlValidator.safeFileName(safeUrl, contentDisposition, mimeType)
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "video/mp4"

            val request = DownloadManager.Request(Uri.parse(safeUrl)).apply {
                setTitle(fileName)
                setDescription("Downloading from $sourceName")
                setMimeType(resolvedMime)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalFilesDir(
                    context,
                    Environment.DIRECTORY_DOWNLOADS,
                    fileName,
                )
            }

            val id = dm.enqueue(request)
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            val localFile = if (dir != null) File(dir, fileName) else File(context.filesDir, fileName)
            val entity = DownloadEntity(
                downloadId = id,
                fileName = fileName,
                sourceUrl = safeUrl,
                sourceName = sourceName.ifBlank { UrlValidator.extractHost(safeUrl).ifBlank { "Media" } },
                localPath = localFile.absolutePath,
                mimeType = resolvedMime,
                status = DownloadStatus.PENDING,
                createdAt = System.currentTimeMillis(),
            )
            dao.upsert(entity)
            entity
        }
    }

    /** Polls active DownloadManager tasks and updates Room progress. Returns true while active tasks remain. */
    suspend fun refreshActiveProgress(): Boolean = withContext(Dispatchers.IO) {
        val dm = manager ?: return@withContext false
        val active = dao.getActive()
        if (active.isEmpty()) return@withContext false
        var stillActive = false
        for (item in active) {
            val query = DownloadManager.Query().setFilterById(item.downloadId)
            val cursor = runCatching { dm.query(query) }.getOrNull()
            if (cursor == null) {
                dao.updateProgress(item.downloadId, item.downloadedBytes, item.totalBytes, item.progress, DownloadStatus.FAILED)
                continue
            }
            cursor.use { c ->
                if (!c.moveToFirst()) {
                    dao.updateProgress(item.downloadId, item.downloadedBytes, item.totalBytes, item.progress, DownloadStatus.FAILED)
                    return@use
                }
                val statusCode = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val downloaded = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val progress = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                val mappedStatus = when (statusCode) {
                    DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.COMPLETED
                    DownloadManager.STATUS_FAILED -> DownloadStatus.FAILED
                    DownloadManager.STATUS_PAUSED -> {
                        stillActive = true
                        DownloadStatus.PAUSED
                    }
                    DownloadManager.STATUS_RUNNING -> {
                        stillActive = true
                        DownloadStatus.RUNNING
                    }
                    else -> {
                        stillActive = true
                        DownloadStatus.PENDING
                    }
                }
                dao.updateProgress(
                    id = item.downloadId,
                    downloaded = downloaded.coerceAtLeast(0L),
                    total = total,
                    progress = if (mappedStatus == DownloadStatus.COMPLETED) 100 else progress,
                    status = mappedStatus,
                )
            }
        }
        stillActive
    }

    /** Opens a completed download via FileProvider in a compatible media viewer. */
    fun openDownload(item: DownloadEntity): Result<Unit> = runCatching {
        val file = File(item.localPath)
        if (!file.exists()) {
            throw IllegalStateException("File no longer exists on device.")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun deleteDownload(item: DownloadEntity) = withContext(Dispatchers.IO) {
        runCatching { manager?.remove(item.downloadId) }
        runCatching { File(item.localPath).takeIf { it.exists() }?.delete() }
        dao.deleteById(item.downloadId)
    }

    suspend fun clearAllDownloads() = withContext(Dispatchers.IO) {
        dao.deleteAll()
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (dir != null && dir.exists()) {
            runCatching { dir.listFiles()?.forEach { it.delete() } }
        }
    }
}
