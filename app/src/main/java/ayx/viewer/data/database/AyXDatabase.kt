package ayx.viewer.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import ayx.viewer.data.models.DownloadEntity
import ayx.viewer.data.models.LikedVideo
import ayx.viewer.data.models.PlaybackHistoryEntity
import ayx.viewer.data.models.SourceConfigEntity
import ayx.viewer.data.models.VideoMetadataEntity

@Database(
    entities = [
        VideoMetadataEntity::class,
        LikedVideo::class,
        DownloadEntity::class,
        SourceConfigEntity::class,
        PlaybackHistoryEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AyXDatabase : RoomDatabase() {
    abstract fun videoMetadataDao(): VideoMetadataDao
    abstract fun likedVideoDao(): LikedVideoDao
    abstract fun downloadDao(): DownloadDao
    abstract fun sourceConfigDao(): SourceConfigDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao

    companion object {
        @Volatile
        private var instance: AyXDatabase? = null

        fun getInstance(context: Context): AyXDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AyXDatabase::class.java,
                    "ayx_viewer.db",
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}
