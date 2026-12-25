package com.example.data.model

enum class AppMode(val label: String) {
    VIDEO("视频"),
    MUSIC("音乐");

    companion object {
        /**
         * Backward-compatible parser that maps legacy "KTV" storage / backup / AI values to [VIDEO].
         */
        fun fromStorage(raw: String?): AppMode {
            val clean = raw?.trim().orEmpty()
            return when {
                clean.equals("MUSIC", ignoreCase = true) || clean == "音乐" -> MUSIC
                clean.equals("VIDEO", ignoreCase = true) ||
                    clean.equals("KTV", ignoreCase = true) ||
                    clean == "视频" ||
                    clean == "K歌" -> VIDEO
                else -> VIDEO
            }
        }
    }
}

enum class VideoSubMode(val label: String) {
    CINEMA("观影"),
    KTV("K歌");

    companion object {
        fun fromStorage(raw: String?): VideoSubMode {
            val clean = raw?.trim().orEmpty()
            return when {
                clean.equals("KTV", ignoreCase = true) || clean == "K歌" -> KTV
                else -> CINEMA
            }
        }
    }
}

enum class VideoSourceTab(val label: String) {
    JELLYFIN("Jellyfin 影视"),
    OPENLIST("OpenList 网盘"),
    LOCAL("本地视频")
}

enum class VideoSourceType(val label: String) {
    JELLYFIN("Jellyfin"),
    OPENLIST("OpenList"),
    LOCAL("本地")
}

enum class SidebarDisplayMode(val label: String) {
    EXPANDED("展开"),
    COMPACT("极简"),
    HIDDEN("隐藏");

    fun next(): SidebarDisplayMode = when (this) {
        EXPANDED -> COMPACT
        COMPACT -> HIDDEN
        HIDDEN -> EXPANDED
    }

    companion object {
        fun fromStorage(raw: String?): SidebarDisplayMode {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.name.equals(clean, ignoreCase = true) } ?: EXPANDED
        }
    }
}

object SearchHistoryCodec {
    private const val MAX_ITEMS = 15

    fun decode(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i).trim()
                    if (item.isNotEmpty() && !contains(item)) add(item)
                }
            }.take(MAX_ITEMS)
        }.getOrDefault(emptyList())
    }

    fun encode(items: List<String>): String {
        val arr = org.json.JSONArray()
        items.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_ITEMS)
            .forEach { arr.put(it) }
        return arr.toString()
    }

    fun addQuery(currentJson: String?, query: String): String {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return encode(decode(currentJson))
        val updated = listOf(trimmed) + decode(currentJson).filterNot { it.equals(trimmed, ignoreCase = true) }
        return encode(updated)
    }

    fun removeQuery(currentJson: String?, query: String): String {
        val updated = decode(currentJson).filterNot { it.equals(query.trim(), ignoreCase = true) }
        return encode(updated)
    }
}

enum class MusicPlayMode(val label: String) {
    LOOP_ALL("列表循环"),
    SHUFFLE("随机播放"),
    LOOP_ONE("单曲循环")
}

enum class AppTab(val label: String) {
    DISCOVER("视频库"),
    PODCASTS("播客"),
    MUSIC_LIBRARY("媒体库"),
    QUEUE("播放队列"),
    SINGERS("常唱歌单"),
    CACHE("本地缓存"),
    AI_AGENT("AI 助手"),
    SETTINGS("服务设置")
}

enum class ProtocolMode {
    OPENLIST_AUTO,
    WEBDAV_ONLY
}

enum class DownloadStatus {
    NOT_CACHED,
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

enum class QueueItemStatus {
    WAITING,
    PLAYING,
    COMPLETED
}

enum class AiProtocol(val displayName: String) {
    OPENAI_COMPATIBLE("OpenAI 兼容协议"),
    GEMINI_NATIVE("原生 Gemini 协议")
}

data class JellyfinConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val apiKey: String = "",
    val userId: String = "",
    val serverName: String = "Jellyfin 媒体库",
    val displayName: String = ""
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && (apiKey.isNotBlank() || username.isNotBlank())

    val effectiveUserDisplayName: String
        get() = displayName.trim().ifEmpty { username.trim() }
}

data class ChartBridgeConfig(
    val baseUrl: String = "",
    val token: String = "",
    val serviceName: String = "热门榜单服务"
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()
}

data class ChartPreviewTrack(
    val rank: Int,
    val title: String,
    val artist: String
)

data class MusicChartSummary(
    val id: String,
    val name: String,
    val source: String = "",
    val coverUrl: String? = null,
    val updatedAt: String = "",
    val trackCount: Int = 0,
    val matchedCount: Int = 0,
    val previewTracks: List<ChartPreviewTrack> = emptyList()
) {
    val matchRatioText: String
        get() = if (trackCount > 0) "已收录 $matchedCount / $trackCount 首" else "已收录 $matchedCount 首"
}

enum class ChartImportStatus(val wireValue: String, val label: String, val stageIndex: Int) {
    NONE("none", "未入库", -1),
    PENDING("pending", "排队中", 0),
    DOWNLOADING("downloading", "下载中", 1),
    TAGGING("tagging", "打标中", 2),
    MOVING("moving", "归档中", 3),
    SCANNING("scanning", "扫描入库", 4),
    DONE("done", "已入库", 5),
    NEEDS_REVIEW("needs_review", "待审核", -1),
    FAILED("failed", "补全失败", -1),
    CANCELED("canceled", "已取消", -1);

    val isInFlight: Boolean
        get() = this == PENDING || this == DOWNLOADING || this == TAGGING || this == MOVING || this == SCANNING

    val isRetryable: Boolean
        get() = this == FAILED || this == CANCELED

