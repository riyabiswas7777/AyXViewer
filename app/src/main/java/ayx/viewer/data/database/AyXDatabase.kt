package ayx.viewer.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import ayx.viewer.data.models.BrowsingHistoryEntity
import ayx.viewer.data.models.DownloadEntity
import ayx.viewer.data.models.LikedVideoEntity

@Database(
    entities = [
        LikedVideoEntity::class,
        BrowsingHistoryEntity::class,
        DownloadEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AyXDatabase : RoomDatabase() {
    abstract fun likedVideoDao(): LikedVideoDao
    abstract fun historyDao(): HistoryDao
    abstract fun downloadDao(): DownloadDao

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
