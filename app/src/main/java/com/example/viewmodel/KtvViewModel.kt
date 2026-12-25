package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatMessage
import com.example.ai.AiToolAction
import com.example.ai.AiUiRegistry
import com.example.ai.AppCapabilityRegistry
import com.example.ai.CustomAiServiceClient
import com.example.ai.FastKtvCommand
import com.example.ai.VoiceEngineState
import com.example.ai.VoiceInterruptEngine
import com.example.ai.VoiceUiStatus
import com.example.data.local.CachedSongEntity
import com.example.data.local.KtvDatabase
import com.example.data.local.LocalVideoEntity
import com.example.data.local.MediaServerEntity
import com.example.data.local.OfflineMusicCatalogStore
import com.example.data.local.PersonalPlaylistItemEntity
import com.example.data.local.QueueItemEntity
import com.example.data.local.SingerSongStatEntity
import com.example.data.local.VideoWatchHistoryEntity
import com.example.data.model.AiConfig
import com.example.data.model.AiProtocol
import com.example.data.model.AppMode
import com.example.data.model.AppSettings
import com.example.data.model.AppTab
import com.example.data.model.ChartHubUiState
import com.example.data.model.ExternalSourceOption
import com.example.data.model.HomeConnectionStatus
import com.example.data.model.MusicCacheUiState
import com.example.data.model.MusicChartTrack
import com.example.data.model.SubscriptionHubUiState
import com.example.data.model.UnifiedVideoItem
import com.example.data.model.VideoSourceTab
import com.example.data.model.VideoSourceType
import com.example.data.model.VideoSubMode
import com.example.data.model.DownloadStatus
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinLibraryView
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.LanServerStatus
import com.example.data.model.LibraryIndexStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.MediaListSortOption
import com.example.data.model.MediaListSorter
import com.example.data.model.AudiobookEpisodeSegment
import com.example.data.model.AudiobookPagination
import com.example.data.model.MusicPlayMode
import com.example.data.model.MusicPlaybackSchedule
import com.example.data.model.MusicSearchSuggestion
import com.example.data.model.ProtocolMode
import com.example.data.model.RemoteMediaItem
import com.example.data.model.SearchHistoryCodec
import com.example.data.model.ServiceTestState
import com.example.data.model.SidebarDisplayMode
import com.example.data.model.SingerSummary
import com.example.data.model.SubtitleCandidate
import com.example.data.model.SubtitleCue
import com.example.data.model.VideoResizeMode
import com.example.data.model.VocalChannelMode
import com.example.data.network.JellyfinApiClient
import com.example.data.network.OpenListWebDavClient
import com.example.data.network.PlaylistPermissionException
import com.example.data.network.ServerConnectionResult
import com.example.data.repo.KtvRepository
import com.example.player.AudioStreamCacheManager
import com.example.data.settings.AppSessionStateStore
import com.example.data.settings.LocalFavoritesStore
import com.example.data.settings.PersistedAppSessionState
import com.example.data.settings.PersistedAudiobookWindow
import com.example.data.settings.PersistedLibrarySnapshot
import com.example.data.settings.SettingsStore
import com.example.data.subtitle.SubtitleParser
import com.example.data.subtitle.SubtitleSearchService
import com.example.ui.theme.StylePackManager
import com.example.ui.theme.ThemeAppearanceMode
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.DiagLogEntry
import com.example.diagnostics.KtvDiagnosticsLog
import com.example.lan.LanPlaybackBridge
import com.example.lan.LanWebKtvServer
import com.example.lan.QrCodeGenerator
import com.example.data.model.TrackSourceReplaceUiState
import com.example.player.DynamicIslandBridge
import com.example.player.KtvPlayerController
import com.example.player.PlaybackRuntimeHolder
import com.example.player.PlayerUiState
import com.example.player.TrackSourcePreviewPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.concurrent.atomic.AtomicLong

data class DiscoverUiState(
    val searchQuery: String = "",
    val currentBrowsePath: String = "/",
    val isBrowseMode: Boolean = false,
    val onlyCachedFilter: Boolean = false,
    val isLoading: Boolean = false,
    val items: List<RemoteMediaItem> = emptyList(),
    val error: String? = null
)

enum class MusicLibrarySection(val label: String) {
    ALBUMS("专辑"),
    ARTISTS("歌手"),
    PLAYLISTS("歌单"),
    FAVORITES("喜欢")
}

enum class MusicLibraryDisplayLayout(val label: String) {
    GRID("方块"),
    LIST("列表")
}

data class MusicUiState(
    val searchQuery: String = "",
    val libraries: List<JellyfinLibraryView> = emptyList(),
    val selectedLibraryId: String? = null,
    val librarySection: MusicLibrarySection = MusicLibrarySection.ALBUMS,
    val libraryDisplayLayout: MusicLibraryDisplayLayout = MusicLibraryDisplayLayout.GRID,
    val playlists: List<JellyfinPlaylist> = emptyList(),
    val selectedPlaylist: JellyfinPlaylist? = null,
    val dailyPicks: List<JellyfinTrack> = emptyList(),
    val recentTracks: List<JellyfinTrack> = emptyList(),
    val favoriteTracks: List<JellyfinTrack> = emptyList(),
    val latestAlbums: List<JellyfinAlbum> = emptyList(),
    val artists: List<JellyfinArtist> = emptyList(),
    val artistsTotalCount: Int = 0,
    val isLoadingMoreArtists: Boolean = false,
    val selectedArtist: JellyfinArtist? = null,
    val selectedArtistAlbums: List<JellyfinAlbum> = emptyList(),
    val albums: List<JellyfinAlbum> = emptyList(),
    val albumsTotalCount: Int = 0,
    val isLoadingMoreAlbums: Boolean = false,
    val selectedAlbum: JellyfinAlbum? = null,
    val tracks: List<JellyfinTrack> = emptyList(),
    val tracksTotalCount: Int = 0,
    val isLoadingMoreTracks: Boolean = false,
    // Isolated drill-down state (Artist / Album / Playlist) so navigating between collections
    // never flashes tracks from the previous page or overwrites top-level library tracks.
    val activeCollectionKey: String? = null,
    val collectionTracks: List<JellyfinTrack> = emptyList(),
    val collectionTracksTotalCount: Int = 0,
    val isLoadingCollection: Boolean = false,
    val isLoadingMoreCollectionTracks: Boolean = false,
    val drillDownSearchQuery: String = "",
    val collectionTrackSort: MediaListSortOption = MediaListSortOption.RATING,
    val artistAlbumSort: MediaListSortOption = MediaListSortOption.RATING,
    val libraryAlbumSort: MediaListSortOption = MediaListSortOption.RATING,
    val libraryArtistSort: MediaListSortOption = MediaListSortOption.RATING,
    val favoriteTrackSort: MediaListSortOption = MediaListSortOption.RATING,
    val isLoading: Boolean = false,
    val isRefreshingDaily: Boolean = false,
    val error: String? = null,
    val queue: List<JellyfinTrack> = emptyList(),
    val currentIndex: Int = -1,
    val playMode: MusicPlayMode = MusicPlayMode.LOOP_ALL,
    val currentLyrics: List<SubtitleCue> = emptyList(),
    val sleepTimerRemainingSec: Int = 0,
    val sleepTimerPresetMinutes: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val testStatus: String? = null,
    val testState: ServiceTestState = ServiceTestState.IDLE,
    val isTesting: Boolean = false,
    val connectionStatus: HomeConnectionStatus = HomeConnectionStatus.IDLE,
    val lastSyncAtMs: Long = 0L,
    val isOfflineFallback: Boolean = false
) {
    val currentTrack: JellyfinTrack?
        get() = queue.getOrNull(currentIndex)

    val selectedLibrary: JellyfinLibraryView?
        get() = selectedLibraryId?.let { id -> libraries.firstOrNull { it.id == id } }

    val hasMoreTracks: Boolean
        get() = tracks.isNotEmpty() && tracks.size < tracksTotalCount

    val hasMoreCollectionTracks: Boolean
        get() = collectionTracks.isNotEmpty() && collectionTracks.size < collectionTracksTotalCount

    val hasMoreAlbums: Boolean
        get() = albums.isNotEmpty() && albums.size < albumsTotalCount

    val hasMoreArtists: Boolean
        get() = artists.isNotEmpty() && artists.size < artistsTotalCount
}

enum class MusicSearchPhase {
    IDLE,
    SUGGESTING,
    RESULTS
}

data class MusicSearchUiState(
    val query: String = "",
    val phase: MusicSearchPhase = MusicSearchPhase.IDLE,
    val suggestions: List<MusicSearchSuggestion> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val isSearching: Boolean = false,
    val isLoadingMoreTracks: Boolean = false,
    val tracks: List<JellyfinTrack> = emptyList(),
    val tracksTotalCount: Int = 0,
    val artists: List<JellyfinArtist> = emptyList(),
    val artistsTotalCount: Int = 0,
    val albums: List<JellyfinAlbum> = emptyList(),
    val albumsTotalCount: Int = 0,
    val playlists: List<JellyfinPlaylist> = emptyList(),
    val error: String? = null,
    val externalTracks: List<MusicChartTrack> = emptyList(),
    val externalAvailableSources: List<ExternalSourceOption> = emptyList(),
    val selectedExternalSourceGroup: String = "all",
    val isSearchingExternal: Boolean = false,
    val externalSearchAttempted: Boolean = false,
    val externalSearchError: String? = null,
    val externalSearchUnsupported: Boolean = false
) {
    val hasMoreTracks: Boolean
        get() = tracks.isNotEmpty() && tracks.size < tracksTotalCount

    val filteredExternalTracks: List<MusicChartTrack>
        get() {
            val key = selectedExternalSourceGroup.trim().lowercase()
            if (key.isEmpty() || key == "all") return externalTracks
            return externalTracks.filter { it.resolvedSourceGroup == key }
        }
}

data class AudiobookDetailState(
    val album: JellyfinAlbum? = null,
    val totalEpisodes: Int = 0,
    val selectedSegmentIndex: Int = 0,
    val sortAscending: Boolean = true,
    val isRangePanelExpanded: Boolean = false,
    val episodes: List<JellyfinTrack> = emptyList(),
    val isLoadingSegment: Boolean = false,
    val isInBookSearchActive: Boolean = false,
    val inBookSearchQuery: String = "",
    val inBookSearchResults: List<JellyfinTrack> = emptyList(),
    val isSearchingInBook: Boolean = false,
    val error: String? = null
) {
    val segments: List<AudiobookEpisodeSegment>
        get() = AudiobookPagination.buildSegments(totalEpisodes)

    val activeSegment: AudiobookEpisodeSegment?
        get() = segments.getOrNull(selectedSegmentIndex) ?: segments.firstOrNull()
}

internal data class AudiobookQueueWindow(
    val albumId: String,
    val albumName: String,
    val totalEpisodes: Int,
    val windowStartIndex: Int,
    val windowEndIndex: Int,
    val isLoadingNext: Boolean = false,
    val isLoadingPrev: Boolean = false
)

internal data class LibraryPlaybackSnapshot(
    val queue: List<JellyfinTrack> = emptyList(),
    val currentIndex: Int = -1,
    val playMode: MusicPlayMode = MusicPlayMode.LOOP_ALL,
    val playbackSpeed: Float = 1.0f,
    val savedPositionMs: Long = 0L,
    val currentLyrics: List<SubtitleCue> = emptyList(),
    val audiobookQueueWindow: AudiobookQueueWindow? = null
)

/**
 * Pure per-library playback queue isolator so switching between Jellyfin libraries
 * (e.g. Music <-> Audiobook) snapshots the outgoing library's queue/position and
 * restores the target library's independent queue paused.
 */
internal class PerLibraryQueueIsolationStore {
    private val snapshots = LinkedHashMap<String, LibraryPlaybackSnapshot>()

    fun normalizeKey(libraryId: String?): String =
        libraryId?.trim()?.takeIf { it.isNotEmpty() } ?: "__default__"

    fun switchLibrary(
        fromLibraryId: String?,
        toLibraryId: String?,
        outgoingSnapshot: LibraryPlaybackSnapshot
    ): LibraryPlaybackSnapshot {
        val fromKey = normalizeKey(fromLibraryId)
        val toKey = normalizeKey(toLibraryId)
        if (fromKey == toKey) return outgoingSnapshot
        if (outgoingSnapshot.queue.isNotEmpty() || fromLibraryId != null) {
            snapshots[fromKey] = outgoingSnapshot
        }
        return snapshots[toKey] ?: LibraryPlaybackSnapshot()
    }

    fun getSnapshot(libraryId: String?): LibraryPlaybackSnapshot? =
        snapshots[normalizeKey(libraryId)]

    fun putSnapshot(libraryId: String?, snapshot: LibraryPlaybackSnapshot) {
        snapshots[normalizeKey(libraryId)] = snapshot
    }

    fun exportAllSnapshots(): Map<String, LibraryPlaybackSnapshot> =
        LinkedHashMap(snapshots)

    fun importAllSnapshots(restored: Map<String, LibraryPlaybackSnapshot>) {
        snapshots.clear()
        restored.forEach { (k, v) ->
            snapshots[normalizeKey(k)] = v
        }
    }

    fun clearAll() {
        snapshots.clear()
    }
}

data class SubtitleSheetState(
    val isOpen: Boolean = false,
    val targetSongId: Long? = null,
    val query: String = "",
    val isSearching: Boolean = false,
    val candidates: List<SubtitleCandidate> = emptyList(),
    val statusMessage: String? = null
)

class KtvViewModel(application: Application) : AndroidViewModel(application) {

    private val db = KtvDatabase.getInstance(application)
    internal val settingsStore = SettingsStore(application)
    private val openListClient = OpenListWebDavClient()
    internal val jellyfinClient = JellyfinApiClient()
    internal val chartBridgeClient = com.example.data.network.ChartBridgeClient()
    internal val subtitleSearchService = SubtitleSearchService(openListClient)

    val repository = KtvRepository(
        context = application,
        db = db,
        settingsStore = settingsStore,
        openListClient = openListClient,
        subtitleSearchService = subtitleSearchService
    )

    val playerController: KtvPlayerController = PlaybackRuntimeHolder.getOrCreateController(application)
    val dynamicIslandBridge = DynamicIslandBridge(application)
    val aiUiRegistry = AiUiRegistry()
    val capabilityRegistry = AppCapabilityRegistry()
    private val aiClient = CustomAiServiceClient()

    private var activeAiJob: Job? = null
    private var ktvSearchDebounceJob: Job? = null
    private var musicSearchDebounceJob: Job? = null
    private var musicLyricsJob: Job? = null
    private var musicSleepTimerJob: Job? = null
    private var lastScheduleStartTriggerKey: String? = null
    private var lastScheduleStopTriggerKey: String? = null
    private var pendingScheduledAutoStart: Boolean = false
    private var fetchedJellyfinUserOnce: Boolean = false

    val voiceEngine = VoiceInterruptEngine(
        context = application,
        onFastCommand = { cmd -> handleFastPlaybackCommand(cmd) },
        onFinalTranscript = { transcript -> submitAiCommand(transcript) },
        onInterruptActiveWork = { cancelActiveAiPipeline() },
        onAudioDuckChanged = { ducked -> playerController.setAudioDucking(ducked) }
    )

    private val lanBridge = object : LanPlaybackBridge {
        override fun getPlaybackSnapshot(): JSONObject {
            val currentItem = currentQueueItem.value
            val p = playerState.value
            return JSONObject().apply {
                put("title", currentItem?.title.orEmpty())
                put("artist", currentItem?.artist.orEmpty())
                put("orderedBy", currentItem?.orderedBy.orEmpty())
                put("isPlaying", p.isPlaying)
                put("positionMs", p.positionMs)
                put("durationMs", p.durationMs)
                put("audioLabel", p.activeAudioLabel)
            }
        }

        override suspend fun handleControlAction(action: String, value: String?): String {
            return withContext(Dispatchers.Main.immediate) {
                when (action) {
                    "play_pause" -> {
                        playerController.togglePlayPause()
                        if (playerController.state.value.isPlaying) "已继续播放" else "已暂停播放"
                    }
                    "next" -> {
                        skipToNextSong()
                        "已切到下一首"
                    }
                    "replay" -> {
                        playerController.replay()
                        "已重唱当前歌曲"
                    }
                    "toggle_vocal" -> playerController.toggleVocalAccompaniment()
                    "volume_up" -> {
                        playerController.adjustVolume(0.12f)
                        "音量已调高"
                    }
                    "volume_down" -> {
                        playerController.adjustVolume(-0.12f)
                        "音量已调低"
                    }
                    "toggle_fair" -> {
                        val enabled = value?.toBooleanStrictOrNull() ?: !settings.value.fairRoundRobinEnabled
                        repository.toggleFairRoundRobin(enabled)
                        if (enabled) "已开启一人一首公平轮唱" else "已切换为先点先唱顺序"
                    }
                    "sub_offset" -> {
                        val delta = value?.toLongOrNull() ?: 0L
                        adjustCurrentSubtitleOffset(delta)
                        "字幕偏移已调整 ${delta}ms"
                    }
                    else -> "已收到控制指令"
                }
            }
        }
    }

    val lanServer = LanWebKtvServer(repository, lanBridge)

    private val releaseChecker = com.example.data.network.GitHubReleaseChecker()
    private val _updateCheckState = MutableStateFlow<com.example.data.network.UpdateCheckUiState>(
        com.example.data.network.UpdateCheckUiState.Idle
    )
    val updateCheckState: StateFlow<com.example.data.network.UpdateCheckUiState> = _updateCheckState.asStateFlow()

    private val _pendingWhatsNewRelease = MutableStateFlow<com.example.data.settings.AppReleaseEntry?>(null)
    val pendingWhatsNewRelease: StateFlow<com.example.data.settings.AppReleaseEntry?> = _pendingWhatsNewRelease.asStateFlow()

    private val _pendingUpdatePromptRelease = MutableStateFlow<com.example.data.network.GitHubReleaseInfo?>(null)
    val pendingUpdatePromptRelease: StateFlow<com.example.data.network.GitHubReleaseInfo?> = _pendingUpdatePromptRelease.asStateFlow()

    // --- Core Reactive Flows ---

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val servers: StateFlow<List<MediaServerEntity>> = repository.serversFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cachedSongs: StateFlow<List<CachedSongEntity>> = repository.cachedSongsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeQueue: StateFlow<List<QueueItemEntity>> = repository.activeQueueFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val singerSummaries: StateFlow<List<SingerSummary>> = repository.singerSummariesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSingerStats: StateFlow<List<SingerSongStatEntity>> = repository.allSingerStatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPersonalPlaylists: StateFlow<List<PersonalPlaylistItemEntity>> = repository.allPersonalPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localVideos: StateFlow<List<LocalVideoEntity>> = repository.localVideosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val videoWatchHistory: StateFlow<List<VideoWatchHistoryEntity>> = repository.videoWatchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playerState: StateFlow<PlayerUiState> = playerController.state
    val lanStatus: StateFlow<LanServerStatus> = lanServer.status
    val voiceStatus: StateFlow<VoiceUiStatus> = voiceEngine.status

