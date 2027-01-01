package ayx.viewer

import android.app.Application
import ayx.viewer.data.database.AyXDatabase
import ayx.viewer.data.repository.DownloadRepository
import ayx.viewer.data.repository.HistoryRepository
import ayx.viewer.data.repository.LikedRepository
import ayx.viewer.data.repository.SettingsRepository
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

class AppContainer(app: Application) {
    val database: AyXDatabase by lazy { AyXDatabase.getInstance(app) }
    val likedRepository: LikedRepository by lazy { LikedRepository(app, database.likedVideoDao()) }
    val historyRepository: HistoryRepository by lazy { HistoryRepository(database.historyDao()) }
    val downloadRepository: DownloadRepository by lazy { DownloadRepository(app, database.downloadDao()) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(app) }
}

class AyXViewerApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L) // 64 MB thumbnail/favicon cache
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