    companion object {
        fun fromWire(raw: String?): ChartImportStatus {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return when (clean) {
                "pending", "queued", "waiting" -> PENDING
                "downloading", "running", "processing", "importing" -> DOWNLOADING
                "tagging", "metadata", "tag" -> TAGGING
                "moving", "archiving", "archive", "organizing" -> MOVING
                "scanning", "indexing", "jellyfin_scan" -> SCANNING
                "done", "already_in_library", "completed", "success", "matched", "imported" -> DONE
                "needs_review", "review", "manual_review", "ambiguous" -> NEEDS_REVIEW
                "canceled", "cancelled" -> CANCELED
                "failed", "error" -> FAILED
                else -> NONE
            }
        }
    }
}

enum class ChartImportReviewType(val wireValue: String, val label: String) {
    NONE("", ""),
    METADATA("metadata", "元数据待确认"),
    DUPLICATE_CONFLICT("duplicate_conflict", "曲库重名冲突");

    companion object {
        fun fromWire(raw: String?): ChartImportReviewType {
            return when (raw?.trim()?.lowercase().orEmpty()) {
                "metadata", "meta", "tag_review" -> METADATA
                "duplicate_conflict", "duplicate", "conflict" -> DUPLICATE_CONFLICT
                else -> NONE
            }
        }
    }
}

data class ChartImportMetadata(
    val title: String = "",
    val artist: String = "",
    val album: String = ""
) {
    val hasAnyField: Boolean
        get() = title.isNotBlank() || artist.isNotBlank() || album.isNotBlank()
}

data class ChartImportSuggestion(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val confidence: Double? = null,
    val reason: String = ""
) {
    val hasAnyField: Boolean
        get() = title.isNotBlank() || artist.isNotBlank() || album.isNotBlank() || reason.isNotBlank()
}

data class ExternalSourceOption(
    val key: String,
    val label: String,
    val count: Int? = null
)

data class ExternalSearchResponse(
    val tracks: List<MusicChartTrack> = emptyList(),
    val availableSources: List<ExternalSourceOption> = emptyList()
)

data class MusicChartTrack(
    val rank: Int,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val coverUrl: String? = null,
    val jellyfinItemId: String? = null,
    val streamUrl: String? = null,
    val importStatus: ChartImportStatus = ChartImportStatus.NONE,
    val sourceRef: String? = null,
    val source: String = "",
    val sourceGroup: String = "",
    val quality: String = "",
    val importProgress: Int? = null,
    val importTaskId: String? = null,
    val importMessage: String? = null
) {
    val isMatchedInLibrary: Boolean
        get() = !jellyfinItemId.isNullOrBlank() || importStatus == ChartImportStatus.DONE

    val canPreviewStream: Boolean
        get() = !streamUrl.isNullOrBlank()

    val resolvedSourceGroup: String
        get() {
            val explicit = sourceGroup.trim().lowercase()
            if (explicit.isNotEmpty()) return explicit
            val ref = sourceRef?.trim()?.lowercase().orEmpty()
            if (ref.startsWith("sub:")) return "subsonic"
            if (ref.startsWith("hicn:")) return "hicn"
            val src = source.trim().lowercase()
            return when {
                src.contains("subsonic") -> "subsonic"
                src.contains("hicn") -> "hicn"
                src.contains("网盘") || src == "cloud" || src.contains("baidu") -> "cloud"
                src.contains("b站") || src.contains("bilibili") || src == "bili" -> "bilibili"
                src.contains("youtube") || src == "yt" -> "youtube"
                src.isNotEmpty() -> "musicapi"
                else -> ""
            }
        }

    val isSubsonicSource: Boolean
        get() = resolvedSourceGroup == "subsonic"

    val displayQualityTag: String?
        get() = quality.trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

    val uniqueKey: String
        get() = "${rank}_${title.trim()}_${artist.trim()}"
}

data class MusicChartDetail(
    val id: String,
    val name: String,
    val source: String = "",
    val coverUrl: String? = null,
    val updatedAt: String = "",
    val trackCount: Int = 0,
    val matchedCount: Int = 0,
    val tracks: List<MusicChartTrack> = emptyList()
) {
    val effectiveTrackCount: Int
        get() = if (trackCount > 0) trackCount else tracks.size

    val effectiveMatchedCount: Int
        get() = tracks.count { !it.jellyfinItemId.isNullOrBlank() }
            .takeIf { tracks.isNotEmpty() } ?: matchedCount
}

data class ChartImportTaskResult(
    val taskId: String,
    val status: ChartImportStatus,
    val message: String = "",
    val errorMessage: String = "",
    val jellyfinItemId: String? = null,
    val alreadyInLibrary: Boolean = false
)

data class ChartImportPollResult(
    val taskId: String,
    val status: ChartImportStatus,
    val progress: Int? = null,
    val jellyfinItemId: String? = null,
    val message: String? = null,
    val errorMessage: String? = null,
    val reviewType: ChartImportReviewType = ChartImportReviewType.NONE,
    val existingLibraryPath: String? = null,
    val meta: ChartImportMetadata? = null,
    val suggestion: ChartImportSuggestion? = null
)

