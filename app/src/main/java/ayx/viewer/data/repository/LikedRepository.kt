package ayx.viewer.data.repository

import android.content.Context
import android.graphics.Bitmap
import ayx.viewer.data.database.LikedVideoDao
import ayx.viewer.data.models.LikedVideoEntity
import ayx.viewer.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class LikedRepository(
    private val context: Context,
    private val dao: LikedVideoDao,
) {
    fun observeAll(): Flow<List<LikedVideoEntity>> = dao.observeAll()

    fun observeLikedKeys(): Flow<Set<String>> =
        dao.observeCanonicalUrls().map { it.toSet() }

    /**
     * Toggles like status for the exact original URL.
     * Returns true when newly saved, false when removed (unliked).
     */
    suspend fun toggleLike(
        originalUrl: String,
        sourceName: String,
        title: String,
        thumbnailBitmap: Bitmap?,
    ): Boolean = withContext(Dispatchers.IO) {
        val safeUrl = UrlValidator.normalizeHttpsUrl(originalUrl) ?: return@withContext false
        val key = UrlValidator.canonicalKey(safeUrl)
        val existing = dao.findByCanonicalUrl(key)
        if (existing != null) {
            dao.deleteByCanonicalUrl(key)
            existing.thumbnailPath?.let { path ->
                runCatching { File(path).takeIf { it.isFile }?.delete() }
            }
            false
        } else {
            val savedThumb = thumbnailBitmap?.let { saveThumbnail(key, it) }
            val cleanTitle = title.trim().ifBlank { sourceName }
            dao.insert(
                LikedVideoEntity(
                    canonicalUrl = key,
                    originalUrl = safeUrl,
                    sourceName = sourceName.ifBlank { SourceRepository.displayNameForUrl(safeUrl) },
                    title = cleanTitle.take(180),
                    thumbnailPath = savedThumb,
                    likedAt = System.currentTimeMillis(),
                ),
            )
            true
        }
    }

    suspend fun removeById(item: LikedVideoEntity) = withContext(Dispatchers.IO) {
        dao.deleteById(item.id)
        item.thumbnailPath?.let { path ->
            runCatching { File(path).takeIf { it.isFile }?.delete() }
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
        clearSavedThumbnails()
    }

    fun clearSavedThumbnails() {
        val dir = File(context.cacheDir, "thumbnails")
        if (dir.exists()) runCatching { dir.deleteRecursively() }
    }

    private fun saveThumbnail(key: String, bitmap: Bitmap): String? {
        return runCatching {
            val dir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(key.toByteArray())
                .take(12)
                .joinToString("") { "%02x".format(it) }
            val outFile = File(dir, "thumb_$hash.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, fos)
            }
            outFile.absolutePath
        }.getOrNull()
    }
}