    val currentQueueItem: StateFlow<QueueItemEntity?> = activeQueue
        .combine(cachedSongs) { queue, _ -> queue.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val currentStageSong: StateFlow<CachedSongEntity?> = combine(activeQueue, cachedSongs) { queue, songs ->
        val head = queue.firstOrNull() ?: return@combine null
        songs.firstOrNull { it.id == head.cachedSongId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // --- UI Screen State ---

    internal val _selectedTab = MutableStateFlow(AppTab.DISCOVER)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    internal val _isStageFullscreen = MutableStateFlow(false)
    val isStageFullscreen: StateFlow<Boolean> = _isStageFullscreen.asStateFlow()

    private val _isStageCollapsed = MutableStateFlow(false)
    val isStageCollapsed: StateFlow<Boolean> = _isStageCollapsed.asStateFlow()

    val diagnosticLogs: StateFlow<List<DiagLogEntry>> = KtvDiagnosticsLog.entries
    val indexStatus: StateFlow<LibraryIndexStatus> = repository.indexStatus

    private val _discoverState = MutableStateFlow(DiscoverUiState())
    val discoverState: StateFlow<DiscoverUiState> = _discoverState.asStateFlow()

    internal val _videoHubState = MutableStateFlow(VideoHubUiState())
    val videoHubState: StateFlow<VideoHubUiState> = _videoHubState.asStateFlow()

    internal val _musicState = MutableStateFlow(MusicUiState())
    val musicState: StateFlow<MusicUiState> = _musicState.asStateFlow()

    internal val _chartHubState = MutableStateFlow(ChartHubUiState())
    val chartHubState: StateFlow<ChartHubUiState> = _chartHubState.asStateFlow()
    internal val chartImportPollJobs = mutableMapOf<String, Job>()
    internal val inFlightImportSubmitKeys = mutableSetOf<String>()
    internal var chartAutoLoadKey: String? = null
    internal var chartDetailLoadJob: Job? = null
    internal val chartDetailLoadEpoch = AtomicLong(0L)
    internal val chartDetailCache = BoundedLruTtlCache<CachedChartDetailEntry>(
        maxEntries = 8,
        staleAfterMs = 120_000L,
        timestampExtractor = { it.cachedAtMs }
    )

    internal val _subscriptionHubState = MutableStateFlow(SubscriptionHubUiState())
    val subscriptionHubState: StateFlow<SubscriptionHubUiState> = _subscriptionHubState.asStateFlow()
    internal var subscriptionAutoKey: String? = null
    internal var lastSubscriptionForegroundSyncMs: Long = 0L

    internal val _trackSourceReplaceState = MutableStateFlow(TrackSourceReplaceUiState())
    val trackSourceReplaceState: StateFlow<TrackSourceReplaceUiState> = _trackSourceReplaceState.asStateFlow()
    internal var replaceSourceSearchJob: Job? = null
    internal val autoResolvedReplaceTaskIds = mutableSetOf<String>()
    internal val completedReplaceTaskIds = mutableSetOf<String>()
    @Volatile
    internal var sourcePreviewInitialized: Boolean = false
    internal val sourcePreviewPlayer: TrackSourcePreviewPlayer by lazy {
        sourcePreviewInitialized = true
        TrackSourcePreviewPlayer(application)
    }
    internal var sourcePreviewObserverJob: Job? = null

    internal val offlineCatalogStore = OfflineMusicCatalogStore(application)
    internal val audioStreamCache: AudioStreamCacheManager by lazy {
        AudioStreamCacheManager.getInstance(application, settings.value.audioCacheMaxMb)
    }
    internal val _musicCacheState = MutableStateFlow(MusicCacheUiState())
    val musicCacheState: StateFlow<MusicCacheUiState> = _musicCacheState.asStateFlow()

    internal val _musicSearchState = MutableStateFlow(MusicSearchUiState())
    val musicSearchState: StateFlow<MusicSearchUiState> = _musicSearchState.asStateFlow()
    private var globalMusicSearchJob: Job? = null
    internal var externalMusicSearchJob: Job? = null
    private var searchSuggestionJob: Job? = null
    private var drillDownSearchJob: Job? = null

    // Multi-library & drill-down concurrency guards + bounded in-memory LRU caches
    private var libraryLoadJob: Job? = null
    private val libraryLoadEpoch = AtomicLong(0L)
    private var collectionLoadJob: Job? = null
    private val collectionLoadEpoch = AtomicLong(0L)
    private var openArtistLookupJob: Job? = null
    private var loadMoreTracksJob: Job? = null
    private var loadMoreAlbumsJob: Job? = null
    private var loadMoreArtistsJob: Job? = null
    private var playlistOriginalTrackOrder: Map<String, Int> = emptyMap()
    private var lastCacheAccountScope: String = ""
    private val libraryCatalogCache = BoundedLruTtlCache<LibraryCatalogSnapshot>(
        maxEntries = 8,
        staleAfterMs = 90_000L,
        timestampExtractor = { it.cachedAtMs }
    )
    private val collectionDetailCache = BoundedLruTtlCache<CollectionDetailSnapshot>(
        maxEntries = 24,
        staleAfterMs = 180_000L,
        timestampExtractor = { it.cachedAtMs }
    )

    private val _audiobookDetailState = MutableStateFlow(AudiobookDetailState())
    val audiobookDetailState: StateFlow<AudiobookDetailState> = _audiobookDetailState.asStateFlow()
    private var audiobookSegmentJob: Job? = null
    private var audiobookSearchJob: Job? = null
    private var audiobookQueueBuildJob: Job? = null
    private var activeAudiobookQueueWindow: AudiobookQueueWindow? = null
    private val libraryQueueStore = PerLibraryQueueIsolationStore()
    private var pendingRestoredLibraryTrackId: String? = null
    private var pendingRestoredPositionMs: Long = 0L
    private val sessionPersistMutex = Mutex()
    private val sessionBackgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var sessionRestoreCompleted: Boolean = false
    private var restoreSessionJob: Job? = null
    private var persistSessionJob: Job? = null

    private val _subtitleSheet = MutableStateFlow(SubtitleSheetState())
    val subtitleSheet: StateFlow<SubtitleSheetState> = _subtitleSheet.asStateFlow()

    internal val _currentSubtitleCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val currentSubtitleCues: StateFlow<List<SubtitleCue>> = _currentSubtitleCues.asStateFlow()

    private val _showLanQrDialog = MutableStateFlow(false)
    val showLanQrDialog: StateFlow<Boolean> = _showLanQrDialog.asStateFlow()

    private val _lanQrBitmap = MutableStateFlow<Bitmap?>(null)
    val lanQrBitmap: StateFlow<Bitmap?> = _lanQrBitmap.asStateFlow()

    private val _showAiConsole = MutableStateFlow(false)
    val showAiConsole: StateFlow<Boolean> = _showAiConsole.asStateFlow()

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(
        listOf(
            AiChatMessage(
                isUser = false,
                text = "你好！我是 NeonAuraPlay 智能影音管家。支持音乐播放与三源视频观影，视频内可一键切换 K 歌模式，随时语音指令我点歌、找片、调倍速或排障。"
            )
        )
    )
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    internal val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private val toastSeqCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val _toastSeq = MutableStateFlow(0L)
    val toastSeq: StateFlow<Long> = _toastSeq.asStateFlow()

    private val _serverTestResult = MutableStateFlow<ServerConnectionResult?>(null)
    val serverTestResult: StateFlow<ServerConnectionResult?> = _serverTestResult.asStateFlow()

    private val _serverTestState = MutableStateFlow(ServiceTestState.IDLE)
    val serverTestState: StateFlow<ServiceTestState> = _serverTestState.asStateFlow()

    private val _aiTestStatus = MutableStateFlow<String?>(null)
    val aiTestStatus: StateFlow<String?> = _aiTestStatus.asStateFlow()

    private val _aiTestState = MutableStateFlow(ServiceTestState.IDLE)
    val aiTestState: StateFlow<ServiceTestState> = _aiTestState.asStateFlow()

    private var lastLoadedSubtitleKey: String? = null
    internal var lastLoadedQueueItemId: Long? = null

    init {
        KtvDiagnosticsLog.info(DiagCategory.UI, "应用启动初始化")
        restoreSessionJob = viewModelScope.launch { restorePersistedSession() }
        registerAllAppCapabilities(capabilityRegistry)
        bindSystemMediaControls()
        observeStagePlaybackLifecycle()
        observeLanAutoStart()
        observeSongEndAutoAdvance()
        observeSubtitleReload()
        observeSeamlessKtvIndexWarmup()
        observeJellyfinAutoLoadAndProgress()
        observeVideoProgressPersistence()
        observeAudioRouteNotices()
        observeMusicPlaybackSchedule()
        observeDynamicIslandLiveLyrics()
        observeChartBridgeAutoLoad()
        observeSubscriptionsAutoLoad()
        playerController.onCacheStatusMayHaveChanged = { refreshAudioCacheStats() }
        refreshAudioCacheStats()
        runStartupWhatsNewAndUpdateCheck()
    }

    private fun runStartupWhatsNewAndUpdateCheck() {
        viewModelScope.launch {
            restoreSessionJob?.join()
            val buildInfo = com.example.data.settings.AppRuntimeBuildInfo()
            val lastSeenWhatsNew = runCatching { settingsStore.getLastSeenWhatsNewVersion() }.getOrDefault("")
            if (com.example.data.settings.AppVersionCatalog.shouldShowWhatsNew(lastSeenWhatsNew, buildInfo.versionName)) {
                _pendingWhatsNewRelease.value = com.example.data.settings.AppVersionCatalog
                    .buildHistory(buildInfo.versionName)
                    .firstOrNull()
            }
            // Wait briefly after cold start so UI & media library finish initial rendering before network check
            delay(900L)
            val currentRepo = runCatching { settingsStore.getCurrentSettings().githubReleaseRepo }
                .getOrDefault(settings.value.githubReleaseRepo)
            checkForAppUpdatesSuspend(repoOverride = currentRepo, silent = true)
        }
    }

    fun dismissWhatsNewAndMarkSeen() {
        _pendingWhatsNewRelease.value = null
        val currentVersion = com.example.data.settings.AppRuntimeBuildInfo().versionName
        viewModelScope.launch {
            runCatching { settingsStore.updateLastSeenWhatsNewVersion(currentVersion) }
        }
    }

    fun dismissUpdatePromptForSession() {
        _pendingUpdatePromptRelease.value = null
    }

    fun ignoreUpdatePromptVersion(tagName: String) {
        _pendingUpdatePromptRelease.value = null
        viewModelScope.launch {
            runCatching { settingsStore.updateDismissedUpdateTag(tagName) }
            showToast("已忽略 $tagName 的更新提醒")
        }
    }

    private suspend fun restorePersistedSession() {
        try {
            val currentSettings = settingsStore.getCurrentSettings()
            val rawSession = settingsStore.getAppSessionStateJson()
            val saved = AppSessionStateStore.decode(rawSession) ?: return

            _selectedTab.value = saved.selectedTab
            _videoHubState.value = _videoHubState.value.copy(
                activeSource = saved.videoSourceTab,
                selectedJellyfinLibraryId = saved.selectedVideoLibraryId
            )

            val restoredSection = MusicLibrarySection.entries
                .firstOrNull { it.name == saved.musicLibrarySectionName }
                ?: MusicLibrarySection.ALBUMS

            val cfg = currentSettings.jellyfinConfig
            if (AppSessionStateStore.matchesAccount(saved.accountKey, cfg)) {
                val hydratedMap = LinkedHashMap<String, LibraryPlaybackSnapshot>()
                saved.librarySnapshots.forEach { (libKey, snap) ->
                    val rebuiltQueue = snap.queue.map { track ->
                        if (track.isChartPreview) track else jellyfinClient.rebuildTrackUrls(cfg, track)
                    }
                    val safeIdx = if (rebuiltQueue.isEmpty()) -1 else snap.currentIndex.coerceIn(0, rebuiltQueue.lastIndex)
                    hydratedMap[libKey] = LibraryPlaybackSnapshot(
                        queue = rebuiltQueue,
                        currentIndex = safeIdx,
                        playMode = snap.playMode,
                        playbackSpeed = snap.playbackSpeed,
                        savedPositionMs = snap.savedPositionMs,
                        audiobookQueueWindow = snap.audiobookWindow?.let { w ->
                            AudiobookQueueWindow(
                                albumId = w.albumId,
                                albumName = w.albumTitle,
                                totalEpisodes = w.totalEpisodes,
                                windowStartIndex = w.windowStartIndex,
                                windowEndIndex = w.windowEndIndex
                            )
                        }
                    )
                }
                libraryQueueStore.importAllSnapshots(hydratedMap)

                val activeSnap = libraryQueueStore.getSnapshot(saved.selectedMusicLibraryId)
                    ?: LibraryPlaybackSnapshot()
                activeAudiobookQueueWindow = activeSnap.audiobookQueueWindow

                val hydratedFavs = hydrateLocalFavoritesImmediately(cfg)
                val hydratedFavIds = hydratedFavs.map { it.id }.toSet()
                val reconciledActiveQueue = reconcileFavoriteFlags(activeSnap.queue, hydratedFavIds)

                _musicState.value = _musicState.value.copy(
                    selectedLibraryId = saved.selectedMusicLibraryId,
                    librarySection = restoredSection,
                    favoriteTracks = hydratedFavs.ifEmpty { _musicState.value.favoriteTracks },
                    queue = reconciledActiveQueue,
                    currentIndex = activeSnap.currentIndex,
                    playMode = activeSnap.playMode,
                    playbackSpeed = activeSnap.playbackSpeed
                )

                val restoredTrack = activeSnap.queue.getOrNull(activeSnap.currentIndex)
                val playerIsIdle = !playerController.exoPlayer.isPlaying &&
                    playerController.state.value.loadedStreamUrl.isNullOrBlank()
                if (restoredTrack != null) {
                    if (playerIsIdle) {
                        pendingRestoredLibraryTrackId = restoredTrack.id
                        pendingRestoredPositionMs = activeSnap.savedPositionMs
                        if (currentSettings.appMode == AppMode.MUSIC) {
                            playerController.setRepeatOne(activeSnap.playMode == MusicPlayMode.LOOP_ONE)
                            playerController.setPlaybackSpeed(activeSnap.playbackSpeed)
                            playerController.setPausedSnapshotPosition(
                                positionMs = activeSnap.savedPositionMs,
                                durationMs = restoredTrack.durationMs
                            )
                        }
                    }
                    loadMusicTrackLyrics(restoredTrack)
                }
                KtvDiagnosticsLog.info(
                    DiagCategory.UI,
                    "已恢复上次会话：页面=${saved.selectedTab.name}，媒体库=${saved.selectedMusicLibraryId ?: "默认"}，队列=${activeSnap.queue.size} 首，当前=${restoredTrack?.title ?: "无"}"
                )
            } else {
                _musicState.value = _musicState.value.copy(librarySection = restoredSection)
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            KtvDiagnosticsLog.error(DiagCategory.UI, "恢复上次会话状态失败：${t.message}")
        } finally {
            sessionRestoreCompleted = true
        }
    }

    private fun captureCurrentSessionState(): PersistedAppSessionState {
        val st = settings.value
        val cfg = st.jellyfinConfig
        val music = _musicState.value
        val video = _videoHubState.value
        val pState = playerController.state.value

        val allSnapshots = libraryQueueStore.exportAllSnapshots().toMutableMap()
        val curTrack = music.currentTrack
        val livePosMs = when {
            curTrack == null -> 0L
            pendingRestoredLibraryTrackId == curTrack.id && pState.loadedStreamUrl.isNullOrBlank() ->
                pendingRestoredPositionMs
            st.appMode == AppMode.MUSIC && pState.isAudioOnlyStream && pState.positionMs > 0L ->
                pState.positionMs
            pendingRestoredLibraryTrackId == curTrack.id ->
                pendingRestoredPositionMs
            else -> curTrack.playbackPositionMs
        }
        val activeKey = libraryQueueStore.normalizeKey(music.selectedLibraryId)
        val activeSnapshot = LibraryPlaybackSnapshot(
            queue = music.queue,
            currentIndex = music.currentIndex,
            playMode = music.playMode,
            playbackSpeed = music.playbackSpeed,
            savedPositionMs = livePosMs,
            audiobookQueueWindow = activeAudiobookQueueWindow
        )
        if (music.queue.isNotEmpty() || music.selectedLibraryId != null) {
            allSnapshots[activeKey] = activeSnapshot
        } else {
            allSnapshots.remove(activeKey)
        }

        val persistedSnapshots = LinkedHashMap<String, PersistedLibrarySnapshot>()
        allSnapshots.forEach { (libKey, snap) ->
            if (snap.queue.isNotEmpty() || snap.savedPositionMs > 0L) {
                persistedSnapshots[libKey] = PersistedLibrarySnapshot(
                    queue = snap.queue,
                    currentIndex = snap.currentIndex,
                    playMode = snap.playMode,
                    playbackSpeed = snap.playbackSpeed,
                    savedPositionMs = snap.savedPositionMs,
                    audiobookWindow = snap.audiobookQueueWindow?.let { w ->
                        PersistedAudiobookWindow(
                            albumId = w.albumId,
                            albumTitle = w.albumName,
                            totalEpisodes = w.totalEpisodes,
                            windowStartIndex = w.windowStartIndex,
                            windowEndIndex = w.windowEndIndex
                        )
                    }
                )
            }
        }

        return PersistedAppSessionState(
            accountKey = LocalFavoritesStore.accountKey(cfg),
            selectedTab = _selectedTab.value,
            musicLibrarySectionName = music.librarySection.name,
            selectedMusicLibraryId = music.selectedLibraryId,
            videoSourceTab = video.activeSource,
            selectedVideoLibraryId = video.selectedJellyfinLibraryId,
            librarySnapshots = persistedSnapshots,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    internal fun schedulePersistSession(immediate: Boolean = false) {
        if (!sessionRestoreCompleted) return
        if (immediate) {
            persistSessionJob?.cancel()
            val snapshot = captureCurrentSessionState()
            sessionBackgroundScope.launch {
                sessionPersistMutex.withLock {
                    runCatching {
                        settingsStore.updateAppSessionStateJson(AppSessionStateStore.encode(snapshot))
                    }
                }
            }
        } else {
            persistSessionJob?.cancel()
            persistSessionJob = viewModelScope.launch {
                delay(350L)
                val snapshot = captureCurrentSessionState()
                withContext(Dispatchers.IO) {
                    sessionPersistMutex.withLock {
                        runCatching {
                            settingsStore.updateAppSessionStateJson(AppSessionStateStore.encode(snapshot))
                        }
                    }
                }
            }
        }
    }

    fun onAppBackgrounded() {
        if (settings.value.appMode == AppMode.VIDEO) {
            persistCurrentVideoProgress(force = true)
        }
        schedulePersistSession(immediate = true)
    }

    fun onAppForegrounded() {
        refreshSubscriptionsOnForeground()
    }

    private fun bindSystemMediaControls() {
        playerController.canSystemSkipNext = {
            if (settings.value.appMode == AppMode.MUSIC) {
                _musicState.value.queue.size > 1
            } else {
                activeQueue.value.size > 1
            }
        }
        playerController.canSystemSkipPrevious = {
            if (settings.value.appMode == AppMode.MUSIC) {
                _musicState.value.queue.size > 1
            } else {
                activeQueue.value.isNotEmpty()
            }
        }
        playerController.onSystemSkipNext = {
            if (settings.value.appMode == AppMode.MUSIC) {
                playNextMusicTrack()
            } else {
                skipToNextSong()
            }
        }
        playerController.onSystemSkipPrevious = {
            if (settings.value.appMode == AppMode.MUSIC) {
                playPreviousMusicTrack()
            } else {
                playerController.replay()
            }
        }
        playerController.notifyQueueCapabilitiesChanged()
    }

    private fun observeAudioRouteNotices() {
        viewModelScope.launch {
            playerController.audioRouteEvents.collect { notice ->
                showToast(notice)
            }
        }
    }

    private fun observeDynamicIslandLiveLyrics() {
        viewModelScope.launch {
            combine(
                playerState,
                settings,
                musicState,
                videoHubState,
                currentQueueItem
            ) { p, st, music, videoHub, ktvHead ->
                val isMusic = st.appMode == AppMode.MUSIC
                val isKtv = st.appMode == AppMode.VIDEO && st.videoSubMode == VideoSubMode.KTV
                val trackKey: String
                val title: String
                val artist: String
                val lyricLine: String?

                fun activeLyricText(cues: List<SubtitleCue>, posMs: Long): String? {
                    if (cues.isEmpty()) return null
                    return cues.lastOrNull { posMs >= it.startMs && posMs <= it.endMs }?.text
                        ?: cues.lastOrNull { posMs >= it.startMs }?.text
                }

                if (isMusic) {
                    val tr = music.currentTrack
                    trackKey = "music:${tr?.id.orEmpty()}"
                    title = tr?.title.orEmpty()
                    artist = tr?.artist.orEmpty()
                    lyricLine = activeLyricText(music.currentLyrics, p.positionMs)
                } else if (isKtv) {
                    trackKey = "ktv:${ktvHead?.id ?: 0L}"
                    title = ktvHead?.title.orEmpty()
                    artist = ktvHead?.artist.orEmpty()
                    lyricLine = activeLyricText(_currentSubtitleCues.value, p.positionMs)
                } else {
                    val v = videoHub.currentVideo
                    trackKey = "video:${v?.mediaKey.orEmpty()}"
                    title = v?.title.orEmpty()
                    artist = v?.sourceType?.label.orEmpty()
                    lyricLine = activeLyricText(_currentSubtitleCues.value, p.positionMs)
                }

                dynamicIslandBridge.updateLivePlayback(
                    trackKey = trackKey,
                    title = title,
                    artist = artist,
                    lyricLine = lyricLine,
                    isPlaying = p.isPlaying,
                    isMusicMode = isMusic,
                    dynamicIslandEnabled = st.dynamicIslandEnabled,
                    statusBarLyricEnabled = st.statusBarLyricEnabled
                )
            }.collect { }
        }
    }

    private fun observeJellyfinAutoLoadAndProgress() {
        viewModelScope.launch {
            restoreSessionJob?.join()
            settings.collect { st ->
                if (st.appMode == AppMode.MUSIC &&
                    st.jellyfinConfig.isConfigured &&
                    _musicState.value.libraries.isEmpty() &&
                    _musicState.value.tracks.isEmpty() &&
                    !_musicState.value.isLoading
                ) {
                    loadJellyfinLibrary(
                        configOverride = st.jellyfinConfig,
                        libraryIdOverride = _musicState.value.selectedLibraryId
                    )
                }
                if (st.appMode == AppMode.VIDEO && st.videoSubMode == VideoSubMode.CINEMA) {
                    if (st.jellyfinConfig.isConfigured &&
                        _videoHubState.value.jellyfinItems.isEmpty() &&
                        !_videoHubState.value.isLoadingJellyfin
                    ) {
                        loadJellyfinVideoHub()
                    } else if (!st.jellyfinConfig.isConfigured &&
                        _videoHubState.value.activeSource == VideoSourceTab.JELLYFIN &&
                        servers.value.isNotEmpty()
                    ) {
                        _videoHubState.value = _videoHubState.value.copy(activeSource = VideoSourceTab.OPENLIST)
                    }
                }
            }
        }
        viewModelScope.launch {
            var tickCount = 0
            while (true) {
                delay(5_000L)
                tickCount++
                val st = settings.value
                val track = _musicState.value.currentTrack
                val p = playerState.value
                if (st.appMode == AppMode.MUSIC &&
                    track != null &&
                    p.isAudioOnlyStream &&
                    p.isPlaying &&
                    p.positionMs > 0L
                ) {
                    // Save exact playback progress locally every 5s so force-kill never loses place
                    schedulePersistSession(immediate = false)
                    // Report playback progress to Jellyfin server every 15s (skip non-Jellyfin preview streams)
                    if (tickCount % 3 == 0 && st.jellyfinConfig.isConfigured && !track.isChartPreview) {
                        jellyfinClient.reportPlaybackProgress(
                            config = st.jellyfinConfig,
                            itemId = track.id,
                            positionMs = p.positionMs,
                            isPaused = false,
                            isStart = false
                        )
                    }
                }
            }
        }
    }

    private fun observeVideoProgressPersistence() {
        viewModelScope.launch {
            while (true) {
                delay(10_000L)
                val p = playerState.value
                if (settings.value.appMode == AppMode.VIDEO &&
                    !p.isAudioOnlyStream &&
                    p.isPlaying &&
                    p.positionMs >= 3_000L
                ) {
                    persistCurrentVideoProgress(force = false)
                }
            }
        }
    }

    private fun observeSeamlessKtvIndexWarmup() {
        viewModelScope.launch {
            combine(servers, indexStatus) { srvList, idx -> srvList to idx }.collect { (srvList, idx) ->
                val active = srvList.firstOrNull { it.isActive } ?: srvList.firstOrNull()
                if (active != null && !_discoverState.value.isBrowseMode && _discoverState.value.searchQuery.isBlank()) {
                    if (idx.indexedCount > 0 && _discoverState.value.items.size < idx.indexedCount.coerceAtMost(120)) {
                        val preview = withContext(Dispatchers.IO) { repository.getIndexedPreviewSongs(120) }
                        if (preview.isNotEmpty() && _discoverState.value.searchQuery.isBlank() && !_discoverState.value.isBrowseMode) {
                            _discoverState.value = _discoverState.value.copy(
                                items = preview,
                                isLoading = false,
                                error = null
                            )
                        }
                    }
                }
            }
        }
    }

    private fun observeStagePlaybackLifecycle() {
        viewModelScope.launch {
            combine(activeQueue, cachedSongs, settings) { queue, songs, appSettings ->
                val head = queue.firstOrNull()
                val song = head?.let { h -> songs.firstOrNull { it.id == h.cachedSongId } }
                Triple(head, song, appSettings)
            }.collect { (head, song, appSettings) ->
                if (appSettings.appMode != AppMode.VIDEO || appSettings.videoSubMode != VideoSubMode.KTV) {
                    return@collect
                }

                if (head == null || song == null) {
                    lastLoadedQueueItemId = null
                    return@collect
                }
                val localPath = song.localVideoPath
                val isCompleted = song.downloadStatus == DownloadStatus.COMPLETED.name &&
                    !localPath.isNullOrBlank() && File(localPath).exists()

                if (isCompleted && localPath != null) {
                    if (head.status != "PLAYING") {
                        repository.markQueueItemPlaying(head.id)
                    }
                    val isNewQueueItem = lastLoadedQueueItemId != head.id
                    if (isNewQueueItem || playerController.state.value.loadedLocalPath != localPath) {
                        lastLoadedQueueItemId = head.id
                        _videoHubState.value = _videoHubState.value.copy(
                            currentVideo = UnifiedVideoItem(
                                mediaKey = "openlist:${head.serverId}:${head.remotePath}",
                                sourceType = VideoSourceType.OPENLIST,
                                title = head.title,
                                subtitle = "${head.orderedBy} · ${head.artist}",
                                localFilePath = localPath,
                                cachedSongId = song.id,
                                serverId = head.serverId,
                                remotePath = head.remotePath
                            )
                        )
                        KtvDiagnosticsLog.info(DiagCategory.QUEUE, "K歌队首就绪开始本地播放：${head.title} (点歌人=${head.orderedBy}, queueId=${head.id})")
                        playerController.playLocalFile(
                            localPath = localPath,
                            forceReload = isNewQueueItem,
                            title = head.title,
                            artist = head.artist,
                            playbackSpeed = 1.0f
                        )
                    }
                } else {
                    if (song.downloadStatus != DownloadStatus.DOWNLOADING.name &&
                        song.downloadStatus != DownloadStatus.FAILED.name
                    ) {
                        repository.kickDownloadScheduler()
                    }
                }
            }
        }
    }

    private fun observeSongEndAutoAdvance() {
        viewModelScope.launch {
            playerController.songEndedEvents.collect {
                val st = settings.value
                if (st.appMode == AppMode.MUSIC) {
                    if (_musicState.value.playMode != MusicPlayMode.LOOP_ONE) {
                        playNextMusicTrack()
                    }
                } else if (!playerController.state.value.isRepeatOne) {
                    if (st.videoSubMode == VideoSubMode.KTV && activeQueue.value.isNotEmpty()) {
                        KtvDiagnosticsLog.info(DiagCategory.PLAYER, "当前 K 歌歌曲播放结束，自动切往下一首")
                        skipToNextSong()
                    } else {
                        persistCurrentVideoProgress(force = true)
                        val hub = _videoHubState.value
                        val nextIdx = hub.activePlaylistIndex + 1
                        if (nextIdx in hub.activePlaylist.indices) {
                            KtvDiagnosticsLog.info(DiagCategory.PLAYER, "当前视频播放结束，自动连播下一集/项")
                            playCinemaPlaylistIndex(nextIdx)
                        }
                    }
                }
            }
        }
    }

    private fun observeSubtitleReload() {
        viewModelScope.launch {
            currentStageSong.collect { song ->
                val subPath = song?.localSubtitlePath
                val key = "${song?.id}:$subPath"
                if (key == lastLoadedSubtitleKey) return@collect
                lastLoadedSubtitleKey = key
                if (subPath.isNullOrBlank()) {
                    _currentSubtitleCues.value = emptyList()
                } else {
                    val cues = withContext(Dispatchers.IO) {
                        subtitleSearchService.loadLocalSubtitleCues(subPath, song.subtitleFormat)
                    }
                    _currentSubtitleCues.value = cues
                }
            }
        }
    }

    private fun observeLanAutoStart() {
        viewModelScope.launch {
            val initial = repository.settingsFlow.first()
            voiceEngine.updateBehaviorConfig(
                continuousStandby = initial.aiConfig.continuousBargeIn,
                wakeWord = initial.aiConfig.wakeWord,
                wakeWordGuardEnabled = initial.aiConfig.wakeWordGuardEnabled,
                localFastPathEnabled = initial.aiConfig.localFastPathEnabled
            )
            if (initial.lanAutoStart && !lanServer.status.value.isRunning) {
                startLanServer(initial.lanServerPort)
            }
        }
        viewModelScope.launch {
            lanStatus.collect { st ->
                if (st.isRunning && st.url.isNotBlank()) {
                    _lanQrBitmap.value = withContext(Dispatchers.Default) {
                        QrCodeGenerator.generateQrBitmap(st.url, 560)
                    }
                }
            }
        }
    }

    // --- Navigation & Toast ---

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        schedulePersistSession(immediate = false)
    }

    fun setStageFullscreen(fullscreen: Boolean) {
        if (!fullscreen && settings.value.appMode == AppMode.VIDEO) {
            persistCurrentVideoProgress(force = true)
        }
        _isStageFullscreen.value = fullscreen
        if (fullscreen) {
            _isStageCollapsed.value = false
        }
        KtvDiagnosticsLog.info(DiagCategory.UI, "舞台全屏切换: fullscreen=$fullscreen")
    }

    fun setStageCollapsed(collapsed: Boolean) {
        _isStageCollapsed.value = collapsed
    }

    fun clearDiagnosticLogs() {
        KtvDiagnosticsLog.clear()
        showToast("已清空运行诊断日志")
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
        _toastSeq.value = toastSeqCounter.incrementAndGet()
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    // --- Mode Switching & Seamless Discover / Search / Browse OpenList ---

    fun switchAppMode(mode: AppMode) {
        if (settings.value.appMode == mode) return
        viewModelScope.launch {
            if (settings.value.appMode == AppMode.VIDEO) {
                persistCurrentVideoProgress(force = true)
            } else if (settings.value.appMode == AppMode.MUSIC) {
                val curTrack = _musicState.value.currentTrack
                val livePos = playerController.state.value.positionMs
                if (curTrack != null && livePos > 0L) {
                    pendingRestoredLibraryTrackId = curTrack.id
                    pendingRestoredPositionMs = livePos
                }
                schedulePersistSession(immediate = true)
            }
            settingsStore.updateAppMode(mode)
            _isStageFullscreen.value = false
            _selectedTab.value = AppTab.DISCOVER
            KtvDiagnosticsLog.info(DiagCategory.UI, "切换应用模式: ${mode.label}")
            if (mode == AppMode.MUSIC) {
                if (!playerController.state.value.isAudioOnlyStream) {
                    playerController.stopAndClear()
                }
                val restoredTrack = _musicState.value.currentTrack
                if (restoredTrack != null && pendingRestoredLibraryTrackId == restoredTrack.id) {
                    playerController.setRepeatOne(_musicState.value.playMode == MusicPlayMode.LOOP_ONE)
                    playerController.setPlaybackSpeed(_musicState.value.playbackSpeed)
                    playerController.setPausedSnapshotPosition(
                        positionMs = pendingRestoredPositionMs,
                        durationMs = restoredTrack.durationMs
                    )
                }
                if (settings.value.jellyfinConfig.isConfigured) {
                    loadJellyfinLibrary()
                }
                schedulePersistSession(immediate = true)
                showToast("已切换至音乐模式（Jellyfin 音乐 / 有声书）")
            } else {
                musicSleepTimerJob?.cancel()
                playerController.setPlaybackSpeed(settings.value.videoDefaultSpeed)
                _musicState.value = _musicState.value.copy(
                    sleepTimerRemainingSec = 0,
                    sleepTimerPresetMinutes = 0
                )
                if (playerController.state.value.isAudioOnlyStream) {
                    playerController.stopAndClear()
                }
                lastLoadedQueueItemId = null
                if (settings.value.jellyfinConfig.isConfigured) {
                    loadJellyfinVideoHub()
                }
                schedulePersistSession(immediate = true)
                showToast("已切换至视频模式（支持观影 / K歌一键切换）")
            }
        }
    }

    fun rebuildKtvIndex() {
        viewModelScope.launch {
            val active = repository.getActiveServer()
            if (active == null) {
                showToast("请先配置 OpenList / WebDAV 媒体源")
                return@launch
            }
            repository.startSilentLibraryIndexing(active, force = true)
            showToast("正在后台刷新本地曲库索引...")
        }
    }

    fun updateSearchQuery(q: String) {
        _discoverState.value = _discoverState.value.copy(
            searchQuery = q,
            isBrowseMode = false
        )
        ktvSearchDebounceJob?.cancel()
        ktvSearchDebounceJob = viewModelScope.launch {
            // Instant sub-20ms local index match first (zero latency even for pure WebDAV!)
            val localHits = withContext(Dispatchers.IO) { repository.searchLocalIndexOnly(q, 150) }
            if (localHits.isNotEmpty() || q.isBlank()) {
                _discoverState.value = _discoverState.value.copy(
                    items = localHits,
                    isLoading = false,
                    error = null
                )
            }
            if (q.isNotBlank()) {
                delay(320L)
                searchOpenList(q, silentIfHasLocal = localHits.isNotEmpty())
            }
        }
    }

    fun toggleOnlyCachedFilter(enabled: Boolean) {
        _discoverState.value = _discoverState.value.copy(onlyCachedFilter = enabled)
    }

    fun exitBrowseModeToSearch() {
        _discoverState.value = _discoverState.value.copy(isBrowseMode = false, onlyCachedFilter = false)
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) {
                repository.searchLocalIndexOnly(_discoverState.value.searchQuery, 150)
            }
            _discoverState.value = _discoverState.value.copy(items = hits, error = null)
        }
    }

    fun searchOpenList(keywordOverride: String? = null, silentIfHasLocal: Boolean = false) {
        val query = (keywordOverride ?: _discoverState.value.searchQuery).trim()
        _isStageCollapsed.value = true
        _discoverState.value = _discoverState.value.copy(
            searchQuery = query,
            isBrowseMode = false,
            isLoading = !silentIfHasLocal,
            error = null
        )
        KtvDiagnosticsLog.info(DiagCategory.NETWORK, "发起 KTV 曲库搜索: keyword='$query'")
        viewModelScope.launch {
            val result = repository.searchRemoteSongs(query, videosOnly = true)
            result.fold(
                onSuccess = { list ->
                    KtvDiagnosticsLog.info(DiagCategory.NETWORK, "KTV 曲库搜索完成: 找到 ${list.size} 条 MV")
                    _discoverState.value = _discoverState.value.copy(
                        isLoading = false,
                        items = list,
                        error = if (list.isEmpty()) "未找到匹配的 MV，可换个关键词或点「目录浏览」" else null
                    )
                },
                onFailure = { err ->
                    KtvDiagnosticsLog.error(DiagCategory.NETWORK, "KTV 曲库搜索失败: ${err.message}")
                    if (!silentIfHasLocal || _discoverState.value.items.isEmpty()) {
                        _discoverState.value = _discoverState.value.copy(
                            isLoading = false,
                            error = err.message ?: "搜索失败"
                        )
                    } else {
                        _discoverState.value = _discoverState.value.copy(isLoading = false)
                    }
                }
            )
        }
    }

    // --- Jellyfin Music Mode (Albums, Search, Direct Streaming, Lyrics & Independent Queue) ---

    fun clearJellyfinTestStatus() {
        if (!_musicState.value.isTesting) {
            _musicState.value = _musicState.value.copy(
                testStatus = null,
                testState = ServiceTestState.IDLE
            )
        }
    }

    fun testAndSaveJellyfinConfig(config: JellyfinConfig) {
        viewModelScope.launch {
            val previousCfg = settings.value.jellyfinConfig
            _musicState.value = _musicState.value.copy(
                isTesting = true,
                testState = ServiceTestState.TESTING,
                testStatus = "正在连接并验证 Jellyfin..."
            )
            val res = jellyfinClient.authenticateAndTest(config)
            res.fold(
                onSuccess = { auth ->
                    val switchedAccount = previousCfg.serverUrl != auth.resolvedConfig.serverUrl ||
                        (previousCfg.userId.isNotBlank() && previousCfg.userId != auth.resolvedConfig.userId)
                    if (switchedAccount) {
                        libraryQueueStore.clearAll()
                        pendingRestoredLibraryTrackId = null
                        pendingRestoredPositionMs = 0L
                    }
                    settingsStore.updateJellyfinConfig(auth.resolvedConfig)
                    _musicState.value = _musicState.value.copy(
                        isTesting = false,
                        testState = ServiceTestState.SUCCESS,
                        testStatus = auth.message,
                        error = null,
                        selectedLibraryId = if (switchedAccount) null else _musicState.value.selectedLibraryId,
                        queue = if (switchedAccount) emptyList() else _musicState.value.queue,
                        currentIndex = if (switchedAccount) -1 else _musicState.value.currentIndex
                    )
                    KtvDiagnosticsLog.info(DiagCategory.NETWORK, "Jellyfin 保存并验证成功：${auth.message}")
                    showToast(auth.message)
                    if (switchedAccount) {
                        schedulePersistSession(immediate = true)
                    }
                    loadJellyfinLibrary(
                        configOverride = auth.resolvedConfig,
                        libraryIdOverride = if (switchedAccount) null else _musicState.value.selectedLibraryId
                    )
                },
                onFailure = { err ->
                    val errMsg = "连接失败：${err.message}"
                    KtvDiagnosticsLog.error(DiagCategory.NETWORK, "Jellyfin $errMsg (url=${config.serverUrl})")
                    _musicState.value = _musicState.value.copy(
                        isTesting = false,
                        testState = ServiceTestState.ERROR,
                        testStatus = errMsg,
                        error = err.message
                    )
                }
            )
        }
    }

    private val favoritesMutex = Mutex()
    private val favoriteMutationSeq = java.util.concurrent.atomic.AtomicLong(0L)

    private fun reconcileFavoriteFlags(
        tracks: List<JellyfinTrack>,
        favIds: Set<String>
    ): List<JellyfinTrack> {
        if (tracks.isEmpty()) return tracks
        return tracks.map { t ->
            val shouldFav = t.id in favIds
            if (t.isFavorite == shouldFav) t else t.copy(isFavorite = shouldFav)
        }
    }

    private fun currentFavoriteIdSet(): Set<String> =
        _musicState.value.favoriteTracks.map { it.id }.toSet()

    private fun reconcileFavoriteFlagsEverywhere(favIds: Set<String>) {
        val cur = _musicState.value
        _musicState.value = cur.copy(
            tracks = reconcileFavoriteFlags(cur.tracks, favIds),
            collectionTracks = reconcileFavoriteFlags(cur.collectionTracks, favIds),
            dailyPicks = reconcileFavoriteFlags(cur.dailyPicks, favIds),
            recentTracks = reconcileFavoriteFlags(cur.recentTracks, favIds),
            queue = reconcileFavoriteFlags(cur.queue, favIds)
        )
        val ms = _musicSearchState.value
        if (ms.tracks.isNotEmpty()) {
            _musicSearchState.value = ms.copy(tracks = reconcileFavoriteFlags(ms.tracks, favIds))
        }
        val ab = _audiobookDetailState.value
        if (ab.episodes.isNotEmpty() || ab.inBookSearchResults.isNotEmpty()) {
            _audiobookDetailState.value = ab.copy(
                episodes = reconcileFavoriteFlags(ab.episodes, favIds),
                inBookSearchResults = reconcileFavoriteFlags(ab.inBookSearchResults, favIds)
            )
        }
    }

    private suspend fun hydrateLocalFavoritesImmediately(cfg: JellyfinConfig): List<JellyfinTrack> {
        val raw = favoritesMutex.withLock { settingsStore.getLocalFavoritesJson() }
        val snap = LocalFavoritesStore.getSnapshotForConfig(raw, cfg)
        return snap.savedTracks
            .filterNot { it.id in snap.pendingRemoveIds }
            .map { jellyfinClient.rebuildTrackUrls(cfg, it).copy(isFavorite = true) }
    }

    /**
     * Replays any pending offline/failed favorite toggles to Jellyfin, fetches server favorites,
     * merges with durable local storage (handling username <-> userId alias migration),
     * and persists the reconciled snapshot.
     */
    private suspend fun syncAndMergeFavorites(cfg: JellyfinConfig): List<JellyfinTrack> {
        val accountKey = LocalFavoritesStore.accountKey(cfg)
        val aliases = LocalFavoritesStore.accountKeyAliases(cfg).filterNot { it == accountKey }
        val initialSnap = favoritesMutex.withLock {
            LocalFavoritesStore.getSnapshot(settingsStore.getLocalFavoritesJson(), accountKey, aliases)
        }

        // 1. Replay pending local additions / removals to server before fetching
        val syncedIds = mutableListOf<String>()
        for (id in initialSnap.pendingAddIds) {
            if (jellyfinClient.setItemFavorite(cfg, id, true).isSuccess) {
                syncedIds.add(id)
            }
        }
        for (id in initialSnap.pendingRemoveIds) {
            if (jellyfinClient.setItemFavorite(cfg, id, false).isSuccess) {
                syncedIds.add(id)
            }
        }
        if (syncedIds.isNotEmpty()) {
            favoritesMutex.withLock {
                var raw = settingsStore.getLocalFavoritesJson()
                syncedIds.forEach { id ->
                    raw = LocalFavoritesStore.markSynced(raw, accountKey, id, aliases = aliases)
                }
                settingsStore.updateLocalFavoritesJson(raw)
            }
        }

        // 2. Fetch latest favorites from Jellyfin and reconcile with durable local store
        val favRes = jellyfinClient.fetchFavoriteTracks(cfg, parentId = null, limit = 200)
        if (favRes.isFailure) {
            KtvDiagnosticsLog.warn(
                DiagCategory.NETWORK,
                "拉取 Jellyfin 我喜欢列表失败，已保留本地收藏：${favRes.exceptionOrNull()?.message}"
            )
        }
        val merged = favoritesMutex.withLock {
            val raw = settingsStore.getLocalFavoritesJson()
            val (updatedJson, mergedList) = LocalFavoritesStore.mergeWithServer(
                rawJson = raw,
                accountKey = accountKey,
                serverFavorites = favRes.getOrDefault(emptyList()),
                serverFetchSucceeded = favRes.isSuccess,
                rebuildUrls = { jellyfinClient.rebuildTrackUrls(cfg, it) },
                aliases = aliases
            )
            settingsStore.updateLocalFavoritesJson(updatedJson)
            mergedList
        }
        reconcileFavoriteFlagsEverywhere(merged.map { it.id }.toSet())
        return merged
    }

    private fun ensureCacheAccountScope(cfg: JellyfinConfig): String {
        val scope = MediaCacheKeys.accountScope(cfg.serverUrl, cfg.userId.ifBlank { cfg.username })
        if (lastCacheAccountScope.isNotEmpty() && lastCacheAccountScope != scope) {
            libraryCatalogCache.clear()
            collectionDetailCache.clear()
        }
        lastCacheAccountScope = scope
        return scope
    }

    private fun cancelDrillDownAndPaginationJobs() {
        collectionLoadJob?.cancel()
        drillDownSearchJob?.cancel()
        loadMoreTracksJob?.cancel()
        loadMoreAlbumsJob?.cancel()
        loadMoreArtistsJob?.cancel()
        openArtistLookupJob?.cancel()
    }

    fun loadJellyfinLibrary(
        configOverride: JellyfinConfig? = null,
        libraryIdOverride: String? = _musicState.value.selectedLibraryId,
        userInitiatedRefresh: Boolean = false,
        silentBackgroundRefresh: Boolean = false
    ) {
        val cfg = configOverride ?: settings.value.jellyfinConfig
        if (!cfg.isConfigured) {
            libraryLoadJob?.cancel()
            libraryLoadEpoch.incrementAndGet()
            _musicState.value = _musicState.value.copy(
                isLoading = false,
                connectionStatus = HomeConnectionStatus.IDLE,
                isOfflineFallback = false,
                error = "尚未配置 Jellyfin 媒体服务器"
            )
            return
        }
        val accountScope = ensureCacheAccountScope(cfg)
        if (userInitiatedRefresh) {
            libraryCatalogCache.clear()
            collectionDetailCache.clear()
        }
        libraryLoadJob?.cancel()
        loadMoreTracksJob?.cancel()
        loadMoreAlbumsJob?.cancel()
        loadMoreArtistsJob?.cancel()
        val requestEpoch = libraryLoadEpoch.incrementAndGet()
        libraryLoadJob = viewModelScope.launch {
            // Immediately hydrate durable local favorites & lightweight cached metadata so UI opens fast
            if (!silentBackgroundRefresh) {
                hydrateOfflineCatalogSnapshot(cfg, forceReplaceEmptyOnly = true)
            }
            val localHydratedFavs = hydrateLocalFavoritesImmediately(cfg)
            val initialFavs = localHydratedFavs.ifEmpty { _musicState.value.favoriteTracks }
            if (libraryLoadEpoch.get() != requestEpoch) return@launch
            if (!silentBackgroundRefresh) {
                _musicState.value = _musicState.value.copy(
                    isLoading = true,
                    connectionStatus = HomeConnectionStatus.SYNCING,
                    error = null,
                    favoriteTracks = initialFavs,
                    selectedArtist = null,
                    selectedArtistAlbums = emptyList(),
                    selectedAlbum = null,
                    selectedPlaylist = null,
                    activeCollectionKey = null,
                    collectionTracks = emptyList(),
                    collectionTracksTotalCount = 0,
                    isLoadingCollection = false,
                    isLoadingMoreCollectionTracks = false
                )
            } else {
                _musicState.value = _musicState.value.copy(
                    connectionStatus = HomeConnectionStatus.SYNCING,
                    favoriteTracks = initialFavs
                )
            }
            if (cfg.displayName.isBlank() && !fetchedJellyfinUserOnce) {
                fetchedJellyfinUserOnce = true
                viewModelScope.launch {
                    val userName = jellyfinClient.fetchCurrentUserName(cfg)
                    if (!userName.isNullOrBlank()) {
                        val latest = settings.value.jellyfinConfig
                        if (latest.serverUrl == cfg.serverUrl && latest.displayName != userName) {
                            settingsStore.updateJellyfinConfig(latest.copy(displayName = userName))
                        }
                    }
                }
            }

            val viewsRes = jellyfinClient.fetchMediaLibraries(cfg)
            if (libraryLoadEpoch.get() != requestEpoch) return@launch
            val resolvedViews = viewsRes.getOrDefault(_musicState.value.libraries)
            val activeLibId = when {
                !libraryIdOverride.isNullOrBlank() && resolvedViews.any { it.id == libraryIdOverride } -> libraryIdOverride
                resolvedViews.isNotEmpty() -> resolvedViews.firstOrNull { it.collectionType == "music" }?.id ?: resolvedViews.first().id
                else -> null
            }
            val activeLib = resolvedViews.firstOrNull { it.id == activeLibId }
            val isActiveAudiobook = activeLib?.let { lib ->
                lib.isAudiobook || lib.name.contains("书") || lib.name.contains("听")
            } == true
            val effectiveSection = if (isActiveAudiobook) MusicLibrarySection.ALBUMS else _musicState.value.librarySection
            _musicState.value = _musicState.value.copy(
                libraries = resolvedViews,
                selectedLibraryId = activeLibId,
                librarySection = effectiveSection
            )

            val queryTerm = _musicState.value.searchQuery.takeIf { it.isNotBlank() }
            val currentSection = effectiveSection

            val includeFolders = activeLibId.isNullOrBlank() || activeLib?.let { lib ->
                val col = lib.collectionType.lowercase()
                col == "books" || col == "audiobooks" || col == "mixed" || lib.name.contains("书") || lib.name.contains("听")
            } == true

            val favSeqAtStart = favoriteMutationSeq.get()
            coroutineScope {
                val playlistsDeferred = async { jellyfinClient.fetchPlaylists(cfg, limit = 80) }
                val dailyDeferred = async { jellyfinClient.fetchDailyRecommendations(cfg, parentId = activeLibId, limit = 20) }
                val recentDeferred = async { jellyfinClient.fetchResumeAndRecent(cfg, parentId = activeLibId, limit = 16) }
                val latestDeferred = async { jellyfinClient.fetchLatestAdditions(cfg, parentId = activeLibId, limit = 16) }
                // Replay pending local toggles, fetch server favorites globally, and merge durably
                val favDeferred = async { syncAndMergeFavorites(cfg) }
                val artistSort = _musicState.value.libraryArtistSort
                val albumSort = if (isActiveAudiobook) MediaListSortOption.RECENT else _musicState.value.libraryAlbumSort
                val artistsDeferred = async {
                    if (isActiveAudiobook) {
                        Result.success(com.example.data.network.JellyfinPage<JellyfinArtist>(emptyList(), 0, 0))
                    } else {
                        jellyfinClient.fetchArtistsPaged(
                            config = cfg,
                            parentId = activeLibId,
                            searchTerm = if (currentSection == MusicLibrarySection.ARTISTS) queryTerm else null,
                            startIndex = 0,
                            limit = 120,
                            sortBy = artistSort.jellyfinSortBy,
                            sortOrder = artistSort.jellyfinSortOrder
                        )
                    }
                }
                val albumsDeferred = async {
                    jellyfinClient.fetchAlbumsPaged(
                        config = cfg,
                        parentId = activeLibId,
                        searchTerm = if (currentSection == MusicLibrarySection.ALBUMS) queryTerm else null,
                        includeFolders = includeFolders,
                        startIndex = 0,
                        limit = 100,
                        sortBy = albumSort.jellyfinSortBy,
                        sortOrder = albumSort.jellyfinSortOrder
                    )
                }
                val tracksDeferred = async {
                    if (isActiveAudiobook) {
                        // Fetch latest podcast/audiobook episodes for Audiobook Home ("最新更新" fallback)
                        jellyfinClient.fetchTracksPaged(
                            config = cfg,
                            parentId = activeLibId,
                            searchTerm = null,
                            startIndex = 0,
                            limit = 24,
                            sortOrder = "Descending",
                            sortBy = "DateCreated,SortName"
                        )
                    } else {
                        jellyfinClient.fetchTracksPaged(
                            config = cfg,
                            parentId = activeLibId,
                            searchTerm = null,
                            startIndex = 0,
                            limit = 80,
                            sortOrder = MediaListSortOption.RATING.jellyfinSortOrder,
                            sortBy = MediaListSortOption.RATING.jellyfinSortBy
                        )
                    }
                }

                val playlistsRes = playlistsDeferred.await()
                val dailyRes = dailyDeferred.await()
                val recentRes = recentDeferred.await()
                val latestRes = latestDeferred.await()
                val mergedFavorites = favDeferred.await()
                val artistsRes = artistsDeferred.await()
                val albumsRes = albumsDeferred.await()
                val tracksRes = tracksDeferred.await()

                // Discard stale network response if user already switched libraries or triggered a newer load
                if (libraryLoadEpoch.get() != requestEpoch) return@coroutineScope

                val st = _musicState.value
                val effectiveFavorites = if (favoriteMutationSeq.get() != favSeqAtStart) {
                    st.favoriteTracks
                } else {
                    mergedFavorites
                }
                val favIds = effectiveFavorites.map { it.id }.toSet()
                val artistsPage = artistsRes.getOrNull()
                val albumsPage = albumsRes.getOrNull()
                val tracksPage = tracksRes.getOrNull()
                val coreNetworkFailed = viewsRes.isFailure &&
                    albumsRes.isFailure &&
                    (isActiveAudiobook || tracksRes.isFailure) &&
                    dailyRes.isFailure
                val loadError = tracksRes.exceptionOrNull()?.message ?: viewsRes.exceptionOrNull()?.message

                if (coreNetworkFailed) {
                    KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "无法连接 Jellyfin，已切换本地缓存离线模式：$loadError")
                    hydrateOfflineCatalogSnapshot(cfg, forceReplaceEmptyOnly = false)
                    val latestAfterHydrate = _musicState.value
                    _musicState.value = latestAfterHydrate.copy(
                        isLoading = false,
                        isLoadingMoreTracks = false,
                        isLoadingMoreAlbums = false,
                        isLoadingMoreArtists = false,
                        favoriteTracks = effectiveFavorites,
                        collectionTracks = reconcileFavoriteFlags(latestAfterHydrate.collectionTracks, favIds),
                        queue = reconcileFavoriteFlags(latestAfterHydrate.queue, favIds),
                        connectionStatus = HomeConnectionStatus.OFFLINE,
                        isOfflineFallback = true,
                        error = null
                    )
                    refreshAudioCacheStats()
                    if (userInitiatedRefresh) {
                        val cachedCount = _musicCacheState.value.playableCount
                        showToast(
                            if (cachedCount > 0) "暂无法连接 Jellyfin，已切换离线模式（$cachedCount 首已缓存可播）"
                            else "暂无法连接 Jellyfin，请检查网络或服务状态"
                        )
                    }
                    return@coroutineScope
                }

                if (loadError != null) {
                    KtvDiagnosticsLog.error(DiagCategory.NETWORK, "加载 Jellyfin 媒体库异常：$loadError")
                } else {
                    KtvDiagnosticsLog.info(
                        DiagCategory.NETWORK,
                        "已加载 Jellyfin 媒体库(${resolvedViews.firstOrNull { it.id == activeLibId }?.name ?: "默认"})：视图=${resolvedViews.size}，歌手=${artistsPage?.items?.size ?: 0}/${artistsPage?.totalCount ?: 0}，专辑=${albumsPage?.items?.size ?: 0}/${albumsPage?.totalCount ?: 0}，曲目=${tracksPage?.items?.size ?: 0}/${tracksPage?.totalCount ?: 0}，收藏=${effectiveFavorites.size}"
                    )
                }
                val resolvedPlaylists = playlistsRes.getOrDefault(st.playlists)
                val resolvedDaily = reconcileFavoriteFlags(dailyRes.getOrDefault(st.dailyPicks), favIds)
                val resolvedRecent = reconcileFavoriteFlags(recentRes.getOrDefault(st.recentTracks), favIds)
                val resolvedLatestAlbums = latestRes.getOrDefault(st.latestAlbums)
                val resolvedAlbums = albumsPage?.items ?: st.albums
                val resolvedAlbumsTotal = albumsPage?.totalCount ?: st.albumsTotalCount
                val resolvedTracks = reconcileFavoriteFlags(tracksPage?.items ?: st.tracks, favIds)
                val resolvedTracksTotal = tracksPage?.totalCount ?: st.tracksTotalCount
                val resolvedArtists = enrichArtistsWithKnownCounts(
                    incoming = artistsPage?.items ?: st.artists,
                    existing = st.artists,
                    albums = resolvedAlbums,
                    tracks = resolvedTracks + resolvedDaily + resolvedRecent + effectiveFavorites
                )
                val resolvedArtistsTotal = artistsPage?.totalCount ?: st.artistsTotalCount
                val nowMs = System.currentTimeMillis()

                _musicState.value = st.copy(
                    isLoading = false,
                    isLoadingMoreTracks = false,
                    isLoadingMoreAlbums = false,
                    isLoadingMoreArtists = false,
                    drillDownSearchQuery = if (silentBackgroundRefresh) st.drillDownSearchQuery else "",
                    libraries = resolvedViews,
                    selectedLibraryId = activeLibId,
                    playlists = resolvedPlaylists,
                    dailyPicks = resolvedDaily,
                    recentTracks = resolvedRecent,
                    latestAlbums = resolvedLatestAlbums,
                    favoriteTracks = effectiveFavorites,
                    artists = resolvedArtists,
                    artistsTotalCount = resolvedArtistsTotal,
                    albums = resolvedAlbums,
                    albumsTotalCount = resolvedAlbumsTotal,
                    tracks = resolvedTracks,
                    tracksTotalCount = resolvedTracksTotal,
                    collectionTracks = reconcileFavoriteFlags(st.collectionTracks, favIds),
                    queue = reconcileFavoriteFlags(st.queue, favIds),
                    connectionStatus = if (loadError != null && resolvedViews.isEmpty()) HomeConnectionStatus.OFFLINE else HomeConnectionStatus.ONLINE,
                    isOfflineFallback = loadError != null && resolvedViews.isEmpty(),
                    lastSyncAtMs = nowMs,
                    error = if (resolvedViews.isEmpty()) loadError else null
                )
                // Save isolated library catalog snapshot for instant zero-flicker multi-library switching
                libraryCatalogCache.put(
                    MediaCacheKeys.libraryKey(accountScope, activeLibId),
                    LibraryCatalogSnapshot(
                        libraryId = activeLibId,
                        playlists = resolvedPlaylists,
                        dailyPicks = resolvedDaily,
                        recentTracks = resolvedRecent,
                        latestAlbums = resolvedLatestAlbums,
                        artists = resolvedArtists,
                        artistsTotalCount = resolvedArtistsTotal,
                        albums = resolvedAlbums,
                        albumsTotalCount = resolvedAlbumsTotal,
                        tracks = resolvedTracks,
                        tracksTotalCount = resolvedTracksTotal,
                        cachedAtMs = nowMs
                    )
                )
                persistCurrentMusicCatalogSnapshot(cfg)
                if (activeLibId != null) {
                    schedulePersistSession(immediate = false)
                }
                if (pendingScheduledAutoStart) {
                    val hasAnyTrack = _musicState.value.tracks.isNotEmpty() ||
                        _musicState.value.dailyPicks.isNotEmpty() ||
                        _musicState.value.favoriteTracks.isNotEmpty() ||
                        _musicState.value.recentTracks.isNotEmpty()
                    if (hasAnyTrack) {
                        pendingScheduledAutoStart = false
                        triggerScheduledAutoPlayback(fromWindowResume = false)
                    }
                }
            }
        }
    }

    private fun isCurrentLibraryAudiobookLike(libId: String? = _musicState.value.selectedLibraryId): Boolean {
        if (libId.isNullOrBlank()) return true
        val lib = _musicState.value.libraries.firstOrNull { it.id == libId } ?: return false
        return lib.isAudiobook || lib.collectionType.equals("mixed", ignoreCase = true) ||
            lib.name.contains("书") || lib.name.contains("听")
    }

    internal fun isSelectedLibrarySpecificallyAudiobook(libId: String? = _musicState.value.selectedLibraryId): Boolean {
        if (libId.isNullOrBlank()) return false
        val lib = _musicState.value.libraries.firstOrNull { it.id == libId } ?: return false
        return lib.isAudiobook || lib.name.contains("书") || lib.name.contains("听")
    }

    private fun isAudiobookAlbum(album: JellyfinAlbum): Boolean {
        if (isSelectedLibrarySpecificallyAudiobook()) return true
        if (album.itemType.equals("Book", ignoreCase = true) || album.itemType.equals("Folder", ignoreCase = true)) {
            return true
        }
        return album.songCount > 80
    }

    fun selectJellyfinLibrary(libraryId: String?) {
        val cur = _musicState.value
        val previousLibId = cur.selectedLibraryId
        val targetLib = libraryId?.let { id -> cur.libraries.firstOrNull { it.id == id } }
        val libName = targetLib?.name ?: "默认媒体库"
        val isTargetAudiobook = targetLib?.isAudiobook == true ||
            (targetLib?.name?.contains("书") == true) ||
            (targetLib?.name?.contains("听") == true)
        KtvDiagnosticsLog.info(DiagCategory.NETWORK, "切换 Jellyfin 媒体库：$libName")

        libraryLoadJob?.cancel()
        cancelDrillDownAndPaginationJobs()
        audiobookSegmentJob?.cancel()
        audiobookSearchJob?.cancel()
        audiobookQueueBuildJob?.cancel()
        globalMusicSearchJob?.cancel()
        searchSuggestionJob?.cancel()
        musicLyricsJob?.cancel()
        _audiobookDetailState.value = AudiobookDetailState()
        _musicSearchState.value = MusicSearchUiState()
        if (isTargetAudiobook && _chartHubState.value.selectedChart != null) {
            closeMusicChart()
        }
        if (!isTargetAudiobook && _selectedTab.value == AppTab.PODCASTS) {
            _selectedTab.value = AppTab.DISCOVER
        }

        val cfg = settings.value.jellyfinConfig
        val accountScope = if (cfg.isConfigured) ensureCacheAccountScope(cfg) else ""
        val isSwitchingDistinctLibraries = previousLibId != libraryId
        var nextQueue = cur.queue
        var nextIndex = cur.currentIndex
        var nextPlayMode = cur.playMode
        var nextSpeed = cur.playbackSpeed
        var nextLyrics = cur.currentLyrics

        // Snapshot outgoing library catalog before switching so returning later is 0ms instant
        if (isSwitchingDistinctLibraries && accountScope.isNotEmpty() &&
            (cur.albums.isNotEmpty() || cur.artists.isNotEmpty() || cur.tracks.isNotEmpty() || cur.dailyPicks.isNotEmpty())
        ) {
            libraryCatalogCache.put(
                MediaCacheKeys.libraryKey(accountScope, previousLibId),
                LibraryCatalogSnapshot(
                    libraryId = previousLibId,
                    playlists = cur.playlists,
                    dailyPicks = cur.dailyPicks,
                    recentTracks = cur.recentTracks,
                    latestAlbums = cur.latestAlbums,
                    artists = cur.artists,
                    artistsTotalCount = cur.artistsTotalCount,
                    albums = cur.albums,
                    albumsTotalCount = cur.albumsTotalCount,
                    tracks = cur.tracks,
                    tracksTotalCount = cur.tracksTotalCount,
                    cachedAtMs = cur.lastSyncAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            )
        }

        if (isSwitchingDistinctLibraries) {
            // 1. Capture outgoing track position & immediately pause active audio
            val outgoingTrack = cur.currentTrack
            val livePosMs = if (settings.value.appMode == AppMode.MUSIC) {
                playerController.state.value.positionMs
            } else {
                0L
            }
            val savedOutgoingPosMs = when {
                outgoingTrack == null -> 0L
                pendingRestoredLibraryTrackId == outgoingTrack.id && livePosMs <= 0L -> pendingRestoredPositionMs
                livePosMs > 0L -> livePosMs
                else -> outgoingTrack.playbackPositionMs
            }
            if (settings.value.appMode == AppMode.MUSIC) {
                playerController.pause()
                playerController.stopAndClear()
            }
            if (cfg.isConfigured && outgoingTrack != null && !outgoingTrack.isChartPreview && savedOutgoingPosMs > 0L) {
                viewModelScope.launch {
                    jellyfinClient.reportPlaybackProgress(
                        config = cfg,
                        itemId = outgoingTrack.id,
                        positionMs = savedOutgoingPosMs,
                        isPaused = true,
                        isStart = false
                    )
                }
            }

            // 2. Snapshot outgoing library queue and restore target library's independent queue (paused)
            val outgoingSnap = LibraryPlaybackSnapshot(
                queue = cur.queue,
                currentIndex = cur.currentIndex,
                playMode = cur.playMode,
                playbackSpeed = cur.playbackSpeed,
                savedPositionMs = savedOutgoingPosMs,
                currentLyrics = cur.currentLyrics,
                audiobookQueueWindow = activeAudiobookQueueWindow
            )
            val restored = libraryQueueStore.switchLibrary(
                fromLibraryId = previousLibId,
                toLibraryId = libraryId,
                outgoingSnapshot = outgoingSnap
            )
            nextQueue = restored.queue
            nextIndex = restored.currentIndex
            nextPlayMode = restored.playMode
            nextSpeed = restored.playbackSpeed
            nextLyrics = restored.currentLyrics
            activeAudiobookQueueWindow = restored.audiobookQueueWindow

            val restoredTrack = restored.queue.getOrNull(restored.currentIndex)
            if (restoredTrack != null) {
                pendingRestoredLibraryTrackId = restoredTrack.id
                pendingRestoredPositionMs = restored.savedPositionMs
                if (settings.value.appMode == AppMode.MUSIC) {
                    playerController.setRepeatOne(restored.playMode == MusicPlayMode.LOOP_ONE)
                    playerController.setPlaybackSpeed(restored.playbackSpeed)
                    playerController.setPausedSnapshotPosition(
                        positionMs = restored.savedPositionMs,
                        durationMs = restoredTrack.durationMs
                    )
                }
            } else {
                pendingRestoredLibraryTrackId = null
                pendingRestoredPositionMs = 0L
                if (settings.value.appMode == AppMode.MUSIC) {
                    playerController.setPlaybackSpeed(restored.playbackSpeed)
                }
            }
        }

        // Hydrate target library synchronously from LRU cache if present, else clear outgoing items
        // immediately so Music albums/tracks never bleed into Audiobook (or vice versa) during switch.
        val cachedTarget = if (accountScope.isNotEmpty()) {
            libraryCatalogCache.get(MediaCacheKeys.libraryKey(accountScope, libraryId))
        } else {
            null
        }
        val favIds = currentFavoriteIdSet()

        _musicState.value = cur.copy(
            selectedLibraryId = libraryId,
            librarySection = if (isTargetAudiobook) MusicLibrarySection.ALBUMS else cur.librarySection,
            selectedArtist = null,
            selectedArtistAlbums = emptyList(),
            selectedAlbum = null,
            selectedPlaylist = null,
            activeCollectionKey = null,
            collectionTracks = emptyList(),
            collectionTracksTotalCount = 0,
            isLoadingCollection = false,
            isLoadingMoreCollectionTracks = false,
            isLoadingMoreTracks = false,
            isLoadingMoreAlbums = false,
            isLoadingMoreArtists = false,
            searchQuery = "",
            drillDownSearchQuery = "",
            playlists = cachedTarget?.playlists ?: cur.playlists,
            dailyPicks = if (cachedTarget != null) reconcileFavoriteFlags(cachedTarget.dailyPicks, favIds) else if (isSwitchingDistinctLibraries) emptyList() else cur.dailyPicks,
            recentTracks = if (cachedTarget != null) reconcileFavoriteFlags(cachedTarget.recentTracks, favIds) else if (isSwitchingDistinctLibraries) emptyList() else cur.recentTracks,
            latestAlbums = cachedTarget?.latestAlbums ?: if (isSwitchingDistinctLibraries) emptyList() else cur.latestAlbums,
            artists = cachedTarget?.artists ?: if (isSwitchingDistinctLibraries) emptyList() else cur.artists,
            artistsTotalCount = cachedTarget?.artistsTotalCount ?: if (isSwitchingDistinctLibraries) 0 else cur.artistsTotalCount,
            albums = cachedTarget?.albums ?: if (isSwitchingDistinctLibraries) emptyList() else cur.albums,
            albumsTotalCount = cachedTarget?.albumsTotalCount ?: if (isSwitchingDistinctLibraries) 0 else cur.albumsTotalCount,
            tracks = if (cachedTarget != null) reconcileFavoriteFlags(cachedTarget.tracks, favIds) else if (isSwitchingDistinctLibraries) emptyList() else cur.tracks,
            tracksTotalCount = cachedTarget?.tracksTotalCount ?: if (isSwitchingDistinctLibraries) 0 else cur.tracksTotalCount,
            isLoading = cachedTarget == null,
            queue = nextQueue,
            currentIndex = nextIndex,
            playMode = nextPlayMode,
            playbackSpeed = nextSpeed,
            currentLyrics = nextLyrics
        )
        schedulePersistSession(immediate = true)
        when {
            cachedTarget == null || !cachedTarget.hasContent -> {
                loadJellyfinLibrary(libraryIdOverride = libraryId, silentBackgroundRefresh = false)
            }
            libraryCatalogCache.isStale(cachedTarget) -> {
                // Stale-while-revalidate: UI switched in 0ms, quietly refresh in background
                loadJellyfinLibrary(libraryIdOverride = libraryId, silentBackgroundRefresh = true)
            }
            else -> {
                // Fresh cache hit: increment epoch so no stale in-flight load can overwrite
                libraryLoadEpoch.incrementAndGet()
            }
        }
    }

    fun selectMusicLibrarySection(section: MusicLibrarySection) {
        cancelDrillDownAndPaginationJobs()
        collectionLoadEpoch.incrementAndGet()
        val targetSection = if (isSelectedLibrarySpecificallyAudiobook()) MusicLibrarySection.ALBUMS else section
        val prevQuery = _musicState.value.searchQuery
        _musicState.value = _musicState.value.copy(
            librarySection = targetSection,
            selectedArtist = null,
            selectedArtistAlbums = emptyList(),
            selectedAlbum = null,
            selectedPlaylist = null,
            activeCollectionKey = null,
            collectionTracks = emptyList(),
            collectionTracksTotalCount = 0,
            isLoadingCollection = false,
            isLoadingMoreCollectionTracks = false,
            drillDownSearchQuery = ""
        )
        schedulePersistSession(immediate = false)
        if (prevQuery.isNotBlank()) {
            updateMusicSearchQuery(prevQuery)
        } else if (targetSection == MusicLibrarySection.ARTISTS && _musicState.value.artists.isEmpty()) {
            val cfg = settings.value.jellyfinConfig
            if (cfg.isConfigured) {
                val epochAtStart = libraryLoadEpoch.get()
                viewModelScope.launch {
                    _musicState.value = _musicState.value.copy(isLoading = true)
                    val artistSort = _musicState.value.libraryArtistSort
                    val res = jellyfinClient.fetchArtistsPaged(
                        config = cfg,
                        parentId = _musicState.value.selectedLibraryId,
                        startIndex = 0,
                        limit = 120,
                        sortBy = artistSort.jellyfinSortBy,
                        sortOrder = artistSort.jellyfinSortOrder
                    )
                    if (libraryLoadEpoch.get() != epochAtStart) return@launch
                    val page = res.getOrNull()
                    val stNow = _musicState.value
                    val enrichedArtists = page?.items?.let { incoming ->
                        enrichArtistsWithKnownCounts(
                            incoming = incoming,
                            existing = stNow.artists,
                            albums = stNow.albums,
                            tracks = stNow.tracks + stNow.favoriteTracks
                        )
                    } ?: stNow.artists
                    _musicState.value = stNow.copy(
                        isLoading = false,
                        artists = enrichedArtists,
                        artistsTotalCount = page?.totalCount ?: stNow.artistsTotalCount
                    )
                }
            }
        } else if (targetSection == MusicLibrarySection.FAVORITES) {
            val cfg = settings.value.jellyfinConfig
            if (cfg.isConfigured) {
                viewModelScope.launch {
                    val seqAtStart = favoriteMutationSeq.get()
                    val mergedFavorites = syncAndMergeFavorites(cfg)
                    if (favoriteMutationSeq.get() != seqAtStart) return@launch
                    val favIds = mergedFavorites.map { it.id }.toSet()
                    val cur = _musicState.value
                    _musicState.value = cur.copy(
                        favoriteTracks = mergedFavorites,
                        tracks = reconcileFavoriteFlags(cur.tracks, favIds),
                        collectionTracks = reconcileFavoriteFlags(cur.collectionTracks, favIds),
                        dailyPicks = reconcileFavoriteFlags(cur.dailyPicks, favIds),
                        recentTracks = reconcileFavoriteFlags(cur.recentTracks, favIds),
                        queue = reconcileFavoriteFlags(cur.queue, favIds)
                    )
                }
            }
        }
    }

    fun toggleMusicLibraryDisplayLayout() {
        val next = if (_musicState.value.libraryDisplayLayout == MusicLibraryDisplayLayout.GRID) {
            MusicLibraryDisplayLayout.LIST
        } else {
            MusicLibraryDisplayLayout.GRID
        }
        _musicState.value = _musicState.value.copy(libraryDisplayLayout = next)
    }

    fun setMusicLibraryDisplayLayout(layout: MusicLibraryDisplayLayout) {
        _musicState.value = _musicState.value.copy(libraryDisplayLayout = layout)
    }

    fun selectJellyfinArtist(artist: JellyfinArtist?) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        collectionLoadJob?.cancel()
        drillDownSearchJob?.cancel()
        loadMoreTracksJob?.cancel()
        val requestEpoch = collectionLoadEpoch.incrementAndGet()
        if (artist == null) {
            _musicState.value = _musicState.value.copy(
                selectedArtist = null,
                selectedArtistAlbums = emptyList(),
                activeCollectionKey = null,
                collectionTracks = emptyList(),
                collectionTracksTotalCount = 0,
                isLoadingCollection = false,
                isLoadingMoreCollectionTracks = false,
                drillDownSearchQuery = "",
                librarySection = MusicLibrarySection.ARTISTS
            )
            return
        }
        val accountScope = ensureCacheAccountScope(cfg)
        val defaultTrackSort = MediaListSortOption.RATING
        val defaultAlbumSort = MediaListSortOption.RATING
        val cacheKey = MediaCacheKeys.artistKey(accountScope, artist.id, defaultTrackSort.name)
        val cached = collectionDetailCache.get(cacheKey)
        val favIdsNow = currentFavoriteIdSet()

        _selectedTab.value = AppTab.MUSIC_LIBRARY
        // Immediately isolate state: serve cached tracks on hit, or clear to emptyList() on miss
        // so previous album/artist tracks NEVER flash under the new artist header.
        _musicState.value = _musicState.value.copy(
            selectedArtist = artist,
            selectedArtistAlbums = cached?.artistAlbums?.let { MediaListSorter.sortAlbums(it, defaultAlbumSort) } ?: emptyList(),
            selectedAlbum = null,
            selectedPlaylist = null,
            activeCollectionKey = cacheKey,
            collectionTracks = cached?.tracks?.let { reconcileFavoriteFlags(it, favIdsNow) } ?: emptyList(),
            collectionTracksTotalCount = cached?.totalCount ?: 0,
            isLoadingCollection = cached == null,
            isLoadingMoreCollectionTracks = false,
            drillDownSearchQuery = "",
            collectionTrackSort = defaultTrackSort,
            artistAlbumSort = defaultAlbumSort,
            librarySection = MusicLibrarySection.ARTISTS,
            error = null
        )

        if (cached != null && !collectionDetailCache.isStale(cached)) return

        collectionLoadJob = viewModelScope.launch {
            coroutineScope {
                val tracksDeferred = async {
                    jellyfinClient.fetchTracksPaged(
                        config = cfg,
                        artistId = artist.id,
                        searchTerm = null,
                        startIndex = 0,
                        limit = 150,
                        sortOrder = defaultTrackSort.jellyfinSortOrder,
                        sortBy = defaultTrackSort.jellyfinSortBy
                    )
                }
                val albumsDeferred = async {
                    jellyfinClient.fetchAlbumsPaged(
                        config = cfg,
                        artistId = artist.id,
                        searchTerm = null,
                        startIndex = 0,
                        limit = 80,
                        sortBy = defaultAlbumSort.jellyfinSortBy,
                        sortOrder = defaultAlbumSort.jellyfinSortOrder
                    )
                }
                val tracksRes = tracksDeferred.await()
                val albumsRes = albumsDeferred.await()
                if (collectionLoadEpoch.get() != requestEpoch) return@coroutineScope
                val latest = _musicState.value
                if (latest.selectedArtist?.id != artist.id || latest.selectedAlbum != null || latest.selectedPlaylist != null) {
                    return@coroutineScope
                }
                val favIds = currentFavoriteIdSet()
                val tracksPage = tracksRes.getOrNull()
                val rawResolvedTracks = reconcileFavoriteFlags(tracksPage?.items ?: emptyList(), favIds)
                val resolvedTotal = tracksPage?.totalCount ?: rawResolvedTracks.size
                val resolvedTracks = if (resolvedTotal <= rawResolvedTracks.size) {
                    MediaListSorter.sortTracks(rawResolvedTracks, latest.collectionTrackSort)
                } else {
                    rawResolvedTracks
                }
                val resolvedAlbums = MediaListSorter.sortAlbums(
                    albumsRes.getOrNull()?.items ?: latest.selectedArtistAlbums,
                    latest.artistAlbumSort
                )
                if (tracksPage != null) {
                    collectionDetailCache.put(
                        cacheKey,
                        CollectionDetailSnapshot(
                            key = cacheKey,
                            tracks = resolvedTracks,
                            totalCount = resolvedTotal,
                            artistAlbums = resolvedAlbums
                        )
                    )
                }
                val updatedArtist = (latest.selectedArtist ?: artist).let { curArt ->
                    val realSongCount = maxOf(curArt.songCount, resolvedTotal, resolvedTracks.size)
                    val realAlbumCount = maxOf(curArt.albumCount, resolvedAlbums.size)
                    if (realSongCount != curArt.songCount || realAlbumCount != curArt.albumCount) {
                        curArt.copy(songCount = realSongCount, albumCount = realAlbumCount)
                    } else {
                        curArt
                    }
                }
                val updatedArtistList = if (latest.artists.any { it.id == updatedArtist.id }) {
                    latest.artists.map { item ->
                        if (item.id == updatedArtist.id) {
                            item.copy(
                                songCount = maxOf(item.songCount, updatedArtist.songCount),
                                albumCount = maxOf(item.albumCount, updatedArtist.albumCount)
                            )
                        } else {
                            item
                        }
                    }
                } else {
                    latest.artists
                }
                _musicState.value = latest.copy(
                    isLoadingCollection = false,
                    selectedArtist = updatedArtist,
                    artists = updatedArtistList,
                    collectionTracks = if (tracksPage != null) resolvedTracks else latest.collectionTracks,
                    collectionTracksTotalCount = if (tracksPage != null) resolvedTotal else latest.collectionTracksTotalCount,
                    selectedArtistAlbums = resolvedAlbums,
                    error = tracksRes.exceptionOrNull()?.message
                )
                val searchCur = _musicSearchState.value
                if (searchCur.artists.any { it.id == updatedArtist.id }) {
                    _musicSearchState.value = searchCur.copy(
                        artists = searchCur.artists.map { item ->
                            if (item.id == updatedArtist.id) {
                                item.copy(
                                    songCount = maxOf(item.songCount, updatedArtist.songCount),
                                    albumCount = maxOf(item.albumCount, updatedArtist.albumCount)
                                )
                            } else {
                                item
                            }
                        }
                    )
                }
            }
        }
    }

    /**
     * Backfills artist `songCount` / `albumCount` when Jellyfin `/Artists` omits counts
     * (common on Jellyfin 10.9–10.11 when `ParentId` is passed), using any previously
     * verified counts plus counts derived from loaded library albums and tracks.
     */
    private fun enrichArtistsWithKnownCounts(
        incoming: List<JellyfinArtist>,
        existing: List<JellyfinArtist>,
        albums: List<JellyfinAlbum>,
        tracks: List<JellyfinTrack>
    ): List<JellyfinArtist> {
        if (incoming.isEmpty()) return incoming
        val existingById = existing.associateBy { it.id }
        val albumsByArtistKey = HashMap<String, MutableList<JellyfinAlbum>>()
        albums.forEach { album ->
            splitArtistTokensForCounting(album.artist).forEach { token ->
                albumsByArtistKey.getOrPut(token) { mutableListOf() }.add(album)
            }
        }
        val tracksByArtistKey = HashMap<String, MutableSet<String>>()
        tracks.forEach { track ->
            splitArtistTokensForCounting(track.artist).forEach { token ->
                tracksByArtistKey.getOrPut(token) { HashSet() }.add(track.id)
            }
        }
        return incoming.map { artist ->
            val prev = existingById[artist.id]
            val key = artist.name.trim().lowercase()
            val matchedAlbums = if (key.isNotEmpty()) albumsByArtistKey[key].orEmpty() else emptyList()
            val albumCountFromAlbums = matchedAlbums.size
            val songCountFromAlbums = matchedAlbums.sumOf { it.songCount.coerceAtLeast(0) }
            val songCountFromTracks = if (key.isNotEmpty()) tracksByArtistKey[key]?.size ?: 0 else 0

            val resolvedAlbumCount = maxOf(
                artist.albumCount,
                prev?.albumCount ?: 0,
                albumCountFromAlbums
            )
            val resolvedSongCount = maxOf(
                artist.songCount,
                prev?.songCount ?: 0,
                songCountFromAlbums,
                songCountFromTracks
            )
            if (resolvedAlbumCount != artist.albumCount || resolvedSongCount != artist.songCount) {
                artist.copy(albumCount = resolvedAlbumCount, songCount = resolvedSongCount)
            } else {
                artist
            }
        }
    }

    private fun splitArtistTokensForCounting(raw: String): List<String> {
        val clean = raw.trim()
        if (clean.isEmpty() || clean == "未知歌手" || clean == "未知艺术家") return emptyList()
        val parts = clean.split(Regex("""\s*(?:/|、|&|,|;|feat\.|ft\.)\s*""", RegexOption.IGNORE_CASE))
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        return if (parts.isEmpty()) listOf(clean.lowercase()) else parts
    }

    /**
     * Navigates from the fullscreen player directly to the artist's homepage in Jellyfin.
     * Matches loaded artists first for instant transition, then falls back to a targeted Jellyfin artist query.
     */
    fun openArtistByNameFromPlayer(artistName: String) {
        val cleanName = artistName.trim()
        if (cleanName.isEmpty()) return
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) {
            showToast("请先配置 Jellyfin 媒体服务器")
            return
        }

        val loadedExact = _musicState.value.artists.firstOrNull {
            it.name.trim().equals(cleanName, ignoreCase = true)
        }
        if (loadedExact != null) {
            closeAudiobookDetail()
            _isStageFullscreen.value = false
            selectJellyfinArtist(loadedExact)
            return
        }

        openArtistLookupJob?.cancel()
        openArtistLookupJob = viewModelScope.launch {
            val currentLibId = _musicState.value.selectedLibraryId
            val primaryItems = jellyfinClient.fetchArtistsPaged(
                config = cfg,
                parentId = currentLibId,
                searchTerm = cleanName,
                startIndex = 0,
                limit = 20
            ).getOrNull()?.items.orEmpty()

            val searchItems = if (primaryItems.isNotEmpty() || currentLibId == null) {
                primaryItems
            } else {
                jellyfinClient.fetchArtistsPaged(
                    config = cfg,
                    parentId = null,
                    searchTerm = cleanName,
                    startIndex = 0,
                    limit = 20
                ).getOrNull()?.items.orEmpty()
            }

            val resolved = searchItems.firstOrNull { it.name.trim().equals(cleanName, ignoreCase = true) }
                ?: searchItems.firstOrNull { it.name.trim().contains(cleanName, ignoreCase = true) }
                ?: searchItems.firstOrNull()

            if (resolved != null) {
                closeAudiobookDetail()
                _isStageFullscreen.value = false
                selectJellyfinArtist(resolved)
            } else {
                showToast("未在 Jellyfin 曲库中找到歌手「$cleanName」")
            }
        }
    }

    fun refreshDailyPicks() {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        viewModelScope.launch {
            _musicState.value = _musicState.value.copy(isRefreshingDaily = true)
            val res = jellyfinClient.fetchDailyRecommendations(cfg, parentId = _musicState.value.selectedLibraryId, limit = 20)
            res.fold(
                onSuccess = { list ->
                    val favIds = currentFavoriteIdSet()
                    _musicState.value = _musicState.value.copy(
                        isRefreshingDaily = false,
                        dailyPicks = reconcileFavoriteFlags(list, favIds)
                    )
                },
                onFailure = { err ->
                    _musicState.value = _musicState.value.copy(isRefreshingDaily = false)
                    showToast("刷新推荐失败：${err.message}")
                }
            )
        }
    }

    fun selectJellyfinAlbum(album: JellyfinAlbum?) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        collectionLoadJob?.cancel()
        drillDownSearchJob?.cancel()
        loadMoreTracksJob?.cancel()
        val requestEpoch = collectionLoadEpoch.incrementAndGet()
        if (album == null) {
            closeAudiobookDetail()
            val prevArtist = _musicState.value.selectedArtist
            if (prevArtist != null) {
                // Returning from Album -> Artist serves synchronously from collectionDetailCache!
                selectJellyfinArtist(prevArtist)
            } else {
                _musicState.value = _musicState.value.copy(
                    selectedAlbum = null,
                    activeCollectionKey = null,
                    collectionTracks = emptyList(),
                    collectionTracksTotalCount = 0,
                    isLoadingCollection = false,
                    isLoadingMoreCollectionTracks = false,
                    drillDownSearchQuery = "",
                    librarySection = MusicLibrarySection.ALBUMS
                )
            }
            return
        }
        if (isAudiobookAlbum(album)) {
            openAudiobookDetail(album)
            return
        }
        val accountScope = ensureCacheAccountScope(cfg)
        val defaultTrackSort = MediaListSortOption.RATING
        val cacheKey = MediaCacheKeys.albumKey(accountScope, album.id, defaultTrackSort.name)
        val cached = collectionDetailCache.get(cacheKey)
        val favIdsNow = currentFavoriteIdSet()

        _audiobookDetailState.value = AudiobookDetailState()
        _selectedTab.value = AppTab.MUSIC_LIBRARY
        // Immediately replace collectionTracks with cached album tracks or emptyList() — zero flash of previous artist/album!
        _musicState.value = _musicState.value.copy(
            selectedAlbum = album,
            selectedPlaylist = null,
            activeCollectionKey = cacheKey,
            collectionTracks = cached?.tracks?.let { reconcileFavoriteFlags(it, favIdsNow) } ?: emptyList(),
            collectionTracksTotalCount = cached?.totalCount ?: 0,
            isLoadingCollection = cached == null,
            isLoadingMoreCollectionTracks = false,
            drillDownSearchQuery = "",
            collectionTrackSort = defaultTrackSort,
            error = null
        )

        if (cached != null && !collectionDetailCache.isStale(cached)) return

        collectionLoadJob = viewModelScope.launch {
            val res = jellyfinClient.fetchTracksPaged(
                config = cfg,
                albumId = album.id,
                searchTerm = null,
                startIndex = 0,
                limit = 150,
                sortOrder = defaultTrackSort.jellyfinSortOrder,
                sortBy = defaultTrackSort.jellyfinSortBy
            )
            if (collectionLoadEpoch.get() != requestEpoch) return@launch
            val latest = _musicState.value
            if (latest.selectedAlbum?.id != album.id) return@launch
            res.fold(
                onSuccess = { page ->
                    val favIds = currentFavoriteIdSet()
                    val reconciled = reconcileFavoriteFlags(page.items, favIds)
                    // Auto-promote to Minimalist Audiobook Detail if server reveals AudioBook items or > 80 episodes
                    if (page.totalCount > 80 || page.items.any { it.isAudiobook }) {
                        val pageSize = AudiobookPagination.segmentSizeForTotal(page.totalCount)
                        val episodeSorted = MediaListSorter.sortTracks(
                            reconciled,
                            MediaListSortOption.DEFAULT_ORDER,
                            preferTrackIndexFallback = true
                        )
                        _musicState.value = latest.copy(
                            isLoadingCollection = false,
                            selectedAlbum = null,
                            activeCollectionKey = null,
                            collectionTracks = emptyList(),
                            collectionTracksTotalCount = 0
                        )
                        _audiobookDetailState.value = AudiobookDetailState(
                            album = album.copy(songCount = page.totalCount),
                            totalEpisodes = page.totalCount,
                            selectedSegmentIndex = 0,
                            sortAscending = !album.isPodcast,
                            isRangePanelExpanded = false,
                            episodes = episodeSorted.take(pageSize),
                            isLoadingSegment = false
                        )
                        return@fold
                    }
                    val sortedTracks = if (page.totalCount <= reconciled.size) {
                        MediaListSorter.sortTracks(reconciled, latest.collectionTrackSort, preferTrackIndexFallback = true)
                    } else {
                        reconciled
                    }
                    collectionDetailCache.put(
                        cacheKey,
                        CollectionDetailSnapshot(
                            key = cacheKey,
                            tracks = sortedTracks,
                            totalCount = page.totalCount
                        )
                    )
                    _musicState.value = latest.copy(
                        isLoadingCollection = false,
                        collectionTracks = sortedTracks,
                        collectionTracksTotalCount = page.totalCount
                    )
                },
                onFailure = { err ->
                    _musicState.value = latest.copy(isLoadingCollection = false, error = err.message)
                }
            )
        }
    }

    // ==================== Minimalist Audiobook Detail Page (50/100 Segmented Pagination & In-Book Search) ====================

    fun openAudiobookDetail(album: JellyfinAlbum) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        audiobookSegmentJob?.cancel()
        audiobookSearchJob?.cancel()
        if (_selectedTab.value !in setOf(AppTab.DISCOVER, AppTab.PODCASTS, AppTab.MUSIC_LIBRARY)) {
            _selectedTab.value = if (album.isPodcast) AppTab.PODCASTS else AppTab.MUSIC_LIBRARY
        }
        val defaultSortAscending = !album.isPodcast
        _musicState.value = _musicState.value.copy(
            selectedAlbum = null,
            selectedPlaylist = null,
            selectedArtist = null,
            drillDownSearchQuery = ""
        )
        _audiobookDetailState.value = AudiobookDetailState(
            album = album,
            totalEpisodes = album.songCount.coerceAtLeast(0),
            selectedSegmentIndex = 0,
            sortAscending = defaultSortAscending,
            isRangePanelExpanded = false,
            episodes = emptyList(),
            isLoadingSegment = true
        )
        loadAudiobookSegment(albumId = album.id, segmentIndex = 0, sortAscending = defaultSortAscending)
    }