data class ChartImportTaskItem(
    val taskId: String,
    val trackKey: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val coverUrl: String? = null,
    val sourceChartId: String = "",
    val sourceChartName: String = "",
    val sourceRef: String? = null,
    val status: ChartImportStatus = ChartImportStatus.PENDING,
    val progress: Int? = null,
    val message: String = "",
    val errorMessage: String = "",
    val jellyfinItemId: String? = null,
    val reviewType: ChartImportReviewType = ChartImportReviewType.NONE,
    val existingLibraryPath: String = "",
    val reviewMeta: ChartImportMetadata? = null,
    val reviewSuggestion: ChartImportSuggestion? = null,
    val isReplaceSource: Boolean = false,
    val replaceTargetTrackId: String? = null,
    val replaceTargetContainer: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val canPlayLossless: Boolean
        get() = status == ChartImportStatus.DONE

    val effectiveReviewType: ChartImportReviewType
        get() = when {
            reviewType != ChartImportReviewType.NONE -> reviewType
            existingLibraryPath.isNotBlank() -> ChartImportReviewType.DUPLICATE_CONFLICT
            status == ChartImportStatus.NEEDS_REVIEW -> ChartImportReviewType.METADATA
            else -> ChartImportReviewType.NONE
        }

    val preferredReviewTitle: String
        get() = reviewMeta?.title?.takeIf { it.isNotBlank() }
            ?: reviewSuggestion?.title?.takeIf { it.isNotBlank() }
            ?: title

    val preferredReviewArtist: String
        get() = reviewMeta?.artist?.takeIf { it.isNotBlank() }
            ?: reviewSuggestion?.artist?.takeIf { it.isNotBlank() }
            ?: artist.takeIf { it != "未知歌手" }.orEmpty()

    val preferredReviewAlbum: String
        get() = reviewMeta?.album?.takeIf { it.isNotBlank() }
            ?: reviewSuggestion?.album?.takeIf { it.isNotBlank() }
            ?: album
}

data class TrackSourceReplaceUiState(
    val targetTrack: JellyfinTrack? = null,
    val query: String = "",
    val candidates: List<MusicChartTrack> = emptyList(),
    val availableSources: List<ExternalSourceOption> = emptyList(),
    val selectedSourceGroup: String = "all",
    val isSearching: Boolean = false,
    val searchAttempted: Boolean = false,
    val searchError: String? = null,
    val searchUnsupported: Boolean = false,
    val isSubmitting: Boolean = false,
    val previewCandidateKey: String? = null,
    val isPreviewBuffering: Boolean = false,
    val isPreviewPlaying: Boolean = false,
    val activeTaskId: String? = null,
    val activeTargetTrackId: String? = null,
    val activeCandidateTitle: String = "",
    val activeStatus: ChartImportStatus = ChartImportStatus.NONE,
    val activeProgress: Int? = null,
    val activeMessage: String = ""
) {
    val filteredCandidates: List<MusicChartTrack>
        get() {
            val key = selectedSourceGroup.trim().lowercase()
            if (key.isEmpty() || key == "all") return candidates
            return candidates.filter { it.resolvedSourceGroup == key }
        }

    val isActiveTaskRunning: Boolean
        get() = !activeTaskId.isNullOrBlank() &&
            (activeStatus.isInFlight || activeStatus == ChartImportStatus.NEEDS_REVIEW)

    fun isReplacingTrack(trackId: String?): Boolean {
        val clean = trackId?.trim().orEmpty()
        return clean.isNotEmpty() &&
            (isSubmitting || isActiveTaskRunning) &&
            activeTargetTrackId?.trim() == clean
    }
}

data class ChartHubUiState(
    val charts: List<MusicChartSummary> = emptyList(),
    val isLoadingCharts: Boolean = false,
    val chartsError: String? = null,
    val selectedChart: MusicChartDetail? = null,
    val isLoadingDetail: Boolean = false,
    val detailError: String? = null,
    val onlyMatchedFilter: Boolean = false,
    val isSyncingPlaylist: Boolean = false,
    val importTasks: List<ChartImportTaskItem> = emptyList(),
    val busyTaskIds: Set<String> = emptySet(),
    val showImportTasksScreen: Boolean = false,
    val isRefreshingImportTasks: Boolean = false,
    val isTesting: Boolean = false,
    val testState: ServiceTestState = ServiceTestState.IDLE,
    val testStatus: String? = null
) {
    val activeImportCount: Int
        get() = importTasks.count { it.status.isInFlight }
}

/**
 * Single episode/item update returned by `GET /api/v1/subscriptions/updates`.
 */
data class SubscriptionUpdateItem(
    val itemId: String,
    val albumId: String,
    val albumName: String,
    val title: String,
    val artist: String = "",
    val durationSec: Int = 0,
    val hasLyrics: Boolean = false,
    val primaryImageTag: String? = null,
    val dateCreated: String = "",
    val formattedDate: String = "",
    val isUnread: Boolean = false
) {
    val durationMs: Long
        get() = durationSec.coerceAtLeast(0) * 1000L
}

/**
 * Response payload for `GET /api/v1/subscriptions/updates`.
 */
data class SubscriptionUpdatesResponse(
    val user: String = "",
    val subscribedCount: Int = 0,
    val unreadCount: Int = 0,
    val ackAt: String = "",
    val updates: List<SubscriptionUpdateItem> = emptyList()
)

/**
 * UI state for music-bridge Audiobook Album Subscriptions & Foreground Update Notifications.
 * Completely inactive & hidden when `chartBridgeConfig.isConfigured` is false.
 */
data class SubscriptionHubUiState(
    val subscribedAlbumIds: Set<String> = emptySet(),
    val subscribedCount: Int = 0,
    val unreadCount: Int = 0,
    val ackAt: String = "",
    val updates: List<SubscriptionUpdateItem> = emptyList(),
    val isLoading: Boolean = false,
    val isSyncingAck: Boolean = false,
    val togglingAlbumIds: Set<String> = emptySet(),
    val error: String? = null,
    val lastSyncedAtMs: Long = 0L
) {
    val unreadCountByAlbumId: Map<String, Int>
        get() = updates.asSequence()
            .filter { it.isUnread && it.albumId.isNotBlank() }
            .groupingBy { it.albumId }
            .eachCount()

    fun isAlbumSubscribed(albumId: String): Boolean {
        val clean = albumId.trim()
        return clean.isNotEmpty() && clean in subscribedAlbumIds
    }
}

/**
 * Single active scheduled playback task for Music Mode (at most one global schedule).
 * Whenever the player app is running, auto-starts continuous queue playback at start time
 * and auto-pauses at stop time.
 */
