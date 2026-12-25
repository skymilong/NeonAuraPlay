package com.example.data.local

import android.content.Context
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinLibraryView
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.SubtitleCue
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight local metadata snapshot persisted for fast startup and graceful offline
 * fallback when Jellyfin is unreachable.
 */
data class OfflineMusicCatalogSnapshot(
    val serverKey: String = "",
    val savedAtMs: Long = 0L,
    val libraries: List<JellyfinLibraryView> = emptyList(),
    val selectedLibraryId: String? = null,
    val playlists: List<JellyfinPlaylist> = emptyList(),
    val dailyPicks: List<JellyfinTrack> = emptyList(),
    val recentTracks: List<JellyfinTrack> = emptyList(),
    val latestAlbums: List<JellyfinAlbum> = emptyList(),
    val albums: List<JellyfinAlbum> = emptyList(),
    val artists: List<JellyfinArtist> = emptyList(),
    val tracks: List<JellyfinTrack> = emptyList(),
    val playedTracksMeta: List<JellyfinTrack> = emptyList()
)

/**
 * Disk-backed lightweight metadata & synced-lyrics cache for Jellyfin Music & Audiobooks.
 * Stores only compact JSON metadata (never raw media files — those live in Media3 SimpleCache).
 */
class OfflineMusicCatalogStore(context: Context) {

    private val rootDir = File(context.filesDir, ROOT_DIR_NAME)
    private val snapshotFile = File(rootDir, SNAPSHOT_FILE_NAME)
    private val lyricsDir = File(rootDir, LYRICS_DIR_NAME)
    private val lock = Any()

    fun loadSnapshot(expectedServerKey: String? = null): OfflineMusicCatalogSnapshot? = synchronized(lock) {
        if (!snapshotFile.exists()) return null
        val raw = runCatching { snapshotFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val decoded = decodeSnapshot(raw) ?: return null
        if (!expectedServerKey.isNullOrBlank() &&
            decoded.serverKey.isNotBlank() &&
            !decoded.serverKey.equals(expectedServerKey, ignoreCase = true)
        ) {
            return null
        }
        return decoded
    }

    fun saveSnapshot(snapshot: OfflineMusicCatalogSnapshot) {
        synchronized(lock) {
            runCatching {
                if (!rootDir.exists()) rootDir.mkdirs()
                val existingMeta = loadSnapshot(snapshot.serverKey)?.playedTracksMeta.orEmpty()
                val mergedPlayed = mergePlayedTracksMeta(existingMeta, snapshot.playedTracksMeta)
                val normalized = snapshot.copy(
                    savedAtMs = if (snapshot.savedAtMs > 0L) snapshot.savedAtMs else System.currentTimeMillis(),
                    playlists = snapshot.playlists.take(MAX_PLAYLISTS),
                    dailyPicks = snapshot.dailyPicks.take(MAX_DAILY_PICKS),
                    recentTracks = snapshot.recentTracks.take(MAX_RECENT_TRACKS),
                    latestAlbums = snapshot.latestAlbums.take(MAX_LATEST_ALBUMS),
                    albums = snapshot.albums.take(MAX_ALBUMS),
                    artists = snapshot.artists.take(MAX_ARTISTS),
                    tracks = snapshot.tracks.take(MAX_TRACKS),
                    playedTracksMeta = mergedPlayed
                )
                val temp = File(rootDir, "$SNAPSHOT_FILE_NAME.tmp")
                temp.writeText(encodeSnapshot(normalized), Charsets.UTF_8)
                if (!temp.renameTo(snapshotFile)) {
                    snapshotFile.writeText(encodeSnapshot(normalized), Charsets.UTF_8)
                    temp.delete()
                }
            }.onFailure { err ->
                KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "写入离线元数据缓存失败: ${err.message}")
            }
        }
    }

    fun recordPlayedTrack(serverKey: String, track: JellyfinTrack) {
        synchronized(lock) {
            if (track.isChartPreview || track.id.isBlank()) return
            val existing = loadSnapshot(serverKey) ?: OfflineMusicCatalogSnapshot(serverKey = serverKey)
            val merged = mergePlayedTracksMeta(existing.playedTracksMeta, listOf(track))
            saveSnapshot(existing.copy(serverKey = serverKey, playedTracksMeta = merged))
        }
    }

