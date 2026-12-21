package com.example.data.settings

import com.example.data.model.AppTab
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinTrack
import com.example.data.model.MusicPlayMode
import com.example.data.model.VideoSourceTab
import org.json.JSONArray
import org.json.JSONObject

data class PersistedAudiobookWindow(
    val albumId: String,
    val albumTitle: String,
    val totalEpisodes: Int,
    val windowStartIndex: Int,
    val windowEndIndex: Int
)

data class PersistedLibrarySnapshot(
    val queue: List<JellyfinTrack> = emptyList(),
    val currentIndex: Int = -1,
    val playMode: MusicPlayMode = MusicPlayMode.LOOP_ALL,
    val playbackSpeed: Float = 1.0f,
    val savedPositionMs: Long = 0L,
    val audiobookWindow: PersistedAudiobookWindow? = null
)

data class PersistedAppSessionState(
    val accountKey: String = "",
    val selectedTab: AppTab = AppTab.DISCOVER,
    val musicLibrarySectionName: String = "ALBUMS",
    val selectedMusicLibraryId: String? = null,
    val videoSourceTab: VideoSourceTab = VideoSourceTab.JELLYFIN,
    val selectedVideoLibraryId: String? = null,
    val librarySnapshots: Map<String, PersistedLibrarySnapshot> = emptyMap(),
    val updatedAtMs: Long = 0L
)

/**
 * Durable JSON codec for persisting and restoring full app navigation & per-library
 * playback session state across app restarts and process death:
 * - Active page/tab, Music Library sub-section, active Jellyfin music/audiobook/video library
 * - Independent per-library playback queues, current track index, playback progress,
 *   play mode, speed, and audiobook sliding window metadata
 */
object AppSessionStateStore {

    private const val SCHEMA_VERSION = 1
    private const val MAX_PERSISTED_QUEUE_ITEMS = 250

    fun decode(rawJson: String?): PersistedAppSessionState? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            val tabName = root.optString("selectedTab", AppTab.DISCOVER.name)
            val selectedTab = AppTab.entries.firstOrNull { it.name == tabName }
                ?.takeUnless { it == AppTab.AI_AGENT || it == AppTab.QUEUE }
                ?: AppTab.DISCOVER

            val sectionName = root.optString("musicLibrarySection", "ALBUMS").ifBlank { "ALBUMS" }
            val selectedMusicLibId = root.optString("selectedMusicLibraryId", "").trim().ifEmpty { null }

            val videoSourceName = root.optString("videoSourceTab", VideoSourceTab.JELLYFIN.name)
            val videoSourceTab = VideoSourceTab.entries.firstOrNull { it.name == videoSourceName }
                ?: VideoSourceTab.JELLYFIN
            val selectedVideoLibId = root.optString("selectedVideoLibraryId", "").trim().ifEmpty { null }

            val snapshotsObj = root.optJSONObject("librarySnapshots")
            val snapshots = LinkedHashMap<String, PersistedLibrarySnapshot>()
            if (snapshotsObj != null) {
                val keys = snapshotsObj.keys()
                while (keys.hasNext()) {
                    val libKey = keys.next()
                    val snapObj = snapshotsObj.optJSONObject(libKey) ?: continue
                    val tracksArr = snapObj.optJSONArray("queue")
                    val tracks = buildList {
                        if (tracksArr != null) {
                            for (i in 0 until tracksArr.length()) {
                                val t = tracksArr.optJSONObject(i) ?: continue
                                val id = t.optString("id", "").trim()
                                if (id.isEmpty()) continue
                                add(
                                    JellyfinTrack(
                                        id = id,
                                        title = t.optString("title", "未知曲目"),
                                        artist = t.optString("artist", "未知歌手"),
                                        album = t.optString("album", ""),
                                        albumId = t.optString("albumId", "").ifBlank { null },
                                        durationMs = t.optLong("durationMs", 0L).coerceAtLeast(0L),
                                        imageUrl = t.optString("imageUrl", "").ifBlank { null },
                                        streamUrl = t.optString("streamUrl", ""),
                                        authHeader = t.optString("authHeader", ""),
                                        container = t.optString("container", "").ifBlank { null },
                                        hasLyrics = t.optBoolean("hasLyrics", false),
                                        itemType = t.optString("itemType", "Audio").ifBlank { "Audio" },
                                        isFavorite = t.optBoolean("isFavorite", false),
                                        playCount = t.optInt("playCount", 0),
                                        playbackPositionMs = t.optLong("playbackPositionMs", 0L).coerceAtLeast(0L),
                                        overview = t.optString("overview", "")
                                    )
                                )
                            }
                        }
                    }
                    val rawIdx = snapObj.optInt("currentIndex", -1)
                    val safeIdx = if (tracks.isEmpty()) -1 else rawIdx.coerceIn(0, tracks.lastIndex)
                    val modeName = snapObj.optString("playMode", MusicPlayMode.LOOP_ALL.name)
                    val playMode = MusicPlayMode.entries.firstOrNull { it.name == modeName }
                        ?: MusicPlayMode.LOOP_ALL
                    val speed = snapObj.optDouble("playbackSpeed", 1.0).toFloat().coerceIn(0.5f, 3.0f)
                    val savedPos = snapObj.optLong("savedPositionMs", 0L).coerceAtLeast(0L)
                    val winObj = snapObj.optJSONObject("audiobookWindow")
                    val abWin = if (winObj != null) {
                        val albumId = winObj.optString("albumId", "").trim()
                        if (albumId.isNotEmpty()) {
                            PersistedAudiobookWindow(
                                albumId = albumId,
                                albumTitle = winObj.optString("albumTitle", ""),
                                totalEpisodes = winObj.optInt("totalEpisodes", 0).coerceAtLeast(0),
                                windowStartIndex = winObj.optInt("windowStartIndex", 0).coerceAtLeast(0),
                                windowEndIndex = winObj.optInt("windowEndIndex", 0).coerceAtLeast(0)
                            )
                        } else null
                    } else null

                    snapshots[libKey] = PersistedLibrarySnapshot(
                        queue = tracks,
                        currentIndex = safeIdx,
                        playMode = playMode,
                        playbackSpeed = speed,
                        savedPositionMs = savedPos,
                        audiobookWindow = abWin
                    )
                }
            }

