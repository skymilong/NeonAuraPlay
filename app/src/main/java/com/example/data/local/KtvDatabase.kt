package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MediaServerEntity::class,
        IndexedMediaEntity::class,
        CachedSongEntity::class,
        QueueItemEntity::class,
        SingerSongStatEntity::class,
        PersonalPlaylistItemEntity::class,
        LocalVideoEntity::class,
        VideoWatchHistoryEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class KtvDatabase : RoomDatabase() {
    abstract fun mediaServerDao(): MediaServerDao
    abstract fun indexedMediaDao(): IndexedMediaDao
    abstract fun cachedSongDao(): CachedSongDao
    abstract fun queueDao(): QueueDao
    abstract fun singerStatsDao(): SingerStatsDao
    abstract fun personalPlaylistDao(): PersonalPlaylistDao
    abstract fun localVideoDao(): LocalVideoDao
    abstract fun videoWatchHistoryDao(): VideoWatchHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: KtvDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `indexed_media` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `serverId` INTEGER NOT NULL,
                        `remotePath` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `parentPath` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `searchText` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_indexed_media_serverId_remotePath` ON `indexed_media` (`serverId`, `remotePath`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_indexed_media_serverId_searchText` ON `indexed_media` (`serverId`, `searchText`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_videos` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `contentUri` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `subtitleUri` TEXT,
                        `addedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_videos_contentUri` ON `local_videos` (`contentUri`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `video_watch_history` (
                        `mediaKey` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subtitle` TEXT NOT NULL,
                        `artworkUrl` TEXT,
                        `streamOrUri` TEXT NOT NULL,
                        `serverId` INTEGER,
                        `remotePath` TEXT,
                        `jellyfinItemId` TEXT,
                        `positionMs` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `playbackSpeed` REAL NOT NULL,
                        `completed` INTEGER NOT NULL,
                        `lastWatchedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`mediaKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_video_watch_history_lastWatchedAt` ON `video_watch_history` (`lastWatchedAt`)"
                )
            }
        }

        fun getInstance(context: Context): KtvDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KtvDatabase::class.java,
                    "neon_ktv_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
