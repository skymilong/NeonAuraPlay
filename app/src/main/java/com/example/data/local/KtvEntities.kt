package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.DownloadStatus
import com.example.data.model.ProtocolMode
import com.example.data.model.QueueItemStatus

@Entity(tableName = "media_servers")
data class MediaServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val baseUrl: String,
    val webDavPath: String = "/dav",
    val rootFolder: String = "/",
    val username: String = "",
    val password: String = "",
    val token: String = "",
    val protocolMode: String = ProtocolMode.OPENLIST_AUTO.name,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "indexed_media",
    indices = [
        Index(value = ["serverId", "remotePath"], unique = true),
        Index(value = ["serverId", "searchText"])
    ]
)
data class IndexedMediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serverId: Long,
    val remotePath: String,
    val name: String,
    val parentPath: String,
    val sizeBytes: Long = 0L,
    val title: String,
    val artist: String,
    val searchText: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_songs",
    indices = [Index(value = ["serverId", "remotePath"], unique = true)]
)
data class CachedSongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serverId: Long,
    val remotePath: String,
    val fileName: String,
    val title: String,
    val artist: String,
    val sizeBytes: Long = 0L,
    val localVideoPath: String? = null,
    val localSubtitlePath: String? = null,
    val subtitleFormat: String? = null,
    val subtitleSource: String? = null,
    val subtitleOffsetMs: Long = 0L,
    val downloadStatus: String = DownloadStatus.NOT_CACHED.name,
    val downloadProgress: Int = 0,
    val downloadedBytes: Long = 0L,
    val downloadSpeedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
    val lastPlayedAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "queue_items")
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cachedSongId: Long,
    val serverId: Long,
    val remotePath: String,
    val title: String,
    val artist: String,
    val orderedBy: String = "房主",
    val roundIndex: Int = 1,
    val isPinned: Boolean = false,
    val status: String = QueueItemStatus.WAITING.name,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "singer_song_stats",
    indices = [Index(value = ["username", "normalizedKey"], unique = true)]
)
data class SingerSongStatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val normalizedKey: String,
    val title: String,
    val artist: String,
    val lastRemotePath: String? = null,
    val lastServerId: Long? = null,
    val singCount: Int = 1,
    val lastSungAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "personal_playlists")
data class PersonalPlaylistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val title: String,
    val artist: String = "",
    val note: String = "",
    val preferredRemotePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "local_videos",
    indices = [Index(value = ["contentUri"], unique = true)]
)
data class LocalVideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contentUri: String,
    val title: String,
    val folderName: String = "本地导入",
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val subtitleUri: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "video_watch_history",
    indices = [Index(value = ["lastWatchedAt"])]
)
data class VideoWatchHistoryEntity(
    @PrimaryKey val mediaKey: String,
    val sourceType: String, // JELLYFIN | OPENLIST | LOCAL
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val streamOrUri: String = "",
    val serverId: Long? = null,
    val remotePath: String? = null,
    val jellyfinItemId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val completed: Boolean = false,
    val lastWatchedAt: Long = System.currentTimeMillis()
)