    fun saveLyrics(trackId: String, cues: List<SubtitleCue>) {
        synchronized(lock) {
            val cleanId = sanitizeTrackFileKey(trackId)
            if (cleanId.isEmpty() || cues.isEmpty()) return
            runCatching {
                if (!lyricsDir.exists()) lyricsDir.mkdirs()
                val file = File(lyricsDir, "$cleanId.json")
                file.writeText(encodeLyrics(cues), Charsets.UTF_8)
                trimLyricsDirIfNeeded()
            }
        }
    }

    fun loadLyrics(trackId: String): List<SubtitleCue> = synchronized(lock) {
        val cleanId = sanitizeTrackFileKey(trackId)
        if (cleanId.isEmpty()) return emptyList()
        val file = File(lyricsDir, "$cleanId.json")
        if (!file.exists()) return emptyList()
        return runCatching {
            decodeLyrics(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    fun removeLyrics(trackId: String) {
        synchronized(lock) {
            val cleanId = sanitizeTrackFileKey(trackId)
            if (cleanId.isEmpty()) return
            runCatching { File(lyricsDir, "$cleanId.json").delete() }
        }
    }

    fun computeStorageBytes(): Long = synchronized(lock) {
        var total = 0L
        if (snapshotFile.exists()) total += snapshotFile.length().coerceAtLeast(0L)
        if (lyricsDir.exists()) {
            lyricsDir.listFiles()?.forEach { f ->
                if (f.isFile) total += f.length().coerceAtLeast(0L)
            }
        }
        total
    }

    fun clearAll(): Long = synchronized(lock) {
        val before = computeStorageBytes()
        runCatching { if (snapshotFile.exists()) snapshotFile.delete() }
        runCatching {
            lyricsDir.listFiles()?.forEach { it.delete() }
        }
        before
    }

    private fun trimLyricsDirIfNeeded() {
        val files = lyricsDir.listFiles()?.filter { it.isFile } ?: return
        if (files.size <= MAX_LYRIC_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_LYRIC_FILES)
            .forEach { runCatching { it.delete() } }
    }

    companion object {
        private const val ROOT_DIR_NAME = "music_offline_cache"
        private const val SNAPSHOT_FILE_NAME = "catalog_snapshot_v1.json"
        private const val LYRICS_DIR_NAME = "lyrics"
        private const val MAX_PLAYLISTS = 80
        private const val MAX_DAILY_PICKS = 30
        private const val MAX_RECENT_TRACKS = 30
        private const val MAX_LATEST_ALBUMS = 30
        private const val MAX_ALBUMS = 100
        private const val MAX_ARTISTS = 100
        private const val MAX_TRACKS = 120
        private const val MAX_PLAYED_TRACKS_META = 500
        private const val MAX_LYRIC_FILES = 500

        fun buildServerKey(serverUrl: String, userIdOrName: String): String =
            "${serverUrl.trim().trimEnd('/').lowercase()}|${userIdOrName.trim().lowercase()}"

        fun sanitizeTrackFileKey(trackId: String): String =
            trackId.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").take(96)

        fun mergePlayedTracksMeta(
            existing: List<JellyfinTrack>,
            incoming: List<JellyfinTrack>
        ): List<JellyfinTrack> {
            val ordered = LinkedHashMap<String, JellyfinTrack>()
            // Most recent incoming tracks first
            incoming.forEach { t ->
                if (t.id.isNotBlank() && !t.isChartPreview) ordered[t.id] = t
            }
            existing.forEach { t ->
                if (t.id.isNotBlank() && !t.isChartPreview && t.id !in ordered) {
                    ordered[t.id] = t
                }
            }
            return ordered.values.take(MAX_PLAYED_TRACKS_META)
        }

        fun encodeSnapshot(snapshot: OfflineMusicCatalogSnapshot): String {
            return JSONObject().apply {
                put("serverKey", snapshot.serverKey)
                put("savedAtMs", snapshot.savedAtMs)
                put("selectedLibraryId", snapshot.selectedLibraryId.orEmpty())
                put("libraries", JSONArray().apply {
                    snapshot.libraries.forEach { lib ->
                        put(JSONObject().apply {
                            put("id", lib.id)
                            put("name", lib.name)
                            put("collectionType", lib.collectionType)
                        })
                    }
                })
                put("playlists", JSONArray().apply {
                    snapshot.playlists.forEach { pl ->
                        put(JSONObject().apply {
                            put("id", pl.id)
                            put("name", pl.name)
                            put("songCount", pl.songCount)
                            put("imageUrl", pl.imageUrl.orEmpty())
                            put("overview", pl.overview)
                            put("canDelete", pl.canDelete)
                            put("canEdit", pl.canEdit)
                            put("isPublic", pl.isPublic)
                            put("isOwnedByCurrentUser", pl.isOwnedByCurrentUser)
                            put("ownerName", pl.ownerName)
                        })
                    }
                })
                put("dailyPicks", encodeTracksArray(snapshot.dailyPicks))
                put("recentTracks", encodeTracksArray(snapshot.recentTracks))
                put("latestAlbums", encodeAlbumsArray(snapshot.latestAlbums))
                put("albums", encodeAlbumsArray(snapshot.albums))
                put("artists", JSONArray().apply {
                    snapshot.artists.forEach { artist ->
                        put(JSONObject().apply {
                            put("id", artist.id)
                            put("name", artist.name)
                            put("albumCount", artist.albumCount)
                            put("songCount", artist.songCount)
                            put("imageUrl", artist.imageUrl.orEmpty())
                            if (artist.communityRating != null) put("communityRating", artist.communityRating)
                        })
                    }
                })
                put("tracks", encodeTracksArray(snapshot.tracks))
                put("playedTracksMeta", encodeTracksArray(snapshot.playedTracksMeta))
            }.toString()
        }

        fun decodeSnapshot(rawJson: String?): OfflineMusicCatalogSnapshot? {
            if (rawJson.isNullOrBlank()) return null
            return runCatching {
                val root = JSONObject(rawJson)
                val libs = buildList {
                    val arr = root.optJSONArray("libraries") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").trim()
                        val name = o.optString("name").trim()
                        if (id.isNotEmpty() && name.isNotEmpty()) {
                            add(JellyfinLibraryView(id = id, name = name, collectionType = o.optString("collectionType").trim()))
                        }
                    }
                }
                val playlists = buildList {
                    val arr = root.optJSONArray("playlists") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").trim()
                        val name = o.optString("name").trim()
                        if (id.isNotEmpty() && name.isNotEmpty()) {
                            add(
                                JellyfinPlaylist(
                                    id = id,
                                    name = name,
                                    songCount = o.optInt("songCount", 0),
                                    imageUrl = o.optString("imageUrl").trim().takeIf { it.isNotEmpty() },
                                    overview = o.optString("overview").trim(),
                                    canDelete = o.optBoolean("canDelete", true),
                                    canEdit = o.optBoolean("canEdit", true),
                                    isPublic = o.optBoolean("isPublic", false),
                                    isOwnedByCurrentUser = o.optBoolean("isOwnedByCurrentUser", true),
                                    ownerName = o.optString("ownerName").trim()
                                )
                            )
                        }
                    }
                }
                val artists = buildList {
                    val arr = root.optJSONArray("artists") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").trim()
                        val name = o.optString("name").trim()
                        if (id.isNotEmpty() && name.isNotEmpty()) {
                            add(
                                JellyfinArtist(
                                    id = id,
                                    name = name,
                                    albumCount = o.optInt("albumCount", 0),
                                    songCount = o.optInt("songCount", 0),
                                    imageUrl = o.optString("imageUrl").trim().takeIf { it.isNotEmpty() },
                                    communityRating = o.optDouble("communityRating", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                                )
                            )
                        }
                    }
                }
                OfflineMusicCatalogSnapshot(
                    serverKey = root.optString("serverKey").trim(),
                    savedAtMs = root.optLong("savedAtMs", 0L),
                    libraries = libs,
                    selectedLibraryId = root.optString("selectedLibraryId").trim().takeIf { it.isNotEmpty() },
                    playlists = playlists,
                    dailyPicks = decodeTracksArray(root.optJSONArray("dailyPicks")),
                    recentTracks = decodeTracksArray(root.optJSONArray("recentTracks")),
                    latestAlbums = decodeAlbumsArray(root.optJSONArray("latestAlbums")),
                    albums = decodeAlbumsArray(root.optJSONArray("albums")),
                    artists = artists,
                    tracks = decodeTracksArray(root.optJSONArray("tracks")),
                    playedTracksMeta = decodeTracksArray(root.optJSONArray("playedTracksMeta"))
                )
            }.getOrNull()
        }

        fun encodeLyrics(cues: List<SubtitleCue>): String {
            return JSONArray().apply {
                cues.forEach { cue ->
                    put(JSONObject().apply {
                        put("s", cue.startMs)
                        put("e", cue.endMs)
                        put("t", cue.text)
                    })
                }
            }.toString()
        }

        fun decodeLyrics(rawJson: String?): List<SubtitleCue> {
            if (rawJson.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(rawJson)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val text = o.optString("t")
                        if (text.isNotBlank()) {
                            add(
                                SubtitleCue(
                                    startMs = o.optLong("s", 0L),
                                    endMs = o.optLong("e", 0L),
                                    text = text
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun encodeStringArray(values: List<String>): JSONArray = JSONArray().apply {
            values.forEach { v -> if (v.isNotBlank()) put(v.trim()) }
        }

        private fun decodeStringArray(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }

        private fun encodeAlbumsArray(albums: List<JellyfinAlbum>): JSONArray = JSONArray().apply {
            albums.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    put("artist", a.artist)
                    if (a.year != null) put("year", a.year)
                    put("songCount", a.songCount)
                    put("imageUrl", a.imageUrl.orEmpty())
                    put("overview", a.overview)
                    put("itemType", a.itemType)
                    if (a.genres.isNotEmpty()) put("genres", encodeStringArray(a.genres))
                    if (a.tags.isNotEmpty()) put("tags", encodeStringArray(a.tags))
                    if (a.communityRating != null) put("communityRating", a.communityRating)
                })
            }
        }

        private fun decodeAlbumsArray(arr: JSONArray?): List<JellyfinAlbum> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val name = o.optString("name").trim()
                    if (id.isNotEmpty() && name.isNotEmpty()) {
                        add(
                            JellyfinAlbum(
                                id = id,
                                name = name,
                                artist = o.optString("artist").trim().ifEmpty { "未知艺术家" },
                                year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
                                songCount = o.optInt("songCount", 0),
                                imageUrl = o.optString("imageUrl").trim().takeIf { it.isNotEmpty() },
                                overview = o.optString("overview").trim(),
                                itemType = o.optString("itemType").trim().ifEmpty { "MusicAlbum" },
                                genres = decodeStringArray(o.optJSONArray("genres")),
                                tags = decodeStringArray(o.optJSONArray("tags")),
                                communityRating = o.optDouble("communityRating", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                            )
                        )
                    }
                }
            }
        }

        private fun encodeTracksArray(tracks: List<JellyfinTrack>): JSONArray = JSONArray().apply {
            tracks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("album", t.album)
                    put("albumId", t.albumId.orEmpty())
                    put("durationMs", t.durationMs)
                    put("imageUrl", t.imageUrl.orEmpty())
                    put("streamUrl", t.streamUrl)
                    put("authHeader", t.authHeader.orEmpty())
                    put("container", t.container.orEmpty())
                    put("itemType", t.itemType)
                    put("isFavorite", t.isFavorite)
                    put("playbackPositionMs", t.playbackPositionMs)
                    put("hasLyrics", t.hasLyrics)
                    if (t.genres.isNotEmpty()) put("genres", encodeStringArray(t.genres))
                    if (t.tags.isNotEmpty()) put("tags", encodeStringArray(t.tags))
                    if (t.communityRating != null) put("communityRating", t.communityRating)
                })
            }
        }

        private fun decodeTracksArray(arr: JSONArray?): List<JellyfinTrack> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val title = o.optString("title").trim()
                    val streamUrl = o.optString("streamUrl").trim()
                    if (id.isNotEmpty() && title.isNotEmpty()) {
                        add(
                            JellyfinTrack(
                                id = id,
                                title = title,
                                artist = o.optString("artist").trim().ifEmpty { "未知歌手" },
                                album = o.optString("album").trim(),
                                albumId = o.optString("albumId").trim().takeIf { it.isNotEmpty() },
                                durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
                                imageUrl = o.optString("imageUrl").trim().takeIf { it.isNotEmpty() },
                                streamUrl = streamUrl.ifEmpty { "http://offline.local/Audio/$id/stream" },
                                authHeader = o.optString("authHeader").trim().takeIf { it.isNotEmpty() },
                                container = o.optString("container").trim().takeIf { it.isNotEmpty() },
                                itemType = o.optString("itemType").trim().ifEmpty { "Audio" },
                                isFavorite = o.optBoolean("isFavorite", false),
                                playbackPositionMs = o.optLong("playbackPositionMs", 0L).coerceAtLeast(0L),
                                hasLyrics = o.optBoolean("hasLyrics", false),
                                genres = decodeStringArray(o.optJSONArray("genres")),
                                tags = decodeStringArray(o.optJSONArray("tags")),
                                communityRating = o.optDouble("communityRating", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                            )
                        )
                    }
                }
            }
        }
    }
}