    fun closeAudiobookDetail() {
        audiobookSegmentJob?.cancel()
        audiobookSearchJob?.cancel()
        _audiobookDetailState.value = AudiobookDetailState()
    }

    fun setAudiobookRangePanelExpanded(expanded: Boolean) {
        _audiobookDetailState.value = _audiobookDetailState.value.copy(isRangePanelExpanded = expanded)
    }

    fun selectAudiobookSegment(segmentIndex: Int) {
        val cur = _audiobookDetailState.value
        val album = cur.album ?: return
        val segments = cur.segments
        val safeIdx = if (segments.isEmpty()) 0 else segmentIndex.coerceIn(0, segments.lastIndex)
        _audiobookDetailState.value = cur.copy(
            selectedSegmentIndex = safeIdx,
            isRangePanelExpanded = false,
            isLoadingSegment = true,
            error = null
        )
        loadAudiobookSegment(albumId = album.id, segmentIndex = safeIdx, sortAscending = cur.sortAscending)
    }

    fun toggleAudiobookSortOrder() {
        val cur = _audiobookDetailState.value
        val album = cur.album ?: return
        val nextAsc = !cur.sortAscending
        _audiobookDetailState.value = cur.copy(
            sortAscending = nextAsc,
            selectedSegmentIndex = 0,
            isRangePanelExpanded = false,
            isLoadingSegment = true,
            error = null
        )
        loadAudiobookSegment(albumId = album.id, segmentIndex = 0, sortAscending = nextAsc)
    }

    fun setAudiobookInBookSearchActive(active: Boolean) {
        val cur = _audiobookDetailState.value
        if (!active) {
            audiobookSearchJob?.cancel()
            _audiobookDetailState.value = cur.copy(
                isInBookSearchActive = false,
                inBookSearchQuery = "",
                inBookSearchResults = emptyList(),
                isSearchingInBook = false
            )
        } else {
            _audiobookDetailState.value = cur.copy(
                isInBookSearchActive = true,
                isRangePanelExpanded = false
            )
        }
    }