data class MusicPlaybackSchedule(
    val enabled: Boolean = false,
    val startEnabled: Boolean = true,
    val startHour: Int = 8,
    val startMinute: Int = 0,
    val stopEnabled: Boolean = true,
    val stopHour: Int = 9,
    val stopMinute: Int = 0,
    val repeatDaily: Boolean = true
) {
    val hasActiveRule: Boolean
        get() = enabled && (startEnabled || stopEnabled)

    fun formatStartTime(): String =
        String.format("%02d:%02d", startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))

    fun formatStopTime(): String =
        String.format("%02d:%02d", stopHour.coerceIn(0, 23), stopMinute.coerceIn(0, 59))

    fun shortBadgeLabel(): String = when {
        !hasActiveRule -> ""
        startEnabled && stopEnabled -> "${formatStartTime()}-${formatStopTime()}"
        startEnabled -> "开 ${formatStartTime()}"
        else -> "停 ${formatStopTime()}"
    }

    fun isCurrentTimeInWindow(nowHour: Int, nowMinute: Int): Boolean {
        if (!enabled || !startEnabled || !stopEnabled) return false
        val now = nowHour.coerceIn(0, 23) * 60 + nowMinute.coerceIn(0, 59)
        val start = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val stop = stopHour.coerceIn(0, 23) * 60 + stopMinute.coerceIn(0, 59)
        if (start == stop) return false
        return if (start < stop) {
            now in start until stop
        } else {
            // Spans midnight (e.g., 23:00 -> 01:00)
            now >= start || now < stop
        }
    }
}

data class JellyfinLibraryView(
    val id: String,
    val name: String,
    val collectionType: String = "music",
    val imageUrl: String? = null
) {
    val isAudiobook: Boolean
        get() = collectionType.equals("books", ignoreCase = true) ||
            collectionType.equals("audiobooks", ignoreCase = true) ||
            name.contains("有声", ignoreCase = true) ||
            name.contains("听书", ignoreCase = true) ||
            name.contains("book", ignoreCase = true)

    val typeBadge: String
        get() = when {
            isAudiobook -> "有声书"
            collectionType.equals("music", ignoreCase = true) -> "音乐"
            collectionType.equals("playlists", ignoreCase = true) -> "歌单"
            else -> "音频库"
        }
}

data class JellyfinVideoLibrary(
    val id: String,
    val name: String,
    val collectionType: String = "movies",
    val imageUrl: String? = null
) {
    val typeBadge: String
        get() = when (collectionType.lowercase()) {
            "movies" -> "电影"
            "tvshows" -> "剧集"
            "homevideos" -> "视频"
            "musicvideos" -> "MV"
            else -> "影视"
        }
}

data class JellyfinVideoItem(
    val id: String,
    val title: String,
    val originalTitle: String = "",
    val itemType: String = "Movie", // Movie, Series, Season, Episode, Video, MusicVideo
    val seriesId: String? = null,
    val seriesName: String? = null,
    val seasonId: String? = null,
    val seasonName: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val year: Int? = null,
    val communityRating: Float? = null,
    val durationMs: Long = 0L,
    val playbackPositionMs: Long = 0L,
    val overview: String = "",
    val imageUrl: String? = null,
    val backdropUrl: String? = null,
    val streamUrl: String = "",
    val authHeader: String? = null,
    val container: String? = null
) {
    val isSeries: Boolean
        get() = itemType.equals("Series", ignoreCase = true)

    val isSeason: Boolean
        get() = itemType.equals("Season", ignoreCase = true)

    val isEpisode: Boolean
        get() = itemType.equals("Episode", ignoreCase = true)

    val displaySubtitle: String
        get() = when {
            isEpisode -> buildList {
                seriesName?.takeIf { it.isNotBlank() }?.let(::add)
                val code = buildString {
                    seasonNumber?.let { append("S%02d".format(it)) }
                    episodeNumber?.let { append("E%02d".format(it)) }
                }
                if (code.isNotBlank()) add(code)
            }.joinToString(" · ")
            else -> buildList {
                year?.let { add(it.toString()) }
                communityRating?.takeIf { it > 0f }?.let { add("★ %.1f".format(it)) }
                if (durationMs > 0L) add(MediaFileParser.formatDurationMs(durationMs))
            }.joinToString(" · ")
        }
}

data class UnifiedVideoItem(
    val mediaKey: String,
    val sourceType: VideoSourceType,
    val title: String,
    val subtitle: String = "",
    val streamUrl: String? = null,
    val localFilePath: String? = null,
    val contentUri: String? = null,
    val authHeader: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val cachedSongId: Long? = null,
    val serverId: Long? = null,
    val remotePath: String? = null,
    val jellyfinItemId: String? = null,
    val localSubtitleUri: String? = null
)

data class JellyfinPlaylist(
    val id: String,
    val name: String,
    val overview: String = "",
    val imageUrl: String? = null,
    val songCount: Int = 0,
    val isPublic: Boolean = false,
    val canEdit: Boolean = true,
    val canDelete: Boolean = true,
    val isOwnedByCurrentUser: Boolean = true,
    val ownerName: String = ""
) {
    /**
     * Shared playlists (either public or created by another Jellyfin user) are grouped
     * below "我的歌单" in the dedicated "共享歌单" section.
     */
    val isSharedSection: Boolean
        get() = !isOwnedByCurrentUser || isPublic

    val visibilityLabel: String
        get() = when {
            !isOwnedByCurrentUser && canEdit -> "共享 · 可编辑"
            !isOwnedByCurrentUser -> "共享 · 只读"
            isPublic -> "我共享的"
            else -> "私有"
        }
}

data class CreatePlaylistRequest(
    val name: String,
    val isPublic: Boolean = false,
    val overview: String = "",
    val initialTrack: JellyfinTrack? = null
)

