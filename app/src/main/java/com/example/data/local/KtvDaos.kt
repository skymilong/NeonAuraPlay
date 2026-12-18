package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaServerDao {
    @Query("SELECT * FROM media_servers ORDER BY isActive DESC, createdAt DESC")
    fun observeAll(): Flow<List<MediaServerEntity>>

    @Query("SELECT * FROM media_servers WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveServer(): MediaServerEntity?

    @Query("SELECT * FROM media_servers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MediaServerEntity?

    @Query("SELECT * FROM media_servers ORDER BY isActive DESC, createdAt DESC")
    suspend fun getAll(): List<MediaServerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(server: MediaServerEntity): Long

    @Update
    suspend fun update(server: MediaServerEntity)

    @Query("UPDATE media_servers SET isActive = 0")
    suspend fun clearActiveFlags()

    @Query("UPDATE media_servers SET isActive = 1 WHERE id = :id")
    suspend fun markActive(id: Long)

    @Query("DELETE FROM media_servers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM media_servers")
    suspend fun deleteAll()
}

@Dao
interface IndexedMediaDao {
    @Query("SELECT COUNT(*) FROM indexed_media WHERE serverId = :serverId")
    fun observeCountForServer(serverId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM indexed_media WHERE serverId = :serverId")
    suspend fun getCountForServer(serverId: Long): Int

    @Query(
        """
        SELECT * FROM indexed_media
        WHERE serverId = :serverId
          AND searchText LIKE '%' || :queryLower || '%'
        ORDER BY
            CASE WHEN LOWER(title) LIKE :queryLower || '%' THEN 0 ELSE 1 END ASC,
            title ASC
        LIMIT :limit
        """
    )
    suspend fun searchByServer(serverId: Long, queryLower: String, limit: Int = 150): List<IndexedMediaEntity>

    @Query("SELECT * FROM indexed_media WHERE serverId = :serverId ORDER BY updatedAt DESC, title ASC LIMIT :limit")
    suspend fun getRecentByServer(serverId: Long, limit: Int = 120): List<IndexedMediaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<IndexedMediaEntity>)

    @Query("DELETE FROM indexed_media WHERE serverId = :serverId")
    suspend fun deleteByServer(serverId: Long)
}

@Dao
interface CachedSongDao {
    @Query("SELECT * FROM cached_songs ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CachedSongEntity>>

    @Query("SELECT * FROM cached_songs WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<CachedSongEntity?>

    @Query("SELECT * FROM cached_songs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CachedSongEntity?

    @Query("SELECT * FROM cached_songs WHERE serverId = :serverId AND remotePath = :remotePath LIMIT 1")
    suspend fun getByRemote(serverId: Long, remotePath: String): CachedSongEntity?

    @Query("SELECT * FROM cached_songs WHERE downloadStatus = 'COMPLETED' ORDER BY lastPlayedAt DESC, updatedAt DESC")
    suspend fun getCompleted(): List<CachedSongEntity>

    @Query("SELECT * FROM cached_songs WHERE title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    suspend fun searchLocal(query: String): List<CachedSongEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(song: CachedSongEntity): Long

    @Update
    suspend fun update(song: CachedSongEntity)

    @Query("UPDATE cached_songs SET downloadStatus = :status, downloadProgress = :progress, downloadedBytes = :downloadedBytes, downloadSpeedBytesPerSec = :speed, errorMessage = :error, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateDownloadProgress(
        id: Long,
        status: String,
        progress: Int,
        downloadedBytes: Long,
        speed: Long,
        error: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE cached_songs SET localVideoPath = :videoPath, downloadStatus = 'COMPLETED', downloadProgress = 100, downloadedBytes = :sizeBytes, sizeBytes = :sizeBytes, downloadSpeedBytesPerSec = 0, errorMessage = NULL, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markDownloadCompleted(
        id: Long,
        videoPath: String,
        sizeBytes: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE cached_songs SET localSubtitlePath = :subPath, subtitleFormat = :format, subtitleSource = :source, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSubtitle(
        id: Long,
        subPath: String?,
        format: String?,
        source: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE cached_songs SET subtitleOffsetMs = :offsetMs WHERE id = :id")
    suspend fun updateSubtitleOffset(id: Long, offsetMs: Long)

    @Query("UPDATE cached_songs SET lastPlayedAt = :timestamp WHERE id = :id")
    suspend fun updateLastPlayed(id: Long, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM cached_songs WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface QueueDao {
    @Query(
        """
        SELECT * FROM queue_items
        WHERE status != 'COMPLETED'
        ORDER BY
            CASE WHEN status = 'PLAYING' THEN 0 ELSE 1 END ASC,
            isPinned DESC,
            roundIndex ASC,
            createdAt ASC
        """
    )
    fun observeActiveQueue(): Flow<List<QueueItemEntity>>

    @Query(
        """
        SELECT * FROM queue_items
        WHERE status != 'COMPLETED'
        ORDER BY
            CASE WHEN status = 'PLAYING' THEN 0 ELSE 1 END ASC,
            isPinned DESC,
            roundIndex ASC,
            createdAt ASC
        """
    )
    suspend fun getActiveQueue(): List<QueueItemEntity>

    @Query("SELECT * FROM queue_items WHERE status = 'WAITING' ORDER BY createdAt ASC")
    suspend fun getWaitingByCreatedAt(): List<QueueItemEntity>

    @Query("SELECT * FROM queue_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): QueueItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: QueueItemEntity): Long

    @Update
    suspend fun update(item: QueueItemEntity)

    @Update
    suspend fun updateAll(items: List<QueueItemEntity>)

    @Query("UPDATE queue_items SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("UPDATE queue_items SET isPinned = 1, roundIndex = 0 WHERE id = :id")
    suspend fun pinItem(id: Long)

    @Query("DELETE FROM queue_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM queue_items WHERE status != 'COMPLETED'")
    suspend fun clearActiveQueue()
}

@Dao
interface SingerStatsDao {
    @Query("SELECT * FROM singer_song_stats ORDER BY singCount DESC, lastSungAt DESC")
    fun observeAllStats(): Flow<List<SingerSongStatEntity>>

    @Query("SELECT * FROM singer_song_stats WHERE username = :username ORDER BY singCount DESC, lastSungAt DESC")
    fun observeByUser(username: String): Flow<List<SingerSongStatEntity>>

    @Query("SELECT * FROM singer_song_stats WHERE username = :username AND normalizedKey = :key LIMIT 1")
    suspend fun getByUserAndKey(username: String, key: String): SingerSongStatEntity?

    @Query("SELECT * FROM singer_song_stats WHERE username = :username ORDER BY singCount DESC, lastSungAt DESC")
    suspend fun getByUser(username: String): List<SingerSongStatEntity>

    @Query("SELECT * FROM singer_song_stats ORDER BY singCount DESC, lastSungAt DESC")
    suspend fun getAll(): List<SingerSongStatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stat: SingerSongStatEntity): Long

    @Update
    suspend fun update(stat: SingerSongStatEntity)

    @Query("DELETE FROM singer_song_stats WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PersonalPlaylistDao {
    @Query("SELECT * FROM personal_playlists ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PersonalPlaylistItemEntity>>

    @Query("SELECT * FROM personal_playlists WHERE username = :username ORDER BY createdAt DESC")
    fun observeByUser(username: String): Flow<List<PersonalPlaylistItemEntity>>

    @Query("SELECT * FROM personal_playlists WHERE username = :username ORDER BY createdAt DESC")
    suspend fun getByUser(username: String): List<PersonalPlaylistItemEntity>

    @Query("SELECT * FROM personal_playlists ORDER BY createdAt DESC")
    suspend fun getAll(): List<PersonalPlaylistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: PersonalPlaylistItemEntity): Long

    @Query("DELETE FROM personal_playlists WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface LocalVideoDao {
    @Query("SELECT * FROM local_videos ORDER BY addedAt DESC, title ASC")
    fun observeAll(): Flow<List<LocalVideoEntity>>

    @Query("SELECT * FROM local_videos ORDER BY addedAt DESC, title ASC")
    suspend fun getAll(): List<LocalVideoEntity>

    @Query("SELECT * FROM local_videos WHERE contentUri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): LocalVideoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(video: LocalVideoEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(videos: List<LocalVideoEntity>)

    @Query("UPDATE local_videos SET subtitleUri = :subtitleUri WHERE id = :id")
    suspend fun updateSubtitleUri(id: Long, subtitleUri: String?)

    @Query("DELETE FROM local_videos WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM local_videos")
    suspend fun deleteAll()
}

@Dao
interface VideoWatchHistoryDao {
    @Query("SELECT * FROM video_watch_history ORDER BY lastWatchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 30): Flow<List<VideoWatchHistoryEntity>>

    @Query("SELECT * FROM video_watch_history WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getByKey(mediaKey: String): VideoWatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: VideoWatchHistoryEntity)

    @Query("DELETE FROM video_watch_history WHERE mediaKey = :mediaKey")
    suspend fun deleteByKey(mediaKey: String)

    @Query("DELETE FROM video_watch_history")
    suspend fun deleteAll()
}