    fun updateAudiobookInBookSearchQuery(query: String) {
        val cur = _audiobookDetailState.value
        val album = cur.album ?: return
        val clean = query.trim()
        audiobookSearchJob?.cancel()
        if (clean.isEmpty()) {
            _audiobookDetailState.value = cur.copy(
                inBookSearchQuery = query,
                inBookSearchResults = emptyList(),
                isSearchingInBook = false
            )
            return
        }
        _audiobookDetailState.value = cur.copy(
            inBookSearchQuery = query,
            isSearchingInBook = true
        )
        audiobookSearchJob = viewModelScope.launch {
            delay(220L)
            val cfg = settings.value.jellyfinConfig
            if (!cfg.isConfigured) return@launch
            val textRes = jellyfinClient.fetchTracksPaged(
                config = cfg,
                albumId = album.id,
                searchTerm = clean,
                startIndex = 0,
                limit = 80,
                sortOrder = "Ascending"
            )
            val favIds = currentFavoriteIdSet()
            var items = reconcileFavoriteFlags(textRes.getOrNull()?.items.orEmpty(), favIds)
            // Smart episode-number fallback: e.g. typing "258" or "第258集" when filenames don't match Jellyfin SearchTerm
            val epNum = AudiobookPagination.extractEpisodeNumberHint(clean)
            if (items.isEmpty() && epNum != null) {
                val safeTotal = _audiobookDetailState.value.totalEpisodes.coerceAtLeast(epNum)
                val targetStart = (epNum - 1).coerceIn(0, (safeTotal - 1).coerceAtLeast(0))
                val numRes = jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    albumId = album.id,
                    startIndex = targetStart,
                    limit = 5,
                    sortOrder = "Ascending"
                )
                items = reconcileFavoriteFlags(numRes.getOrNull()?.items.orEmpty(), favIds)
            }
            if (_audiobookDetailState.value.album?.id == album.id &&
                _audiobookDetailState.value.inBookSearchQuery.trim() == clean
            ) {
                _audiobookDetailState.value = _audiobookDetailState.value.copy(
                    inBookSearchResults = items,
                    isSearchingInBook = false
                )
            }
        }
    }

    private fun loadAudiobookSegment(albumId: String, segmentIndex: Int, sortAscending: Boolean) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        audiobookSegmentJob?.cancel()
        audiobookSegmentJob = viewModelScope.launch {
            val curTotal = _audiobookDetailState.value.totalEpisodes
            val isPodcastAlbum = _audiobookDetailState.value.album?.isPodcast == true
            val initialSize = AudiobookPagination.segmentSizeForTotal(curTotal)
            val requestedStart = (segmentIndex * initialSize).coerceAtLeast(0)
            val sortOrder = if (sortAscending) "Ascending" else "Descending"
            val effectiveSortBy = if (isPodcastAlbum) "SortName" else null
            val res = jellyfinClient.fetchTracksPaged(
                config = cfg,
                albumId = albumId,
                startIndex = requestedStart,
                limit = initialSize,
                sortOrder = sortOrder,
                sortBy = effectiveSortBy
            )
            res.fold(
                onSuccess = { page ->
                    val latest = _audiobookDetailState.value
                    if (latest.album?.id != albumId) return@fold
                    val realTotal = page.totalCount.coerceAtLeast(page.items.size)
                    val idealSize = AudiobookPagination.segmentSizeForTotal(realTotal)
                    // If server reports > 1000 episodes while we initially guessed 50 (e.g. album.songCount was 0), fetch full 100-item segment!
                    if (segmentIndex == 0 && idealSize > initialSize && page.items.size < idealSize && realTotal > page.items.size) {
                        val fullRes = jellyfinClient.fetchTracksPaged(
                            config = cfg,
                            albumId = albumId,
                            startIndex = 0,
                            limit = idealSize,
                            sortOrder = sortOrder,
                            sortBy = effectiveSortBy
                        )
                        val fullPage = fullRes.getOrNull()
                        if (fullPage != null) {
                            val favIds = currentFavoriteIdSet()
                            _audiobookDetailState.value = _audiobookDetailState.value.copy(
                                album = latest.album.copy(songCount = realTotal),
                                totalEpisodes = fullPage.totalCount.coerceAtLeast(realTotal),
                                selectedSegmentIndex = 0,
                                episodes = reconcileFavoriteFlags(fullPage.items, favIds),
                                isLoadingSegment = false,
                                error = null
                            )
                            return@fold
                        }
                    }
                    val favIds = currentFavoriteIdSet()
                    _audiobookDetailState.value = latest.copy(
                        album = latest.album.copy(songCount = realTotal),
                        totalEpisodes = realTotal,
                        selectedSegmentIndex = segmentIndex,
                        episodes = reconcileFavoriteFlags(page.items, favIds),
                        isLoadingSegment = false,
                        error = null
                    )
                },
                onFailure = { err ->
                    if (_audiobookDetailState.value.album?.id == albumId) {
                        _audiobookDetailState.value = _audiobookDetailState.value.copy(
                            isLoadingSegment = false,
                            error = err.message ?: "加载有声书分集失败"
                        )
                    }
                }
            )
        }
    }

    fun selectJellyfinPlaylist(playlist: JellyfinPlaylist?) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        val accountScope = ensureCacheAccountScope(cfg)
        collectionLoadJob?.cancel()
        drillDownSearchJob?.cancel()
        loadMoreTracksJob?.cancel()
        val requestEpoch = collectionLoadEpoch.incrementAndGet()
        if (playlist == null) {
            _musicState.value = _musicState.value.copy(
                selectedPlaylist = null,
                activeCollectionKey = null,
                collectionTracks = emptyList(),
                collectionTracksTotalCount = 0,
                isLoadingCollection = false,
                isLoadingMoreCollectionTracks = false,
                drillDownSearchQuery = "",
                librarySection = MusicLibrarySection.PLAYLISTS
            )
            return
        }
        val cacheKey = MediaCacheKeys.playlistKey(accountScope, playlist.id)
        val cached = collectionDetailCache.get(cacheKey)
        val favIdsNow = currentFavoriteIdSet()
        val defaultTrackSort = MediaListSortOption.RATING

        if (cached != null) {
            playlistOriginalTrackOrder = cached.tracks.mapIndexed { idx, t -> t.id to idx }.toMap()
        } else {
            playlistOriginalTrackOrder = emptyMap()
        }

        _selectedTab.value = AppTab.MUSIC_LIBRARY
        _musicState.value = _musicState.value.copy(
            selectedPlaylist = playlist,
            selectedArtist = null,
            selectedArtistAlbums = emptyList(),
            selectedAlbum = null,
            activeCollectionKey = cacheKey,
            collectionTracks = cached?.tracks?.let {
                MediaListSorter.sortTracks(reconcileFavoriteFlags(it, favIdsNow), defaultTrackSort)
            } ?: emptyList(),
            collectionTracksTotalCount = cached?.totalCount ?: playlist.songCount,
            drillDownSearchQuery = "",
            collectionTrackSort = defaultTrackSort,
            isLoadingCollection = cached == null,
            isLoadingMoreCollectionTracks = false,
            error = null
        )

        if (cached != null && !collectionDetailCache.isStale(cached)) {
            return
        }

        collectionLoadJob = viewModelScope.launch {
            val res = jellyfinClient.fetchPlaylistTracksPaged(cfg, playlist.id, startIndex = 0, limit = 150)
            if (collectionLoadEpoch.get() != requestEpoch || _musicState.value.activeCollectionKey != cacheKey) {
                return@launch
            }
            res.fold(
                onSuccess = { page ->
                    val favIds = currentFavoriteIdSet()
                    val reconciled = reconcileFavoriteFlags(page.items, favIds)
                    playlistOriginalTrackOrder = reconciled.mapIndexed { idx, t -> t.id to idx }.toMap()
                    collectionDetailCache.put(
                        cacheKey,
                        CollectionDetailSnapshot(
                            key = cacheKey,
                            tracks = reconciled,
                            totalCount = page.totalCount
                        )
                    )
                    val activeSort = _musicState.value.collectionTrackSort
                    _musicState.value = _musicState.value.copy(
                        isLoadingCollection = false,
                        collectionTracks = sortPlaylistTracks(reconciled, activeSort),
                        collectionTracksTotalCount = page.totalCount
                    )
                },
                onFailure = { err ->
                    _musicState.value = _musicState.value.copy(
                        isLoadingCollection = false,
                        error = if (cached == null) err.message else _musicState.value.error
                    )
                }
            )
        }
    }

    private fun sortPlaylistTracks(
        tracks: List<JellyfinTrack>,
        option: MediaListSortOption
    ): List<JellyfinTrack> {
        return when (option) {
            MediaListSortOption.DEFAULT_ORDER -> {
                if (playlistOriginalTrackOrder.isEmpty()) tracks
                else tracks.sortedBy { playlistOriginalTrackOrder[it.id] ?: Int.MAX_VALUE }
            }
            else -> MediaListSorter.sortTracks(tracks, option, preferTrackIndexFallback = false)
        }
    }

    /**
     * Changes the sort order for the currently opened collection song list
     * (Artist songs, Album songs, or Playlist songs).
     * Performs instant local re-sorting when all items are loaded, and triggers
     * server-side paginated re-fetch when more pages exist or when sorting by DateCreated.
     */
    fun setCollectionTrackSort(option: MediaListSortOption) {
        val cur = _musicState.value
        if (cur.collectionTrackSort == option) return
        val activePlaylist = cur.selectedPlaylist
        val activeAlbum = cur.selectedAlbum
        val activeArtist = cur.selectedArtist

        if (activePlaylist != null) {
            _musicState.value = cur.copy(
                collectionTrackSort = option,
                collectionTracks = sortPlaylistTracks(cur.collectionTracks, option)
            )
            return
        }

        if (activeAlbum == null && activeArtist == null) {
            _musicState.value = cur.copy(collectionTrackSort = option)
            return
        }

        val preferTrackIndex = activeAlbum != null
        val optimisticSorted = if (option == MediaListSortOption.RECENT) {
            cur.collectionTracks
        } else {
            MediaListSorter.sortTracks(cur.collectionTracks, option, preferTrackIndexFallback = preferTrackIndex)
        }

        val cfg = settings.value.jellyfinConfig
        val needsServerReload = cfg.isConfigured && (cur.hasMoreCollectionTracks || option == MediaListSortOption.RECENT)
        if (!needsServerReload) {
            _musicState.value = cur.copy(
                collectionTrackSort = option,
                collectionTracks = optimisticSorted
            )
            return
        }

        val accountScope = ensureCacheAccountScope(cfg)
        val nextCacheKey = if (activeAlbum != null) {
            MediaCacheKeys.albumKey(accountScope, activeAlbum.id, option.name)
        } else {
            MediaCacheKeys.artistKey(accountScope, activeArtist!!.id, option.name)
        }
        val activeTerm = cur.drillDownSearchQuery.trim().takeIf { it.isNotEmpty() }
        val cached = if (activeTerm == null) collectionDetailCache.get(nextCacheKey) else null
        val favIdsNow = currentFavoriteIdSet()

        collectionLoadJob?.cancel()
        loadMoreTracksJob?.cancel()
        val requestEpoch = collectionLoadEpoch.incrementAndGet()

        _musicState.value = cur.copy(
            collectionTrackSort = option,
            activeCollectionKey = nextCacheKey,
            collectionTracks = cached?.tracks?.let { reconcileFavoriteFlags(it, favIdsNow) } ?: optimisticSorted,
            collectionTracksTotalCount = cached?.totalCount ?: cur.collectionTracksTotalCount,
            isLoadingCollection = cached == null,
            isLoadingMoreCollectionTracks = false,
            error = null
        )

        if (cached != null && !collectionDetailCache.isStale(cached)) return

        collectionLoadJob = viewModelScope.launch {
            val res = if (activeAlbum != null) {
                jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    albumId = activeAlbum.id,
                    searchTerm = activeTerm,
                    startIndex = 0,
                    limit = 150,
                    sortOrder = option.jellyfinSortOrder,
                    sortBy = option.jellyfinSortBy
                )
            } else {
                jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    artistId = activeArtist!!.id,
                    searchTerm = activeTerm,
                    startIndex = 0,
                    limit = 150,
                    sortOrder = option.jellyfinSortOrder,
                    sortBy = option.jellyfinSortBy
                )
            }
            if (collectionLoadEpoch.get() != requestEpoch) return@launch
            val latest = _musicState.value
            if (latest.selectedAlbum?.id != activeAlbum?.id || latest.selectedArtist?.id != activeArtist?.id) {
                return@launch
            }
            res.fold(
                onSuccess = { page ->
                    val favIds = currentFavoriteIdSet()
                    val reconciled = reconcileFavoriteFlags(page.items, favIds)
                    val finalTracks = if (page.totalCount <= reconciled.size && option != MediaListSortOption.RECENT) {
                        MediaListSorter.sortTracks(reconciled, option, preferTrackIndexFallback = preferTrackIndex)
                    } else {
                        reconciled
                    }
                    if (activeTerm == null) {
                        collectionDetailCache.put(
                            nextCacheKey,
                            CollectionDetailSnapshot(
                                key = nextCacheKey,
                                tracks = finalTracks,
                                totalCount = page.totalCount,
                                artistAlbums = latest.selectedArtistAlbums
                            )
                        )
                    }
                    _musicState.value = latest.copy(
                        isLoadingCollection = false,
                        collectionTracks = finalTracks,
                        collectionTracksTotalCount = page.totalCount
                    )
                },
                onFailure = { err ->
                    _musicState.value = latest.copy(isLoadingCollection = false, error = err.message)
                }
            )
        }
    }

    fun setArtistAlbumSort(option: MediaListSortOption) {
        val cur = _musicState.value
        if (cur.artistAlbumSort == option) return
        _musicState.value = cur.copy(
            artistAlbumSort = option,
            selectedArtistAlbums = MediaListSorter.sortAlbums(cur.selectedArtistAlbums, option)
        )
    }

    fun setFavoriteTrackSort(option: MediaListSortOption) {
        val cur = _musicState.value
        if (cur.favoriteTrackSort == option) return
        _musicState.value = cur.copy(favoriteTrackSort = option)
    }

    fun setLibraryAlbumSort(option: MediaListSortOption) {
        val cur = _musicState.value
        if (cur.libraryAlbumSort == option) return
        val cfg = settings.value.jellyfinConfig
        val optimistic = MediaListSorter.sortAlbums(cur.albums, option)
        if (!cfg.isConfigured) {
            _musicState.value = cur.copy(libraryAlbumSort = option, albums = optimistic)
            return
        }
        val activeLibId = cur.selectedLibraryId
        val activeQuery = cur.searchQuery.trim().takeIf { it.isNotEmpty() }
        val includeFolders = isCurrentLibraryAudiobookLike(activeLibId)
        val startEpoch = libraryLoadEpoch.get()
        _musicState.value = cur.copy(
            libraryAlbumSort = option,
            albums = optimistic,
            isLoadingMoreAlbums = false
        )
        loadMoreAlbumsJob?.cancel()
        loadMoreAlbumsJob = viewModelScope.launch {
            val res = jellyfinClient.fetchAlbumsPaged(
                config = cfg,
                parentId = activeLibId,
                searchTerm = activeQuery,
                includeFolders = includeFolders,
                startIndex = 0,
                limit = 100,
                sortBy = option.jellyfinSortBy,
                sortOrder = option.jellyfinSortOrder
            )
            res.onSuccess { page ->
                val latest = _musicState.value
                if (libraryLoadEpoch.get() != startEpoch || latest.selectedLibraryId != activeLibId || latest.libraryAlbumSort != option) {
                    return@onSuccess
                }
                val resolved = if (page.totalCount <= page.items.size && option != MediaListSortOption.RECENT) {
                    MediaListSorter.sortAlbums(page.items, option)
                } else {
                    page.items
                }
                _musicState.value = latest.copy(
                    albums = resolved,
                    albumsTotalCount = page.totalCount
                )
            }
        }
    }

    fun setLibraryArtistSort(option: MediaListSortOption) {
        val cur = _musicState.value
        if (cur.libraryArtistSort == option) return
        val cfg = settings.value.jellyfinConfig
        val optimistic = MediaListSorter.sortArtists(cur.artists, option)
        if (!cfg.isConfigured) {
            _musicState.value = cur.copy(libraryArtistSort = option, artists = optimistic)
            return
        }
        val activeLibId = cur.selectedLibraryId
        val activeQuery = cur.searchQuery.trim().takeIf { it.isNotEmpty() }
        val startEpoch = libraryLoadEpoch.get()
        _musicState.value = cur.copy(
            libraryArtistSort = option,
            artists = optimistic,
            isLoadingMoreArtists = false
        )
        loadMoreArtistsJob?.cancel()
        loadMoreArtistsJob = viewModelScope.launch {
            val res = jellyfinClient.fetchArtistsPaged(
                config = cfg,
                parentId = activeLibId,
                searchTerm = activeQuery,
                startIndex = 0,
                limit = 120,
                sortBy = option.jellyfinSortBy,
                sortOrder = option.jellyfinSortOrder
            )
            res.onSuccess { page ->
                val latest = _musicState.value
                if (libraryLoadEpoch.get() != startEpoch || latest.selectedLibraryId != activeLibId || latest.libraryArtistSort != option) {
                    return@onSuccess
                }
                val enriched = enrichArtistsWithKnownCounts(
                    incoming = page.items,
                    existing = latest.artists,
                    albums = latest.albums,
                    tracks = latest.tracks + latest.favoriteTracks
                )
                val resolved = if (page.totalCount <= enriched.size && option != MediaListSortOption.RECENT) {
                    MediaListSorter.sortArtists(enriched, option)
                } else {
                    enriched
                }
                _musicState.value = latest.copy(
                    artists = resolved,
                    artistsTotalCount = page.totalCount
                )
            }
        }
    }

    /**
     * Loads the next page (150 items) of tracks/audiobook episodes for whichever context is active
     * (All Tracks, Album/Audiobook drill-down, Artist drill-down, or Playlist).
     */
    fun loadMoreMusicTracks() {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        val cur = _musicState.value
        val activePlaylist = cur.selectedPlaylist
        val activeAlbum = cur.selectedAlbum
        val activeArtist = cur.selectedArtist
        val isDrillDown = activePlaylist != null || activeAlbum != null || activeArtist != null

        if (isDrillDown) {
            if (cur.isLoadingCollection || cur.isLoadingMoreCollectionTracks || !cur.hasMoreCollectionTracks) return
        } else {
            if (cur.isLoading || cur.isLoadingMoreTracks || !cur.hasMoreTracks) return
        }

        val nextStart = if (isDrillDown) cur.collectionTracks.size else cur.tracks.size
        val activeLibId = cur.selectedLibraryId
        val activeCollectionKey = cur.activeCollectionKey
        val activeDrillQuery = cur.drillDownSearchQuery.trim().takeIf { it.isNotEmpty() }
        val activeLibQuery = cur.searchQuery.trim().takeIf { it.isNotEmpty() }
        val startLibraryEpoch = libraryLoadEpoch.get()
        val startCollectionEpoch = collectionLoadEpoch.get()

        _musicState.value = if (isDrillDown) {
            cur.copy(isLoadingMoreCollectionTracks = true)
        } else {
            cur.copy(isLoadingMoreTracks = true)
        }

        val activeTrackSort = cur.collectionTrackSort
        loadMoreTracksJob?.cancel()
        loadMoreTracksJob = viewModelScope.launch {
            val res = when {
                activePlaylist != null -> jellyfinClient.fetchPlaylistTracksPaged(
                    config = cfg,
                    playlistId = activePlaylist.id,
                    startIndex = nextStart,
                    limit = 150
                )
                activeAlbum != null -> jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    albumId = activeAlbum.id,
                    searchTerm = activeDrillQuery,
                    startIndex = nextStart,
                    limit = 150,
                    sortOrder = activeTrackSort.jellyfinSortOrder,
                    sortBy = activeTrackSort.jellyfinSortBy
                )
                activeArtist != null -> jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    artistId = activeArtist.id,
                    searchTerm = activeDrillQuery,
                    startIndex = nextStart,
                    limit = 150,
                    sortOrder = activeTrackSort.jellyfinSortOrder,
                    sortBy = activeTrackSort.jellyfinSortBy
                )
                else -> jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    parentId = activeLibId,
                    searchTerm = activeLibQuery,
                    startIndex = nextStart,
                    limit = 150,
                    sortOrder = MediaListSortOption.RATING.jellyfinSortOrder,
                    sortBy = MediaListSortOption.RATING.jellyfinSortBy
                )
            }
            res.fold(
                onSuccess = { page ->
                    val latest = _musicState.value
                    val contextUnchanged = if (isDrillDown) {
                        collectionLoadEpoch.get() == startCollectionEpoch &&
                            latest.activeCollectionKey == activeCollectionKey &&
                            latest.selectedPlaylist?.id == activePlaylist?.id &&
                            latest.selectedAlbum?.id == activeAlbum?.id &&
                            latest.selectedArtist?.id == activeArtist?.id &&
                            latest.drillDownSearchQuery.trim().takeIf { it.isNotEmpty() } == activeDrillQuery
                    } else {
                        libraryLoadEpoch.get() == startLibraryEpoch &&
                            latest.selectedLibraryId == activeLibId &&
                            latest.searchQuery.trim().takeIf { it.isNotEmpty() } == activeLibQuery &&
                            latest.selectedPlaylist == null &&
                            latest.selectedAlbum == null &&
                            latest.selectedArtist == null
                    }
                    if (!contextUnchanged) {
                        _musicState.value = latest.copy(
                            isLoadingMoreCollectionTracks = if (isDrillDown) false else latest.isLoadingMoreCollectionTracks,
                            isLoadingMoreTracks = if (!isDrillDown) false else latest.isLoadingMoreTracks
                        )
                        return@fold
                    }
                    val favIds = currentFavoriteIdSet()
                    if (isDrillDown) {
                        val existingIds = latest.collectionTracks.mapTo(HashSet()) { it.id }
                        val fresh = reconcileFavoriteFlags(page.items, favIds).filterNot { it.id in existingIds }
                        val merged = latest.collectionTracks + fresh
                        val effectiveTotal = if (fresh.isEmpty()) merged.size else page.totalCount.coerceAtLeast(merged.size)
                        _musicState.value = latest.copy(
                            isLoadingMoreCollectionTracks = false,
                            collectionTracks = merged,
                            collectionTracksTotalCount = effectiveTotal
                        )
                        if (activeDrillQuery == null && !activeCollectionKey.isNullOrBlank()) {
                            collectionDetailCache.put(
                                activeCollectionKey,
                                CollectionDetailSnapshot(
                                    key = activeCollectionKey,
                                    tracks = merged,
                                    totalCount = effectiveTotal,
                                    artistAlbums = latest.selectedArtistAlbums
                                )
                            )
                        }
                    } else {
                        val existingIds = latest.tracks.mapTo(HashSet()) { it.id }
                        val fresh = reconcileFavoriteFlags(page.items, favIds).filterNot { it.id in existingIds }
                        val merged = latest.tracks + fresh
                        val effectiveTotal = if (fresh.isEmpty()) merged.size else page.totalCount.coerceAtLeast(merged.size)
                        _musicState.value = latest.copy(
                            isLoadingMoreTracks = false,
                            tracks = merged,
                            tracksTotalCount = effectiveTotal
                        )
                    }
                },
                onFailure = { err ->
                    KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "加载更多曲目/章节失败：${err.message}")
                    _musicState.value = if (isDrillDown) {
                        _musicState.value.copy(isLoadingMoreCollectionTracks = false)
                    } else {
                        _musicState.value.copy(isLoadingMoreTracks = false)
                    }
                }
            )
        }
    }

    fun loadMoreMusicAlbums() {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        val cur = _musicState.value
        if (cur.isLoading || cur.isLoadingMoreAlbums || !cur.hasMoreAlbums) return

        val nextStart = cur.albums.size
        val activeLibId = cur.selectedLibraryId
        val activeQuery = cur.searchQuery.trim().takeIf { it.isNotEmpty() }
        val includeFolders = isCurrentLibraryAudiobookLike(activeLibId)
        val startEpoch = libraryLoadEpoch.get()

        val albumSort = if (includeFolders) MediaListSortOption.RECENT else cur.libraryAlbumSort
        _musicState.value = cur.copy(isLoadingMoreAlbums = true)
        loadMoreAlbumsJob?.cancel()
        loadMoreAlbumsJob = viewModelScope.launch {
            val res = jellyfinClient.fetchAlbumsPaged(
                config = cfg,
                parentId = activeLibId,
                searchTerm = activeQuery,
                includeFolders = includeFolders,
                startIndex = nextStart,
                limit = 100,
                sortBy = albumSort.jellyfinSortBy,
                sortOrder = albumSort.jellyfinSortOrder
            )
            res.fold(
                onSuccess = { page ->
                    val latest = _musicState.value
                    if (libraryLoadEpoch.get() != startEpoch || latest.selectedLibraryId != activeLibId || latest.searchQuery.trim().takeIf { it.isNotEmpty() } != activeQuery) {
                        _musicState.value = latest.copy(isLoadingMoreAlbums = false)
                        return@fold
                    }
                    val existingIds = latest.albums.mapTo(HashSet()) { it.id }
                    val fresh = page.items.filterNot { it.id in existingIds }
                    val merged = latest.albums + fresh
                    val effectiveTotal = if (fresh.isEmpty()) merged.size else page.totalCount.coerceAtLeast(merged.size)
                    _musicState.value = latest.copy(
                        isLoadingMoreAlbums = false,
                        albums = merged,
                        albumsTotalCount = effectiveTotal
                    )
                },
                onFailure = {
                    _musicState.value = _musicState.value.copy(isLoadingMoreAlbums = false)
                }
            )
        }
    }

    fun loadMoreMusicArtists() {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        val cur = _musicState.value
        if (cur.isLoading || cur.isLoadingMoreArtists || !cur.hasMoreArtists) return

        val nextStart = cur.artists.size
        val activeLibId = cur.selectedLibraryId
        val activeQuery = cur.searchQuery.trim().takeIf { it.isNotEmpty() }
        val startEpoch = libraryLoadEpoch.get()

        val artistSort = cur.libraryArtistSort
        _musicState.value = cur.copy(isLoadingMoreArtists = true)
        loadMoreArtistsJob?.cancel()
        loadMoreArtistsJob = viewModelScope.launch {
            val res = jellyfinClient.fetchArtistsPaged(
                config = cfg,
                parentId = activeLibId,
                searchTerm = activeQuery,
                startIndex = nextStart,
                limit = 120,
                sortBy = artistSort.jellyfinSortBy,
                sortOrder = artistSort.jellyfinSortOrder
            )
            res.fold(
                onSuccess = { page ->
                    val latest = _musicState.value
                    if (libraryLoadEpoch.get() != startEpoch || latest.selectedLibraryId != activeLibId || latest.searchQuery.trim().takeIf { it.isNotEmpty() } != activeQuery) {
                        _musicState.value = latest.copy(isLoadingMoreArtists = false)
                        return@fold
                    }
                    val existingIds = latest.artists.mapTo(HashSet()) { it.id }
                    val fresh = enrichArtistsWithKnownCounts(
                        incoming = page.items.filterNot { it.id in existingIds },
                        existing = latest.artists,
                        albums = latest.albums,
                        tracks = latest.tracks + latest.favoriteTracks
                    )
                    val merged = latest.artists + fresh
                    val effectiveTotal = if (fresh.isEmpty()) merged.size else page.totalCount.coerceAtLeast(merged.size)
                    _musicState.value = latest.copy(
                        isLoadingMoreArtists = false,
                        artists = merged,
                        artistsTotalCount = effectiveTotal
                    )
                },
                onFailure = {
                    _musicState.value = _musicState.value.copy(isLoadingMoreArtists = false)
                }
            )
        }
    }

    /**
     * Server-side search scoped inside the currently opened Album / Audiobook or Artist
     * (essential for jumping directly to episode 3500 in a 4,000-episode audiobook).
     */
    fun updateDrillDownSearchQuery(q: String) {
        val cur = _musicState.value
        val activeAlbum = cur.selectedAlbum
        val activeArtist = cur.selectedArtist
        val activeKey = cur.activeCollectionKey
        _musicState.value = cur.copy(drillDownSearchQuery = q)
        if (activeAlbum == null && activeArtist == null) return

        drillDownSearchJob?.cancel()
        val term = q.trim().takeIf { it.isNotEmpty() }
        if (term == null && !activeKey.isNullOrBlank()) {
            val cached = collectionDetailCache.get(activeKey)
            if (cached != null) {
                val favIds = currentFavoriteIdSet()
                _musicState.value = _musicState.value.copy(
                    isLoadingCollection = false,
                    isLoadingMoreCollectionTracks = false,
                    collectionTracks = reconcileFavoriteFlags(cached.tracks, favIds),
                    collectionTracksTotalCount = cached.totalCount
                )
                if (!collectionDetailCache.isStale(cached)) return
            }
        }

        val startEpoch = collectionLoadEpoch.get()
        drillDownSearchJob = viewModelScope.launch {
            delay(260L)
            val cfg = settings.value.jellyfinConfig
            if (!cfg.isConfigured) return@launch
            if (collectionLoadEpoch.get() != startEpoch || _musicState.value.activeCollectionKey != activeKey) return@launch
            _musicState.value = _musicState.value.copy(
                isLoadingCollection = true,
                isLoadingMoreCollectionTracks = false,
                error = null
            )
            val activeSort = _musicState.value.collectionTrackSort
            val res = if (activeAlbum != null) {
                jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    albumId = activeAlbum.id,
                    searchTerm = term,
                    startIndex = 0,
                    limit = 150,
                    sortOrder = activeSort.jellyfinSortOrder,
                    sortBy = activeSort.jellyfinSortBy
                )
            } else {
                jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    artistId = activeArtist!!.id,
                    searchTerm = term,
                    startIndex = 0,
                    limit = 150,
                    sortOrder = activeSort.jellyfinSortOrder,
                    sortBy = activeSort.jellyfinSortBy
                )
            }
            res.fold(
                onSuccess = { page ->
                    val latest = _musicState.value
                    if (collectionLoadEpoch.get() != startEpoch || latest.selectedAlbum?.id != activeAlbum?.id || latest.selectedArtist?.id != activeArtist?.id) {
                        return@fold
                    }
                    val favIds = currentFavoriteIdSet()
                    val reconciled = reconcileFavoriteFlags(page.items, favIds)
                    _musicState.value = latest.copy(
                        isLoadingCollection = false,
                        collectionTracks = reconciled,
                        collectionTracksTotalCount = page.totalCount
                    )
                    if (term == null && !activeKey.isNullOrBlank()) {
                        collectionDetailCache.put(
                            activeKey,
                            CollectionDetailSnapshot(
                                key = activeKey,
                                tracks = reconciled,
                                totalCount = page.totalCount,
                                artistAlbums = latest.selectedArtistAlbums
                            )
                        )
                    }
                },
                onFailure = { err ->
                    if (collectionLoadEpoch.get() != startEpoch || _musicState.value.activeCollectionKey != activeKey) return@fold
                    _musicState.value = _musicState.value.copy(isLoadingCollection = false, error = err.message)
                }
            )
        }
    }

    fun startInstantMix(seedTrack: JellyfinTrack? = _musicState.value.currentTrack ?: _musicState.value.dailyPicks.firstOrNull()) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) {
            showToast("请先在设置中配置 Jellyfin 服务")
            return
        }
        val seed = seedTrack ?: _musicState.value.tracks.firstOrNull()
        if (seed == null) {
            refreshDailyPicks()
            showToast("当前媒体库暂无种子曲目")
            return
        }
        viewModelScope.launch {
            showToast("正在根据《${seed.title}》生成私人漫游...")
            val res = jellyfinClient.fetchInstantMix(cfg, seed.id, limit = 25)
            res.fold(
                onSuccess = { mix ->
                    val list = if (mix.isEmpty()) _musicState.value.dailyPicks else mix
                    if (list.isNotEmpty()) {
                        playJellyfinTrack(list.first(), list)
                        _isStageFullscreen.value = true
                    } else {
                        showToast("未能生成相似推荐")
                    }
                },
                onFailure = { err ->
                    showToast("私人漫游失败：${err.message}")
                }
            )
        }
    }

    fun toggleTrackFavorite(track: JellyfinTrack) {
        val cleanId = track.id.trim()
        if (track.isChartPreview || cleanId.startsWith("chart_preview:")) {
            showToast("当前为榜单试听流，请先点击「补全」入库后再收藏")
            return
        }
        if (cleanId.isEmpty()) {
            showToast("当前曲目缺少有效 Jellyfin ID，无法收藏")
            return
        }
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) {
            showToast("请先在设置中配置 Jellyfin 媒体服务")
            return
        }
        // Use favoriteTracks as authoritative source of truth so stale track.isFavorite flags
        // (e.g. from restored sessions or cached lists) can never invert POST into DELETE.
        val currentlyFav = _musicState.value.favoriteTracks.any { it.id.trim() == cleanId }
        val nextFav = !currentlyFav
        favoriteMutationSeq.incrementAndGet()
        val accountKey = LocalFavoritesStore.accountKey(cfg)
        val aliases = LocalFavoritesStore.accountKeyAliases(cfg).filterNot { it == accountKey }

        fun applyFavoriteLocally(targetFav: Boolean) {
            fun List<JellyfinTrack>.patchFav() = map { if (it.id.trim() == cleanId) it.copy(isFavorite = targetFav) else it }
            val cur = _musicState.value
            val updatedFavList = if (targetFav) {
                (listOf(track.copy(id = cleanId, isFavorite = true)) + cur.favoriteTracks.filterNot { it.id.trim() == cleanId })
            } else {
                cur.favoriteTracks.filterNot { it.id.trim() == cleanId }
            }
            _musicState.value = cur.copy(
                tracks = cur.tracks.patchFav(),
                collectionTracks = cur.collectionTracks.patchFav(),
                dailyPicks = cur.dailyPicks.patchFav(),
                recentTracks = cur.recentTracks.patchFav(),
                queue = cur.queue.patchFav(),
                favoriteTracks = updatedFavList
            )
            // Keep Search results and Audiobook Detail episode lists strictly in sync!
            val ms = _musicSearchState.value
            if (ms.tracks.any { it.id.trim() == cleanId }) {
                _musicSearchState.value = ms.copy(tracks = ms.tracks.patchFav())
            }
            val ab = _audiobookDetailState.value
            if (ab.episodes.any { it.id.trim() == cleanId } || ab.inBookSearchResults.any { it.id.trim() == cleanId }) {
                _audiobookDetailState.value = ab.copy(
                    episodes = ab.episodes.patchFav(),
                    inBookSearchResults = ab.inBookSearchResults.patchFav()
                )
            }
        }

        // 1. Optimistic UI update across ALL music collections, queue, search results & audiobook detail
        applyFavoriteLocally(nextFav)
        schedulePersistSession(immediate = false)

        viewModelScope.launch {
            // 2. Persist immediately as pending so killing the app right away never loses the favorite
            favoritesMutex.withLock {
                val raw = settingsStore.getLocalFavoritesJson()
                val updated = LocalFavoritesStore.recordToggle(
                    rawJson = raw,
                    accountKey = accountKey,
                    track = track.copy(id = cleanId),
                    favorite = nextFav,
                    syncedToServer = false,
                    aliases = aliases
                )
                settingsStore.updateLocalFavoritesJson(updated)
            }

            // 3. Sync with Jellyfin server (verified across standard endpoints)
            val res = jellyfinClient.setItemFavorite(cfg, cleanId, nextFav)
            res.fold(
                onSuccess = { confirmed ->
                    if (confirmed != nextFav) applyFavoriteLocally(confirmed)
                    favoritesMutex.withLock {
                        val raw = settingsStore.getLocalFavoritesJson()
                        val updated = LocalFavoritesStore.recordToggle(
                            rawJson = raw,
                            accountKey = accountKey,
                            track = track.copy(id = cleanId),
                            favorite = confirmed,
                            syncedToServer = true,
                            aliases = aliases
                        )
                        settingsStore.updateLocalFavoritesJson(updated)
                    }
                },
                onFailure = { err ->
                    // Keep the durable local favorite & pending sync flag so it survives app restarts
                    // and automatically replays on next reconnect, while surfacing the real error reason.
                    val reason = err.message?.trim()?.take(48).orEmpty()
                    KtvDiagnosticsLog.warn(
                        DiagCategory.NETWORK,
                        "同步喜欢状态到 Jellyfin 失败，已保留本地收藏待重连同步(《${track.title}》, id=$cleanId, target=$nextFav)：${err.message}"
                    )
                    val suffix = if (reason.isNotEmpty()) "（$reason）" else ""
                    showToast(
                        if (nextFav) "已本地收藏，Jellyfin 同步失败$suffix"
                        else "已本地取消，Jellyfin 同步失败$suffix"
                    )
                }
            )
        }
    }

    fun createJellyfinPlaylist(
        name: String,
        initialTrack: JellyfinTrack? = null,
        isPublic: Boolean = false,
        overview: String = ""
    ) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) {
            showToast("请先在设置中配置 Jellyfin 服务")
            return
        }
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            showToast("请输入歌单名称")
            return
        }
        viewModelScope.launch {
            val ids = if (initialTrack != null) listOf(initialTrack.id) else emptyList()
            val res = jellyfinClient.createPlaylist(
                config = cfg,
                name = cleanName,
                initialTrackIds = ids,
                isPublic = isPublic,
                overview = overview
            )
            res.fold(
                onSuccess = { created ->
                    _musicState.value = _musicState.value.copy(
                        playlists = listOf(created) + _musicState.value.playlists.filterNot { it.id == created.id }
                    )
                    val scopeTag = if (isPublic) "共享歌单" else "私有歌单"
                    val msg = if (initialTrack != null) {
                        "已创建$scopeTag「$cleanName」并加入《${initialTrack.title}》"
                    } else {
                        "已创建$scopeTag「$cleanName」"
                    }
                    showToast(msg)
                    jellyfinClient.fetchPlaylists(cfg, limit = 80).onSuccess { refreshed ->
                        _musicState.value = _musicState.value.copy(playlists = refreshed)
                    }
                },
                onFailure = { err ->
                    showToast("创建歌单失败：${err.message}")
                }
            )
        }
    }

    private fun markPlaylistReadOnlyLocally(playlistId: String) {
        val cur = _musicState.value
        val updatedList = cur.playlists.map { pl ->
            if (pl.id == playlistId) pl.copy(canEdit = false, canDelete = false, isOwnedByCurrentUser = false, isPublic = true) else pl
        }
        val updatedSelected = cur.selectedPlaylist?.let { sel ->
            if (sel.id == playlistId) sel.copy(canEdit = false, canDelete = false, isOwnedByCurrentUser = false, isPublic = true) else sel
        }
        _musicState.value = cur.copy(playlists = updatedList, selectedPlaylist = updatedSelected)
    }

    fun addTrackToJellyfinPlaylist(playlist: JellyfinPlaylist, track: JellyfinTrack) {
        val cleanId = track.id.trim()
        if (track.isChartPreview || cleanId.startsWith("chart_preview:")) {
            showToast("该曲目尚未入库 Jellyfin，点击「补全」入库后即可加入歌单")
            return
        }
        if (cleanId.isEmpty()) {
            showToast("当前曲目缺少有效 Jellyfin ID，无法加入歌单")
            return
        }
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) {
            showToast("请先在设置中配置 Jellyfin 媒体服务")
            return
        }
        if (!playlist.canEdit) {
            showToast("无法添加：「${playlist.name}」为共享只读歌单，当前账号没有编辑权限")
            return
        }
        viewModelScope.launch {
            val res = jellyfinClient.addTracksToPlaylist(cfg, playlist.id, listOf(cleanId))
            res.fold(
                onSuccess = {
                    val cur = _musicState.value
                    _musicState.value = cur.copy(
                        playlists = cur.playlists.map { pl ->
                            if (pl.id == playlist.id) pl.copy(songCount = pl.songCount + 1) else pl
                        },
                        selectedPlaylist = cur.selectedPlaylist?.let { sel ->
                            if (sel.id == playlist.id) sel.copy(songCount = sel.songCount + 1) else sel
                        }
                    )
                    showToast("已将《${track.title}》加入歌单「${playlist.name}」")
                    jellyfinClient.fetchPlaylists(cfg, limit = 80).onSuccess { refreshedPlaylists ->
                        _musicState.value = _musicState.value.copy(playlists = refreshedPlaylists)
                    }
                    val playlistCacheKey = MediaCacheKeys.playlistKey(ensureCacheAccountScope(cfg), playlist.id)
                    collectionDetailCache.remove(playlistCacheKey)
                    if (_musicState.value.selectedPlaylist?.id == playlist.id) {
                        jellyfinClient.fetchPlaylistTracks(cfg, playlist.id).onSuccess { tracks ->
                            if (_musicState.value.selectedPlaylist?.id == playlist.id) {
                                val favIds = currentFavoriteIdSet()
                                val reconciled = reconcileFavoriteFlags(tracks, favIds)
                                collectionDetailCache.put(
                                    playlistCacheKey,
                                    CollectionDetailSnapshot(key = playlistCacheKey, tracks = reconciled, totalCount = reconciled.size)
                                )
                                _musicState.value = _musicState.value.copy(
                                    collectionTracks = reconciled,
                                    collectionTracksTotalCount = reconciled.size
                                )
                            }
                        }
                    }
                },
                onFailure = { err ->
                    if (err is PlaylistPermissionException) {
                        markPlaylistReadOnlyLocally(playlist.id)
                        showToast("无编辑权限：「${playlist.name}」为他人共享的只读歌单，无法添加歌曲")
                    } else {
                        showToast("加入歌单失败：${err.message}")
                    }
                }
            )
        }
    }

    fun removeTrackFromJellyfinPlaylist(playlist: JellyfinPlaylist, track: JellyfinTrack) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        if (!playlist.canEdit) {
            showToast("无编辑权限：「${playlist.name}」为共享只读歌单，无法移除歌曲")
            return
        }
        val entryId = track.playlistItemId?.takeIf { it.isNotBlank() } ?: track.id
        viewModelScope.launch {
            val res = jellyfinClient.removeTrackFromPlaylist(cfg, playlist.id, entryId)
            res.fold(
                onSuccess = {
                    val playlistCacheKey = MediaCacheKeys.playlistKey(ensureCacheAccountScope(cfg), playlist.id)
                    collectionDetailCache.remove(playlistCacheKey)
                    if (_musicState.value.selectedPlaylist?.id == playlist.id) {
                        val remaining = _musicState.value.collectionTracks.filterNot {
                            (it.playlistItemId != null && it.playlistItemId == track.playlistItemId) || it.id == track.id
                        }
                        collectionDetailCache.put(
                            playlistCacheKey,
                            CollectionDetailSnapshot(key = playlistCacheKey, tracks = remaining, totalCount = remaining.size)
                        )
                        _musicState.value = _musicState.value.copy(
                            collectionTracks = remaining,
                            collectionTracksTotalCount = remaining.size
                        )
                    }
                    jellyfinClient.fetchPlaylists(cfg, limit = 80).onSuccess { pls ->
                        _musicState.value = _musicState.value.copy(playlists = pls)
                    }
                    showToast("已从歌单「${playlist.name}」移除《${track.title}》")
                },
                onFailure = { err ->
                    if (err is PlaylistPermissionException) {
                        markPlaylistReadOnlyLocally(playlist.id)
                        showToast("无编辑权限：「${playlist.name}」为共享只读歌单，无法移除歌曲")
                    } else {
                        showToast("移除歌曲失败：${err.message}")
                    }
                }
            )
        }
    }

    fun deleteJellyfinPlaylist(playlist: JellyfinPlaylist) {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        if (!playlist.canDelete) {
            showToast("无删除权限：无法删除他人共享歌单「${playlist.name}」")
            return
        }
        viewModelScope.launch {
            val res = jellyfinClient.deletePlaylist(cfg, playlist.id)
            res.fold(
                onSuccess = {
                    collectionDetailCache.remove(MediaCacheKeys.playlistKey(ensureCacheAccountScope(cfg), playlist.id))
                    val wasViewing = _musicState.value.selectedPlaylist?.id == playlist.id
                    _musicState.value = _musicState.value.copy(
                        playlists = _musicState.value.playlists.filterNot { it.id == playlist.id },
                        selectedPlaylist = if (wasViewing) null else _musicState.value.selectedPlaylist,
                        activeCollectionKey = if (wasViewing) null else _musicState.value.activeCollectionKey,
                        collectionTracks = if (wasViewing) emptyList() else _musicState.value.collectionTracks,
                        collectionTracksTotalCount = if (wasViewing) 0 else _musicState.value.collectionTracksTotalCount,
                        isLoadingCollection = if (wasViewing) false else _musicState.value.isLoadingCollection
                    )
                    if (wasViewing) {
                        loadJellyfinLibrary(libraryIdOverride = _musicState.value.selectedLibraryId)
                    }
                    showToast("已删除歌单「${playlist.name}」")
                },
                onFailure = { err ->
                    if (err is PlaylistPermissionException) {
                        markPlaylistReadOnlyLocally(playlist.id)
                        showToast("无删除权限：无法删除共享歌单「${playlist.name}」")
                    } else {
                        showToast("删除歌单失败：${err.message}")
                    }
                }
            )
        }
    }

    fun setMusicSleepTimer(minutes: Int) {
        musicSleepTimerJob?.cancel()
        val safeMin = minutes.coerceIn(0, 60)
        if (safeMin <= 0) {
            _musicState.value = _musicState.value.copy(
                sleepTimerRemainingSec = 0,
                sleepTimerPresetMinutes = 0
            )
            KtvDiagnosticsLog.info(DiagCategory.PLAYER, "已关闭定时停止播放")
            return
        }
        val totalSec = safeMin * 60
        _musicState.value = _musicState.value.copy(
            sleepTimerRemainingSec = totalSec,
            sleepTimerPresetMinutes = safeMin
        )
        KtvDiagnosticsLog.info(DiagCategory.PLAYER, "已开启定时停止：${safeMin} 分钟后自动暂停")
        musicSleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
                _musicState.value = _musicState.value.copy(sleepTimerRemainingSec = remaining)
            }
            playerController.pause()
            _musicState.value = _musicState.value.copy(
                sleepTimerRemainingSec = 0,
                sleepTimerPresetMinutes = 0
            )
            KtvDiagnosticsLog.info(DiagCategory.PLAYER, "定时停止倒计时结束，已自动暂停播放")
            showToast("定时时间已到，已自动暂停播放")
        }
    }

    fun setMusicPlaybackSpeed(speed: Float) {
        val applied = playerController.setPlaybackSpeed(speed)
        _musicState.value = _musicState.value.copy(playbackSpeed = applied)
        schedulePersistSession(immediate = false)
    }

    fun saveMusicPlaybackSchedule(schedule: MusicPlaybackSchedule) {
        val normalized = schedule.copy(
            enabled = schedule.enabled && (schedule.startEnabled || schedule.stopEnabled),
            startHour = schedule.startHour.coerceIn(0, 23),
            startMinute = schedule.startMinute.coerceIn(0, 59),
            stopHour = schedule.stopHour.coerceIn(0, 23),
            stopMinute = schedule.stopMinute.coerceIn(0, 59)
        )
        lastScheduleStartTriggerKey = null
        lastScheduleStopTriggerKey = null
        pendingScheduledAutoStart = false

        viewModelScope.launch {
            settingsStore.updateMusicPlaybackSchedule(normalized)
            if (!normalized.hasActiveRule) {
                KtvDiagnosticsLog.info(DiagCategory.PLAYER, "已关闭音乐定时播放计划")
                showToast("已关闭定时播放任务")
                return@launch
            }
            val repeatTag = if (normalized.repeatDaily) "每天重复" else "仅一次"
            KtvDiagnosticsLog.info(
                DiagCategory.PLAYER,
                "已保存定时播放任务：${normalized.shortBadgeLabel()} ($repeatTag)"
            )
            val nowCal = Calendar.getInstance()
            val nowH = nowCal.get(Calendar.HOUR_OF_DAY)
            val nowM = nowCal.get(Calendar.MINUTE)
            if (normalized.isCurrentTimeInWindow(nowH, nowM) && !playerController.state.value.isPlaying) {
                lastScheduleStartTriggerKey = calendarMinuteKey(nowCal)
                triggerScheduledAutoPlayback(fromWindowResume = true)
                showToast("当前已在定时时段内，已自动开始连续播放（${normalized.formatStopTime()} 停止）")
            } else {
                showToast("已开启定时任务：${normalized.shortBadgeLabel()}（$repeatTag）")
            }
        }
    }

    fun clearMusicPlaybackSchedule() {
        saveMusicPlaybackSchedule(settings.value.musicPlaybackSchedule.copy(enabled = false))
    }

    private fun observeMusicPlaybackSchedule() {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val sched = settings.value.musicPlaybackSchedule
                if (!sched.hasActiveRule) continue

                val cal = Calendar.getInstance()
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                val minute = cal.get(Calendar.MINUTE)
                val minuteKey = calendarMinuteKey(cal)

                if (sched.startEnabled &&
                    hour == sched.startHour &&
                    minute == sched.startMinute &&
                    lastScheduleStartTriggerKey != minuteKey
                ) {
                    lastScheduleStartTriggerKey = minuteKey
                    KtvDiagnosticsLog.info(
                        DiagCategory.PLAYER,
                        "触发定时开始播放任务 (${sched.formatStartTime()})"
                    )
                    triggerScheduledAutoPlayback(fromWindowResume = false)
                    if (!sched.repeatDaily && !sched.stopEnabled) {
                        settingsStore.updateMusicPlaybackSchedule(sched.copy(enabled = false))
                    }
                }

                if (sched.stopEnabled &&
                    hour == sched.stopHour &&
                    minute == sched.stopMinute &&
                    lastScheduleStopTriggerKey != minuteKey
                ) {
                    lastScheduleStopTriggerKey = minuteKey
                    musicSleepTimerJob?.cancel()
                    _musicState.value = _musicState.value.copy(
                        sleepTimerRemainingSec = 0,
                        sleepTimerPresetMinutes = 0
                    )
                    if (playerController.state.value.isPlaying || playerController.exoPlayer.playWhenReady) {
                        playerController.pause()
                    }
                    KtvDiagnosticsLog.info(
                        DiagCategory.PLAYER,
                        "触发定时停止播放任务 (${sched.formatStopTime()})，已自动暂停"
                    )
                    showToast("定时计划已到点（${sched.formatStopTime()}），已自动停止播放")
                    if (!sched.repeatDaily) {
                        settingsStore.updateMusicPlaybackSchedule(sched.copy(enabled = false))
                    }
                }
            }
        }
    }

    private fun triggerScheduledAutoPlayback(fromWindowResume: Boolean) {
        viewModelScope.launch {
            if (settings.value.appMode != AppMode.MUSIC) {
                settingsStore.updateAppMode(AppMode.MUSIC)
            }
            val p = playerController.state.value
            val ms = _musicState.value

            when {
                p.isAudioOnlyStream && !p.loadedStreamUrl.isNullOrBlank() -> {
                    if (!p.isPlaying) {
                        playerController.play()
                    }
                    if (!fromWindowResume) {
                        showToast("定时播放已启动，正在连续播放")
                    }
                }
                ms.queue.isNotEmpty() -> {
                    val idx = ms.currentIndex.coerceIn(0, ms.queue.lastIndex)
                    _musicState.value = ms.copy(currentIndex = idx)
                    startPlayingMusicTrackAt(idx, resumeIfAvailable = true)
                    if (!fromWindowResume) {
                        showToast("定时播放已启动：${ms.queue[idx].title}")
                    }
                }
                else -> {
                    val candidateList = when {
                        ms.tracks.isNotEmpty() -> ms.tracks
                        ms.dailyPicks.isNotEmpty() -> ms.dailyPicks
                        ms.favoriteTracks.isNotEmpty() -> ms.favoriteTracks
                        ms.recentTracks.isNotEmpty() -> ms.recentTracks
                        else -> emptyList()
                    }
                    if (candidateList.isNotEmpty()) {
                        // Ensure continuous song-after-song playback
                        val continuousMode = if (ms.playMode == MusicPlayMode.LOOP_ONE) MusicPlayMode.LOOP_ALL else ms.playMode
                        _musicState.value = ms.copy(
                            queue = candidateList,
                            currentIndex = 0,
                            playMode = continuousMode,
                            currentLyrics = emptyList()
                        )
                        startPlayingMusicTrackAt(0, resumeIfAvailable = false)
                        if (!fromWindowResume) {
                            showToast("定时播放已启动，共 ${candidateList.size} 首将连续播放")
                        }
                    } else if (settings.value.jellyfinConfig.isConfigured) {
                        pendingScheduledAutoStart = true
                        loadJellyfinLibrary()
                    } else {
                        showToast("定时播放已到点，请先配置 Jellyfin 曲库")
                    }
                }
            }
        }
    }

    private fun calendarMinuteKey(cal: Calendar): String =
        "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}-${cal.get(Calendar.HOUR_OF_DAY)}-${cal.get(Calendar.MINUTE)}"

    fun updateMusicSearchQuery(q: String) {
        val currentSection = _musicState.value.librarySection
        _musicState.value = _musicState.value.copy(
            searchQuery = q,
            selectedArtist = null,
            selectedArtistAlbums = emptyList(),
            selectedAlbum = null,
            selectedPlaylist = null,
            drillDownSearchQuery = ""
        )
        musicSearchDebounceJob?.cancel()
        if (currentSection == MusicLibrarySection.PLAYLISTS || currentSection == MusicLibrarySection.FAVORITES) {
            return
        }
        musicSearchDebounceJob = viewModelScope.launch {
            delay(300L)
            val cfg = settings.value.jellyfinConfig
            if (!cfg.isConfigured) return@launch
            val term = q.takeIf { it.isNotBlank() }
            val libId = _musicState.value.selectedLibraryId
            _musicState.value = _musicState.value.copy(isLoading = true, error = null)
            when (currentSection) {
                MusicLibrarySection.ARTISTS -> {
                    val artistSort = _musicState.value.libraryArtistSort
                    val res = jellyfinClient.fetchArtistsPaged(
                        config = cfg,
                        parentId = libId,
                        searchTerm = term,
                        startIndex = 0,
                        limit = 120,
                        sortBy = artistSort.jellyfinSortBy,
                        sortOrder = artistSort.jellyfinSortOrder
                    )
                    res.fold(
                        onSuccess = { page ->
                            val stNow = _musicState.value
                            _musicState.value = stNow.copy(
                                isLoading = false,
                                artists = enrichArtistsWithKnownCounts(
                                    incoming = page.items,
                                    existing = stNow.artists,
                                    albums = stNow.albums,
                                    tracks = stNow.tracks + stNow.favoriteTracks
                                ),
                                artistsTotalCount = page.totalCount
                            )
                        },
                        onFailure = { err ->
                            _musicState.value = _musicState.value.copy(isLoading = false, error = err.message)
                        }
                    )
                }
                MusicLibrarySection.ALBUMS -> {
                    val includeFolders = isCurrentLibraryAudiobookLike(libId)
                    val albumSort = if (includeFolders) MediaListSortOption.RECENT else _musicState.value.libraryAlbumSort
                    val res = jellyfinClient.fetchAlbumsPaged(
                        config = cfg,
                        parentId = libId,
                        searchTerm = term,
                        includeFolders = includeFolders,
                        startIndex = 0,
                        limit = 100,
                        sortBy = albumSort.jellyfinSortBy,
                        sortOrder = albumSort.jellyfinSortOrder
                    )
                    res.fold(
                        onSuccess = { page ->
                            _musicState.value = _musicState.value.copy(
                                isLoading = false,
                                albums = page.items,
                                albumsTotalCount = page.totalCount
                            )
                        },
                        onFailure = { err ->
                            _musicState.value = _musicState.value.copy(isLoading = false, error = err.message)
                        }
                    )
                }
                else -> {
                    val res = jellyfinClient.fetchTracksPaged(
                        config = cfg,
                        parentId = libId,
                        searchTerm = term,
                        startIndex = 0,
                        limit = 150,
                        sortOrder = MediaListSortOption.RATING.jellyfinSortOrder,
                        sortBy = MediaListSortOption.RATING.jellyfinSortBy
                    )
                    res.fold(
                        onSuccess = { page ->
                            val favIds = currentFavoriteIdSet()
                            _musicState.value = _musicState.value.copy(
                                isLoading = false,
                                tracks = reconcileFavoriteFlags(page.items, favIds),
                                tracksTotalCount = page.totalCount
                            )
                        },
                        onFailure = { err ->
                            _musicState.value = _musicState.value.copy(isLoading = false, error = err.message)
                        }
                    )
                }
            }
        }
    }

    /**
     * Step-1 Search Transit: updates input and fetches lightweight autocomplete suggestions
     * scoped to the active Jellyfin media library without recording search history.
     */
    fun updateMusicSearchInput(query: String) {
        val clean = query.trim()
        searchSuggestionJob?.cancel()
        globalMusicSearchJob?.cancel()
        externalMusicSearchJob?.cancel()
        if (clean.isEmpty()) {
            _musicSearchState.value = MusicSearchUiState(
                query = "",
                phase = MusicSearchPhase.IDLE
            )
            return
        }
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) {
            _musicSearchState.value = _musicSearchState.value.copy(
                query = query,
                phase = MusicSearchPhase.SUGGESTING,
                suggestions = emptyList(),
                isLoadingSuggestions = false,
                error = "尚未配置 Jellyfin 媒体服务器"
            )
            return
        }
        _musicSearchState.value = _musicSearchState.value.copy(
            query = query,
            phase = MusicSearchPhase.SUGGESTING,
            isLoadingSuggestions = true,
            error = null
        )
        searchSuggestionJob = viewModelScope.launch {
            delay(200L)
            val activeLibId = _musicState.value.selectedLibraryId
            val isAudiobookLib = isSelectedLibrarySpecificallyAudiobook(activeLibId)
            val res = jellyfinClient.fetchSearchSuggestions(
                config = cfg,
                query = clean,
                parentId = activeLibId,
                isAudiobookLibrary = isAudiobookLib,
                limit = 12
            )
            if (_musicSearchState.value.query.trim() == clean &&
                _musicSearchState.value.phase == MusicSearchPhase.SUGGESTING
            ) {
                _musicSearchState.value = _musicSearchState.value.copy(
                    suggestions = res.getOrDefault(emptyList()),
                    isLoadingSuggestions = false
                )
            }
        }
    }

    /**
     * Step-2 Search Confirm: records search history and queries full categorized results
     * strictly inside the currently selected Jellyfin media library (never mixing Music & Audiobook).
     */
    fun confirmMusicSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        addSearchHistory(clean)
        searchSuggestionJob?.cancel()
        searchMusicCatalog(query = clean, immediate = true)
    }

    /**
     * Full multi-category server-side search for the dedicated MediaSearchScreen (Step-2 RESULTS),
     * strictly scoped to the currently active Jellyfin media library.
     */
    fun searchMusicCatalog(
        query: String,
        immediate: Boolean = false
    ) {
        val clean = query.trim()
        globalMusicSearchJob?.cancel()
        externalMusicSearchJob?.cancel()
        searchSuggestionJob?.cancel()
        if (clean.isEmpty()) {
            _musicSearchState.value = MusicSearchUiState(
                query = "",
                phase = MusicSearchPhase.IDLE
            )
            return
        }
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) {
            _musicSearchState.value = MusicSearchUiState(
                query = clean,
                phase = MusicSearchPhase.RESULTS,
                error = "尚未配置 Jellyfin 媒体服务器"
            )
            if (!isSelectedLibrarySpecificallyAudiobook() && settings.value.chartBridgeConfig.isConfigured) {
                searchExternalMusicTracks(rawQuery = clean, force = true)
            }
            return
        }
        _musicSearchState.value = _musicSearchState.value.copy(
            query = clean,
            phase = MusicSearchPhase.RESULTS,
            isSearching = true,
            isLoadingSuggestions = false,
            isLoadingMoreTracks = false,
            error = null,
            externalTracks = emptyList(),
            externalAvailableSources = emptyList(),
            selectedExternalSourceGroup = "all",
            isSearchingExternal = false,
            externalSearchAttempted = false,
            externalSearchError = null,
            externalSearchUnsupported = false
        )
        globalMusicSearchJob = viewModelScope.launch {
            if (!immediate) delay(280L)
            val targetParentId = _musicState.value.selectedLibraryId
            val isAudiobookLib = isSelectedLibrarySpecificallyAudiobook(targetParentId)
            val includeFolders = isCurrentLibraryAudiobookLike(targetParentId)
            coroutineScope {
                val tracksDeferred = async {
                    jellyfinClient.fetchTracksPaged(
                        config = cfg,
                        parentId = targetParentId,
                        searchTerm = clean,
                        startIndex = 0,
                        limit = 150,
                        sortOrder = MediaListSortOption.RATING.jellyfinSortOrder,
                        sortBy = MediaListSortOption.RATING.jellyfinSortBy
                    )
                }
                val artistsDeferred = async {
                    if (isAudiobookLib) {
                        Result.success(com.example.data.network.JellyfinPage<JellyfinArtist>(emptyList(), 0, 0))
                    } else {
                        jellyfinClient.fetchArtistsPaged(
                            config = cfg,
                            parentId = targetParentId,
                            searchTerm = clean,
                            startIndex = 0,
                            limit = 60
                        )
                    }
                }
                val albumsDeferred = async {
                    jellyfinClient.fetchAlbumsPaged(
                        config = cfg,
                        parentId = targetParentId,
                        searchTerm = clean,
                        includeFolders = includeFolders,
                        startIndex = 0,
                        limit = 60
                    )
                }

                val tracksRes = tracksDeferred.await()
                val artistsRes = artistsDeferred.await()
                val albumsRes = albumsDeferred.await()

                val favIds = currentFavoriteIdSet()
                val tracksPage = tracksRes.getOrNull()
                val artistsPage = artistsRes.getOrNull()
                val albumsPage = albumsRes.getOrNull()
                val matchedPlaylists = if (isAudiobookLib) {
                    emptyList()
                } else {
                    _musicState.value.playlists.filter {
                        it.name.contains(clean, ignoreCase = true) || it.overview.contains(clean, ignoreCase = true)
                    }
                }
                val resolvedTracks = reconcileFavoriteFlags(tracksPage?.items ?: emptyList(), favIds)
                val resolvedSearchAlbums = albumsPage?.items ?: emptyList()
                val enrichedSearchArtists = enrichArtistsWithKnownCounts(
                    incoming = artistsPage?.items ?: emptyList(),
                    existing = _musicState.value.artists,
                    albums = resolvedSearchAlbums + _musicState.value.albums,
                    tracks = resolvedTracks + _musicState.value.tracks
                )
                _musicSearchState.value = _musicSearchState.value.copy(
                    query = clean,
                    phase = MusicSearchPhase.RESULTS,
                    isSearching = false,
                    isLoadingMoreTracks = false,
                    tracks = resolvedTracks,
                    tracksTotalCount = tracksPage?.totalCount ?: 0,
                    artists = enrichedSearchArtists,
                    artistsTotalCount = artistsPage?.totalCount ?: 0,
                    albums = resolvedSearchAlbums,
                    albumsTotalCount = albumsPage?.totalCount ?: 0,
                    playlists = matchedPlaylists,
                    error = tracksRes.exceptionOrNull()?.message
                )
                // Auto-fallback to external extension search when Jellyfin music library has no matching tracks
                if (!isAudiobookLib &&
                    resolvedTracks.isEmpty() &&
                    settings.value.chartBridgeConfig.isConfigured
                ) {
                    searchExternalMusicTracks(rawQuery = clean, force = true)
                }
            }
        }
    }

    fun loadMoreMusicSearchTracks() {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return
        val cur = _musicSearchState.value
        if (cur.query.isBlank() || cur.isSearching || cur.isLoadingMoreTracks || !cur.hasMoreTracks) return

        val activeQuery = cur.query
        val targetParentId = _musicState.value.selectedLibraryId
        val nextStart = cur.tracks.size

        _musicSearchState.value = cur.copy(isLoadingMoreTracks = true)
        viewModelScope.launch {
            val res = jellyfinClient.fetchTracksPaged(
                config = cfg,
                parentId = targetParentId,
                searchTerm = activeQuery,
                startIndex = nextStart,
                limit = 150
            )
            res.fold(
                onSuccess = { page ->
                    val latest = _musicSearchState.value
                    if (latest.query != activeQuery || _musicState.value.selectedLibraryId != targetParentId) {
                        _musicSearchState.value = latest.copy(isLoadingMoreTracks = false)
                        return@fold
                    }
                    val favIds = currentFavoriteIdSet()
                    val existingIds = latest.tracks.mapTo(HashSet()) { it.id }
                    val fresh = reconcileFavoriteFlags(page.items, favIds).filterNot { it.id in existingIds }
                    val merged = latest.tracks + fresh
                    val effectiveTotal = if (fresh.isEmpty()) merged.size else page.totalCount.coerceAtLeast(merged.size)
                    _musicSearchState.value = latest.copy(
                        isLoadingMoreTracks = false,
                        tracks = merged,
                        tracksTotalCount = effectiveTotal
                    )
                },
                onFailure = {
                    _musicSearchState.value = _musicSearchState.value.copy(isLoadingMoreTracks = false)
                }
            )
        }
    }

    /**
     * Plays a specific audiobook episode immediately, opens Fullscreen Player,
     * forces sequential playback order (never shuffle), and builds a contiguous
     * ascending queue window starting from that episode (auto-refilling past 4,000+ episodes).
     */
    fun playAudiobookEpisode(
        track: JellyfinTrack,
        albumIdOverride: String? = null,
        albumNameOverride: String? = null,
        totalEpisodesOverride: Int? = null,
        knownAscendingIndex: Int? = null,
        openFullscreen: Boolean = true
    ) {
        audiobookQueueBuildJob?.cancel()
        val detail = _audiobookDetailState.value
        val targetAlbumId = albumIdOverride ?: detail.album?.id ?: track.albumId
        val targetAlbumName = albumNameOverride ?: detail.album?.name ?: track.album
        val targetTotal = totalEpisodesOverride ?: detail.totalEpisodes.takeIf { it > 0 } ?: 0

        viewModelScope.launch {
            if (settings.value.appMode != AppMode.MUSIC) {
                settingsStore.updateAppMode(AppMode.MUSIC)
            }
            // Audiobooks always play sequentially (prevent accidental shuffle scrambling chapters)
            val safePlayMode = if (_musicState.value.playMode == MusicPlayMode.SHUFFLE) {
                MusicPlayMode.LOOP_ALL
            } else {
                _musicState.value.playMode
            }
            _musicState.value = _musicState.value.copy(
                playMode = safePlayMode,
                queue = listOf(track),
                currentIndex = 0,
                currentLyrics = emptyList()
            )
            activeAudiobookQueueWindow = null
            startPlayingMusicTrackAt(0, resumeIfAvailable = true)
            if (openFullscreen) {
                _isStageFullscreen.value = true
            }
        }

        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured || targetAlbumId.isNullOrBlank()) return

        audiobookQueueBuildJob = viewModelScope.launch {
            val isPodcastContext = detail.album?.takeIf { it.id == targetAlbumId }?.isPodcast == true || track.isPodcast
            if (isPodcastContext) {
                val res = jellyfinClient.fetchTracksPaged(
                    config = cfg,
                    albumId = targetAlbumId,
                    startIndex = 0,
                    limit = 150,
                    sortOrder = if (detail.album?.id == targetAlbumId && detail.sortAscending) "Ascending" else "Descending",
                    sortBy = "SortName"
                )
                val page = res.getOrNull() ?: return@launch
                if (_musicState.value.currentTrack?.id != track.id) return@launch
                val favIds = currentFavoriteIdSet()
                val windowTracks = reconcileFavoriteFlags(page.items, favIds)
                val idxInWindow = windowTracks.indexOfFirst { it.id == track.id }
                val finalQueue = if (idxInWindow >= 0) windowTracks else listOf(track) + windowTracks.filterNot { it.id == track.id }
                val finalIndex = if (idxInWindow >= 0) idxInWindow else 0
                _musicState.value = _musicState.value.copy(
                    queue = finalQueue,
                    currentIndex = finalIndex
                )
                return@launch
            }
            val ascIndex = knownAscendingIndex ?: jellyfinClient.resolveTrackAscendingOffset(
                config = cfg,
                albumId = targetAlbumId,
                targetTrack = track,
                totalCount = targetTotal.coerceAtLeast(1)
            )
            val res = jellyfinClient.fetchTracksPaged(
                config = cfg,
                albumId = targetAlbumId,
                startIndex = ascIndex,
                limit = 150,
                sortOrder = "Ascending"
            )
            val page = res.getOrNull() ?: return@launch
            // Only replace queue if user is still listening to this exact episode
            if (_musicState.value.currentTrack?.id != track.id) return@launch

            val favIds = currentFavoriteIdSet()
            val windowTracks = reconcileFavoriteFlags(page.items, favIds)
            val idxInWindow = windowTracks.indexOfFirst { it.id == track.id }
            val finalQueue: List<JellyfinTrack>
            val finalIndex: Int
            if (idxInWindow >= 0) {
                finalQueue = windowTracks
                finalIndex = idxInWindow
            } else {
                finalQueue = listOf(track) + windowTracks.filterNot { it.id == track.id }
                finalIndex = 0
            }
            val resolvedTotal = maxOf(targetTotal, page.totalCount, ascIndex + finalQueue.size)
            activeAudiobookQueueWindow = AudiobookQueueWindow(
                albumId = targetAlbumId,
                albumName = targetAlbumName,
                totalEpisodes = resolvedTotal,
                windowStartIndex = ascIndex,
                windowEndIndex = (ascIndex + windowTracks.size).coerceAtMost(resolvedTotal)
            )
            _musicState.value = _musicState.value.copy(
                queue = finalQueue,
                currentIndex = finalIndex
            )
            schedulePersistSession(immediate = false)
        }
    }

    private fun maybeExtendAudiobookQueueForward() {
        val window = activeAudiobookQueueWindow ?: return
        if (window.isLoadingNext || window.windowEndIndex >= window.totalEpisodes) return
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return

        activeAudiobookQueueWindow = window.copy(isLoadingNext = true)
        viewModelScope.launch {
            val res = jellyfinClient.fetchTracksPaged(
                config = cfg,
                albumId = window.albumId,
                startIndex = window.windowEndIndex,
                limit = 150,
                sortOrder = "Ascending"
            )
            val latestWin = activeAudiobookQueueWindow
            if (latestWin == null || latestWin.albumId != window.albumId) return@launch
            val page = res.getOrNull()
            if (page == null) {
                activeAudiobookQueueWindow = latestWin.copy(isLoadingNext = false)
                return@launch
            }
            val favIds = currentFavoriteIdSet()
            val curQueue = _musicState.value.queue
            val existingIds = curQueue.mapTo(HashSet()) { it.id }
            val fresh = reconcileFavoriteFlags(page.items, favIds).filterNot { it.id in existingIds }
            val nextEnd = if (page.items.isEmpty()) latestWin.totalEpisodes else (latestWin.windowEndIndex + page.items.size)
            val nextTotal = maxOf(latestWin.totalEpisodes, page.totalCount, nextEnd)
            activeAudiobookQueueWindow = latestWin.copy(
                totalEpisodes = nextTotal,
                windowEndIndex = nextEnd.coerceAtMost(nextTotal),
                isLoadingNext = false
            )
            if (fresh.isNotEmpty()) {
                _musicState.value = _musicState.value.copy(queue = curQueue + fresh)
                schedulePersistSession(immediate = false)
            }
        }
    }

    fun playJellyfinTrack(
        track: JellyfinTrack,
        contextList: List<JellyfinTrack> = _musicState.value.tracks,
        resumeIfAvailable: Boolean = true
    ) {
        audiobookQueueBuildJob?.cancel()
        activeAudiobookQueueWindow = null
        viewModelScope.launch {
            if (settings.value.appMode != AppMode.MUSIC) {
                settingsStore.updateAppMode(AppMode.MUSIC)
            }
            val queue = if (contextList.any { it.id == track.id }) contextList else listOf(track)
            val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            _musicState.value = _musicState.value.copy(
                queue = queue,
                currentIndex = idx,
                currentLyrics = emptyList()
            )
            startPlayingMusicTrackAt(idx, resumeIfAvailable = resumeIfAvailable)
        }
    }

    /**
     * Mainstream player single-track search playback (NetEase / QQ Music / Apple Music style):
     * Does NOT wipe the user's current playback queue.
     * - If the track is already in the queue, jumps directly to it and plays immediately.
     * - Otherwise inserts it right after the currently playing track and plays immediately.
     */
    fun playTrackFromSearch(
        track: JellyfinTrack,
        resumeIfAvailable: Boolean = false
    ) {
        audiobookQueueBuildJob?.cancel()
        activeAudiobookQueueWindow = null
        viewModelScope.launch {
            if (settings.value.appMode != AppMode.MUSIC) {
                settingsStore.updateAppMode(AppMode.MUSIC)
            }
            val curState = _musicState.value
            val (nextQueue, targetIdx) = MusicQueueOperations.insertAndPlay(
                queue = curState.queue,
                currentIndex = curState.currentIndex,
                track = track
            )
            _musicState.value = curState.copy(
                queue = nextQueue,
                currentIndex = targetIdx,
                currentLyrics = emptyList()
            )
            startPlayingMusicTrackAt(targetIdx, resumeIfAvailable = resumeIfAvailable)
        }
    }

    /**
     * Mainstream "Play Next" (下一首播放) action:
     * - If queue is empty, starts playing immediately.
     * - If already playing, notifies without duplicating.
     * - Otherwise inserts (or moves) right after the currently playing track.
     */
    fun addTrackToMusicQueue(track: JellyfinTrack) {
        val curState = _musicState.value
        val currentQueue = curState.queue
        if (currentQueue.isEmpty()) {
            playJellyfinTrack(track, listOf(track), resumeIfAvailable = false)
            return
        }
        val curIdx = curState.currentIndex
        if (curIdx in currentQueue.indices && currentQueue[curIdx].id == track.id) {
            showToast("《${track.title}》正在播放中")
            return
        }
        val alreadyQueued = currentQueue.any { it.id == track.id }
        val (nextQueue, nextCurIdx) = MusicQueueOperations.insertNextUp(
            queue = currentQueue,
            currentIndex = curIdx,
            track = track
        )
        _musicState.value = curState.copy(
            queue = nextQueue,
            currentIndex = nextCurIdx
        )
        schedulePersistSession(immediate = false)
        showToast(
            if (alreadyQueued) "已移至下一首播放：《${track.title}》"
            else "已添加到下一首播放：《${track.title}》"
        )
    }

    /**
     * Seamlessly upgrades any matching chart preview track in the current playback queue
     * to the newly imported Jellyfin lossless track.
     *
     * Returns `true` if the active (currently playing or loaded) preview track was switched
     * live to the lossless source.
     */
    internal fun upgradeCurrentOrQueuedPreviewTrack(
        targetTitle: String,
        targetArtist: String,
        losslessTrack: JellyfinTrack
    ): Boolean {
        val curState = _musicState.value
        if (curState.queue.isEmpty()) return false
        val targetNorm = MediaFileParser.normalizeSongKey(targetTitle, targetArtist)
        if (targetNorm.isBlank()) return false

        val result = MusicQueueOperations.replaceMatchingPreviewInQueue(
            queue = curState.queue,
            currentIndex = curState.currentIndex,
            targetSongKey = targetNorm,
            losslessTrack = losslessTrack
        )
        if (!result.replacedAny) return false

        if (result.replacedCurrent && settings.value.appMode == AppMode.MUSIC) {
            val pState = playerController.state.value
            val livePos = pState.positionMs
            val liveDur = pState.durationMs
            val keepPosition = pState.isPlaying &&
                livePos > 3_000L &&
                (liveDur <= 0L || livePos < liveDur - 6_000L)
            _musicState.value = curState.copy(
                queue = result.queue,
                currentIndex = result.currentIndex,
                currentLyrics = emptyList()
            )
            startPlayingMusicTrackAt(
                index = result.currentIndex,
                resumeIfAvailable = false,
                explicitResumePositionMs = if (keepPosition) livePos else null
            )
            return true
        }

        _musicState.value = curState.copy(
            queue = result.queue,
            currentIndex = result.currentIndex
        )
        schedulePersistSession(immediate = false)
        return false
    }

    internal fun ensureSourcePreviewObserver() {
        if (sourcePreviewObserverJob?.isActive == true) return
        sourcePreviewObserverJob = viewModelScope.launch {
            sourcePreviewPlayer.state.collect { pState ->
                _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                    previewCandidateKey = pState.activeCandidateKey,
                    isPreviewBuffering = pState.isBuffering,
                    isPreviewPlaying = pState.isPlaying
                )
                val err = pState.errorMessage
                if (!err.isNullOrBlank()) {
                    showToast(err)
                }
            }
        }
    }

    internal fun stopSourcePreviewIfActive() {
        if (sourcePreviewInitialized) {
            sourcePreviewPlayer.stopAndRelease()
        }
    }

    /**
     * Replaces an existing Jellyfin track with a freshly replaced audio source across in-memory
     * library caches, playlists/favorites/queue lists, and hot-swaps live playback if it is
     * currently the active track.
     *
     * Returns `true` if the active track in the player was hot-swapped immediately.
     */
    internal fun applyReplacedTrackEverywhere(
        oldTrackId: String?,
        targetTitle: String,
        targetArtist: String,
        newTrack: JellyfinTrack
    ): Boolean {
        libraryCatalogCache.clear()
        collectionDetailCache.clear()

        val cleanOldId = oldTrackId?.trim().orEmpty()
        val targetNorm = MediaFileParser.normalizeSongKey(targetTitle, targetArtist)
        fun matchesTarget(item: JellyfinTrack): Boolean {
            if (item.isChartPreview || item.isAudiobook) return false
            if (cleanOldId.isNotEmpty() && item.id == cleanOldId) return true
            if (item.id == newTrack.id) return true
            return cleanOldId.isEmpty() &&
                targetNorm.isNotBlank() &&
                MediaFileParser.normalizeSongKey(item.title, item.artist) == targetNorm
        }

        val curState = _musicState.value
        val wasFavorite = newTrack.isFavorite ||
            curState.favoriteTracks.any { matchesTarget(it) } ||
            (curState.currentTrack?.let { matchesTarget(it) && it.isFavorite } == true)
        val finalTrack = newTrack.copy(isFavorite = wasFavorite)

        fun replaceInList(list: List<JellyfinTrack>): List<JellyfinTrack> {
            if (list.isEmpty()) return list
            var changed = false
            val mapped = list.map { item ->
                if (matchesTarget(item)) {
                    changed = true
                    finalTrack.copy(playlistItemId = item.playlistItemId)
                } else {
                    item
                }
            }
            return if (changed) mapped else list
        }

        val nextQueue = replaceInList(curState.queue)
        val nextTracks = replaceInList(curState.tracks)
        val nextCollectionTracks = replaceInList(curState.collectionTracks)
        val nextDaily = replaceInList(curState.dailyPicks)
        val nextRecent = replaceInList(curState.recentTracks)
        val nextFavorites = replaceInList(curState.favoriteTracks)

        // Sync favorite flag to Jellyfin server if the replaced file received a new ItemId
        val cfg = settings.value.jellyfinConfig
        if (wasFavorite && cleanOldId.isNotEmpty() && finalTrack.id != cleanOldId && cfg.isConfigured) {
            viewModelScope.launch {
                runCatching { jellyfinClient.setItemFavorite(cfg, finalTrack.id, true) }
            }
        }

        // Update search results in-place if the user had searched this song
        val curSearch = _musicSearchState.value
        if (curSearch.tracks.any { matchesTarget(it) }) {
            _musicSearchState.value = curSearch.copy(tracks = replaceInList(curSearch.tracks))
        }

        val isCurrentActive = curState.currentIndex in curState.queue.indices &&
            matchesTarget(curState.queue[curState.currentIndex])

        if (isCurrentActive && settings.value.appMode == AppMode.MUSIC) {
            val pState = playerController.state.value
            val livePos = pState.positionMs
            val liveDur = pState.durationMs
            val keepPosition = pState.isPlaying &&
                livePos > 3_000L &&
                (liveDur <= 0L || livePos < liveDur - 6_000L)
            _musicState.value = curState.copy(
                tracks = nextTracks,
                collectionTracks = nextCollectionTracks,
                dailyPicks = nextDaily,
                recentTracks = nextRecent,
                favoriteTracks = nextFavorites,
                queue = nextQueue,
                currentLyrics = emptyList()
            )
            startPlayingMusicTrackAt(
                index = curState.currentIndex,
                resumeIfAvailable = false,
                explicitResumePositionMs = if (keepPosition) livePos else null
            )
            return true
        }

        _musicState.value = curState.copy(
            tracks = nextTracks,
            collectionTracks = nextCollectionTracks,
            dailyPicks = nextDaily,
            recentTracks = nextRecent,
            favoriteTracks = nextFavorites,
            queue = nextQueue
        )
        schedulePersistSession(immediate = false)
        return false
    }

    fun playMusicQueueIndex(index: Int) {
        val q = _musicState.value.queue
        if (index !in q.indices) return
        _musicState.value = _musicState.value.copy(currentIndex = index)
        startPlayingMusicTrackAt(index, resumeIfAvailable = false)
        if (activeAudiobookQueueWindow != null && index >= q.size - 5) {
            maybeExtendAudiobookQueueForward()
        }
    }

    fun removeMusicQueueIndex(index: Int) {
        val q = _musicState.value.queue.toMutableList()
        if (index !in q.indices) return
        q.removeAt(index)
        val cur = _musicState.value.currentIndex
        val nextCur = when {
            q.isEmpty() -> -1
            index < cur -> cur - 1
            index == cur -> cur.coerceAtMost(q.lastIndex)
            else -> cur
        }
        _musicState.value = _musicState.value.copy(queue = q, currentIndex = nextCur)
        if (q.isEmpty()) {
            activeAudiobookQueueWindow = null
            pendingRestoredLibraryTrackId = null
            pendingRestoredPositionMs = 0L
            playerController.stopAndClear()
            schedulePersistSession(immediate = true)
        } else if (index == cur) {
            startPlayingMusicTrackAt(nextCur, resumeIfAvailable = false)
        } else {
            schedulePersistSession(immediate = false)
        }
    }

    fun clearMusicQueue() {
        audiobookQueueBuildJob?.cancel()
        activeAudiobookQueueWindow = null
        pendingRestoredLibraryTrackId = null
        pendingRestoredPositionMs = 0L
        _musicState.value = _musicState.value.copy(queue = emptyList(), currentIndex = -1, currentLyrics = emptyList())
        playerController.stopAndClear()
        schedulePersistSession(immediate = true)
        showToast("已清空播放列表")
    }

    /**
     * Seeks playback cleanly, including when scrubbing a restored paused track
     * before ExoPlayer has loaded the stream.
     */
    fun seekActivePlayback(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        if (settings.value.appMode == AppMode.MUSIC) {
            val pState = playerController.state.value
            val curTrack = _musicState.value.currentTrack
            if (curTrack != null && (pendingRestoredLibraryTrackId == curTrack.id || pState.loadedStreamUrl.isNullOrBlank())) {
                pendingRestoredLibraryTrackId = curTrack.id
                pendingRestoredPositionMs = clamped
                playerController.setPausedSnapshotPosition(clamped, curTrack.durationMs)
                schedulePersistSession(immediate = false)
                return
            }
        }
        playerController.seekTo(clamped)
        schedulePersistSession(immediate = false)
    }

    /**
     * Toggles play/pause for the active player, seamlessly resuming a paused restored
     * per-library track from its saved playback position when the user manually taps Play.
     */
    fun toggleMusicOrActivePlayPause() {
        if (settings.value.appMode == AppMode.MUSIC) {
            val pState = playerController.state.value
            val curState = _musicState.value
            val curTrack = curState.currentTrack
            if (!pState.isPlaying && curTrack != null) {
                val restoredId = pendingRestoredLibraryTrackId
                if (restoredId == curTrack.id || pState.loadedStreamUrl.isNullOrBlank()) {
                    val resumeAt = if (restoredId == curTrack.id) pendingRestoredPositionMs else curTrack.playbackPositionMs
                    pendingRestoredLibraryTrackId = null
                    pendingRestoredPositionMs = 0L
                    startPlayingMusicTrackAt(
                        index = curState.currentIndex,
                        resumeIfAvailable = resumeAt <= 0L,
                        explicitResumePositionMs = resumeAt.takeIf { it > 0L }
                    )
                    return
                }
            }
        }
        if (!playerController.state.value.isPlaying) {
            stopSourcePreviewIfActive()
        }
        playerController.togglePlayPause()
        schedulePersistSession(immediate = true)
    }

    fun playNextMusicTrack() {
        val st = _musicState.value
        if (st.queue.isEmpty()) return
        val abWindow = activeAudiobookQueueWindow
        if (abWindow != null && st.playMode != MusicPlayMode.LOOP_ONE) {
            val nextIdx = st.currentIndex + 1
            if (nextIdx < st.queue.size) {
                _musicState.value = st.copy(currentIndex = nextIdx)
                startPlayingMusicTrackAt(nextIdx, resumeIfAvailable = false)
                if (nextIdx >= st.queue.size - 5 && abWindow.windowEndIndex < abWindow.totalEpisodes) {
                    maybeExtendAudiobookQueueForward()
                }
                return
            }
            // Reached end of currently loaded window while more episodes remain on server: fetch & continue seamlessly
            if (abWindow.windowEndIndex < abWindow.totalEpisodes && !abWindow.isLoadingNext) {
                val cfg = settings.value.jellyfinConfig
                if (cfg.isConfigured) {
                    activeAudiobookQueueWindow = abWindow.copy(isLoadingNext = true)
                    viewModelScope.launch {
                        val res = jellyfinClient.fetchTracksPaged(
                            config = cfg,
                            albumId = abWindow.albumId,
                            startIndex = abWindow.windowEndIndex,
                            limit = 150,
                            sortOrder = "Ascending"
                        )
                        val latestWin = activeAudiobookQueueWindow
                        val page = res.getOrNull()
                        if (latestWin != null && latestWin.albumId == abWindow.albumId && page != null && page.items.isNotEmpty()) {
                            val favIds = currentFavoriteIdSet()
                            val curQ = _musicState.value.queue
                            val existing = curQ.mapTo(HashSet()) { it.id }
                            val fresh = reconcileFavoriteFlags(page.items, favIds).filterNot { it.id in existing }
                            val nextEnd = latestWin.windowEndIndex + page.items.size
                            val nextTotal = maxOf(latestWin.totalEpisodes, page.totalCount, nextEnd)
                            activeAudiobookQueueWindow = latestWin.copy(
                                totalEpisodes = nextTotal,
                                windowEndIndex = nextEnd.coerceAtMost(nextTotal),
                                isLoadingNext = false
                            )
                            if (fresh.isNotEmpty()) {
                                val merged = curQ + fresh
                                val playAt = curQ.size
                                _musicState.value = _musicState.value.copy(queue = merged, currentIndex = playAt)
                                startPlayingMusicTrackAt(playAt, resumeIfAvailable = false)
                                return@launch
                            }
                        } else if (latestWin != null && latestWin.albumId == abWindow.albumId) {
                            activeAudiobookQueueWindow = latestWin.copy(isLoadingNext = false)
                        }
                        showToast("已播完本书最后一集")
                    }
                    return
                }
            }
            showToast("已播完本书最后一集")
            return
        }

        val cachedIds = _musicCacheState.value.fullyCachedTrackIds
        val nextIdx = when (st.playMode) {
            MusicPlayMode.SHUFFLE -> if (st.queue.size == 1) 0 else {
                val pool = st.queue.indices.filter { it != st.currentIndex }
                if (st.isOfflineFallback && cachedIds.isNotEmpty()) {
                    pool.filter { st.queue[it].id in cachedIds }.ifEmpty { pool }.random()
                } else {
                    pool.random()
                }
            }
            MusicPlayMode.LOOP_ONE -> st.currentIndex.coerceAtLeast(0)
            MusicPlayMode.LOOP_ALL -> {
                val defaultNext = (st.currentIndex + 1) % st.queue.size
                if (st.isOfflineFallback && cachedIds.isNotEmpty()) {
                    var found = defaultNext
                    for (step in 1..st.queue.size) {
                        val candidate = (st.currentIndex + step) % st.queue.size
                        if (st.queue[candidate].id in cachedIds) {
                            found = candidate
                            break
                        }
                    }
                    found
                } else {
                    defaultNext
                }
            }
        }
        _musicState.value = st.copy(currentIndex = nextIdx)
        startPlayingMusicTrackAt(nextIdx, resumeIfAvailable = false)
    }

    fun playPreviousMusicTrack() {
        val st = _musicState.value
        if (st.queue.isEmpty()) return
        val abWindow = activeAudiobookQueueWindow
        if (abWindow != null && st.currentIndex <= 0 && abWindow.windowStartIndex > 0 && !abWindow.isLoadingPrev) {
            val cfg = settings.value.jellyfinConfig
            if (cfg.isConfigured) {
                val prevStart = (abWindow.windowStartIndex - 50).coerceAtLeast(0)
                val prevLimit = (abWindow.windowStartIndex - prevStart).coerceAtLeast(1)
                activeAudiobookQueueWindow = abWindow.copy(isLoadingPrev = true)
                viewModelScope.launch {
                    val res = jellyfinClient.fetchTracksPaged(
                        config = cfg,
                        albumId = abWindow.albumId,
                        startIndex = prevStart,
                        limit = prevLimit,
                        sortOrder = "Ascending"
                    )
                    val latestWin = activeAudiobookQueueWindow
                    val page = res.getOrNull()
                    if (latestWin != null && latestWin.albumId == abWindow.albumId && page != null && page.items.isNotEmpty()) {
                        val favIds = currentFavoriteIdSet()
                        val curQ = _musicState.value.queue
                        val existing = curQ.mapTo(HashSet()) { it.id }
                        val fresh = reconcileFavoriteFlags(page.items, favIds).filterNot { it.id in existing }
                        activeAudiobookQueueWindow = latestWin.copy(
                            windowStartIndex = prevStart,
                            isLoadingPrev = false
                        )
                        if (fresh.isNotEmpty()) {
                            val merged = fresh + curQ
                            val playAt = fresh.lastIndex
                            _musicState.value = _musicState.value.copy(queue = merged, currentIndex = playAt)
                            startPlayingMusicTrackAt(playAt, resumeIfAvailable = false)
                            return@launch
                        }
                    } else if (latestWin != null && latestWin.albumId == abWindow.albumId) {
                        activeAudiobookQueueWindow = latestWin.copy(isLoadingPrev = false)
                    }
                }
                return
            }
        }
        val prevIdx = if (st.currentIndex <= 0) st.queue.lastIndex else st.currentIndex - 1
        _musicState.value = st.copy(currentIndex = prevIdx)
        startPlayingMusicTrackAt(prevIdx, resumeIfAvailable = false)
    }

    fun cycleMusicPlayMode() {
        val all = MusicPlayMode.entries
        val next = all[(all.indexOf(_musicState.value.playMode) + 1) % all.size]
        _musicState.value = _musicState.value.copy(playMode = next)
        playerController.setRepeatOne(next == MusicPlayMode.LOOP_ONE)
        schedulePersistSession(immediate = false)
    }

    private fun startPlayingMusicTrackAt(
        index: Int,
        resumeIfAvailable: Boolean = true,
        explicitResumePositionMs: Long? = null
    ) {
        stopSourcePreviewIfActive()
        val track = _musicState.value.queue.getOrNull(index) ?: return
        pendingRestoredLibraryTrackId = null
        pendingRestoredPositionMs = 0L
        val cfg = settings.value.jellyfinConfig
        val isOfflineMode = _musicState.value.isOfflineFallback
        val isCachedOffline = !track.isChartPreview && (
            track.id in _musicCacheState.value.fullyCachedTrackIds ||
                audioStreamCache.isTrackFullyCached(track.id)
            )
        if (isOfflineMode && !isCachedOffline) {
            showToast("当前离线模式，《${track.title}》尚未缓存到本地")
            return
        }

        recordTrackPlayedForOfflineCache(track)
        playerController.setRepeatOne(_musicState.value.playMode == MusicPlayMode.LOOP_ONE)
        playerController.setPlaybackSpeed(_musicState.value.playbackSpeed)
        val desiredResumeMs = when {
            explicitResumePositionMs != null && explicitResumePositionMs > 1_000L -> explicitResumePositionMs
            resumeIfAvailable && track.playbackPositionMs > 3_000L -> track.playbackPositionMs
            else -> 0L
        }
        val canResume = desiredResumeMs > 0L &&
            (track.durationMs <= 0L || desiredResumeMs < track.durationMs - 5_000L)
        val stableCacheKey = if (!track.isChartPreview && track.id.isNotBlank()) {
            AudioStreamCacheManager.cacheKeyForTrack(track.id)
        } else {
            null
        }
        playerController.playStreamUrl(
            streamUrl = track.streamUrl,
            displayTitle = "${track.title} - ${track.artist}",
            authHeader = track.authHeader,
            forceReload = true,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artworkUrl = track.imageUrl,
            resumePositionMs = if (canResume) desiredResumeMs else 0L,
            cacheKey = stableCacheKey
        )
        if (canResume && explicitResumePositionMs == null) {
            showToast("已从 ${MediaFileParser.formatDurationMs(desiredResumeMs)} 继续收听")
        }
        if (cfg.isConfigured && !track.isChartPreview && !isOfflineMode) {
            viewModelScope.launch {
                jellyfinClient.reportPlaybackProgress(
                    config = cfg,
                    itemId = track.id,
                    positionMs = if (canResume) desiredResumeMs else 0L,
                    isPaused = false,
                    isStart = true
                )
            }
        }
        schedulePersistSession(immediate = true)
        loadMusicTrackLyrics(track)
    }

    private fun loadMusicTrackLyrics(track: JellyfinTrack) {
        musicLyricsJob?.cancel()
        musicLyricsJob = viewModelScope.launch {
            val cachedCues = withContext(Dispatchers.IO) {
                offlineCatalogStore.loadLyrics(track.id)
            }
            if (cachedCues.isNotEmpty() && _musicState.value.currentTrack?.id == track.id) {
                _musicState.value = _musicState.value.copy(currentLyrics = cachedCues)
            }
            if (_musicState.value.isOfflineFallback) {
                return@launch
            }
            val cfg = settings.value.jellyfinConfig
            var cues = if (cfg.isConfigured && !track.isChartPreview) {
                jellyfinClient.fetchTrackLyrics(cfg, track.id)
            } else emptyList()

            if (cues.isEmpty()) {
                val query = listOf(track.title, track.artist.takeIf { it != "未知歌手" }.orEmpty())
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                val online = withContext(Dispatchers.IO) {
                    subtitleSearchService.searchLrcLibOnline(query)
                }
                val firstRaw = online.firstOrNull()?.rawContent
                if (!firstRaw.isNullOrBlank()) {
                    cues = SubtitleParser.parse(firstRaw, "lrc")
                }
            }
            if (cues.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    offlineCatalogStore.saveLyrics(track.id, cues)
                }
                if (_musicState.value.currentTrack?.id == track.id) {
                    _musicState.value = _musicState.value.copy(currentLyrics = cues)
                }
            } else if (cachedCues.isEmpty() && _musicState.value.currentTrack?.id == track.id) {
                _musicState.value = _musicState.value.copy(currentLyrics = emptyList())
            }
        }
    }

    fun browseFolder(path: String) {
        _isStageCollapsed.value = true
        _discoverState.value = _discoverState.value.copy(
            currentBrowsePath = path,
            isBrowseMode = true,
            isLoading = true,
            error = null
        )
        KtvDiagnosticsLog.info(DiagCategory.NETWORK, "浏览 OpenList 目录: path='$path'")
        viewModelScope.launch {
            val result = repository.browseDirectory(path)
            result.fold(
                onSuccess = { list ->
                    KtvDiagnosticsLog.info(DiagCategory.NETWORK, "目录加载完成: ${list.size} 项")
                    _discoverState.value = _discoverState.value.copy(
                        isLoading = false,
                        items = list.filter { it.isDirectory || it.isVideo },
                        error = if (list.isEmpty()) "该目录下暂无文件" else null
                    )
                },
                onFailure = { err ->
                    KtvDiagnosticsLog.error(DiagCategory.NETWORK, "目录加载失败: ${err.message}")
                    _discoverState.value = _discoverState.value.copy(
                        isLoading = false,
                        error = err.message ?: "目录加载失败"
                    )
                }
            )
        }
    }

    fun navigateFolderUp() {
        val current = _discoverState.value.currentBrowsePath
        if (current == "/" || current.isBlank()) return
        val parent = current.substringBeforeLast('/', "").ifEmpty { "/" }
        browseFolder(parent)
    }

    // --- KTV Queue & Fair Round-Robin ---

    fun orderRemoteSong(item: RemoteMediaItem, pinToTop: Boolean = false, usernameOverride: String? = null) {
        viewModelScope.launch {
            val singer = usernameOverride?.ifBlank { null } ?: settings.value.defaultUsername
            val added = repository.enqueueRemoteSong(item, singer, pinToTop)
            val modeText = if (pinToTop) "已置顶插播" else "已排入第 ${added.roundIndex} 轮"
            showToast("[$singer] $modeText《${added.title}》，正在准备本地缓存")
        }
    }

    fun orderCachedSong(song: CachedSongEntity, pinToTop: Boolean = false, usernameOverride: String? = null) {
        viewModelScope.launch {
            val singer = usernameOverride?.ifBlank { null } ?: settings.value.defaultUsername
            val added = repository.enqueueCachedSong(song, singer, pinToTop)
            showToast("[$singer] 已点歌《${added.title}》(本地缓存就绪)")
        }
    }

    fun pinQueueItem(queueItemId: Long) {
        viewModelScope.launch {
            repository.pinQueueItem(queueItemId)
            showToast("已置顶插播，优先缓存该歌曲")
        }
    }

    fun removeQueueItem(queueItemId: Long) {
        viewModelScope.launch {
            repository.removeQueueItem(queueItemId)
        }
    }

    fun clearQueue() {
        viewModelScope.launch {
            repository.clearQueue()
            playerController.stopAndClear()
            showToast("已清空点歌队列")
        }
    }

    fun skipToNextSong() {
        viewModelScope.launch {
            lastLoadedQueueItemId = null
            playerController.setRepeatOne(false)
            playerController.stopAndClear()
            val next = repository.finishCurrentAndAdvance()
            if (next != null) {
                KtvDiagnosticsLog.info(DiagCategory.QUEUE, "切歌至：${next.title} (${next.orderedBy})")
                showToast("切歌：下一首《${next.title}》(${next.orderedBy})")
            } else {
                showToast("队列已全部唱完")
            }
        }
    }

    fun toggleFairRoundRobin(enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleFairRoundRobin(enabled)
            showToast(if (enabled) "已开启「一人一首」公平轮唱" else "已切换为「先点先唱」顺序")
        }
    }

    fun updateDefaultUsername(name: String) {
        viewModelScope.launch {
            settingsStore.updateDefaultUsername(name)
            showToast("当前本机点歌人已切换为：${name.trim().ifEmpty { "房主" }}")
        }
    }

    // --- Singer Repertoire & OpenList Quick Match ---

    fun addPersonalSong(username: String, title: String, artist: String) {
        viewModelScope.launch {
            repository.addPersonalPlaylistItem(username, title, artist)
            showToast("已添加《$title》到 $username 的个人歌单")
        }
    }

    fun importPersonalSongsBulk(username: String, rawLines: String) {
        viewModelScope.launch {
            val count = repository.importPersonalPlaylistBulk(username, rawLines)
            showToast("已导入 $count 首歌曲到 $username 的个人歌单")
        }
    }

    fun deletePersonalSong(id: Long) {
        viewModelScope.launch { repository.deletePersonalPlaylistItem(id) }
    }

    fun quickOrderFromRepertoire(title: String, artist: String, username: String, pinToTop: Boolean = false) {
        viewModelScope.launch {
            showToast("正在从 OpenList 匹配《$title》...")
            val result = repository.quickOrderByNameFromOpenList(title, artist, username, pinToTop)
            result.fold(
                onSuccess = { queued ->
                    showToast("已匹配并点播《${queued.title}》($username · 第${queued.roundIndex}轮)")
                },
                onFailure = { err ->
                    showToast(err.message ?: "未找到匹配 MV")
                }
            )
        }
    }

    // --- Subtitle Search & Mounting ---

    fun openSubtitleSheet(songId: Long? = currentStageSong.value?.id) {
        val target = songId?.let { id -> cachedSongs.value.firstOrNull { it.id == id } } ?: currentStageSong.value
        if (target == null) {
            showToast("请先点一首歌或选择已缓存歌曲再挂载字幕")
            return
        }
        val defaultQuery = listOf(target.title, target.artist.takeIf { it != "未知歌手" }.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        _subtitleSheet.value = SubtitleSheetState(
            isOpen = true,
            targetSongId = target.id,
            query = defaultQuery,
            isSearching = true,
            candidates = emptyList(),
            statusMessage = "正在检索 OpenList 同目录与 LRCLIB 在线歌词..."
        )
        searchSubtitles(defaultQuery)
    }

    fun closeSubtitleSheet() {
        _subtitleSheet.value = _subtitleSheet.value.copy(isOpen = false)
    }

    fun updateSubtitleSearchQuery(q: String) {
        _subtitleSheet.value = _subtitleSheet.value.copy(query = q)
    }

    fun searchSubtitles(queryOverride: String? = null) {
        val sheet = _subtitleSheet.value
        val songId = sheet.targetSongId ?: currentStageSong.value?.id ?: return
        val q = (queryOverride ?: sheet.query).trim()
        _subtitleSheet.value = sheet.copy(query = q, isSearching = true, statusMessage = "搜索中...")
        viewModelScope.launch {
            val song = repository.getCachedSongById(songId) ?: return@launch
            val list = repository.searchSubtitlesForSong(song, q)
            _subtitleSheet.value = _subtitleSheet.value.copy(
                isSearching = false,
                candidates = list,
                statusMessage = if (list.isEmpty()) "未搜到字幕，请尝试只输入歌名关键词" else "找到 ${list.size} 条字幕候选"
            )
        }
    }

    fun mountSubtitle(candidate: SubtitleCandidate) {
        val songId = _subtitleSheet.value.targetSongId ?: currentStageSong.value?.id ?: return
        viewModelScope.launch {
            _subtitleSheet.value = _subtitleSheet.value.copy(statusMessage = "正在下载并缓存字幕到本地...")
            val res = repository.mountSubtitleCandidate(songId, candidate)
            res.fold(
                onSuccess = {
                    lastLoadedSubtitleKey = null // force immediate reload
                    _subtitleSheet.value = _subtitleSheet.value.copy(
                        statusMessage = "已成功挂载并缓存字幕：${candidate.title}"
                    )
                    showToast("字幕已缓存并挂载成功")
                },
                onFailure = { err ->
                    _subtitleSheet.value = _subtitleSheet.value.copy(
                        statusMessage = "挂载失败：${err.message}"
                    )
                }
            )
        }
    }

    fun adjustCurrentSubtitleOffset(deltaMs: Long) {
        val song = currentStageSong.value ?: return
        viewModelScope.launch {
            val next = (song.subtitleOffsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
            repository.updateSubtitleOffset(song.id, next)
        }
    }

    fun removeCurrentSubtitle(songId: Long) {
        viewModelScope.launch {
            repository.removeSubtitle(songId)
            lastLoadedSubtitleKey = null
            _currentSubtitleCues.value = emptyList()
            showToast("已卸载当前字幕")
        }
    }

    // --- Cache Management ---

    fun retrySongDownload(songId: Long) {
        viewModelScope.launch {
            repository.retryDownload(songId)
            showToast("已重新加入本地缓存下载队列")
        }
    }

    fun deleteCachedSong(songId: Long) {
        viewModelScope.launch {
            repository.deleteCachedSongFiles(songId)
            showToast("已删除该曲目本地缓存")
        }
    }

    fun clearAllCache() {
        viewModelScope.launch {
            playerController.stopAndClear()
            val count = repository.clearAllCache()
            showToast("已清理 $count 首曲目的本地视频与字幕缓存")
        }
    }

    // --- Server, AI & LAN Settings ---

    fun saveServer(server: MediaServerEntity, setActive: Boolean = true) {
        viewModelScope.launch {
            repository.saveServer(server, setActive)
            showToast("已保存媒体源「${server.name}」")
        }
    }

    fun setActiveServer(id: Long) {
        viewModelScope.launch {
            repository.setActiveServer(id)
            showToast("已切换当前曲库源")
        }
    }

    fun deleteServer(id: Long) {
        viewModelScope.launch {
            repository.deleteServer(id)
            showToast("已删除媒体源")
        }
    }

    fun clearServerTestResult() {
        if (_serverTestState.value != ServiceTestState.TESTING) {
            _serverTestResult.value = null
            _serverTestState.value = ServiceTestState.IDLE
        }
    }

    fun testServerConnection(server: MediaServerEntity) {
        viewModelScope.launch {
            _serverTestState.value = ServiceTestState.TESTING
            _serverTestResult.value = ServerConnectionResult(false, "正在测试 OpenList / WebDAV 连接...")
            val res = repository.testServer(server)
            _serverTestResult.value = res
            _serverTestState.value = if (res.success) ServiceTestState.SUCCESS else ServiceTestState.ERROR
        }
    }

    fun testAndSaveServer(server: MediaServerEntity, setActive: Boolean = true) {
        viewModelScope.launch {
            _serverTestState.value = ServiceTestState.TESTING
            _serverTestResult.value = ServerConnectionResult(false, "正在连接并验证 OpenList / WebDAV...")
            val res = repository.testServer(server)
            _serverTestResult.value = res
            if (res.success) {
                repository.saveServer(server, setActive)
                _serverTestState.value = ServiceTestState.SUCCESS
                showToast("已连接并保存媒体源「${server.name}」")
            } else {
                _serverTestState.value = ServiceTestState.ERROR
            }
        }
    }

    fun clearAiTestStatus() {
        if (_aiTestState.value != ServiceTestState.TESTING) {
            _aiTestStatus.value = null
            _aiTestState.value = ServiceTestState.IDLE
        }
    }

    fun saveAiConfig(config: AiConfig) {
        viewModelScope.launch {
            settingsStore.updateAiConfig(config)
            voiceEngine.updateBehaviorConfig(
                continuousStandby = config.continuousBargeIn,
                wakeWord = config.wakeWord,
                wakeWordGuardEnabled = config.wakeWordGuardEnabled,
                localFastPathEnabled = config.localFastPathEnabled
            )
            if (!config.continuousBargeIn && voiceEngine.status.value.state == VoiceEngineState.STANDBY_WAKE) {
                voiceEngine.interruptAndStop()
            }
            showToast("已保存自定义 AI 服务配置 (${config.protocol.displayName})")
        }
    }

    fun testAiConnection(config: AiConfig) {
        viewModelScope.launch {
            _aiTestState.value = ServiceTestState.TESTING
            _aiTestStatus.value = "正在测试 AI 端点连通性..."
            val res = aiClient.testConnection(config)
            res.fold(
                onSuccess = { msg ->
                    _aiTestState.value = ServiceTestState.SUCCESS
                    _aiTestStatus.value = msg
                },
                onFailure = { err ->
                    _aiTestState.value = ServiceTestState.ERROR
                    _aiTestStatus.value = "连接失败：${err.message}"
                }
            )
        }
    }

    fun testAndSaveAiConfig(config: AiConfig) {
        viewModelScope.launch {
            _aiTestState.value = ServiceTestState.TESTING
            _aiTestStatus.value = "正在验证并保存 AI 服务..."
            val res = aiClient.testConnection(config)
            res.fold(
                onSuccess = { msg ->
                    settingsStore.updateAiConfig(config)
                    voiceEngine.updateBehaviorConfig(
                        continuousStandby = config.continuousBargeIn,
                        wakeWord = config.wakeWord,
                        wakeWordGuardEnabled = config.wakeWordGuardEnabled,
                        localFastPathEnabled = config.localFastPathEnabled
                    )
                    if (!config.continuousBargeIn && voiceEngine.status.value.state == VoiceEngineState.STANDBY_WAKE) {
                        voiceEngine.interruptAndStop()
                    }
                    _aiTestState.value = ServiceTestState.SUCCESS
                    _aiTestStatus.value = msg
                    showToast("AI 服务验证通过并已保存")
                },
                onFailure = { err ->
                    _aiTestState.value = ServiceTestState.ERROR
                    _aiTestStatus.value = "连接失败：${err.message}"
                }
            )
        }
    }

    fun startLanServer(port: Int = settings.value.lanServerPort) {
        lanServer.start(port)
    }

    fun stopLanServer() {
        lanServer.stop()
    }

    fun saveLanSettings(port: Int, passcode: String, autoStart: Boolean) {
        viewModelScope.launch {
            settingsStore.updateLanSettings(port, passcode, autoStart)
            if (lanServer.status.value.isRunning) {
                lanServer.start(port)
            }
            showToast("已更新局域网点歌服务配置")
        }
    }

    fun setShowLanQrDialog(show: Boolean) {
        if (show && !lanServer.status.value.isRunning) {
            startLanServer(settings.value.lanServerPort)
        }
        _showLanQrDialog.value = show
    }

    fun setSubtitleFontSize(sizeSp: Float) {
        viewModelScope.launch { settingsStore.updateSubtitleFontSize(sizeSp) }
    }

    fun setHdForceMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setHdForceMode(enabled) }
    }

    fun setUiScale(scale: Float) {
        viewModelScope.launch {
            settingsStore.updateUiScale(scale)
            KtvDiagnosticsLog.info(DiagCategory.UI, "界面缩放调整为 ${(scale * 100).toInt()}%")
        }
    }

    fun cycleSidebarDisplayMode() {
        val next = settings.value.sidebarDisplayMode.next()
        setSidebarDisplayMode(next)
    }

    fun setSidebarDisplayMode(mode: SidebarDisplayMode) {
        viewModelScope.launch {
            settingsStore.updateSidebarDisplayMode(mode)
        }
    }

    fun toggleVideoGridLayout() {
        val next = !settings.value.videoGridLayout
        viewModelScope.launch {
            settingsStore.updateVideoGridLayout(next)
        }
    }

    fun addSearchHistory(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val updated = SearchHistoryCodec.addQuery(settings.value.searchHistoryJson, trimmed)
        viewModelScope.launch {
            settingsStore.updateSearchHistoryJson(updated)
        }
    }

    fun removeSearchHistoryItem(query: String) {
        val updated = SearchHistoryCodec.removeQuery(settings.value.searchHistoryJson, query)
        viewModelScope.launch {
            settingsStore.updateSearchHistoryJson(updated)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            settingsStore.updateSearchHistoryJson("[]")
        }
    }

    fun setDynamicIslandEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.updateDynamicIslandEnabled(enabled)
            if (!enabled && !settings.value.statusBarLyricEnabled) {
                dynamicIslandBridge.clear()
            }
        }
    }

    fun setStatusBarLyricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.updateStatusBarLyricEnabled(enabled)
            if (!enabled && !settings.value.dynamicIslandEnabled) {
                dynamicIslandBridge.clear()
            }
        }
    }

    // --- App Version Management & GitHub Releases Update Check ---

    fun saveGithubReleaseRepo(rawInput: String) {
        viewModelScope.launch {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) {
                val fallback = AppSettings.DEFAULT_GITHUB_RELEASE_REPO
                settingsStore.updateGithubReleaseRepo(fallback)
                _updateCheckState.value = com.example.data.network.UpdateCheckUiState.Idle
                showToast("已恢复内置更新仓库：$fallback")
                return@launch
            }
            val normalized = com.example.data.network.GitHubReleaseChecker.normalizeRepoSlug(trimmed)
            if (normalized == null) {
                showToast("仓库格式无效，请输入 owner/repo 或完整 GitHub 地址")
                return@launch
            }
            settingsStore.updateGithubReleaseRepo(normalized)
            KtvDiagnosticsLog.info(DiagCategory.UI, "已配置 GitHub 更新仓库：$normalized")
            showToast("已保存更新仓库：$normalized")
        }
    }

    fun checkForAppUpdates(repoOverride: String? = null) {
        viewModelScope.launch {
            checkForAppUpdatesSuspend(repoOverride = repoOverride, silent = false)
        }
    }

    suspend fun checkForAppUpdatesSuspend(
        repoOverride: String? = null,
        silent: Boolean = false
    ): String {
        val targetRepo = repoOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: settings.value.githubReleaseRepo.trim().ifEmpty { AppSettings.DEFAULT_GITHUB_RELEASE_REPO }
        if (targetRepo.isEmpty()) {
            val msg = "尚未配置 GitHub 更新仓库（请先在设置 → 版本管理中填入 owner/repo）"
            if (!silent) {
                _updateCheckState.value = com.example.data.network.UpdateCheckUiState.Error(msg)
            }
            return msg
        }

        if (!silent) {
            _updateCheckState.value = com.example.data.network.UpdateCheckUiState.Checking
        }
        val buildInfo = com.example.data.settings.AppRuntimeBuildInfo()
        val result = releaseChecker.fetchLatestRelease(
            repoInput = targetRepo,
            currentVersionName = buildInfo.versionName,
            supportedAbis = buildInfo.supportedAbis
        )
        return result.fold(
            onSuccess = { release ->
                val now = System.currentTimeMillis()
                if (release.hasUpdate) {
                    _updateCheckState.value = com.example.data.network.UpdateCheckUiState.UpdateAvailable(release, now)
                    val assetNote = release.recommendedAsset?.let { "，推荐安装包 ${it.name}" }.orEmpty()
                    val msg = "发现新版本 ${release.tagName}（当前 v${buildInfo.versionName}）$assetNote"
                    KtvDiagnosticsLog.info(DiagCategory.NETWORK, msg)
                    if (silent) {
                        val dismissedTag = runCatching { settingsStore.getDismissedUpdateTag() }.getOrDefault("")
                        if (com.example.data.settings.AppVersionCatalog.shouldPromptUpdate(true, release.tagName, dismissedTag)) {
                            _pendingUpdatePromptRelease.value = release
                        }
                    } else {
                        showToast("发现新版本 ${release.tagName}")
                    }
                    msg
                } else {
                    _updateCheckState.value = com.example.data.network.UpdateCheckUiState.UpToDate(release, now)
                    val msg = "当前已是最新版本 v${buildInfo.versionName}（远端最新 ${release.tagName}）"
                    KtvDiagnosticsLog.info(DiagCategory.NETWORK, msg)
                    if (!silent) {
                        showToast("当前已是最新版本")
                    }
                    msg
                }
            },
            onFailure = { err ->
                val msg = err.message ?: "检查更新失败，请检查网络连接"
                if (!silent) {
                    _updateCheckState.value = com.example.data.network.UpdateCheckUiState.Error(msg)
                }
                KtvDiagnosticsLog.error(DiagCategory.NETWORK, "检查更新失败：$msg")
                msg
            }
        )
    }

    // --- App-Private Encrypted Full Settings Export / Import ---

    suspend fun exportEncryptedConfig(password: String): Result<String> {
        val currentSettings = settingsStore.getCurrentSettings()
        val currentServers = repository.getAllServers()
        val bundle = com.example.data.settings.ConfigBackupBundle(
            settings = currentSettings,
            servers = currentServers
        )
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.example.data.settings.EncryptedConfigBackup.encrypt(bundle, password)
        }.onSuccess {
            KtvDiagnosticsLog.info(DiagCategory.UI, "已生成加密配置包：${bundle.buildSummary()}")
        }
    }

    suspend fun importEncryptedConfig(rawPayload: String, password: String): Result<String> {
        val decoded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.example.data.settings.EncryptedConfigBackup.decrypt(rawPayload, password)
        }
        val bundle = decoded.getOrElse { return Result.failure(it) }

        settingsStore.applyAllSettings(bundle.settings)
        if (bundle.servers.isNotEmpty()) {
            repository.replaceImportedServers(bundle.servers)
        }

        // Sync runtime voice engine settings immediately
        val ai = bundle.settings.aiConfig
        voiceEngine.updateBehaviorConfig(
            continuousStandby = ai.continuousBargeIn,
            wakeWord = ai.wakeWord,
            wakeWordGuardEnabled = ai.wakeWordGuardEnabled,
            localFastPathEnabled = ai.localFastPathEnabled
        )
        if (!ai.continuousBargeIn && voiceEngine.status.value.state == VoiceEngineState.STANDBY_WAKE) {
            voiceEngine.interruptAndStop()
        }

        // Sync LAN server port if currently running
        if (lanServer.status.value.isRunning) {
            lanServer.start(bundle.settings.lanServerPort)
        }

        // Reload Jellyfin music library automatically if configured
        val jf = bundle.settings.jellyfinConfig
        if (jf.isConfigured) {
            loadJellyfinLibrary(configOverride = jf, libraryIdOverride = null)
        }

        val summary = "导入成功：${bundle.buildSummary()}"
        KtvDiagnosticsLog.info(DiagCategory.UI, summary)
        showToast(summary)
        return Result.success(summary)
    }

    // --- Theme Appearance (Light/Dark/System) & Extensible JSON Style Packs ---

    fun setThemeAppearanceMode(mode: com.example.ui.theme.ThemeAppearanceMode) {
        viewModelScope.launch {
            settingsStore.updateThemeAppearance(mode)
            KtvDiagnosticsLog.info(DiagCategory.UI, "主题外观切换为：${mode.label}")
        }
    }

    fun toggleLightDarkQuick() {
        val next = when (settings.value.themeAppearanceMode) {
            com.example.ui.theme.ThemeAppearanceMode.LIGHT -> com.example.ui.theme.ThemeAppearanceMode.DARK
            else -> com.example.ui.theme.ThemeAppearanceMode.LIGHT
        }
        setThemeAppearanceMode(next)
    }

    fun selectStylePack(packId: String) {
        viewModelScope.launch {
            settingsStore.updateActiveStylePack(packId)
            val all = com.example.ui.theme.StylePackManager.allAvailablePacks(
                com.example.ui.theme.StylePackManager.parseCustomPacksList(settings.value.customStylePacksJson)
            )
            val name = all.firstOrNull { it.id == packId }?.name ?: packId
            showToast("已切换样式包：$name")
            KtvDiagnosticsLog.info(DiagCategory.UI, "切换样式包：$name ($packId)")
        }
    }

    fun importStylePackJson(rawJson: String): Boolean {
        val parsed = com.example.ui.theme.StylePackManager.parseStylePackJson(rawJson)
        val pack = parsed.getOrElse { err ->
            showToast("样式包导入失败：${err.message ?: "JSON 格式错误"}")
            KtvDiagnosticsLog.warn(DiagCategory.UI, "样式包导入失败: ${err.message}")
            return false
        }
        viewModelScope.launch {
            persistImportedStylePack(pack, activateImmediately = true)
        }
        return true
    }

    internal suspend fun importStylePackJsonSuspend(
        rawJson: String,
        activateImmediately: Boolean = true
    ): Result<com.example.ui.theme.KtvStylePack> {
        val parsed = com.example.ui.theme.StylePackManager.parseStylePackJson(rawJson)
        val pack = parsed.getOrElse { err ->
            KtvDiagnosticsLog.warn(DiagCategory.UI, "AI 样式包导入失败: ${err.message}")
            return Result.failure(err)
        }
        persistImportedStylePack(pack, activateImmediately = activateImmediately)
        return Result.success(pack)
    }

    internal suspend fun persistImportedStylePack(
        pack: com.example.ui.theme.KtvStylePack,
        activateImmediately: Boolean = true
    ) {
        val existing = com.example.ui.theme.StylePackManager
            .parseCustomPacksList(settings.value.customStylePacksJson)
            .filterNot { it.id == pack.id }
        val updated = existing + pack.copy(isBuiltIn = false)
        settingsStore.updateCustomStylePacksJson(
            com.example.ui.theme.StylePackManager.serializeCustomPacksList(updated)
        )
        if (activateImmediately) {
            settingsStore.updateActiveStylePack(pack.id)
            showToast("已导入并应用样式包：${pack.name}")
        } else {
            showToast("已导入样式包：${pack.name}")
        }
        KtvDiagnosticsLog.info(DiagCategory.UI, "成功导入样式包：${pack.name} (${pack.id}), active=$activateImmediately")
    }

    fun deleteCustomStylePack(packId: String) {
        viewModelScope.launch {
            val existing = com.example.ui.theme.StylePackManager
                .parseCustomPacksList(settings.value.customStylePacksJson)
            val updated = existing.filterNot { it.id == packId }
            settingsStore.updateCustomStylePacksJson(
                com.example.ui.theme.StylePackManager.serializeCustomPacksList(updated)
            )
            if (settings.value.activeStylePackId == packId) {
                settingsStore.updateActiveStylePack(com.example.ui.theme.StylePackManager.DEFAULT_PACK_ID)
            }
            showToast("已删除自定义样式包")
        }
    }

    fun updateStyleVisualTuning(tuning: com.example.ui.theme.StyleVisualTuning) {
        viewModelScope.launch {
            settingsStore.updateStyleVisualTuningJson(tuning.normalized().toJsonString())
        }
    }

    fun resetStyleVisualTuning() {
        viewModelScope.launch {
            settingsStore.updateStyleVisualTuningJson("")
            showToast("已恢复当前样式包默认视觉参数")
        }
    }

    // --- Voice AI Hub with Instant Barge-In Interruption & Full-Page Conversational Workspace ---

    fun setShowAiConsole(show: Boolean) {
        _showAiConsole.value = false
        if (show) {
            _isStageFullscreen.value = false
            _selectedTab.value = AppTab.AI_AGENT
        } else if (_selectedTab.value == AppTab.AI_AGENT) {
            _selectedTab.value = AppTab.DISCOVER
        }
    }

    fun clearAiMessages() {
        val isMusic = settings.value.appMode == AppMode.MUSIC
        _aiMessages.value = listOf(
            AiChatMessage(
                isUser = false,
                text = if (isMusic) {
                    "你好，我是音乐 AI 助手。你可以让我搜索或切歌、开启私人漫游，或查看运行日志排查 Jellyfin 连接与音频播放问题。"
                } else {
                    "你好，我是 NeonAuraPlay 智能助手。你可以让我点歌、切歌、切换原伴唱、挂载字幕，或直接查看实时日志排查无声与解码问题。"
                }
            )
        )
    }

    fun onVoiceOrbClick(hasAudioPermission: Boolean) {
        val currentState = voiceEngine.status.value.state
        when (currentState) {
            VoiceEngineState.LISTENING -> voiceEngine.interruptAndStop()
            VoiceEngineState.STANDBY_WAKE,
            VoiceEngineState.THINKING,
            VoiceEngineState.EXECUTING,
            VoiceEngineState.SPEAKING -> {
                // Instant Barge-In Interruption! Abort active AI/TTS or upgrade standby to direct listening.
                if (hasAudioPermission) {
                    voiceEngine.interruptAndStartListening()
                } else {
                    voiceEngine.interruptAndStop()
                }
            }
            else -> {
                if (hasAudioPermission) {
                    voiceEngine.interruptAndStartListening()
                } else {
                    setShowAiConsole(true)
                }
            }
        }
    }

    fun toggleWakeStandby(hasAudioPermission: Boolean) {
        if (voiceEngine.status.value.state == VoiceEngineState.STANDBY_WAKE) {
            voiceEngine.interruptAndStop()
            showToast("已关闭播放期间唤醒词待命")
            return
        }
        if (!hasAudioPermission) {
            showToast("请先授予麦克风权限再开启唤醒词待命")
            return
        }
        val cfg = settings.value.aiConfig
        voiceEngine.updateBehaviorConfig(
            continuousStandby = true,
            wakeWord = cfg.wakeWord,
            wakeWordGuardEnabled = cfg.wakeWordGuardEnabled,
            localFastPathEnabled = cfg.localFastPathEnabled
        )
        voiceEngine.startWakeWordStandby()
        showToast("已开启待命：播放中喊「${cfg.wakeWord} 切歌/暂停/换伴奏」即可打断")
    }

    private fun handleFastPlaybackCommand(command: FastKtvCommand) {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            val isMusic = settings.value.appMode == AppMode.MUSIC
            val detail = when (command) {
                FastKtvCommand.NEXT_SONG -> {
                    if (isMusic) playNextMusicTrack() else skipToNextSong()
                    "切歌"
                }
                FastKtvCommand.PAUSE -> {
                    playerController.pause()
                    "暂停播放"
                }
                FastKtvCommand.RESUME -> {
                    playerController.play()
                    "继续播放"
                }
                FastKtvCommand.REPLAY -> {
                    playerController.replay()
                    "重唱本首"
                }
                FastKtvCommand.TOGGLE_VOCAL -> {
                    if (isMusic) {
                        cycleMusicPlayMode()
                        "播放模式：${_musicState.value.playMode.label}"
                    } else {
                        playerController.toggleVocalAccompaniment()
                    }
                }
                FastKtvCommand.VOLUME_UP -> {
                    playerController.adjustVolume(0.15f)
                    "音量已调高"
                }
                FastKtvCommand.VOLUME_DOWN -> {
                    playerController.adjustVolume(-0.15f)
                    "音量已调低"
                }
                FastKtvCommand.MUTE -> {
                    playerController.setVolume(0f)
                    "已静音"
                }
                FastKtvCommand.FULLSCREEN -> {
                    setStageFullscreen(true)
                    if (isMusic) "已展开播放详情页" else "已进入全屏舞台"
                }
                FastKtvCommand.EXIT_FULLSCREEN -> {
                    setStageFullscreen(false)
                    if (isMusic) "已收起播放详情页" else "已退出全屏舞台"
                }
            }
            showToast("⚡ 极速打断：$detail")
            appendAiReply("已极速执行：$detail", listOf("本地快通道直达 → ${command.label}"))
        }
    }

    fun interruptAiNow() {
        voiceEngine.interruptAndStop()
    }

    private fun cancelActiveAiPipeline() {
        aiClient.cancelActiveRequest()
        activeAiJob?.cancel()
        activeAiJob = null
    }

    fun submitAiCommand(utterance: String) {
        val text = utterance.trim()
        if (text.isEmpty()) return

        // Interrupt any prior running AI job immediately
        cancelActiveAiPipeline()

        _aiMessages.value = (_aiMessages.value + AiChatMessage(isUser = true, text = text)).takeLast(30)
        voiceEngine.setStateThinking(text)
        KtvDiagnosticsLog.info(DiagCategory.AI, "启动 AI Agent Loop，指令：$text")

        activeAiJob = viewModelScope.launch {
            try {
                val cfg = settings.value.aiConfig
                if (cfg.baseUrl.isBlank() || cfg.model.isBlank()) {
                    val hint = "你尚未配置自定义 AI 服务端点，请在「服务设置」中填写 OpenAI 兼容或原生 Gemini 接口信息。"
                    appendAiReply(hint, emptyList())
                    voiceEngine.speakReply(hint, cfg.ttsEnabled)
                    return@launch
                }

                val maxSteps = 4
                val scratchpad = StringBuilder()
                val allStepLogs = mutableListOf<String>()
                val executedReadOnlySignatures = mutableSetOf<String>()
                var finalReply = "已完成。"
                var needsFinalSynthesis = false

                for (step in 1..maxSteps) {
                    voiceEngine.setStateExecuting("Agent 思考中（第 $step/$maxSteps 步）...")
                    val appStateContext = buildLiveAppContextForAi()
                    val uiNodesJson = aiUiRegistry.buildNodesSnapshotJson()

                    val toolsCatalogPrompt = capabilityRegistry.renderToolsPrompt(settings.value.appMode)
                    val planResult = aiClient.sendCommand(
                        config = cfg,
                        userUtterance = text,
                        appStateContext = appStateContext,
                        uiNodesJson = uiNodesJson,
                        history = _aiMessages.value.dropLast(1),
                        toolsCatalogPrompt = toolsCatalogPrompt,
                        agentScratchpad = scratchpad.toString(),
                        forceFinalConclusion = false
                    )

                    val plan = planResult.getOrElse { err ->
                        if (err is CancellationException) throw err
                        val msg = "AI 调用失败：${err.message ?: "请检查网络或 AI 配置"}"
                        KtvDiagnosticsLog.error(DiagCategory.AI, msg)
                        appendAiReply(msg, allStepLogs)
                        voiceEngine.speakReply("AI 服务连接失败，请检查服务设置", cfg.ttsEnabled)
                        return@launch
                    }

                    finalReply = plan.reply
                    val stepObservations = mutableListOf<String>()
                    var ranAnyNewTool = false
                    var ranAnyQueryOrTest = false
                    var duplicateCount = 0

                    if (plan.actions.isNotEmpty()) {
                        voiceEngine.setStateExecuting("Agent 第 $step 步：执行 ${plan.actions.size} 项工具...")
                        for (action in plan.actions) {
                            val toolKey = action.tool.lowercase()
                            val isReadOrList = capabilityRegistry.isReadOnlyCall(toolKey, action.args)
                            val signature = "$toolKey:${action.args}"
                            if (isReadOrList && !executedReadOnlySignatures.add(signature)) {
                                duplicateCount++
                                stepObservations.add("[${action.tool}] 本轮已查过完全相同的参数，无新变化，请直接依据已有结果给出结论。")
                                continue
                            }
                            ranAnyNewTool = true
                            if (isReadOrList) ranAnyQueryOrTest = true
                            val obs = capabilityRegistry.dispatch(action.tool, action.args)
                            stepObservations.add("[${action.tool}] $obs")
                            allStepLogs.add("Step $step → ${action.tool}: ${obs.lineSequence().firstOrNull().orEmpty().take(90)}")
                        }
                    }

                    scratchpad.appendLine("--- Step $step ---")
                    if (plan.thought.isNotBlank()) scratchpad.appendLine("Thought: ${plan.thought}")
                    if (stepObservations.isNotEmpty()) {
                        scratchpad.appendLine("Observations:")
                        stepObservations.forEach { scratchpad.appendLine(it) }
                    }

                    val allWereDuplicates = plan.actions.isNotEmpty() && !ranAnyNewTool && duplicateCount > 0
                    if (allWereDuplicates) {
                        needsFinalSynthesis = true
                        KtvDiagnosticsLog.info(DiagCategory.AI, "Agent Step $step 检测到重复只读查询，触发收尾总结")
                        break
                    }

                    val wantContinue = plan.continueLoop && plan.actions.isNotEmpty()
                    KtvDiagnosticsLog.info(
                        DiagCategory.AI,
                        "Agent Step $step 完成: tools=${plan.actions.map { it.tool }}, continue=$wantContinue"
                    )
                    if (!wantContinue) {
                        needsFinalSynthesis = ranAnyQueryOrTest &&
                            (finalReply.isBlank() || finalReply == "已为你执行操作。" || finalReply.length < 18)
                        break
                    }
                    if (step == maxSteps) {
                        needsFinalSynthesis = true
                    }
                }

                if (needsFinalSynthesis) {
                    voiceEngine.setStateExecuting("Agent 正在整理最终诊断结论...")
                    val summaryRes = aiClient.sendCommand(
                        config = cfg,
                        userUtterance = text,
                        appStateContext = buildLiveAppContextForAi(),
                        uiNodesJson = aiUiRegistry.buildNodesSnapshotJson(),
                        history = _aiMessages.value.dropLast(1),
                        toolsCatalogPrompt = capabilityRegistry.renderToolsPrompt(settings.value.appMode),
                        agentScratchpad = scratchpad.toString(),
                        forceFinalConclusion = true
                    )
                    summaryRes.onSuccess { summaryPlan ->
                        if (summaryPlan.reply.isNotBlank()) {
                            finalReply = summaryPlan.reply
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                    }
                }

                if (finalReply.isBlank() || finalReply == "已为你执行操作。") {
                    finalReply = if (allStepLogs.isNotEmpty()) {
                        "已完成执行，结果如下：\n" + allStepLogs.joinToString("\n")
                    } else {
                        "已完成。"
                    }
                }

                appendAiReply(finalReply, allStepLogs)
                voiceEngine.speakReply(finalReply, cfg.ttsEnabled)
            } catch (_: CancellationException) {
                KtvDiagnosticsLog.info(DiagCategory.AI, "AI Agent Loop 已被用户打断取消")
            }
        }
    }

    private fun appendAiReply(reply: String, logs: List<String>) {
        _aiMessages.value = (_aiMessages.value + AiChatMessage(
            isUser = false,
            text = reply,
            actionLogs = logs
        )).takeLast(30)
    }

    internal fun buildLiveAppContextForAi(): String {
        val st = settings.value
        val p = playerState.value
        val customPacks = StylePackManager.parseCustomPacksList(st.customStylePacksJson)
        val allPacks = StylePackManager.allAvailablePacks(customPacks)
        val activePack = allPacks.firstOrNull { it.id == st.activeStylePackId } ?: StylePackManager.builtInPacks.first()
        val appearanceLine = "外观=${st.themeAppearanceMode.label}(${st.themeAppearanceMode.name}) | 样式包=${activePack.name}(id=${activePack.id}) | 可选样式包=${allPacks.joinToString("、") { "${it.name}(${it.id})" }}"
        val sharedSettingsLine = "HD分屏=${st.hdForceMode} | UI缩放=${(st.uiScale * 100).toInt()}% | 字幕字号=${st.subtitleFontSizeSp.toInt()}sp | AI配置(TTS=${st.aiConfig.ttsEnabled}, 快通道=${st.aiConfig.localFastPathEnabled}, 唤醒词=${st.aiConfig.wakeWord}, 防误触=${st.aiConfig.wakeWordGuardEnabled}, 连续待命=${st.aiConfig.continuousBargeIn})"
        val capabilityLiveStates = capabilityRegistry.renderStateSnapshot(st.appMode)
        val capabilityStateBlock = if (capabilityLiveStates.isNotBlank()) "\n$capabilityLiveStates" else ""

        if (st.appMode == AppMode.MUSIC) {
            val jf = st.jellyfinConfig
            val ms = _musicState.value
            val jfSummary = if (jf.serverUrl.isBlank()) {
                "未填写服务地址"
            } else {
                "地址=${jf.serverUrl}, 登录用户=${jf.effectiveUserDisplayName.ifBlank { "未填" }}, 是否已获取Token=${jf.apiKey.isNotBlank()}, userId=${jf.userId.ifBlank { "空" }}, 服务名=${jf.serverName.ifBlank { "未知" }}"
            }
            val curTrack = ms.currentTrack
            val libsText = ms.libraries.joinToString("、") { "${it.name}[id=${it.id},${it.typeBadge}]" }.ifBlank { "未加载" }
            val activeLibName = ms.selectedLibrary?.name ?: "默认音乐库"
            val playlistsPreview = ms.playlists.take(8).joinToString("、") { "${it.name}(${it.songCount}首)" }.ifBlank { "无" }
            return """
应用模式：纯净音乐模式 (MUSIC)
当前页面：${selectedTab.value.label} (${selectedTab.value.name}) | 全屏播放页：${isStageFullscreen.value}
$appearanceLine
$sharedSettingsLine
Jellyfin 配置：$jfSummary
Jellyfin 测试状态：${ms.testStatus ?: "暂无"} | 最近加载错误：${ms.error ?: "无"}
当前媒体库：$activeLibName | 全部视图($libsText)
数据统计：每日推荐=${ms.dailyPicks.size}首, 最近续播=${ms.recentTracks.size}首, 我喜欢=${ms.favoriteTracks.size}首, 专辑=${ms.albums.size}个, 曲目=${ms.tracks.size}首, 歌单=${ms.playlists.size}个($playlistsPreview)
当前播放曲目：${curTrack?.let { "${it.title} - ${it.artist} (${it.itemType}, 喜欢=${it.isFavorite})" } ?: "无"} | 队列长度：${ms.queue.size} | 播放模式：${ms.playMode.label}
播放器状态：播放中=${p.isPlaying}, 位置=${p.positionMs}ms/${p.durationMs}ms, 音频告警=${p.audioWarning ?: "无"}, 播放报错=${p.playbackError ?: "无"}$capabilityStateBlock
            """.trimIndent()
        }

        val playing = currentQueueItem.value
        val stageSong = currentStageSong.value
        val qPreview = activeQueue.value.take(6).mapIndexed { i, q ->
            "${i + 1}.${q.title}(${q.orderedBy},第${q.roundIndex}轮${if (q.isPinned) ",置顶" else ""})"
        }.joinToString("；")
        val singersPreview = singerSummaries.value.take(5).joinToString("、") { "${it.username}(${it.totalSings}次)" }
        val serversSummary = servers.value.joinToString("、") { srv ->
            "[id=${srv.id}]${srv.name}(${srv.baseUrl},${srv.protocolMode}${if (srv.isActive) ",当前" else ""})"
        }.ifBlank { "未配置" }
        val cachedAll = cachedSongs.value
        val doneCnt = cachedAll.count { it.downloadStatus == DownloadStatus.COMPLETED.name }
        val dlCnt = cachedAll.count { it.downloadStatus == DownloadStatus.DOWNLOADING.name || it.downloadStatus == DownloadStatus.QUEUED.name }
        val failCnt = cachedAll.count { it.downloadStatus == DownloadStatus.FAILED.name }
        return """
应用模式：家庭 KTV 模式 (KTV)
当前页面：${selectedTab.value.label} (${selectedTab.value.name}) | 全屏舞台：${isStageFullscreen.value} | 迷你小窗：${isStageCollapsed.value} | 画面模式：${p.videoResizeMode.label}
$appearanceLine
$sharedSettingsLine
OpenList/WebDAV 媒体源：$serversSummary | 测试结果：${_serverTestResult.value?.message ?: "暂无"}
无感索引：${indexStatus.value.indexedCount}首 (${indexStatus.value.message ?: "空闲"}) | 发现页浏览模式=${_discoverState.value.isBrowseMode}(路径=${_discoverState.value.currentBrowsePath}, 仅缓存=${_discoverState.value.onlyCachedFilter})
本地缓存统计：共${cachedAll.size}首 (已完成=$doneCnt, 下载/排队=$dlCnt, 失败=$failCnt)
当前本机点歌人：${st.defaultUsername} | 一人一首公平轮唱：${if (st.fairRoundRobinEnabled) "开启" else "关闭"}
局域网扫码点歌：${if (lanStatus.value.isRunning) "${lanStatus.value.url} (端口=${lanStatus.value.port}, 在线=${lanStatus.value.activeGuestCount})" else "未启动"}
正在演唱/队首：${playing?.title ?: "无"} - ${playing?.artist ?: ""} (缓存: ${stageSong?.downloadStatus ?: "无"} ${stageSong?.downloadProgress ?: 0}%, 播放中: ${p.isPlaying}, 单曲循环: ${p.isRepeatOne}, 音轨: ${p.activeAudioLabel}, 告警: ${p.audioWarning ?: "无"}, 错误: ${p.playbackError ?: "无"})
队列前6首：${qPreview.ifBlank { "空" }}
常唱成员：${singersPreview.ifBlank { "暂无记录" }} | 个人歌单总条目：${allPersonalPlaylists.value.size}$capabilityStateBlock
        """.trimIndent()
    }

    internal suspend fun executeJellyfinPlaylistManage(args: JSONObject): String {
        val cfg = settings.value.jellyfinConfig
        if (!cfg.isConfigured) return "尚未配置 Jellyfin 媒体服务"
        val sub = args.optString("action", "list").trim().lowercase()
        val plNameArg = args.optString("playlist_name", args.optString("name", "")).trim()
        val plIdArg = args.optString("playlist_id", "").trim()
        val trackTitleArg = args.optString("track_title", args.optString("title", "")).trim()

        val playlists = _musicState.value.playlists.ifEmpty {
            jellyfinClient.fetchPlaylists(cfg, limit = 50).getOrDefault(emptyList()).also {
                if (it.isNotEmpty()) _musicState.value = _musicState.value.copy(playlists = it)
            }
        }
        fun findPlaylist(): JellyfinPlaylist? = when {
            plIdArg.isNotBlank() -> playlists.firstOrNull { it.id == plIdArg }
            plNameArg.isNotBlank() -> playlists.firstOrNull { it.name.equals(plNameArg, true) }
                ?: playlists.firstOrNull { it.name.contains(plNameArg, true) }
            else -> null
        }
        fun findTrack(): JellyfinTrack? {
            val ms = _musicState.value
            return if (trackTitleArg.isNotBlank()) {
                (listOfNotNull(ms.currentTrack) + ms.queue + ms.tracks + ms.dailyPicks + ms.favoriteTracks)
                    .firstOrNull { it.title.contains(trackTitleArg, true) }
            } else {
                ms.currentTrack
            }
        }

        return when (sub) {
            "list" -> {
                if (playlists.isEmpty()) "Jellyfin 暂无歌单"
                else "当前共有 ${playlists.size} 个 Jellyfin 歌单：\n" +
                    playlists.take(15).mapIndexed { i, p -> "${i + 1}. ${p.name} (${p.songCount}首, id=${p.id})" }.joinToString("\n")
            }
            "create" -> {
                if (plNameArg.isBlank()) return "新建歌单缺少 playlist_name 参数"
                val initTrack = if (args.optBoolean("include_current", false) || trackTitleArg.isNotBlank()) findTrack() else null
                val res = jellyfinClient.createPlaylist(cfg, plNameArg, listOfNotNull(initTrack?.id))
                res.fold(
                    onSuccess = {
                        val refreshed = jellyfinClient.fetchPlaylists(cfg, limit = 50).getOrDefault(playlists)
                        _musicState.value = _musicState.value.copy(playlists = refreshed)
                        if (initTrack != null) "已新建 Jellyfin 歌单「$plNameArg」并加入《${initTrack.title}》"
                        else "已新建 Jellyfin 歌单「$plNameArg」"
                    },
                    onFailure = { "新建歌单失败：${it.message}" }
                )
            }
            "add_track" -> {
                val pl = findPlaylist() ?: return "未找到目标歌单「$plNameArg」"
                val track = findTrack() ?: return "未找到要加入歌单的曲目"
                jellyfinClient.addTracksToPlaylist(cfg, pl.id, listOf(track.id)).fold(
                    onSuccess = {
                        val refreshed = jellyfinClient.fetchPlaylists(cfg, limit = 50).getOrDefault(playlists)
                        _musicState.value = _musicState.value.copy(playlists = refreshed)
                        "已将《${track.title}》添加到歌单「${pl.name}」"
                    },
                    onFailure = { "加入歌单失败：${it.message}" }
                )
            }
            "remove_track" -> {
                val pl = findPlaylist() ?: return "未找到目标歌单「$plNameArg」"
                val plTracks = jellyfinClient.fetchPlaylistTracks(cfg, pl.id).getOrDefault(emptyList())
                val target = if (trackTitleArg.isNotBlank()) {
                    plTracks.firstOrNull { it.title.contains(trackTitleArg, true) }
                } else {
                    val curId = _musicState.value.currentTrack?.id
                    plTracks.firstOrNull { it.id == curId }
                } ?: return "在歌单「${pl.name}」中未找到要移除的曲目"
                val entryId = target.playlistItemId.orEmpty().ifBlank { target.id }
                jellyfinClient.removeTrackFromPlaylist(cfg, pl.id, entryId).fold(
                    onSuccess = {
                        val refreshed = jellyfinClient.fetchPlaylists(cfg, limit = 50).getOrDefault(playlists)
                        _musicState.value = _musicState.value.copy(playlists = refreshed)
                        "已从歌单「${pl.name}」移除《${target.title}》"
                    },
                    onFailure = { "移出歌单失败：${it.message}" }
                )
            }
            "delete" -> {
                val pl = findPlaylist() ?: return "未找到要删除的歌单「$plNameArg」"
                jellyfinClient.deletePlaylist(cfg, pl.id).fold(
                    onSuccess = {
                        val remaining = _musicState.value.playlists.filterNot { it.id == pl.id }
                        _musicState.value = _musicState.value.copy(
                            playlists = remaining,
                            selectedPlaylist = if (_musicState.value.selectedPlaylist?.id == pl.id) null else _musicState.value.selectedPlaylist
                        )
                        "已删除 Jellyfin 歌单「${pl.name}」"
                    },
                    onFailure = { "删除歌单失败：${it.message}" }
                )
            }
            else -> "未知歌单管理操作：$sub（支持 list|create|add_track|remove_track|delete）"
        }
    }

    internal suspend fun executeLegacyAiAction(action: AiToolAction): String {
        val args = action.args
        return when (action.tool.lowercase()) {
            "inspect_app_state" -> buildLiveAppContextForAi()
            "read_runtime_logs" -> {
                if (args.optBoolean("clear", false)) {
                    clearDiagnosticLogs()
                    "已清空运行诊断日志"
                } else {
                    val cat = args.optString("category", "ALL")
                    val limit = args.optInt("limit", 35)
                    KtvDiagnosticsLog.queryFormatted(cat, limit)
                }
            }
            "diagnose_audio_video" -> {
                withContext(Dispatchers.Main.immediate) {
                    playerController.buildDiagnosticsReport()
                }
            }
            "fix_audio_playback" -> {
                val sub = args.optString("action", "").lowercase()
                withContext(Dispatchers.Main.immediate) {
                    when (sub) {
                        "restore_normal_audio", "unmute_max" -> playerController.restoreNormalAudioModeAndUnmute()
                        "mute" -> { playerController.setVolume(0f); "已静音" }
                        "stereo" -> playerController.setVocalChannelMode(VocalChannelMode.STEREO)
                        "left_channel" -> playerController.setVocalChannelMode(VocalChannelMode.LEFT_ONLY)
                        "right_channel" -> playerController.setVocalChannelMode(VocalChannelMode.RIGHT_ONLY)
                        "reload_current" -> {
                            val path = playerState.value.loadedLocalPath
                            if (!path.isNullOrBlank()) {
                                playerController.playLocalFile(path, forceReload = true)
                                "已重新加载并播放当前本地 MV"
                            } else "当前没有可重载的本地 MV"
                        }
                        "repeat_one_on" -> { playerController.setRepeatOne(true); "已开启单曲循环" }
                        "repeat_one_off" -> { playerController.setRepeatOne(false); "已关闭单曲循环" }
                        "resize_fit" -> { playerController.setVideoResizeMode(VideoResizeMode.FIT); "画面已设为适应比例" }
                        "resize_zoom" -> { playerController.setVideoResizeMode(VideoResizeMode.ZOOM); "画面已设为铺满裁剪" }
                        "resize_fill" -> { playerController.setVideoResizeMode(VideoResizeMode.FILL); "画面已设为拉伸填满" }
                        else -> "未知修复操作：$sub"
                    }
                }
            }
            "navigate" -> {
                val tabName = args.optString("tab", "DISCOVER").uppercase()
                val tab = runCatching { AppTab.valueOf(tabName) }.getOrDefault(AppTab.DISCOVER)
                selectTab(tab)
                "切换页面 → ${tab.label}"
            }
            "switch_mode" -> {
                val raw = args.optString("mode", "").trim().lowercase()
                when {
                    raw in setOf("music", "音乐", "纯净音乐", "音乐模式") -> {
                        if (settings.value.appMode == AppMode.MUSIC) "当前已处于「音乐」模式"
                        else {
                            switchAppMode(AppMode.MUSIC)
                            "已切换应用模式 → 音乐"
                        }
                    }
                    raw in setOf("video", "视频", "视频模式", "观影", "影院", "cinema") -> {
                        switchAppMode(AppMode.VIDEO)
                        switchVideoSubMode(VideoSubMode.CINEMA)
                        "已切换至视频模式（观影子模式）"
                    }
                    raw in setOf("ktv", "k歌", "ktv模式", "点歌") -> {
                        switchAppMode(AppMode.VIDEO)
                        switchVideoSubMode(VideoSubMode.KTV)
                        "已切换至视频模式 → K 歌子模式"
                    }
                    else -> "不支持的模式：$raw（可选 MUSIC、VIDEO 或 KTV）"
                }
            }
            "configure_app_settings" -> {
                val changes = mutableListOf<String>()
                if (args.has("appearance")) {
                    val raw = args.optString("appearance", "").trim().lowercase()
                    when (raw) {
                        "light", "day", "日间", "白天" -> {
                            setThemeAppearanceMode(ThemeAppearanceMode.LIGHT)
                            changes.add("外观=日间")
                        }
                        "dark", "night", "夜间", "黑夜", "暗色" -> {
                            setThemeAppearanceMode(ThemeAppearanceMode.DARK)
                            changes.add("外观=夜间")
                        }
                        "system", "auto", "跟随系统" -> {
                            setThemeAppearanceMode(ThemeAppearanceMode.SYSTEM)
                            changes.add("外观=跟随系统")
                        }
                        "toggle", "切换" -> {
                            toggleLightDarkQuick()
                            changes.add("外观已切换日夜模式")
                        }
                    }
                }
                if (args.has("style_pack")) {
                    val packQuery = args.optString("style_pack", "").trim()
                    if (packQuery.isNotEmpty()) {
                        val custom = StylePackManager.parseCustomPacksList(settings.value.customStylePacksJson)
                        val allPacks = StylePackManager.allAvailablePacks(custom)
                        val matched = allPacks.firstOrNull { it.id.equals(packQuery, true) }
                            ?: allPacks.firstOrNull { it.name.contains(packQuery, true) }
                        if (matched != null) {
                            selectStylePack(matched.id)
                            changes.add("样式包=${matched.name}")
                        } else {
                            return "未找到样式包「$packQuery」，可选：${allPacks.joinToString("、") { "${it.name}(${it.id})" }}"
                        }
                    }
                }
                if (args.has("ui_scale")) {
                    val sc = args.optDouble("ui_scale", settings.value.uiScale.toDouble()).toFloat().coerceIn(0.70f, 1.05f)
                    setUiScale(sc)
                    changes.add("UI缩放=${(sc * 100).toInt()}%")
                }
                if (args.has("hd_force_mode")) {
                    val hd = args.optBoolean("hd_force_mode", settings.value.hdForceMode)
                    setHdForceMode(hd)
                    changes.add("强制HD分屏=$hd")
                }
                if (args.has("subtitle_font_size")) {
                    val sp = args.optDouble("subtitle_font_size", settings.value.subtitleFontSizeSp.toDouble())
                        .toFloat().coerceIn(16f, 40f)
                    setSubtitleFontSize(sp)
                    changes.add("字幕字号=${sp.toInt()}sp")
                }

                val hasAiPatch = listOf(
                    "tts_enabled", "fast_path_enabled", "wake_guard_enabled",
                    "continuous_standby", "wake_word", "system_prompt",
                    "base_url", "model", "api_key", "protocol"
                ).any { args.has(it) }
                if (hasAiPatch) {
                    var ai = settings.value.aiConfig
                    if (args.has("tts_enabled")) {
                        val v = args.optBoolean("tts_enabled", ai.ttsEnabled)
                        ai = ai.copy(ttsEnabled = v)
                        changes.add("AI语音播报=$v")
                    }
                    if (args.has("fast_path_enabled")) {
                        val v = args.optBoolean("fast_path_enabled", ai.localFastPathEnabled)
                        ai = ai.copy(localFastPathEnabled = v)
                        changes.add("本地快通道=$v")
                    }
                    if (args.has("wake_guard_enabled")) {
                        val v = args.optBoolean("wake_guard_enabled", ai.wakeWordGuardEnabled)
                        ai = ai.copy(wakeWordGuardEnabled = v)
                        changes.add("唤醒防误触=$v")
                    }
                    if (args.has("continuous_standby")) {
                        val v = args.optBoolean("continuous_standby", ai.continuousBargeIn)
                        ai = ai.copy(continuousBargeIn = v)
                        changes.add("连续待命=$v")
                    }
                    if (args.has("wake_word")) {
                        val w = args.optString("wake_word", ai.wakeWord).trim().take(12)
                        if (w.isNotEmpty()) {
                            ai = ai.copy(wakeWord = w)
                            changes.add("唤醒词=$w")
                        }
                    }
                    if (args.has("system_prompt")) {
                        ai = ai.copy(systemPrompt = args.optString("system_prompt", ai.systemPrompt))
                        changes.add("已更新AI人设提示词")
                    }
                    if (args.has("base_url")) {
                        ai = ai.copy(baseUrl = args.optString("base_url", ai.baseUrl).trim())
                        changes.add("已更新AI端点")
                    }
                    if (args.has("model")) {
                        ai = ai.copy(model = args.optString("model", ai.model).trim())
                        changes.add("AI模型=${ai.model}")
                    }
                    if (args.has("api_key")) {
                        ai = ai.copy(apiKey = args.optString("api_key", ai.apiKey).trim())
                        changes.add("已更新AI Key")
                    }
                    if (args.has("protocol")) {
                        val proto = args.optString("protocol", "").uppercase()
                        val parsedProto = runCatching { AiProtocol.valueOf(proto) }.getOrNull()
                        if (parsedProto != null) {
                            ai = ai.copy(protocol = parsedProto)
                            changes.add("AI协议=${parsedProto.displayName}")
                        }
                    }
                    saveAiConfig(ai)
                }

                if (changes.isEmpty()) "未提供可修改的设置字段" else "已在底层更新设置：${changes.joinToString("；")}"
            }
            "test_ai_connection" -> {
                val cfg = settings.value.aiConfig
                _aiTestState.value = ServiceTestState.TESTING
                _aiTestStatus.value = "正在测试 AI 端点连通性..."
                val res = aiClient.testConnection(cfg)
                val msg = res.fold(
                    onSuccess = {
                        _aiTestState.value = ServiceTestState.SUCCESS
                        it
                    },
                    onFailure = {
                        _aiTestState.value = ServiceTestState.ERROR
                        "连接失败：${it.message}"
                    }
                )
                _aiTestStatus.value = msg
                msg
            }
            "test_openlist_connection" -> {
                val sid = args.optLong("server_id", -1L)
                val baseSrv = if (sid > 0L) {
                    servers.value.firstOrNull { it.id == sid }
                } else {
                    servers.value.firstOrNull { it.isActive } ?: servers.value.firstOrNull()
                }
                val urlOverride = args.optString("url", "").trim()
                val effective = when {
                    baseSrv == null && urlOverride.isBlank() -> return "尚未配置 OpenList / WebDAV 媒体源"
                    baseSrv != null -> baseSrv.copy(
                        baseUrl = urlOverride.ifBlank { baseSrv.baseUrl },
                        username = args.optString("username", "").ifBlank { baseSrv.username },
                        password = if (args.has("password")) args.optString("password", "") else baseSrv.password,
                        token = if (args.has("token")) args.optString("token", "") else baseSrv.token,
                        webDavPath = args.optString("webdav_path", "").ifBlank { baseSrv.webDavPath },
                        rootFolder = args.optString("root_folder", "").ifBlank { baseSrv.rootFolder }
                    )
                    else -> MediaServerEntity(
                        name = args.optString("name", "OpenList"),
                        baseUrl = urlOverride,
                        webDavPath = args.optString("webdav_path", "/dav"),
                        rootFolder = args.optString("root_folder", "/"),
                        username = args.optString("username", ""),
                        password = args.optString("password", ""),
                        token = args.optString("token", "")
                    )
                }
                _serverTestState.value = ServiceTestState.TESTING
                _serverTestResult.value = ServerConnectionResult(false, "正在底层直连验证 OpenList / WebDAV...")
                val res = repository.testServer(effective)
                _serverTestResult.value = res
                _serverTestState.value = if (res.success) ServiceTestState.SUCCESS else ServiceTestState.ERROR
                if (res.success) {
                    KtvDiagnosticsLog.info(DiagCategory.NETWORK, "OpenList 底层实测成功：${res.message}")
                } else {
                    KtvDiagnosticsLog.error(DiagCategory.NETWORK, "OpenList 底层实测失败：${res.message}")
                }
                "OpenList/WebDAV 实测${if (res.success) "成功" else "失败"}：${res.message}（协议=${res.detectedProtocol.ifBlank { effective.protocolMode }}，发现条目=${res.itemCount}）"
            }
            "manage_openlist_server" -> {
                val sub = args.optString("action", "list").lowercase()
                val sid = args.optLong("server_id", -1L)
                val nameArg = args.optString("name", "").trim()
                val target = when {
                    sid > 0L -> servers.value.firstOrNull { it.id == sid }
                    nameArg.isNotBlank() -> servers.value.firstOrNull { it.name.contains(nameArg, true) }
                    else -> null
                }
                when (sub) {
                    "list" -> {
                        if (servers.value.isEmpty()) "尚未保存任何 OpenList / WebDAV 媒体源"
                        else servers.value.joinToString("\n") {
                            "- [id=${it.id}] ${it.name} | ${it.baseUrl} | 根目录=${it.rootFolder} | 协议=${it.protocolMode}${if (it.isActive) " [当前启用]" else ""}"
                        }
                    }
                    "activate" -> {
                        val srv = target ?: return "未找到目标媒体源"
                        repository.setActiveServer(srv.id)
                        "已切换并启用 OpenList 媒体源：${srv.name}"
                    }
                    "delete" -> {
                        val srv = target ?: return "未找到要删除的媒体源"
                        repository.deleteServer(srv.id)
                        "已删除 OpenList 媒体源：${srv.name}"
                    }
                    "save" -> {
                        val url = args.optString("url", "").trim()
                        if (url.isBlank()) return "保存媒体源缺少 url 参数"
                        val proto = args.optString("protocol", ProtocolMode.OPENLIST_AUTO.name).uppercase()
                        val safeProto = runCatching { ProtocolMode.valueOf(proto).name }.getOrDefault(ProtocolMode.OPENLIST_AUTO.name)
                        val entity = MediaServerEntity(
                            id = target?.id ?: 0L,
                            name = nameArg.ifBlank { target?.name ?: "OpenList 曲库" },
                            baseUrl = url,
                            webDavPath = args.optString("webdav_path", target?.webDavPath ?: "/dav"),
                            rootFolder = args.optString("root_folder", target?.rootFolder ?: "/"),
                            username = args.optString("username", target?.username ?: ""),
                            password = args.optString("password", target?.password ?: ""),
                            token = args.optString("token", target?.token ?: ""),
                            protocolMode = safeProto,
                            isActive = true
                        )
                        val savedId = repository.saveServer(entity, setActive = true)
                        "已保存并启用媒体源「${entity.name}」(id=$savedId)"
                    }
                    else -> "未知媒体源管理指令：$sub"
                }
            }
            "rebuild_ktv_index" -> {
                val active = repository.getActiveServer() ?: return "尚未配置 OpenList / WebDAV 媒体源，无法重建索引"
                repository.startSilentLibraryIndexing(active, force = true)
                "已启动后台曲库全量索引重建：${active.name} (${active.rootFolder})"
            }
            "test_jellyfin_connection" -> {
                val saved = settings.value.jellyfinConfig
                val urlArg = args.optString("server_url", "").trim()
                val userArg = args.optString("username", "").trim()
                val passArg = if (args.has("password")) args.optString("password", "") else saved.password
                val keyArg = if (args.has("api_key")) args.optString("api_key", "").trim() else saved.apiKey
                val effectiveUrl = urlArg.ifBlank { saved.serverUrl }
                val effectiveUser = userArg.ifBlank { saved.username }
                val sameIdentity = effectiveUrl == saved.serverUrl &&
                    effectiveUser == saved.username &&
                    keyArg.isNotBlank() &&
                    keyArg == saved.apiKey
                val effectiveCfg = saved.copy(
                    serverUrl = effectiveUrl,
                    username = effectiveUser,
                    password = passArg,
                    apiKey = keyArg,
                    userId = if (sameIdentity) saved.userId else ""
                )
                if (effectiveCfg.serverUrl.isBlank()) {
                    "尚未填写 Jellyfin 服务地址，请先在设置中填写或直接告诉我服务地址、用户名和密码。"
                } else {
                    _musicState.value = _musicState.value.copy(isTesting = true, testStatus = "正在底层直连验证 Jellyfin...")
                    val res = jellyfinClient.authenticateAndTest(effectiveCfg)
                    res.fold(
                        onSuccess = { auth ->
                            settingsStore.updateJellyfinConfig(auth.resolvedConfig)
                            _musicState.value = _musicState.value.copy(isTesting = false, testStatus = auth.message, error = null)
                            loadJellyfinLibrary(auth.resolvedConfig)
                            "Jellyfin 底层实测成功：${auth.message}"
                        },
                        onFailure = { err ->
                            val msg = "Jellyfin 底层实测失败：${err.message}"
                            _musicState.value = _musicState.value.copy(isTesting = false, testStatus = msg, error = err.message)
                            "$msg\n最近网络日志：\n${KtvDiagnosticsLog.queryFormatted("NETWORK", 8)}"
                        }
                    )
                }
            }
            "jellyfin_library" -> {
                val cfg = settings.value.jellyfinConfig
                if (!cfg.isConfigured) return "尚未配置 Jellyfin 媒体服务"
                var libs = _musicState.value.libraries
                if (libs.isEmpty()) {
                    libs = jellyfinClient.fetchMediaLibraries(cfg).getOrDefault(emptyList())
                    if (libs.isNotEmpty()) {
                        _musicState.value = _musicState.value.copy(libraries = libs)
                    }
                }
                val libArg = args.optString("library", "").trim()
                val sub = args.optString("action", if (libArg.isNotBlank()) "switch" else "list").lowercase()
                if (sub == "list") {
                    if (libs.isEmpty()) "未获取到 Jellyfin 媒体库视图"
                    else {
                        val curId = _musicState.value.selectedLibraryId
                        "当前选中：${_musicState.value.selectedLibrary?.name ?: "全部音频库"}\n可用媒体库：\n" +
                            libs.joinToString("\n") { "- [id=${it.id}] ${it.name} (${it.typeBadge})${if (it.id == curId) " [当前]" else ""}" }
                    }
                } else {
                    if (libArg.isBlank() || libArg.equals("all", true) || libArg.contains("全部")) {
                        selectJellyfinLibrary(null)
                        "已切换 Jellyfin 视图 → 全部音频库"
                    } else {
                        val matched = libs.firstOrNull { it.id.equals(libArg, true) }
                            ?: libs.firstOrNull { it.name.equals(libArg, true) }
                            ?: libs.firstOrNull { it.name.contains(libArg, true) }
                            ?: when {
                                libArg.contains("有声") || libArg.contains("听书") || libArg.equals("audiobook", true) ->
                                    libs.firstOrNull { it.isAudiobook }
                                libArg.contains("音乐") || libArg.equals("music", true) ->
                                    libs.firstOrNull { !it.isAudiobook && it.collectionType.equals("music", true) }
                                else -> null
                            }
                        if (matched == null) {
                            "未找到匹配的媒体库「$libArg」，可用视图：${libs.joinToString("、") { it.name }}"
                        } else {
                            selectJellyfinLibrary(matched.id)
                            "已切换 Jellyfin 媒体库 → ${matched.name} (${matched.typeBadge})"
                        }
                    }
                }
            }
            "jellyfin_search_play" -> {
                val cfg = settings.value.jellyfinConfig
                if (!cfg.isConfigured) return "尚未配置 Jellyfin 媒体服务"
                val kw = args.optString("keyword", "").trim()
                if (kw.isBlank()) return "缺少搜索关键词"
                val sub = args.optString("action", "play").lowercase()
                val idx = (args.optInt("index", 1) - 1).coerceAtLeast(0)
                val res = jellyfinClient.fetchTracks(
                    config = cfg,
                    parentId = _musicState.value.selectedLibraryId,
                    searchTerm = kw,
                    limit = 30
                )
                val list = res.getOrElse { return "Jellyfin 搜索失败：${it.message}" }
                if (list.isEmpty()) return "在 Jellyfin 中未找到与「$kw」匹配的歌曲或有声书"
                _musicState.value = _musicState.value.copy(searchQuery = kw, tracks = list, error = null)
                when (sub) {
                    "search" -> list.take(8).mapIndexed { i, t ->
                        "${i + 1}. 《${t.title}》 - ${t.artist}${if (t.album.isNotBlank()) " (${t.album})" else ""}"
                    }.joinToString("\n")
                    "enqueue" -> {
                        val target = list.getOrNull(idx) ?: list.first()
                        addTrackToMusicQueue(target)
                        "已加入音乐播放列表：《${target.title}》 - ${target.artist}"
                    }
                    else -> {
                        val target = list.getOrNull(idx) ?: list.first()
                        playJellyfinTrack(target, list)
                        "正在播放：《${target.title}》 - ${target.artist}（共搜到 ${list.size} 条匹配）"
                    }
                }
            }
            "jellyfin_collection" -> {
                val cfg = settings.value.jellyfinConfig
                if (!cfg.isConfigured) return "尚未配置 Jellyfin 媒体服务"
                val colType = args.optString("type", "daily").lowercase()
                val nameArg = args.optString("name", "").trim()
                val idxArg = args.optInt("index", 1)
                val sub = args.optString(
                    "action",
                    if (nameArg.isNotBlank() || args.has("index")) "play" else "list"
                ).lowercase()
                val parentId = _musicState.value.selectedLibraryId

                when (colType) {
                    "daily" -> {
                        val forceRefresh = sub == "refresh_daily" || _musicState.value.dailyPicks.isEmpty()
                        val picks = if (forceRefresh) {
                            jellyfinClient.fetchDailyRecommendations(cfg, parentId = parentId, limit = 20)
                                .getOrElse { return "获取每日推荐失败：${it.message}" }
                                .also { _musicState.value = _musicState.value.copy(dailyPicks = it) }
                        } else {
                            _musicState.value.dailyPicks
                        }
                        if (picks.isEmpty()) return "当前媒体库暂无每日推荐曲目"
                        if (sub == "play") {
                            val target = picks.getOrNull((idxArg - 1).coerceAtLeast(0)) ?: picks.first()
                            playJellyfinTrack(target, picks)
                            "已播放每日推荐：《${target.title}》 - ${target.artist}"
                        } else {
                            "每日推荐（共${picks.size}首）：\n" +
                                picks.take(10).mapIndexed { i, t -> "${i + 1}. 《${t.title}》 - ${t.artist}" }.joinToString("\n")
                        }
                    }
                    "playlists" -> {
                        val pls = _musicState.value.playlists.ifEmpty {
                            jellyfinClient.fetchPlaylists(cfg, limit = 30)
                                .getOrElse { return "获取歌单失败：${it.message}" }
                                .also { _musicState.value = _musicState.value.copy(playlists = it) }
                        }
                        if (pls.isEmpty()) return "Jellyfin 暂无歌单"
                        if (sub == "play") {
                            val pl = if (nameArg.isNotBlank()) {
                                pls.firstOrNull { it.name.contains(nameArg, true) }
                            } else {
                                pls.getOrNull((idxArg - 1).coerceAtLeast(0))
                            } ?: return "未找到歌单「$nameArg」"
                            val tracks = jellyfinClient.fetchPlaylistTracks(cfg, pl.id)
                                .getOrElse { return "加载歌单曲目失败：${it.message}" }
                            if (tracks.isEmpty()) return "歌单「${pl.name}」内暂无曲目"
                            _musicState.value = _musicState.value.copy(selectedPlaylist = pl, tracks = tracks)
                            playJellyfinTrack(tracks.first(), tracks)
                            "已播放歌单「${pl.name}」（共${tracks.size}首），首曲：《${tracks.first().title}》"
                        } else {
                            "Jellyfin 歌单（共${pls.size}个）：\n" +
                                pls.take(12).mapIndexed { i, p -> "${i + 1}. ${p.name} (${p.songCount}首)" }.joinToString("\n")
                        }
                    }
                    "albums" -> {
                        val albs = _musicState.value.albums.ifEmpty {
                            jellyfinClient.fetchAlbums(cfg, parentId = parentId, limit = 40)
                                .getOrElse { return "获取专辑失败：${it.message}" }
                                .also { _musicState.value = _musicState.value.copy(albums = it) }
                        }
                        if (albs.isEmpty()) return "当前媒体库暂无专辑"
                        if (sub == "play") {
                            val alb = if (nameArg.isNotBlank()) {
                                albs.firstOrNull { it.name.contains(nameArg, true) }
                            } else {
                                albs.getOrNull((idxArg - 1).coerceAtLeast(0))
                            } ?: return "未找到专辑「$nameArg」"
                            val tracks = jellyfinClient.fetchTracks(cfg, albumId = alb.id, limit = 150)
                                .getOrElse { return "加载专辑曲目失败：${it.message}" }
                            if (tracks.isEmpty()) return "专辑「${alb.name}」内暂无曲目"
                            _musicState.value = _musicState.value.copy(selectedAlbum = alb, tracks = tracks)
                            playJellyfinTrack(tracks.first(), tracks)
                            "已播放专辑「${alb.name}」(${alb.artist})，首曲：《${tracks.first().title}》"
                        } else {
                            "专辑列表（共${albs.size}张）：\n" +
                                albs.take(12).mapIndexed { i, a -> "${i + 1}. ${a.name} - ${a.artist} (${a.songCount}首)" }.joinToString("\n")
                        }
                    }
                    "favorites" -> {
                        val favs = _musicState.value.favoriteTracks.ifEmpty {
                            jellyfinClient.fetchFavoriteTracks(cfg, parentId = parentId, limit = 100)
                                .getOrElse { return "获取我喜欢失败：${it.message}" }
                                .also { _musicState.value = _musicState.value.copy(favoriteTracks = it) }
                        }
                        if (favs.isEmpty()) return "当前媒体库暂无收藏「我喜欢」的曲目"
                        if (sub == "play") {
                            val target = favs.getOrNull((idxArg - 1).coerceAtLeast(0)) ?: favs.first()
                            playJellyfinTrack(target, favs)
                            "已播放我喜欢的音乐：《${target.title}》 - ${target.artist}"
                        } else {
                            "我喜欢的曲目（共${favs.size}首）：\n" +
                                favs.take(12).mapIndexed { i, t -> "${i + 1}. 《${t.title}》 - ${t.artist}" }.joinToString("\n")
                        }
                    }
                    "recent" -> {
                        val recs = _musicState.value.recentTracks.ifEmpty {
                            jellyfinClient.fetchResumeAndRecent(cfg, parentId = parentId, limit = 16)
                                .getOrElse { return "获取最近续播失败：${it.message}" }
                                .also { _musicState.value = _musicState.value.copy(recentTracks = it) }
                        }
                        if (recs.isEmpty()) return "暂无最近播放或有声书续播记录"
                        if (sub == "play") {
                            val target = recs.getOrNull((idxArg - 1).coerceAtLeast(0)) ?: recs.first()
                            playJellyfinTrack(target, recs, resumeIfAvailable = true)
                            val resumeText = if (target.playbackPositionMs > 3000L) {
                                "（断点续播 ${MediaFileParser.formatDurationMs(target.playbackPositionMs)}）"
                            } else ""
                            "已继续收听：《${target.title}》 - ${target.artist}$resumeText"
                        } else {
                            "最近播放 / 有声书续播：\n" +
                                recs.take(10).mapIndexed { i, t ->
                                    val pos = if (t.playbackPositionMs > 3000L) " [进度 ${MediaFileParser.formatDurationMs(t.playbackPositionMs)}]" else ""
                                    "${i + 1}. 《${t.title}》 - ${t.artist}$pos"
                                }.joinToString("\n")
                        }
                    }
                    else -> "未知集合类型：$colType（支持 daily|playlists|albums|favorites|recent）"
                }
            }
            "jellyfin_favorite" -> {
                val cfg = settings.value.jellyfinConfig
                if (!cfg.isConfigured) return "尚未配置 Jellyfin 媒体服务"
                val titleArg = args.optString("title", "").trim()
                val ms = _musicState.value
                val target = if (titleArg.isNotBlank()) {
                    (ms.queue + ms.tracks + ms.dailyPicks + ms.favoriteTracks)
                        .firstOrNull { it.title.contains(titleArg, true) }
                } else {
                    ms.currentTrack
                } ?: return "未找到要收藏/取消收藏的曲目"

                val sub = args.optString("action", "toggle").lowercase()
                val desired = when (sub) {
                    "like", "favorite", "add" -> true
                    "unlike", "remove" -> false
                    else -> !target.isFavorite
                }
                if (desired == target.isFavorite) {
                    "《${target.title}》当前已${if (desired) "收藏在「我喜欢」" else "处于未收藏状态"}"
                } else {
                    toggleTrackFavorite(target)
                    if (desired) "已将《${target.title}》加入 Jellyfin「我喜欢」" else "已将《${target.title}》移出「我喜欢」"
                }
            }
            "search_songs" -> {
                val kw = args.optString("keyword", "").trim()
                if (args.optBoolean("open_page", false)) {
                    selectTab(AppTab.DISCOVER)
                }
                val res = repository.searchRemoteSongs(kw, videosOnly = true)
                res.fold(
                    onSuccess = { list ->
                        _discoverState.value = _discoverState.value.copy(
                            searchQuery = kw,
                            isBrowseMode = false,
                            isLoading = false,
                            items = list,
                            error = if (list.isEmpty()) "未找到匹配的 MV" else null
                        )
                        if (list.isEmpty()) {
                            "在 OpenList/WebDAV 中未搜到匹配「$kw」的 MV"
                        } else {
                            "搜到 ${list.size} 首匹配「$kw」的 MV：\n" +
                                list.take(8).mapIndexed { i, it -> "${i + 1}. 《${it.title}》 - ${it.artist} (${it.remotePath})" }.joinToString("\n")
                        }
                    },
                    onFailure = { err -> "KTV 曲库搜索失败：${err.message}" }
                )
            }
            "ktv_browse" -> {
                val sub = args.optString("action", "list").lowercase()
                when (sub) {
                    "only_cached" -> {
                        val en = args.optBoolean("enabled", !_discoverState.value.onlyCachedFilter)
                        toggleOnlyCachedFilter(en)
                        if (en) "已开启「仅看本地已缓存」过滤" else "已关闭「仅看本地已缓存」过滤"
                    }
                    "exit_to_search" -> {
                        exitBrowseModeToSearch()
                        "已退出目录浏览模式返回搜歌视图"
                    }
                    "up", "open_folder", "list" -> {
                        val cur = _discoverState.value.currentBrowsePath.ifBlank { "/" }
                        val targetPath = when (sub) {
                            "up" -> if (cur == "/") "/" else cur.substringBeforeLast('/', "").ifEmpty { "/" }
                            else -> args.optString("path", cur).ifBlank { "/" }
                        }
                        val res = repository.browseDirectory(targetPath)
                        res.fold(
                            onSuccess = { items ->
                                val filtered = items.filter { it.isDirectory || it.isVideo }
                                _discoverState.value = _discoverState.value.copy(
                                    currentBrowsePath = targetPath,
                                    isBrowseMode = true,
                                    isLoading = false,
                                    items = filtered,
                                    error = if (filtered.isEmpty()) "该目录下暂无文件" else null
                                )
                                if (filtered.isEmpty()) {
                                    "目录 $targetPath 下暂无子目录或视频"
                                } else {
                                    "目录 $targetPath 共 ${filtered.size} 项：\n" +
                                        filtered.take(12).joinToString("\n") {
                                            if (it.isDirectory) "[目录] ${it.name} (${it.remotePath})"
                                            else "[MV] 《${it.title}》 - ${it.artist}"
                                        }
                                }
                            },
                            onFailure = { err -> "读取目录 $targetPath 失败：${err.message}" }
                        )
                    }
                    else -> "未知目录浏览指令：$sub"
                }
            }
            "search_and_order" -> {
                val kw = args.optString("keyword", "").trim()
                val user = args.optString("username", "").ifBlank { settings.value.defaultUsername }
                val pin = args.optBoolean("pin", false)
                if (kw.isBlank()) return "缺少歌名关键词"
                val res = repository.quickOrderByNameFromOpenList(kw, "", user, pin)
                res.fold(
                    onSuccess = { q -> "已为 $user 点歌《${q.title}》(${if (pin) "置顶插播，" else ""}第${q.roundIndex}轮，正准备本地缓存)" },
                    onFailure = { e -> "点歌失败：${e.message}" }
                )
            }
            "quick_order_repertoire" -> {
                val user = args.optString("username", "").ifBlank { settings.value.defaultUsername }
                val titleArg = args.optString("title", "").trim()
                val pin = args.optBoolean("pin", false)
                val targetTitle: String
                val targetArtist: String
                if (titleArg.isNotBlank()) {
                    targetTitle = titleArg
                    targetArtist = ""
                } else {
                    val userTop = allSingerStats.value.firstOrNull { it.username.equals(user, true) }
                    val userPl = allPersonalPlaylists.value.firstOrNull { it.username.equals(user, true) }
                    targetTitle = userTop?.title ?: userPl?.title ?: return "未找到 $user 的常唱歌单记录"
                    targetArtist = userTop?.artist ?: userPl?.artist ?: ""
                }
                val res = repository.quickOrderByNameFromOpenList(targetTitle, targetArtist, user, pin)
                res.fold(
                    onSuccess = { q -> "已从常唱歌单为 $user 匹配点播《${q.title}》" },
                    onFailure = { e -> "常唱歌单点播失败：${e.message}" }
                )
            }
            "manage_repertoire" -> {
                val sub = args.optString("action", "list").lowercase()
                val user = args.optString("username", "").ifBlank { settings.value.defaultUsername }
                val titleArg = args.optString("title", "").trim()
                val artistArg = args.optString("artist", "").trim()
                val itemId = args.optLong("item_id", -1L)
                val pin = args.optBoolean("pin", false)
                when (sub) {
                    "list" -> {
                        val stats = allSingerStats.value.filter { !args.has("username") || it.username.equals(user, true) }
                        val personal = allPersonalPlaylists.value.filter { !args.has("username") || it.username.equals(user, true) }
                        val sText = if (stats.isEmpty()) "无历史演唱统计" else stats.take(8).joinToString("\n") { "- [${it.username}] 《${it.title}》 - ${it.artist} (${it.singCount}次)" }
                        val pText = if (personal.isEmpty()) "无个人常唱歌单" else personal.take(10).joinToString("\n") { "- [id=${it.id}][${it.username}] 《${it.title}》${if (it.artist.isNotBlank()) " - ${it.artist}" else ""}" }
                        "历史高频唱榜：\n$sText\n个人收藏歌单：\n$pText"
                    }
                    "add" -> {
                        if (titleArg.isBlank()) return "添加到个人歌单缺少 title"
                        repository.addPersonalPlaylistItem(user, titleArg, artistArg)
                        "已添加《$titleArg》到 $user 的个人常唱歌单"
                    }
                    "delete" -> {
                        val target = when {
                            itemId > 0L -> allPersonalPlaylists.value.firstOrNull { it.id == itemId }
                            titleArg.isNotBlank() -> allPersonalPlaylists.value.firstOrNull {
                                it.username.equals(user, true) && it.title.contains(titleArg, true)
                            } ?: allPersonalPlaylists.value.firstOrNull { it.title.contains(titleArg, true) }
                            else -> null
                        } ?: return "未找到要删除的个人歌单曲目"
                        repository.deletePersonalPlaylistItem(target.id)
                        "已从 ${target.username} 个人歌单删除《${target.title}》"
                    }
                    "quick_order" -> {
                        val targetTitle: String
                        val targetArtist: String
                        if (titleArg.isNotBlank()) {
                            targetTitle = titleArg
                            targetArtist = artistArg
                        } else {
                            val userTop = allSingerStats.value.firstOrNull { it.username.equals(user, true) }
                            val userPl = allPersonalPlaylists.value.firstOrNull { it.username.equals(user, true) }
                            targetTitle = userTop?.title ?: userPl?.title ?: return "未找到 $user 的常唱歌单记录"
                            targetArtist = userTop?.artist ?: userPl?.artist ?: ""
                        }
                        repository.quickOrderByNameFromOpenList(targetTitle, targetArtist, user, pin).fold(
                            onSuccess = { q -> "已从常唱歌单为 $user 点播《${q.title}》" },
                            onFailure = { e -> "常唱歌单点播失败：${e.message}" }
                        )
                    }
                    else -> "未知歌单管理操作：$sub"
                }
            }
            "music_control" -> {
                when (args.optString("action", "").lowercase()) {
                    "play_pause" -> { withContext(Dispatchers.Main.immediate) { toggleMusicOrActivePlayPause() }; "已切换播放/暂停" }
                    "next" -> { withContext(Dispatchers.Main.immediate) { playNextMusicTrack() }; "已切到下一首" }
                    "previous" -> { withContext(Dispatchers.Main.immediate) { playPreviousMusicTrack() }; "已切到上一首" }
                    "cycle_play_mode" -> {
                        withContext(Dispatchers.Main.immediate) { cycleMusicPlayMode() }
                        "播放模式已切换为：${_musicState.value.playMode.label}"
                    }
                    "section_all", "section_albums" -> { selectMusicLibrarySection(MusicLibrarySection.ALBUMS); "媒体库分栏已切至：专辑" }
                    "section_artists" -> { selectMusicLibrarySection(MusicLibrarySection.ARTISTS); "媒体库分栏已切至：歌手" }
                    "section_playlists" -> { selectMusicLibrarySection(MusicLibrarySection.PLAYLISTS); "媒体库分栏已切至：歌单" }
                    "section_favorites" -> { selectMusicLibrarySection(MusicLibrarySection.FAVORITES); "媒体库分栏已切至：喜欢" }
                    "layout_grid" -> { setMusicLibraryDisplayLayout(MusicLibraryDisplayLayout.GRID); "歌手/专辑已切换为方块网格视图" }
                    "layout_list" -> { setMusicLibraryDisplayLayout(MusicLibraryDisplayLayout.LIST); "歌手/专辑已切换为列表视图" }
                    "toggle_layout" -> {
                        toggleMusicLibraryDisplayLayout()
                        "歌手/专辑视图已切换为：${_musicState.value.libraryDisplayLayout.label}"
                    }
                    "roam" -> {
                        val cfg = settings.value.jellyfinConfig
                        if (!cfg.isConfigured) return "尚未配置 Jellyfin 服务，无法开启私人漫游"
                        val seed = _musicState.value.currentTrack
                            ?: _musicState.value.dailyPicks.firstOrNull()
                            ?: _musicState.value.tracks.firstOrNull()
                            ?: return "当前媒体库暂无可用于漫游的种子曲目"
                        val mixRes = jellyfinClient.fetchInstantMix(cfg, seed.id, limit = 25)
                        mixRes.fold(
                            onSuccess = { mix ->
                                val list = if (mix.isEmpty()) _musicState.value.dailyPicks else mix
                                if (list.isEmpty()) "未能生成相似推荐"
                                else {
                                    playJellyfinTrack(list.first(), list)
                                    "已根据《${seed.title}》开启私人漫游（${list.size}首），正在播放：《${list.first().title}》"
                                }
                            },
                            onFailure = { err -> "私人漫游失败：${err.message}" }
                        )
                    }
                    "refresh_library" -> { loadJellyfinLibrary(); "正在刷新 Jellyfin 媒体库" }
                    else -> "未知音乐控制操作"
                }
            }
            "playback_control" -> {
                val isMusic = settings.value.appMode == AppMode.MUSIC
                withContext(Dispatchers.Main.immediate) {
                    when (args.optString("action", "").lowercase()) {
                        "play" -> { playerController.play(); "继续播放" }
                        "pause" -> { playerController.pause(); "已暂停" }
                        "toggle" -> { toggleMusicOrActivePlayPause(); "切换播放/暂停" }
                        "next" -> {
                            if (isMusic) playNextMusicTrack() else skipToNextSong()
                            "已切到下一首"
                        }
                        "previous" -> {
                            if (isMusic) playPreviousMusicTrack() else playerController.replay()
                            if (isMusic) "已切到上一首" else "重唱本首"
                        }
                        "replay" -> { playerController.replay(); "重唱本首" }
                        "repeat_one" -> if (playerController.toggleRepeatOne()) "已开启单曲循环" else "已关闭单曲循环"
                        "toggle_vocal" -> {
                            if (isMusic) {
                                cycleMusicPlayMode()
                                "音乐播放模式：${_musicState.value.playMode.label}"
                            } else {
                                playerController.toggleVocalAccompaniment()
                            }
                        }
                        "fullscreen" -> { setStageFullscreen(true); if (isMusic) "展开全屏播放页" else "进入全屏舞台" }
                        "exit_fullscreen" -> { setStageFullscreen(false); if (isMusic) "收起全屏播放页" else "退出全屏舞台" }
                        "mini_stage" -> { setStageCollapsed(true); "收起为迷你播放条" }
                        "expand_stage" -> { setStageCollapsed(false); "展开播放器" }
                        "resize_cycle" -> "画面模式切换为：${playerController.cycleVideoResizeMode().label}"
                        "volume_up" -> { playerController.adjustVolume(0.15f); "调高音量" }
                        "volume_down" -> { playerController.adjustVolume(-0.15f); "调低音量" }
                        "mute" -> { playerController.setVolume(0f); "已静音" }
                        else -> "未知播放指令"
                    }
                }
            }
            "seek" -> {
                val sec = args.optLong("seconds", 0L)
                withContext(Dispatchers.Main.immediate) { playerController.seekTo(sec * 1000L) }
                "跳转进度至 ${sec} 秒"
            }
            "queue_control" -> {
                val sub = args.optString("action", "list").lowercase()
                val idx = args.optInt("index", 1) - 1
                if (settings.value.appMode == AppMode.MUSIC) {
                    val q = _musicState.value.queue
                    when (sub) {
                        "list" -> if (q.isEmpty()) "音乐播放列表为空" else q.take(15).mapIndexed { i, t ->
                            "${i + 1}. 《${t.title}》 - ${t.artist}${if (i == _musicState.value.currentIndex) " [正在播放]" else ""}"
                        }.joinToString("\n")
                        "play_index" -> {
                            val target = q.getOrNull(idx) ?: return "播放列表不存在第 ${idx + 1} 首"
                            withContext(Dispatchers.Main.immediate) { playMusicQueueIndex(idx) }
                            "已切到播放列表第 ${idx + 1} 首：《${target.title}》"
                        }
                        "remove" -> {
                            val target = q.getOrNull(idx) ?: return "播放列表不存在第 ${idx + 1} 首"
                            withContext(Dispatchers.Main.immediate) { removeMusicQueueIndex(idx) }
                            "已从音乐播放列表移除：《${target.title}》"
                        }
                        "clear" -> {
                            withContext(Dispatchers.Main.immediate) { clearMusicQueue() }
                            "已清空音乐播放列表"
                        }
                        "cycle_mode" -> {
                            withContext(Dispatchers.Main.immediate) { cycleMusicPlayMode() }
                            "音乐播放模式切换为：${_musicState.value.playMode.label}"
                        }
                        else -> "未知音乐队列操作：$sub"
                    }
                } else {
                    val q = activeQueue.value
                    val target = q.getOrNull(idx)
                    when (sub) {
                        "list" -> if (q.isEmpty()) "KTV 排麦队列为空" else q.take(15).mapIndexed { i, item ->
                            "${i + 1}. 《${item.title}》(${item.orderedBy} · 第${item.roundIndex}轮${if (item.isPinned) ",置顶" else ""})"
                        }.joinToString("\n")
                        "pin_top" -> if (target != null) { repository.pinQueueItem(target.id); "已置顶插播《${target.title}》" } else "未找到第 ${idx + 1} 项"
                        "remove" -> if (target != null) { repository.removeQueueItem(target.id); "已移除《${target.title}》" } else "未找到第 ${idx + 1} 项"
                        "clear" -> {
                            repository.clearQueue()
                            withContext(Dispatchers.Main.immediate) { playerController.stopAndClear() }
                            "已清空 KTV 队列"
                        }
                        else -> "未知 KTV 队列操作：$sub"
                    }
                }
            }
            "set_fair_round_robin" -> {
                val enabled = args.optBoolean("enabled", true)
                repository.toggleFairRoundRobin(enabled)
                if (enabled) "已开启一人一首公平轮唱" else "已关闭一人一首模式"
            }
            "search_mount_subtitle" -> {
                val song = currentStageSong.value ?: return "当前没有正在播放或等待的歌曲"
                val sub = args.optString("action", "mount").lowercase()
                if (sub == "remove") {
                    repository.removeSubtitle(song.id)
                    lastLoadedSubtitleKey = null
                    _currentSubtitleCues.value = emptyList()
                    return "已卸载《${song.title}》的当前字幕"
                }
                val q = args.optString("query", "").ifBlank { song.title }
                val autoMount = args.optBoolean("auto_mount_first", true) && sub != "open_sheet"
                val candidates = repository.searchSubtitlesForSong(song, q)
                if (candidates.isEmpty()) {
                    "未搜到《$q》的可用字幕"
                } else if (autoMount) {
                    val first = candidates.first()
                    repository.mountSubtitleCandidate(song.id, first)
                    lastLoadedSubtitleKey = null
                    "已自动挂载字幕：${first.title} (${first.sourceType.label})"
                } else {
                    openSubtitleSheet(song.id)
                    "已打开字幕面板，找到 ${candidates.size} 条结果"
                }
            }
            "adjust_subtitle_offset" -> {
                val delta = args.optLong("delta_ms", 0L)
                adjustCurrentSubtitleOffset(delta)
                "字幕偏移调整 ${delta}ms"
            }
            "manage_lan_server" -> {
                val sub = args.optString("action", "status").lowercase()
                when (sub) {
                    "status" -> {
                        val st = lanStatus.value
                        if (st.isRunning) "局域网点歌台运行中：${st.url}（端口=${st.port}，密码保护=${st.passcodeRequired}，访客=${st.activeGuestCount}）"
                        else "局域网点歌台未启动（配置端口=${settings.value.lanServerPort}）"
                    }
                    "start" -> {
                        val port = args.optInt("port", settings.value.lanServerPort)
                        startLanServer(port)
                        val st = lanStatus.value
                        "已启动局域网点歌台：${st.url.ifBlank { "端口 $port" }}"
                    }
                    "stop" -> {
                        stopLanServer()
                        "已停止局域网扫码点歌服务"
                    }
                    "save" -> {
                        val st = settings.value
                        val port = args.optInt("port", st.lanServerPort).coerceIn(1024, 65535)
                        val pass = if (args.has("passcode")) args.optString("passcode", "") else st.lanRoomPasscode
                        val auto = args.optBoolean("auto_start", st.lanAutoStart)
                        settingsStore.updateLanSettings(port, pass, auto)
                        if (lanStatus.value.isRunning) lanServer.start(port)
                        "已保存局域网设置：端口=$port, 口令=${if (pass.isBlank()) "无" else "已设"}, 自启=$auto"
                    }
                    "open_qr" -> { setShowLanQrDialog(true); "已打开局域网扫码点歌二维码" }
                    "close_qr" -> { setShowLanQrDialog(false); "已关闭扫码弹窗" }
                    else -> "未知局域网服务指令：$sub"
                }
            }
            "toggle_lan_qr" -> {
                val open = args.optBoolean("open", true)
                setShowLanQrDialog(open)
                if (open) "已打开局域网扫码点歌二维码" else "已关闭扫码弹窗"
            }
            "set_username" -> {
                val name = args.optString("username", "").trim()
                if (name.isNotBlank()) {
                    updateDefaultUsername(name)
                    "切换点歌人为：$name"
                } else "缺少用户名"
            }
            "manage_cache" -> {
                val sub = args.optString("action", "list").lowercase()
                val songId = args.optLong("song_id", -1L)
                val titleArg = args.optString("title", "").trim()
                val target = when {
                    songId > 0L -> cachedSongs.value.firstOrNull { it.id == songId }
                    titleArg.isNotBlank() -> cachedSongs.value.firstOrNull { it.title.contains(titleArg, true) }
                    else -> null
                }
                when (sub) {
                    "list" -> {
                        val all = cachedSongs.value
                        if (all.isEmpty()) "本地暂无缓存歌曲"
                        else "本地缓存共 ${all.size} 首：\n" + all.take(15).joinToString("\n") {
                            "- [id=${it.id}] 《${it.title}》(${it.downloadStatus} ${it.downloadProgress}%${if (!it.errorMessage.isNullOrBlank()) ", 错误=${it.errorMessage}" else ""})"
                        }
                    }
                    "retry" -> {
                        val s = target ?: cachedSongs.value.firstOrNull { it.downloadStatus == DownloadStatus.FAILED.name }
                            ?: return "未找到需要重试下载的缓存曲目"
                        repository.retryDownload(s.id)
                        "已将《${s.title}》重新加入下载队列"
                    }
                    "delete" -> {
                        val s = target ?: return "未找到要删除的本地缓存曲目"
                        repository.deleteCachedSongFiles(s.id)
                        "已删除《${s.title}》的本地视频与字幕缓存"
                    }
                    "clear_all" -> {
                        withContext(Dispatchers.Main.immediate) { playerController.stopAndClear() }
                        val count = repository.clearAllCache()
                        "已清理全部 $count 首曲目的本地缓存"
                    }
                    else -> "未知缓存管理操作：$sub"
                }
            }
            "clear_cache" -> {
                withContext(Dispatchers.Main.immediate) { playerController.stopAndClear() }
                val count = repository.clearAllCache()
                "已执行本地缓存清理（清理 $count 首）"
            }
            "ui_click" -> {
                val nodeId = args.optString("node_id", "")
                withContext(Dispatchers.Main.immediate) {
                    aiUiRegistry.performClick(nodeId).fold(
                        onSuccess = { it },
                        onFailure = { it.message ?: "点击失败" }
                    )
                }
            }
            "ui_input" -> {
                val nodeId = args.optString("node_id", "")
                val textVal = args.optString("text", "")
                withContext(Dispatchers.Main.immediate) {
                    aiUiRegistry.performInput(nodeId, textVal).fold(
                        onSuccess = { it },
                        onFailure = { it.message ?: "输入失败" }
                    )
                }
            }
            else -> "已忽略未知指令：${action.tool}"
        }
    }

    override fun onCleared() {
        schedulePersistSession(immediate = true)
        super.onCleared()
        libraryLoadJob?.cancel()
        cancelDrillDownAndPaginationJobs()
        chartDetailLoadJob?.cancel()
        audiobookSegmentJob?.cancel()
        audiobookSearchJob?.cancel()
        audiobookQueueBuildJob?.cancel()
        globalMusicSearchJob?.cancel()
        externalMusicSearchJob?.cancel()
        replaceSourceSearchJob?.cancel()
        sourcePreviewObserverJob?.cancel()
        stopSourcePreviewIfActive()
        autoResolvedReplaceTaskIds.clear()
        completedReplaceTaskIds.clear()
        searchSuggestionJob?.cancel()
        musicLyricsJob?.cancel()
        musicSleepTimerJob?.cancel()
        cancelAllChartImportPolls()
        cancelActiveAiPipeline()
        libraryCatalogCache.clear()
        collectionDetailCache.clear()
        chartDetailCache.clear()
        _lanQrBitmap.value = null
        lanServer.stop()
        voiceEngine.release()
        // Keep shared ExoPlayer alive if music is actively playing in background via MusicPlaybackService
        if (!playerController.exoPlayer.isPlaying && !playerController.exoPlayer.playWhenReady) {
            dynamicIslandBridge.release()
            PlaybackRuntimeHolder.releaseSessionConnectionIfIdle()
        }
    }
}
