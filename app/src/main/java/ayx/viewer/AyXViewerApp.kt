package ayx.viewer

import android.app.Application
import ayx.viewer.data.database.AyXDatabase
import ayx.viewer.data.repository.DownloadRepository
import ayx.viewer.data.repository.LikedRepository
import ayx.viewer.data.repository.PlaybackHistoryRepository
import ayx.viewer.data.repository.RoomLikedStore
import ayx.viewer.data.repository.SettingsRepository
import ayx.viewer.data.repository.SourceRepository
import ayx.viewer.data.repository.VideoRepository
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

class AppContainer(app: Application) {
    val database: AyXDatabase by lazy { AyXDatabase.getInstance(app) }
    val videoRepository: VideoRepository by lazy { VideoRepository(database.videoMetadataDao()) }
    val likedRepository: LikedRepository by lazy { LikedRepository(RoomLikedStore(database.likedVideoDao())) }
    val downloadRepository: DownloadRepository by lazy { DownloadRepository(app, database.downloadDao()) }
    val sourceRepository: SourceRepository by lazy { SourceRepository(database.sourceConfigDao()) }
    val playbackHistoryRepository: PlaybackHistoryRepository by lazy {
        PlaybackHistoryRepository(database.playbackHistoryDao())
    }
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
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