internal fun splitJellyfinMetadataValues(raw: List<String>): List<String> {
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<String>()
    raw.forEach { entry ->
        entry.split(';', '；', ',', '，', '/').forEach { part ->
            val clean = part.trim()
            if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                result += clean
            }
        }
    }
    return result
}

private val ArtistFeatRegex = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+""", RegexOption.IGNORE_CASE)

internal fun extractArtistCandidates(
    rawArtist: String,
    knownArtistNames: Collection<String> = emptyList()
): List<String> {
    val cleanRaw = rawArtist.trim()
    if (cleanRaw.isEmpty()) return emptyList()
    if (knownArtistNames.any { it.trim().equals(cleanRaw, ignoreCase = true) }) {
        return listOf(cleanRaw)
    }
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<String>()
    cleanRaw.split(ArtistFeatRegex)
        .flatMap { segment -> segment.split('/', '、', ';', '；', ',', '，') }
        .forEach { token ->
            val name = token.trim()
            if (name.isNotEmpty() && seen.add(name.lowercase())) {
                result += name
            }
        }
    return if (result.isEmpty()) listOf(cleanRaw) else result
}

data class JellyfinAlbum(
    val id: String,
    val name: String,
    val artist: String,
    val year: Int? = null,
    val imageUrl: String? = null,
    val songCount: Int = 0,
    val itemType: String = "MusicAlbum",
    val overview: String = "",
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val communityRating: Double? = null
) {
    val isPodcast: Boolean
        get() {
            val tagTokens = splitJellyfinMetadataValues(tags)
            val genreTokens = splitJellyfinMetadataValues(genres)
            return tagTokens.any { it.equals("podcast", ignoreCase = true) || it.equals("podcasts", ignoreCase = true) } ||
                genreTokens.any {
                    it.equals("podcast", ignoreCase = true) ||
                        it.equals("podcasts", ignoreCase = true) ||
                        it.contains("播客")
                }
        }

    /** Sub-genres displayed as podcast category filter chips (splits multi-value strings and excludes generic "podcast" tag). */
    val podcastSubGenres: List<String>
        get() = splitJellyfinMetadataValues(genres)
            .filter {
                !it.equals("podcast", ignoreCase = true) &&
                    !it.equals("podcasts", ignoreCase = true)
            }
}

data class JellyfinArtist(
    val id: String,
    val name: String,
    val imageUrl: String? = null,
    val albumCount: Int = 0,
    val songCount: Int = 0,
    val overview: String = "",
    val communityRating: Double? = null
)

data class JellyfinTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String? = null,
    val durationMs: Long = 0L,
    val imageUrl: String? = null,
    val streamUrl: String,
    val authHeader: String? = null,
    val container: String? = null,
    val hasLyrics: Boolean = false,
    val itemType: String = "Audio",
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val playbackPositionMs: Long = 0L,
    val overview: String = "",
    val playlistItemId: String? = null,
    val indexNumber: Int? = null,
    val parentIndexNumber: Int? = null,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val communityRating: Double? = null
) {
    val isAudiobook: Boolean
        get() = itemType.equals("AudioBook", ignoreCase = true)

    val isPodcast: Boolean
        get() {
            val tagTokens = splitJellyfinMetadataValues(tags)
            val genreTokens = splitJellyfinMetadataValues(genres)
            return tagTokens.any { it.equals("podcast", ignoreCase = true) || it.equals("podcasts", ignoreCase = true) } ||
                genreTokens.any {
                    it.equals("podcast", ignoreCase = true) ||
                        it.equals("podcasts", ignoreCase = true) ||
                        it.contains("播客")
                }
        }

    val isChartPreview: Boolean
        get() = itemType.equals("ChartPreview", ignoreCase = true)
}

enum class MediaListSortOption(
    val label: String,
    val shortLabel: String,
    val jellyfinSortBy: String,
    val jellyfinSortOrder: String
) {
    RATING(
        label = "按评分排序",
        shortLabel = "评分",
        jellyfinSortBy = "CommunityRating,SortName",
        jellyfinSortOrder = "Descending"
    ),
    NAME(
        label = "按名称排序",
        shortLabel = "名称",
        jellyfinSortBy = "SortName",
        jellyfinSortOrder = "Ascending"
    ),
    RECENT(
        label = "最新添加",
        shortLabel = "最新",
        jellyfinSortBy = "DateCreated,SortName",
        jellyfinSortOrder = "Descending"
    ),
    DEFAULT_ORDER(
        label = "默认顺序",
        shortLabel = "默认",
        jellyfinSortBy = "ParentIndexNumber,IndexNumber,SortName",
        jellyfinSortOrder = "Ascending"
    );

    fun menuLabel(defaultOrderLabel: String = "默认顺序"): String = when (this) {
        RATING -> "按评分排序 (高→低)"
        NAME -> "按名称排序 (A→Z)"
        RECENT -> "最新添加"
        DEFAULT_ORDER -> defaultOrderLabel
    }

    fun chipLabel(defaultOrderShortLabel: String = "默认"): String = when (this) {
        RATING -> "按评分"
        NAME -> "按名称"
        RECENT -> "按最新"
        DEFAULT_ORDER -> defaultOrderShortLabel
    }
}

object MediaListSorter {
    private val chineseCollator: java.text.Collator
        get() = java.text.Collator.getInstance(java.util.Locale.CHINA).apply {
            strength = java.text.Collator.PRIMARY
        }

    fun formatRatingBadge(rating: Double?): String? {
        if (rating == null || rating.isNaN() || rating <= 0.0) return null
        val rounded = kotlin.math.round(rating * 10.0) / 10.0
        return if (rounded % 1.0 == 0.0) {
            String.format(java.util.Locale.US, "%.1f", rounded)
        } else {
            String.format(java.util.Locale.US, "%.1f", rounded)
        }
    }

    fun sortTracks(
        tracks: List<JellyfinTrack>,
        option: MediaListSortOption,
        preferTrackIndexFallback: Boolean = false
    ): List<JellyfinTrack> {
        if (tracks.size <= 1) return tracks
        val collator = chineseCollator
        return when (option) {
            MediaListSortOption.RATING -> tracks.sortedWith { a, b ->
                val ra = a.communityRating?.takeIf { !it.isNaN() && it > 0.0 } ?: -1.0
                val rb = b.communityRating?.takeIf { !it.isNaN() && it > 0.0 } ?: -1.0
                val ratingCmp = rb.compareTo(ra)
                if (ratingCmp != 0) return@sortedWith ratingCmp
                if (preferTrackIndexFallback) {
                    val discCmp = (a.parentIndexNumber ?: Int.MAX_VALUE).compareTo(b.parentIndexNumber ?: Int.MAX_VALUE)
                    if (discCmp != 0) return@sortedWith discCmp
                    val idxCmp = (a.indexNumber ?: Int.MAX_VALUE).compareTo(b.indexNumber ?: Int.MAX_VALUE)
                    if (idxCmp != 0) return@sortedWith idxCmp
                }
                val playCmp = b.playCount.compareTo(a.playCount)
                if (playCmp != 0) return@sortedWith playCmp
                collator.compare(a.title, b.title)
            }
            MediaListSortOption.NAME -> tracks.sortedWith { a, b ->
                val titleCmp = collator.compare(a.title, b.title)
                if (titleCmp != 0) titleCmp else collator.compare(a.artist, b.artist)
            }
            MediaListSortOption.DEFAULT_ORDER -> if (preferTrackIndexFallback) {
                tracks.sortedWith { a, b ->
                    val discCmp = (a.parentIndexNumber ?: Int.MAX_VALUE).compareTo(b.parentIndexNumber ?: Int.MAX_VALUE)
                    if (discCmp != 0) return@sortedWith discCmp
                    val idxCmp = (a.indexNumber ?: Int.MAX_VALUE).compareTo(b.indexNumber ?: Int.MAX_VALUE)
                    if (idxCmp != 0) return@sortedWith idxCmp
                    collator.compare(a.title, b.title)
                }
            } else {
                tracks
            }
            MediaListSortOption.RECENT -> tracks
        }
    }

    fun sortAlbums(
        albums: List<JellyfinAlbum>,
        option: MediaListSortOption
    ): List<JellyfinAlbum> {
        if (albums.size <= 1) return albums
        val collator = chineseCollator
        return when (option) {
            MediaListSortOption.RATING -> albums.sortedWith { a, b ->
                val ra = a.communityRating?.takeIf { !it.isNaN() && it > 0.0 } ?: -1.0
                val rb = b.communityRating?.takeIf { !it.isNaN() && it > 0.0 } ?: -1.0
                val ratingCmp = rb.compareTo(ra)
                if (ratingCmp != 0) return@sortedWith ratingCmp
                val yearCmp = (b.year ?: 0).compareTo(a.year ?: 0)
                if (yearCmp != 0) return@sortedWith yearCmp
                collator.compare(a.name, b.name)
            }
            MediaListSortOption.NAME -> albums.sortedWith { a, b ->
                val nameCmp = collator.compare(a.name, b.name)
                if (nameCmp != 0) nameCmp else (b.year ?: 0).compareTo(a.year ?: 0)
            }
            MediaListSortOption.RECENT -> albums.sortedWith { a, b ->
                val yearCmp = (b.year ?: 0).compareTo(a.year ?: 0)
                if (yearCmp != 0) yearCmp else collator.compare(a.name, b.name)
            }
            MediaListSortOption.DEFAULT_ORDER -> albums
        }
    }

    fun sortArtists(
        artists: List<JellyfinArtist>,
        option: MediaListSortOption
    ): List<JellyfinArtist> {
        if (artists.size <= 1) return artists
        val collator = chineseCollator
        return when (option) {
            MediaListSortOption.RATING -> artists.sortedWith { a, b ->
                val ra = a.communityRating?.takeIf { !it.isNaN() && it > 0.0 } ?: -1.0
                val rb = b.communityRating?.takeIf { !it.isNaN() && it > 0.0 } ?: -1.0
                val ratingCmp = rb.compareTo(ra)
                if (ratingCmp != 0) return@sortedWith ratingCmp
                val songCmp = b.songCount.compareTo(a.songCount)
                if (songCmp != 0) return@sortedWith songCmp
                collator.compare(a.name, b.name)
            }
            MediaListSortOption.NAME -> artists.sortedWith { a, b ->
                collator.compare(a.name, b.name)
            }
            MediaListSortOption.RECENT, MediaListSortOption.DEFAULT_ORDER -> artists
        }
    }
}

data class MusicSearchSuggestion(
    val keyword: String,
    val subtitle: String = "",
    val typeBadge: String = "",
    val directAlbum: JellyfinAlbum? = null
)

data class AudiobookEpisodeSegment(
    val index: Int,
    val startOffset: Int,
    val count: Int,
    val label: String
)

object AudiobookPagination {
    fun segmentSizeForTotal(totalEpisodes: Int): Int =
        if (totalEpisodes > 1000) 100 else 50

    fun buildSegments(totalEpisodes: Int): List<AudiobookEpisodeSegment> {
        if (totalEpisodes <= 0) return emptyList()
        val size = segmentSizeForTotal(totalEpisodes)
        val segmentCount = (totalEpisodes + size - 1) / size
        return List(segmentCount) { idx ->
            val startOffset = idx * size
            val endNumber = ((idx + 1) * size).coerceAtMost(totalEpisodes)
            val count = (endNumber - startOffset).coerceAtLeast(0)
            AudiobookEpisodeSegment(
                index = idx,
                startOffset = startOffset,
                count = count,
                label = "${startOffset + 1}-$endNumber"
            )
        }
    }

    fun displayEpisodeNumber(
        segmentStartOffset: Int,
        indexInSegment: Int,
        totalEpisodes: Int,
        sortAscending: Boolean
    ): Int {
        val rawPos = segmentStartOffset + indexInSegment
        return if (sortAscending) {
            rawPos + 1
        } else {
            (totalEpisodes - rawPos).coerceAtLeast(1)
        }
    }

    fun ascendingIndexForSegmentItem(
        segmentStartOffset: Int,
        indexInSegment: Int,
        totalEpisodes: Int,
        sortAscending: Boolean
    ): Int {
        val rawPos = segmentStartOffset + indexInSegment
        return if (sortAscending) {
            rawPos.coerceAtLeast(0)
        } else {
            (totalEpisodes - 1 - rawPos).coerceAtLeast(0)
        }
    }

    fun extractEpisodeNumberHint(input: String): Int? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val pureDigits = trimmed.toIntOrNull()
        if (pureDigits != null && pureDigits > 0) return pureDigits
        val match = Regex("""^(?:第)?\s*(\d{1,5})\s*(?:集|章|回|话)?$""").find(trimmed)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
    }
}

data class LibraryIndexStatus(
    val isIndexing: Boolean = false,
    val indexedCount: Int = 0,
    val scannedDirs: Int = 0,
    val lastIndexedAt: Long = 0L,
    val message: String? = null
)

data class AiConfig(
    val protocol: AiProtocol = AiProtocol.OPENAI_COMPATIBLE,
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini",
    val systemPrompt: String = "你是 NeonAuraPlay 的智能影音管家，支持音乐模式与视频模式（视频内可一键切换观影/K歌子模式）。请用简洁热情的中文回复，并积极调用提供的媒体工具或 UI 操控指令，帮用户完成音乐播放、三源视频搜片与续播、K歌点歌排麦、倍速音轨字幕调节、自定义外观样式包设计/优化/导入及界面操作。",
    val ttsEnabled: Boolean = true,
    val continuousBargeIn: Boolean = false,
    val wakeWord: String = "星幕",
    val wakeWordGuardEnabled: Boolean = true,
    val localFastPathEnabled: Boolean = true
)

enum class ServiceTestState {
    IDLE,
    TESTING,
    SUCCESS,
    ERROR;

    companion object {
        fun classifyMessage(message: String?, explicitSuccess: Boolean? = null): ServiceTestState {
            if (explicitSuccess == true) return SUCCESS
            val text = message?.trim().orEmpty()
            if (text.isEmpty()) {
                return if (explicitSuccess == false) ERROR else IDLE
            }
            if (text.startsWith("正在")) return TESTING
            if (explicitSuccess == false) return ERROR
            val looksFailed = text.startsWith("连接失败") ||
                text.startsWith("失败") ||
                text.contains("异常") ||
                text.contains("错误") ||
                text.contains("超时")
            if (looksFailed) return ERROR
            val looksSuccess = text.startsWith("已连接") ||
                text.startsWith("已登录") ||
                text.startsWith("连通成功") ||
                text.startsWith("连接成功") ||
                text.contains("测试通过") ||
                text.contains("校验成功")
            return if (looksSuccess) SUCCESS else ERROR
        }
    }
}

data class AppSettings(
    val appMode: AppMode = AppMode.VIDEO,
    val videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    val videoDefaultSpeed: Float = 1.0f,
    val videoAutoResume: Boolean = true,
    val jellyfinConfig: JellyfinConfig = JellyfinConfig(),
    val chartBridgeConfig: ChartBridgeConfig = ChartBridgeConfig(),
    val aiConfig: AiConfig = AiConfig(),
    val defaultUsername: String = "房主",
    val fairRoundRobinEnabled: Boolean = true,
    val lanServerPort: Int = 8899,
    val lanRoomPasscode: String = "",
    val lanAutoStart: Boolean = true,
    val subtitleFontSizeSp: Float = 24f,
    val hdForceMode: Boolean = false,
    val uiScale: Float = 0.92f,
    val themeAppearanceMode: com.example.ui.theme.ThemeAppearanceMode = com.example.ui.theme.ThemeAppearanceMode.DARK,
    val activeStylePackId: String = com.example.ui.theme.StylePackManager.DEFAULT_PACK_ID,
    val customStylePacksJson: String = "",
    val styleVisualTuningJson: String = "",
    val musicPlaybackSchedule: MusicPlaybackSchedule = MusicPlaybackSchedule(),
    val githubReleaseRepo: String = DEFAULT_GITHUB_RELEASE_REPO,
    val sidebarDisplayMode: SidebarDisplayMode = SidebarDisplayMode.EXPANDED,
    val videoGridLayout: Boolean = true,
    val searchHistoryJson: String = "[]",
    val dynamicIslandEnabled: Boolean = true,
    val statusBarLyricEnabled: Boolean = true,
    val audioCacheMaxMb: Int = 2048
) {
    companion object {
        val DEFAULT_GITHUB_RELEASE_REPO: String
            get() = com.example.BuildConfig.DEFAULT_GITHUB_REPO.trim().ifEmpty { "skymilong/NeonAuraPlay" }
    }
}

enum class VideoResizeMode(val label: String) {
    FIT("适应"),
    ZOOM("铺满"),
    FILL("拉伸")
}

enum class VocalChannelMode(val label: String) {
    STEREO("立体声"),
    LEFT_ONLY("左声道(伴奏)"),
    RIGHT_ONLY("右声道(原唱)")
}

data class SubtitleTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean,
    val mimeType: String? = null
)

data class RemoteMediaItem(
    val serverId: Long,
    val remotePath: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val title: String,
    val artist: String,
    val parentPath: String,
    val isVideo: Boolean,
    val isSubtitle: Boolean
)

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

enum class SubtitleSourceType(val label: String) {
    OPENLIST_SAME_DIR("OpenList 同目录"),
    OPENLIST_SEARCH("OpenList 搜索"),
    LRCLIB_ONLINE("LRCLIB 在线歌词"),
    LOCAL_CACHE("本地缓存")
}

data class SubtitleCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val format: String,
    val sourceType: SubtitleSourceType,
    val remotePath: String? = null,
    val serverId: Long? = null,
    val rawContent: String? = null,
    val durationSec: Int? = null
)

data class SingerSummary(
    val username: String,
    val totalSings: Int,
    val distinctSongs: Int,
    val lastSungAt: Long
)

data class AudioTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean,
    val isSupported: Boolean = true,
    val mimeType: String? = null,
    val channelCount: Int = 2,
    val sampleRate: Int = 44100
)

data class LanServerStatus(
    val isRunning: Boolean = false,
    val ipAddress: String = "",
    val port: Int = 8899,
    val url: String = "",
    val passcodeRequired: Boolean = false,
    val activeGuestCount: Int = 0,
    val error: String? = null
)

object MediaFileParser {
    val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "webm", "avi", "m4v", "ts", "flv", "mpg", "mpeg")
    val AUDIO_EXTENSIONS = setOf("flac", "mp3", "m4a", "aac", "ogg", "opus", "wav", "alac", "wma")
    val SUBTITLE_EXTENSIONS = setOf("lrc", "srt", "ass", "ssa", "vtt")

    fun isVideoFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in VIDEO_EXTENSIONS
    }

    fun isAudioFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in AUDIO_EXTENSIONS
    }

    fun isSubtitleFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in SUBTITLE_EXTENSIONS
    }

    fun parseTitleAndArtist(fileName: String): Pair<String, String> {
        val base = fileName.substringBeforeLast('.').trim()
        val cleaned = base
            .replace(Regex("\\[(?:4K|1080P|720P|KTV|MV|HD|原版|伴奏|国语|粤语|Hi-Res).*?]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\((?:KTV|MV|Official.*?|HD|4K)\\)", RegexOption.IGNORE_CASE), "")
            .trim()

        val separators = listOf(" - ", " – ", " — ", "-")
        for (sep in separators) {
            val idx = cleaned.indexOf(sep)
            if (idx > 0 && idx < cleaned.length - sep.length) {
                val left = cleaned.substring(0, idx).trim()
                val right = cleaned.substring(idx + sep.length).trim()
                if (left.isNotEmpty() && right.isNotEmpty()) {
                    return right to left // "Artist - Title" -> (Title, Artist)
                }
            }
        }
        return (cleaned.ifEmpty { base }) to "未知歌手"
    }

    fun normalizeSongKey(title: String, artist: String): String {
        val cleanTitle = title.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")
        val cleanArtist = artist.lowercase().replace("未知歌手", "").replace(Regex("[^\\p{L}\\p{N}]"), "")
        return "$cleanTitle|$cleanArtist"
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "--"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format("%.2f GB", gb)
            mb >= 1.0 -> String.format("%.1f MB", mb)
            kb >= 1.0 -> String.format("%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatDurationMs(ms: Long): String {
        if (ms <= 0L) return "--:--"
        val totalSec = ms / 1000L
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return String.format("%02d:%02d", min, sec)
    }

    /**
     * Normalizes ffmpeg/Jellyfin container lists such as "mov,mp4,m4a,3gp,3g2,mj2"
     * or "matroska,webm" into a crisp single-token badge like "M4A", "MP4", "MKV", "FLAC".
     */
    fun formatShortContainer(raw: String?, preferAudio: Boolean = true): String? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val tokens = cleaned.split(',', ';', '/', ' ')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        if (tokens.size == 1) {
            val single = tokens.first()
            return when (single) {
                "matroska" -> "MKV"
                "mpegts" -> "TS"
                else -> single.uppercase().take(6)
            }
        }
        val priority = if (preferAudio) {
            listOf("flac", "alac", "m4a", "aac", "mp3", "opus", "ogg", "wav", "wma", "mp4", "mkv", "mov")
        } else {
            listOf("mkv", "matroska", "mp4", "mov", "webm", "avi", "m4v", "ts", "flv")
        }
        val picked = priority.firstOrNull { it in tokens } ?: tokens.first()
        return when (picked) {
            "matroska" -> "MKV"
            "mpegts" -> "TS"
            else -> picked.uppercase().take(6)
        }
    }
}

/**
 * Live connectivity / sync indicator shown alongside the Home overall refresh button.
 */
enum class HomeConnectionStatus(val shortLabel: String) {
    IDLE("等待连接"),
    SYNCING("同步中"),
    ONLINE("已连接"),
    OFFLINE("离线缓存")
}

/**
 * Snapshot of local stream-and-cache audio storage + lightweight metadata/lyrics cache.
 */
data class MusicCacheUiState(
    val audioUsedBytes: Long = 0L,
    val metadataUsedBytes: Long = 0L,
    val maxBytes: Long = 2048L * 1024L * 1024L,
    val fullyCachedTrackIds: Set<String> = emptySet(),
    val partialCachedCount: Int = 0,
    val cachedTracks: List<JellyfinTrack> = emptyList(),
    val perTrackBytes: Map<String, Long> = emptyMap(),
    val isRefreshing: Boolean = false,
    val isClearing: Boolean = false
) {
    val totalUsedBytes: Long
        get() = (audioUsedBytes + metadataUsedBytes).coerceAtLeast(0L)

    val usageRatio: Float
        get() = if (maxBytes <= 0L) 0f else (audioUsedBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)

    val playableCount: Int
        get() = fullyCachedTrackIds.size

    fun isTrackPlayableOffline(trackId: String): Boolean = trackId in fullyCachedTrackIds
}