            PersistedAppSessionState(
                accountKey = root.optString("accountKey", ""),
                selectedTab = selectedTab,
                musicLibrarySectionName = sectionName,
                selectedMusicLibraryId = selectedMusicLibId,
                videoSourceTab = videoSourceTab,
                selectedVideoLibraryId = selectedVideoLibId,
                librarySnapshots = snapshots,
                updatedAtMs = root.optLong("updatedAtMs", 0L)
            )
        }.getOrNull()
    }

    fun encode(state: PersistedAppSessionState): String {
        val root = JSONObject()
        root.put("version", SCHEMA_VERSION)
        root.put("accountKey", state.accountKey)
        root.put("selectedTab", state.selectedTab.name)
        root.put("musicLibrarySection", state.musicLibrarySectionName)
        root.put("selectedMusicLibraryId", state.selectedMusicLibraryId.orEmpty())
        root.put("videoSourceTab", state.videoSourceTab.name)
        root.put("selectedVideoLibraryId", state.selectedVideoLibraryId.orEmpty())
        root.put("updatedAtMs", state.updatedAtMs)

        val snapshotsObj = JSONObject()
        state.librarySnapshots.forEach { (libKey, snap) ->
            val trimmed = trimQueueForStorage(snap)
            val snapObj = JSONObject()
            val tracksArr = JSONArray()
            trimmed.queue.forEach { track ->
                tracksArr.put(
                    JSONObject().apply {
                        put("id", track.id)
                        put("title", track.title)
                        put("artist", track.artist)
                        put("album", track.album)
                        put("albumId", track.albumId.orEmpty())
                        put("durationMs", track.durationMs)
                        put("imageUrl", track.imageUrl.orEmpty())
                        put("streamUrl", track.streamUrl)
                        put("authHeader", track.authHeader)
                        put("container", track.container.orEmpty())
                        put("hasLyrics", track.hasLyrics)
                        put("itemType", track.itemType)
                        put("isFavorite", track.isFavorite)
                        put("playCount", track.playCount)
                        put("playbackPositionMs", track.playbackPositionMs)
                        put("overview", track.overview.take(240))
                    }
                )
            }
            snapObj.put("queue", tracksArr)
            snapObj.put("currentIndex", trimmed.currentIndex)
            snapObj.put("playMode", trimmed.playMode.name)
            snapObj.put("playbackSpeed", trimmed.playbackSpeed.toDouble())
            snapObj.put("savedPositionMs", trimmed.savedPositionMs.coerceAtLeast(0L))
            trimmed.audiobookWindow?.let { win ->
                snapObj.put(
                    "audiobookWindow",
                    JSONObject().apply {
                        put("albumId", win.albumId)
                        put("albumTitle", win.albumTitle)
                        put("totalEpisodes", win.totalEpisodes)
                        put("windowStartIndex", win.windowStartIndex)
                        put("windowEndIndex", win.windowEndIndex)
                    }
                )
            }
            snapshotsObj.put(libKey, snapObj)
        }
        root.put("librarySnapshots", snapshotsObj)
        return root.toString()
    }

    /**
     * Checks whether a persisted session's Jellyfin account matches the current config
     * (supporting canonical userId and legacy username aliases).
     */
    fun matchesAccount(savedAccountKey: String, config: JellyfinConfig): Boolean {
        if (savedAccountKey.isBlank()) return false
        if (!config.isConfigured) return false
        val aliases = LocalFavoritesStore.accountKeyAliases(config)
        return savedAccountKey in aliases
    }

    /**
     * Caps huge queues (e.g. 4000-episode audiobooks) to a compact window centered around
     * [PersistedLibrarySnapshot.currentIndex], adjusting [audiobookWindow] offsets accordingly
     * so seamless forward/backward loading continues accurately after restart.
     */
    internal fun trimQueueForStorage(snap: PersistedLibrarySnapshot): PersistedLibrarySnapshot {
        val q = snap.queue
        if (q.size <= MAX_PERSISTED_QUEUE_ITEMS) return snap
        val safeIdx = snap.currentIndex.coerceIn(0, q.lastIndex)
        val halfBefore = 50
        val start = (safeIdx - halfBefore).coerceAtLeast(0)
        val endExclusive = (start + MAX_PERSISTED_QUEUE_ITEMS).coerceAtMost(q.size)
        val adjustedStart = (endExclusive - MAX_PERSISTED_QUEUE_ITEMS).coerceAtLeast(0)
        val sliced = q.subList(adjustedStart, endExclusive)
        val newIdx = (safeIdx - adjustedStart).coerceIn(0, sliced.lastIndex)
        val adjustedWin = snap.audiobookWindow?.let { win ->
            val newWinStart = win.windowStartIndex + adjustedStart
            val newWinEnd = (newWinStart + sliced.size).coerceAtMost(maxOf(win.totalEpisodes, newWinStart + sliced.size))
            win.copy(
                windowStartIndex = newWinStart,
                windowEndIndex = newWinEnd
            )
        }
        return snap.copy(
            queue = sliced,
            currentIndex = newIdx,
            audiobookWindow = adjustedWin
        )
    }
}
