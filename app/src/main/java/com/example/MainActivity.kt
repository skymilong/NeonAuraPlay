package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.LocalAiUiRegistry
import com.example.data.model.AppMode
import com.example.data.model.AppTab
import com.example.data.model.JellyfinTrack
import com.example.data.model.RemoteMediaItem
import com.example.data.model.VideoSourceTab
import com.example.data.model.VideoSubMode
import com.example.player.MusicPlaybackService
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.DockedMiniPlayerBar
import com.example.ui.components.LanQrDialog
import com.example.ui.components.LibraryPickerDialog
import com.example.ui.components.MusicFullscreenStage
import com.example.ui.components.MusicTimerAndSpeedDialog
import com.example.ui.components.QuickSearchDialog
import com.example.ui.components.SubtitleMountDialog
import com.example.ui.components.VideoFullscreenStage
import com.example.ui.components.VideoSubModeTogglePill
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.CacheScreen
import com.example.ui.screens.CinemaQueueAndHistoryScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.JellyfinMusicScreen
import com.example.ui.screens.MusicDiscoverScreen
import com.example.ui.screens.MusicQueueScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SingersScreen
import com.example.ui.screens.VideoHubScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonKtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.StylePackManager
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.KtvViewModel
import com.example.viewmodel.MusicLibrarySection
import com.example.viewmodel.attachLocalSubtitleToCurrentVideo
import com.example.viewmodel.cacheCurrentOpenListVideo
import com.example.viewmodel.cacheOpenListVideoOffline
import com.example.viewmodel.closeJellyfinSeries
import com.example.viewmodel.deleteLocalVideo
import com.example.viewmodel.deleteWatchHistoryItem
import com.example.viewmodel.dismissResumeNotice
import com.example.viewmodel.importLocalVideoFolder
import com.example.viewmodel.importLocalVideos
import com.example.viewmodel.loadJellyfinVideoHub
import com.example.viewmodel.openJellyfinSeries
import com.example.viewmodel.playCinemaPlaylistIndex
import com.example.viewmodel.playFromWatchHistory
import com.example.viewmodel.playJellyfinVideo
import com.example.viewmodel.playLocalVideo
import com.example.viewmodel.playNextCinemaVideo
import com.example.viewmodel.playOpenListVideoCinema
import com.example.viewmodel.playPreviousCinemaVideo
import com.example.viewmodel.restartCurrentVideoFromBeginning
import com.example.viewmodel.selectJellyfinSeason
import com.example.viewmodel.selectJellyfinVideoLibrary
import com.example.viewmodel.selectVideoSourceTab
import com.example.viewmodel.setVideoAutoResume
import com.example.viewmodel.setVideoPlaybackSpeed
import com.example.viewmodel.streamCurrentKtvSongNow
import com.example.viewmodel.switchVideoSubMode
import com.example.viewmodel.updateJellyfinVideoSearchQuery
import com.example.viewmodel.updateLocalVideoSearchQuery
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class MainActivity : ComponentActivity() {
    private val _remoteVoiceBargeInEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val remoteVoiceBargeInEvents: SharedFlow<Unit> = _remoteVoiceBargeInEvents.asSharedFlow()

    private val _openMusicStageEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val openMusicStageEvents: SharedFlow<Unit> = _openMusicStageEvents.asSharedFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra(MusicPlaybackService.EXTRA_OPEN_MUSIC_STAGE, false) == true) {
            _openMusicStageEvents.tryEmit(Unit)
        }
        setContent {
            NeonKtvApp(
                remoteVoiceBargeInEvents = remoteVoiceBargeInEvents,
                openMusicStageEvents = openMusicStageEvents,
                onApplySystemBarTheme = { isDark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                        }
                    )
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(MusicPlaybackService.EXTRA_OPEN_MUSIC_STAGE, false)) {
            _openMusicStageEvents.tryEmit(Unit)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOICE_ASSIST,
            KeyEvent.KEYCODE_SEARCH,
            KeyEvent.KEYCODE_ASSIST -> {
                _remoteVoiceBargeInEvents.tryEmit(Unit)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }
}

@Composable
fun NeonKtvApp(
    viewModel: KtvViewModel = viewModel(),
    remoteVoiceBargeInEvents: SharedFlow<Unit>? = null,
    openMusicStageEvents: SharedFlow<Unit>? = null,
    onApplySystemBarTheme: (Boolean) -> Unit = {}
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val customStylePacks = remember(settings.customStylePacksJson) {
        StylePackManager.parseCustomPacksList(settings.customStylePacksJson)
    }

    NeonKtvTheme(
        appearanceMode = settings.themeAppearanceMode,
        stylePackId = settings.activeStylePackId,
        customStylePacks = customStylePacks
    ) {
        val tokens = KtvTheme.tokens
        LaunchedEffect(tokens.isDark) {
            onApplySystemBarTheme(tokens.isDark)
        }

        NeonKtvAppContent(
            viewModel = viewModel,
            remoteVoiceBargeInEvents = remoteVoiceBargeInEvents,
            openMusicStageEvents = openMusicStageEvents
        )
    }
}

@Composable
private fun NeonKtvAppContent(
    viewModel: KtvViewModel,
    remoteVoiceBargeInEvents: SharedFlow<Unit>?,
    openMusicStageEvents: SharedFlow<Unit>? = null
) {
    val context = LocalContext.current
    val tokens = KtvTheme.tokens
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val cachedSongs by viewModel.cachedSongs.collectAsStateWithLifecycle()
    val activeQueue by viewModel.activeQueue.collectAsStateWithLifecycle()
    val singerSummaries by viewModel.singerSummaries.collectAsStateWithLifecycle()
    val allSingerStats by viewModel.allSingerStats.collectAsStateWithLifecycle()
    val allPersonalPlaylists by viewModel.allPersonalPlaylists.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val lanStatus by viewModel.lanStatus.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
    val currentQueueItem by viewModel.currentQueueItem.collectAsStateWithLifecycle()
    val currentStageSong by viewModel.currentStageSong.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isStageFullscreen by viewModel.isStageFullscreen.collectAsStateWithLifecycle()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val indexStatus by viewModel.indexStatus.collectAsStateWithLifecycle()
    val discoverState by viewModel.discoverState.collectAsStateWithLifecycle()
    val musicState by viewModel.musicState.collectAsStateWithLifecycle()
    val videoHubState by viewModel.videoHubState.collectAsStateWithLifecycle()
    val localVideos by viewModel.localVideos.collectAsStateWithLifecycle()
    val videoWatchHistory by viewModel.videoWatchHistory.collectAsStateWithLifecycle()
    val subtitleSheet by viewModel.subtitleSheet.collectAsStateWithLifecycle()
    val subtitleCues by viewModel.currentSubtitleCues.collectAsStateWithLifecycle()
    val showLanQrDialog by viewModel.showLanQrDialog.collectAsStateWithLifecycle()
    val lanQrBitmap by viewModel.lanQrBitmap.collectAsStateWithLifecycle()
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val serverTestResult by viewModel.serverTestResult.collectAsStateWithLifecycle()
    val aiTestStatus by viewModel.aiTestStatus.collectAsStateWithLifecycle()
    val aiActionBanner by viewModel.aiUiRegistry.lastActionBanner.collectAsStateWithLifecycle()

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var addToPlaylistTargetTrack by remember { mutableStateOf<JellyfinTrack?>(null) }
    var showMusicTimerDialog by remember { mutableStateOf(false) }
    var showLibraryPickerDialog by remember { mutableStateOf(false) }
    var showQuickSearchDialog by remember { mutableStateOf(false) }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            viewModel.onVoiceOrbClick(hasAudioPermission = true)
        } else {
            viewModel.showToast("未授予麦克风权限，已切换至 AI 对话页面")
            viewModel.setShowAiConsole(true)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    BackHandler(enabled = isStageFullscreen || selectedTab != AppTab.DISCOVER) {
        if (isStageFullscreen) {
            viewModel.setStageFullscreen(false)
        } else {
            viewModel.selectTab(AppTab.DISCOVER)
        }
    }

    val activeServer = remember(servers) { servers.firstOrNull { it.isActive } ?: servers.firstOrNull() }
    val subtitleTargetSong = remember(subtitleSheet.targetSongId, cachedSongs, currentStageSong) {
        subtitleSheet.targetSongId?.let { id -> cachedSongs.firstOrNull { it.id == id } } ?: currentStageSong
    }

    val triggerVoiceInput: () -> Unit = {
        if (hasAudioPermission) {
            viewModel.onVoiceOrbClick(true)
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val toggleWakeStandbyAction: () -> Unit = {
        if (hasAudioPermission) {
            viewModel.toggleWakeStandby(true)
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var requestedNotificationPermOnce by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Media playback continues seamlessly regardless of grant status */ }

    LaunchedEffect(playerState.isPlaying, settings.appMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            playerState.isPlaying &&
            settings.appMode == AppMode.MUSIC &&
            !requestedNotificationPermOnce
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestedNotificationPermOnce = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(remoteVoiceBargeInEvents) {
        remoteVoiceBargeInEvents?.collect { triggerVoiceInput() }
    }

    LaunchedEffect(openMusicStageEvents) {
        openMusicStageEvents?.collect {
            if (settings.appMode == AppMode.MUSIC && musicState.currentTrack != null) {
                viewModel.setStageFullscreen(true)
            }
        }
    }

    val appMode = settings.appMode
    val videoSubMode = settings.videoSubMode
    val isVideoCinema = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA
    val isVideoKtv = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV
    val brandTitle = when {
        appMode == AppMode.MUSIC -> settings.jellyfinConfig.effectiveUserDisplayName.ifBlank { "云乐 Music" }
        isVideoKtv -> "NeonKTV"
        else -> "NeonPlay"
    }
    val hasActiveMusicTimer = musicState.sleepTimerRemainingSec > 0 || settings.musicPlaybackSchedule.hasActiveRule
    // Primary mode-exclusive navigation tabs ONLY (Settings is accessed from top bar / sidebar)
    val wideSidebarTabs = remember(appMode, videoSubMode) {
        when {
            appMode == AppMode.MUSIC -> listOf(AppTab.DISCOVER, AppTab.MUSIC_LIBRARY, AppTab.QUEUE, AppTab.AI_AGENT)
            videoSubMode == VideoSubMode.KTV -> listOf(AppTab.DISCOVER, AppTab.QUEUE, AppTab.SINGERS, AppTab.CACHE, AppTab.AI_AGENT)
            else -> listOf(AppTab.DISCOVER, AppTab.QUEUE, AppTab.CACHE, AppTab.AI_AGENT)
        }
    }
    val compactBottomTabs = remember(appMode, videoSubMode) {
        when {
            appMode == AppMode.MUSIC -> listOf(AppTab.DISCOVER, AppTab.MUSIC_LIBRARY, AppTab.QUEUE, AppTab.AI_AGENT)
            videoSubMode == VideoSubMode.KTV -> listOf(AppTab.DISCOVER, AppTab.QUEUE, AppTab.SINGERS, AppTab.CACHE)
            else -> listOf(AppTab.DISCOVER, AppTab.QUEUE, AppTab.CACHE, AppTab.AI_AGENT)
        }
    }
    val queueBadgeCount = when {
        appMode == AppMode.MUSIC -> musicState.queue.size
        isVideoKtv -> activeQueue.size
        else -> videoHubState.activePlaylist.size
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, settings.uiScale) {
        val factor = settings.uiScale.coerceIn(0.70f, 1.08f)
        Density(
            density = baseDensity.density * factor,
            fontScale = baseDensity.fontScale * factor
        )
    }

    CompositionLocalProvider(
        LocalAiUiRegistry provides viewModel.aiUiRegistry,
        LocalDensity provides scaledDensity
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
        ) {
            if (isStageFullscreen) {
                if (appMode == AppMode.VIDEO) {
                    VideoFullscreenStage(
                        exoPlayer = viewModel.playerController.exoPlayer,
                        videoSubMode = videoSubMode,
                        playerState = playerState,
                        videoHubState = videoHubState,
                        currentQueueItem = currentQueueItem,
                        currentSong = currentStageSong,
                        activeQueue = activeQueue,
                        discoverItems = discoverState.items,
                        quickSearchQuery = discoverState.searchQuery,
                        lanStatus = lanStatus,
                        subtitleCues = subtitleCues,
                        subtitleFontSizeSp = settings.subtitleFontSizeSp,
                        voiceStatus = voiceStatus,
                        onSwitchVideoSubMode = { viewModel.switchVideoSubMode(it) },
                        onExitFullscreen = { viewModel.setStageFullscreen(false) },
                        onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                        onSkipNext = {
                            if (videoSubMode == VideoSubMode.KTV) viewModel.skipToNextSong()
                            else viewModel.playNextCinemaVideo()
                        },
                        onSkipPrevious = { viewModel.playPreviousCinemaVideo() },
                        onReplay = { viewModel.playerController.replay() },
                        onToggleRepeatOne = {
                            val on = viewModel.playerController.toggleRepeatOne()
                            viewModel.showToast(if (on) "已开启单曲循环" else "已关闭单曲循环")
                        },
                        onToggleVocal = { viewModel.showToast(viewModel.playerController.toggleVocalAccompaniment()) },
                        onCycleResizeMode = {
                            val mode = viewModel.playerController.cycleVideoResizeMode()
                            viewModel.showToast("画面缩放：${mode.label}")
                        },
                        onSetPlaybackSpeed = { viewModel.setVideoPlaybackSpeed(it) },
                        onSelectAudioTrack = { track ->
                            val ok = viewModel.playerController.selectAudioTrack(track)
                            viewModel.showToast(if (ok) "已切换音轨：${track.label}" else "当前设备不支持该音轨：${track.label}")
                        },
                        onSelectSubtitleTrack = { sub ->
                            viewModel.showToast(viewModel.playerController.selectSubtitleTrack(sub))
                        },
                        onOpenSubtitles = { viewModel.openSubtitleSheet() },
                        onAttachLocalSubtitleUri = { viewModel.attachLocalSubtitleToCurrentVideo(it) },
                        onCacheCurrentOpenListVideo = { viewModel.cacheCurrentOpenListVideo() },
                        onStreamKtvNow = { viewModel.streamCurrentKtvSongNow() },
                        onPlayCinemaPlaylistIndex = { viewModel.playCinemaPlaylistIndex(it) },
                        onRestartFromBeginning = { viewModel.restartCurrentVideoFromBeginning() },
                        onDismissResumeNotice = { viewModel.dismissResumeNotice() },
                        onSeek = { viewModel.playerController.seekTo(it) },
                        onRetryDownload = { viewModel.retrySongDownload(it) },
                        onQuickSearchChange = { viewModel.updateSearchQuery(it) },
                        onQuickOrderRemote = { item, pin -> viewModel.orderRemoteSong(item, pin) },
                        onPinQueueItem = { viewModel.pinQueueItem(it) },
                        onRemoveQueueItem = { viewModel.removeQueueItem(it) },
                        onOpenQr = { viewModel.setShowLanQrDialog(true) },
                        onVoiceClick = triggerVoiceInput,
                        onOpenAiConsole = { viewModel.setShowAiConsole(true) }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                    ) {
                        MusicFullscreenStage(
                            musicState = musicState,
                            playerState = playerState,
                            onExitFullscreen = { viewModel.setStageFullscreen(false) },
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onPrevious = { viewModel.playPreviousMusicTrack() },
                            onNext = { viewModel.playNextMusicTrack() },
                            onCyclePlayMode = { viewModel.cycleMusicPlayMode() },
                            onSeek = { viewModel.playerController.seekTo(it) },
                            onPlayQueueIndex = { viewModel.playMusicQueueIndex(it) },
                            onRemoveQueueIndex = { viewModel.removeMusicQueueIndex(it) },
                            onVoiceClick = triggerVoiceInput,
                            onToggleFavorite = { viewModel.toggleTrackFavorite(it) },
                            onStartInstantMix = { viewModel.startInstantMix() },
                            onAddTrackToPlaylist = { pl, tr -> viewModel.addTrackToJellyfinPlaylist(pl, tr) },
                            onCreatePlaylistAndAdd = { name, tr -> viewModel.createJellyfinPlaylist(name, tr) },
                            onSelectSleepTimer = { viewModel.setMusicSleepTimer(it) },
                            onSelectPlaybackSpeed = { viewModel.setMusicPlaybackSpeed(it) },
                            playbackSchedule = settings.musicPlaybackSchedule,
                            onSavePlaybackSchedule = { viewModel.saveMusicPlaybackSchedule(it) }
                        )
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWideLayout = (maxWidth >= 680.dp && maxWidth > maxHeight) ||
                        maxWidth >= 840.dp ||
                        settings.hdForceMode

                    val activeTabContent: @Composable (Modifier) -> Unit = { contentMod ->
                        when (selectedTab) {
                            AppTab.DISCOVER -> {
                                when {
                                    isVideoCinema -> VideoHubScreen(
                                        videoHubState = videoHubState,
                                        discoverState = discoverState,
                                        indexStatus = indexStatus,
                                        jellyfinConfig = settings.jellyfinConfig,
                                        activeOpenListServer = activeServer,
                                        cachedSongs = cachedSongs,
                                        localVideos = localVideos,
                                        watchHistory = videoWatchHistory,
                                        onSelectSource = { viewModel.selectVideoSourceTab(it) },
                                        onRefreshJellyfin = { viewModel.loadJellyfinVideoHub(force = true) },
                                        onSelectJellyfinLibrary = { viewModel.selectJellyfinVideoLibrary(it) },
                                        onJellyfinSearchChange = { viewModel.updateJellyfinVideoSearchQuery(it) },
                                        onPlayJellyfinVideo = { item, list -> viewModel.playJellyfinVideo(item, list) },
                                        onOpenJellyfinSeries = { viewModel.openJellyfinSeries(it) },
                                        onSelectJellyfinSeason = { viewModel.selectJellyfinSeason(it) },
                                        onCloseJellyfinSeries = { viewModel.closeJellyfinSeries() },
                                        onOpenListQueryChange = { viewModel.updateSearchQuery(it) },
                                        onOpenListSearchSubmit = { viewModel.searchOpenList() },
                                        onExitBrowseToSearch = { viewModel.exitBrowseModeToSearch() },
                                        onBrowseFolder = { viewModel.browseFolder(it) },
                                        onNavigateUp = { viewModel.navigateFolderUp() },
                                        onToggleOnlyCached = { viewModel.toggleOnlyCachedFilter(it) },
                                        onRebuildIndex = { viewModel.rebuildKtvIndex() },
                                        onStreamOpenListVideo = { item, list -> viewModel.playOpenListVideoCinema(item, list) },
                                        onCacheOpenListVideo = { viewModel.cacheOpenListVideoOffline(it) },
                                        onLocalSearchChange = { viewModel.updateLocalVideoSearchQuery(it) },
                                        onImportLocalUris = { viewModel.importLocalVideos(it) },
                                        onImportLocalFolder = { viewModel.importLocalVideoFolder(it) },
                                        onPlayLocalVideo = { video, list -> viewModel.playLocalVideo(video, list) },
                                        onDeleteLocalVideo = { viewModel.deleteLocalVideo(it) },
                                        onPlayWatchHistory = { viewModel.playFromWatchHistory(it) },
                                        onDeleteWatchHistory = { viewModel.deleteWatchHistoryItem(it) },
                                        onGoToSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                        modifier = contentMod
                                    )

                                    isVideoKtv -> DiscoverScreen(
                                        discoverState = discoverState,
                                        indexStatus = indexStatus,
                                        activeServer = activeServer,
                                        cachedSongs = cachedSongs,
                                        currentUsername = settings.defaultUsername,
                                        onQueryChange = { viewModel.updateSearchQuery(it) },
                                        onSearchSubmit = { viewModel.searchOpenList() },
                                        onExitBrowseToSearch = { viewModel.exitBrowseModeToSearch() },
                                        onBrowseFolder = { viewModel.browseFolder(it) },
                                        onNavigateUp = { viewModel.navigateFolderUp() },
                                        onToggleOnlyCached = { viewModel.toggleOnlyCachedFilter(it) },
                                        onRebuildIndex = { viewModel.rebuildKtvIndex() },
                                        onOrderRemote = { item, pin -> viewModel.orderRemoteSong(item, pin) },
                                        onOrderCached = { song, pin -> viewModel.orderCachedSong(song, pin) },
                                        onUpdateUsername = { viewModel.updateDefaultUsername(it) },
                                        onGoToSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                        modifier = contentMod
                                    )

                                    else -> MusicDiscoverScreen(
                                        musicState = musicState,
                                        jellyfinConfig = settings.jellyfinConfig,
                                        onSelectLibrary = { viewModel.selectJellyfinLibrary(it) },
                                        onRefreshLibrary = { viewModel.loadJellyfinLibrary() },
                                        onRefreshDaily = { viewModel.refreshDailyPicks() },
                                        onPlayTrack = { track, list ->
                                            if (musicState.currentTrack?.id == track.id) {
                                                viewModel.setStageFullscreen(true)
                                            } else {
                                                viewModel.playJellyfinTrack(track, list)
                                            }
                                        },
                                        onToggleFavorite = { viewModel.toggleTrackFavorite(it) },
                                        onStartInstantMix = { viewModel.startInstantMix() },
                                        onOpenPlaylist = { playlist ->
                                            viewModel.selectJellyfinPlaylist(playlist)
                                            viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                                        },
                                        onCreatePlaylist = { showCreatePlaylistDialog = true },
                                        onAddToPlaylist = { addToPlaylistTargetTrack = it },
                                        onOpenAlbum = { album ->
                                            viewModel.selectJellyfinAlbum(album)
                                            viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                                        },
                                        onOpenFavoritesTab = {
                                            viewModel.selectMusicLibrarySection(MusicLibrarySection.FAVORITES)
                                            viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                                        },
                                        onGoToSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                        modifier = contentMod
                                    )
                                }
                            }

                            AppTab.MUSIC_LIBRARY -> JellyfinMusicScreen(
                                musicState = musicState,
                                jellyfinConfig = settings.jellyfinConfig,
                                onSelectLibrary = { viewModel.selectJellyfinLibrary(it) },
                                onSelectSection = { viewModel.selectMusicLibrarySection(it) },
                                onToggleDisplayLayout = { viewModel.toggleMusicLibraryDisplayLayout() },
                                onSearchQueryChange = { viewModel.updateMusicSearchQuery(it) },
                                onOpenSearchPopup = { showQuickSearchDialog = true },
                                onRefreshLibrary = { viewModel.loadJellyfinLibrary() },
                                onSelectArtist = { viewModel.selectJellyfinArtist(it) },
                                onSelectAlbum = { viewModel.selectJellyfinAlbum(it) },
                                onSelectPlaylist = { viewModel.selectJellyfinPlaylist(it) },
                                onPlayTrack = { track, list ->
                                    if (musicState.currentTrack?.id == track.id) {
                                        viewModel.setStageFullscreen(true)
                                    } else {
                                        viewModel.playJellyfinTrack(track, list)
                                    }
                                },
                                onAddToQueue = { viewModel.addTrackToMusicQueue(it) },
                                onToggleFavorite = { viewModel.toggleTrackFavorite(it) },
                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                onAddToPlaylist = { addToPlaylistTargetTrack = it },
                                onRemoveFromPlaylist = { pl, track -> viewModel.removeTrackFromJellyfinPlaylist(pl, track) },
                                onDeletePlaylist = { viewModel.deleteJellyfinPlaylist(it) },
                                onGoToSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                modifier = contentMod
                            )

                            AppTab.QUEUE -> {
                                when {
                                    isVideoCinema -> CinemaQueueAndHistoryScreen(
                                        videoHubState = videoHubState,
                                        watchHistory = videoWatchHistory,
                                        onPlayPlaylistIndex = { viewModel.playCinemaPlaylistIndex(it) },
                                        onPlayWatchHistory = { viewModel.playFromWatchHistory(it) },
                                        onDeleteWatchHistory = { viewModel.deleteWatchHistoryItem(it) },
                                        modifier = contentMod
                                    )

                                    isVideoKtv -> QueueScreen(
                                        queue = activeQueue,
                                        cachedSongs = cachedSongs,
                                        fairRoundRobinEnabled = settings.fairRoundRobinEnabled,
                                        onToggleFairMode = { viewModel.toggleFairRoundRobin(it) },
                                        onPinItem = { viewModel.pinQueueItem(it) },
                                        onRemoveItem = { viewModel.removeQueueItem(it) },
                                        onClearQueue = { viewModel.clearQueue() },
                                        onRetryDownload = { viewModel.retrySongDownload(it) },
                                        modifier = contentMod
                                    )

                                    else -> MusicQueueScreen(
                                        musicState = musicState,
                                        onPlayIndex = { viewModel.playMusicQueueIndex(it) },
                                        onRemoveIndex = { viewModel.removeMusicQueueIndex(it) },
                                        onCyclePlayMode = { viewModel.cycleMusicPlayMode() },
                                        onClearQueue = { viewModel.clearMusicQueue() },
                                        modifier = contentMod
                                    )
                                }
                            }

                            AppTab.SINGERS -> SingersScreen(
                                singerSummaries = singerSummaries,
                                allStats = allSingerStats,
                                allPlaylists = allPersonalPlaylists,
                                defaultUsername = settings.defaultUsername,
                                onAddPersonalSong = { u, t, a -> viewModel.addPersonalSong(u, t, a) },
                                onImportBulk = { u, raw -> viewModel.importPersonalSongsBulk(u, raw) },
                                onDeletePersonalSong = { viewModel.deletePersonalSong(it) },
                                onQuickOrderFromOpenList = { t, a, u, pin ->
                                    viewModel.quickOrderFromRepertoire(t, a, u, pin)
                                },
                                modifier = contentMod
                            )

                            AppTab.CACHE -> CacheScreen(
                                cachedSongs = cachedSongs,
                                onOrderCached = { song, pin ->
                                    if (isVideoCinema) {
                                        val remote = RemoteMediaItem(
                                            serverId = song.serverId,
                                            remotePath = song.remotePath,
                                            name = song.fileName,
                                            isDirectory = false,
                                            sizeBytes = song.sizeBytes,
                                            title = song.title,
                                            artist = song.artist,
                                            parentPath = song.remotePath.substringBeforeLast('/', "/"),
                                            isVideo = true,
                                            isSubtitle = false
                                        )
                                        viewModel.playOpenListVideoCinema(remote)
                                    } else {
                                        viewModel.orderCachedSong(song, pin)
                                    }
                                },
                                onOpenSubtitles = { viewModel.openSubtitleSheet(it) },
                                onRetryDownload = { viewModel.retrySongDownload(it) },
                                onDeleteSong = { viewModel.deleteCachedSong(it) },
                                onClearAllCache = { viewModel.clearAllCache() },
                                modifier = contentMod
                            )

                            AppTab.AI_AGENT -> AiChatScreen(
                                voiceStatus = voiceStatus,
                                wakeWord = settings.aiConfig.wakeWord,
                                messages = aiMessages,
                                diagnosticLogs = diagnosticLogs,
                                onVoiceListenOrInterrupt = triggerVoiceInput,
                                onToggleWakeStandby = toggleWakeStandbyAction,
                                onInterruptStop = { viewModel.interruptAiNow() },
                                onSendTextCommand = { viewModel.submitAiCommand(it) },
                                onClearMessages = { viewModel.clearAiMessages() },
                                onClearLogs = { viewModel.clearDiagnosticLogs() },
                                onShowNotice = { viewModel.showToast(it) },
                                appMode = appMode,
                                videoSubMode = videoSubMode,
                                modifier = contentMod
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                servers = servers,
                                settings = settings,
                                lanStatus = lanStatus,
                                indexStatus = indexStatus,
                                serverTestResult = serverTestResult,
                                jellyfinTestStatus = musicState.testStatus,
                                isTestingJellyfin = musicState.isTesting,
                                aiTestStatus = aiTestStatus,
                                onSaveServer = { viewModel.saveServer(it) },
                                onSetActiveServer = { viewModel.setActiveServer(it) },
                                onDeleteServer = { viewModel.deleteServer(it) },
                                onTestServer = { viewModel.testServerConnection(it) },
                                onRebuildKtvIndex = { viewModel.rebuildKtvIndex() },
                                onTestAndSaveJellyfin = { viewModel.testAndSaveJellyfinConfig(it) },
                                onSaveAiConfig = { viewModel.saveAiConfig(it) },
                                onTestAiConfig = { viewModel.testAiConnection(it) },
                                onSaveLanSettings = { p, c, a -> viewModel.saveLanSettings(p, c, a) },
                                onToggleLanServer = { on -> if (on) viewModel.startLanServer() else viewModel.stopLanServer() },
                                onOpenLanQr = { viewModel.setShowLanQrDialog(true) },
                                onUpdateSubtitleFontSize = { viewModel.setSubtitleFontSize(it) },
                                onSetHdForceMode = { viewModel.setHdForceMode(it) },
                                onUpdateUiScale = { viewModel.setUiScale(it) },
                                onSelectAppearance = { viewModel.setThemeAppearanceMode(it) },
                                onSelectStylePack = { viewModel.selectStylePack(it) },
                                onImportStylePackJson = { viewModel.importStylePackJson(it) },
                                onDeleteCustomStylePack = { viewModel.deleteCustomStylePack(it) },
                                onRequestAiStyleDesign = { prompt ->
                                    viewModel.selectTab(AppTab.AI_AGENT)
                                    viewModel.submitAiCommand(prompt)
                                },
                                onSwitchAppMode = { viewModel.switchAppMode(it) },
                                onSwitchVideoSubMode = { viewModel.switchVideoSubMode(it) },
                                onSetVideoDefaultSpeed = { viewModel.setVideoPlaybackSpeed(it) },
                                onSetVideoAutoResume = { viewModel.setVideoAutoResume(it) },
                                onExportEncryptedConfig = { pwd -> viewModel.exportEncryptedConfig(pwd) },
                                onImportEncryptedConfig = { payload, pwd -> viewModel.importEncryptedConfig(payload, pwd) },
                                updateCheckState = updateCheckState,
                                onSaveGithubReleaseRepo = { viewModel.saveGithubReleaseRepo(it) },
                                onCheckForUpdates = { viewModel.checkForAppUpdates(it) },
                                onShowNotice = { viewModel.showToast(it) },
                                modifier = contentMod
                            )
                        }
                    }

                    val dockedMiniPlayer: @Composable () -> Unit = {
                        DockedMiniPlayerBar(
                            appMode = appMode,
                            videoSubMode = videoSubMode,
                            playerState = playerState,
                            currentVideo = videoHubState.currentVideo,
                            currentQueueItem = currentQueueItem,
                            currentSong = currentStageSong,
                            currentMusicTrack = musicState.currentTrack,
                            musicPlayMode = musicState.playMode,
                            voiceStatus = voiceStatus,
                            isWideScreen = isWideLayout,
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onSkipPreviousOrReplay = {
                                when {
                                    appMode == AppMode.MUSIC -> viewModel.playPreviousMusicTrack()
                                    isVideoCinema -> viewModel.playPreviousCinemaVideo()
                                    else -> viewModel.playerController.replay()
                                }
                            },
                            onSkipNext = {
                                when {
                                    appMode == AppMode.MUSIC -> viewModel.playNextMusicTrack()
                                    isVideoCinema -> viewModel.playNextCinemaVideo()
                                    else -> viewModel.skipToNextSong()
                                }
                            },
                            onToggleVocalOrPlayMode = {
                                if (appMode == AppMode.MUSIC) viewModel.cycleMusicPlayMode()
                                else viewModel.showToast(viewModel.playerController.toggleVocalAccompaniment())
                            },
                            onEnterFullscreen = { viewModel.setStageFullscreen(true) },
                            onOpenQr = { viewModel.setShowLanQrDialog(true) },
                            onVoiceClick = triggerVoiceInput,
                            onOpenAiConsole = { viewModel.selectTab(AppTab.AI_AGENT) }
                        )
                    }

                    val isSettingsOpen = selectedTab == AppTab.SETTINGS
                    val showMiniPlayerBar = selectedTab != AppTab.AI_AGENT && !isSettingsOpen

                    val isCompactHeight = maxHeight < 480.dp
                    val showLibraryPickerAction = when {
                        appMode == AppMode.MUSIC -> settings.jellyfinConfig.isConfigured
                        isVideoCinema -> videoHubState.activeSource == VideoSourceTab.JELLYFIN && settings.jellyfinConfig.isConfigured
                        else -> false
                    }
                    val activeLibraryLabel = when {
                        appMode == AppMode.MUSIC -> musicState.selectedLibrary?.name ?: "媒体库"
                        isVideoCinema -> videoHubState.jellyfinLibraries
                            .firstOrNull { it.id == videoHubState.selectedJellyfinLibraryId }?.name ?: "全部影视"
                        else -> ""
                    }
                    val activeSearchQuery = when {
                        appMode == AppMode.MUSIC -> musicState.searchQuery
                        isVideoCinema -> when (videoHubState.activeSource) {
                            VideoSourceTab.JELLYFIN -> videoHubState.jellyfinSearchQuery
                            VideoSourceTab.OPENLIST -> discoverState.searchQuery
                            VideoSourceTab.LOCAL -> videoHubState.localSearchQuery
                        }
                        else -> discoverState.searchQuery
                    }

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!isWideLayout && !isSettingsOpen) {
                                Column(modifier = Modifier.navigationBarsPadding()) {
                                    if (showMiniPlayerBar) {
                                        dockedMiniPlayer()
                                    }
                                    PlanBBottomNavBar(
                                        appMode = appMode,
                                        videoSubMode = videoSubMode,
                                        tabs = compactBottomTabs,
                                        selectedTab = selectedTab,
                                        queueCount = queueBadgeCount,
                                        onSelectTab = { viewModel.selectTab(it) }
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        if (isWideLayout) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .displayCutoutPadding()
                                    .padding(innerPadding)
                                    .testTag("hd_split_layout")
                            ) {
                                PlanBSidebarNav(
                                    brandTitle = brandTitle,
                                    appMode = appMode,
                                    videoSubMode = videoSubMode,
                                    isDark = tokens.isDark,
                                    compactHeight = isCompactHeight,
                                    tabs = wideSidebarTabs,
                                    selectedTab = selectedTab,
                                    queueCount = queueBadgeCount,
                                    lanRunning = lanStatus.isRunning,
                                    guestCount = lanStatus.activeGuestCount,
                                    hasActiveMusicTimer = hasActiveMusicTimer,
                                    showLibraryPicker = showLibraryPickerAction,
                                    activeLibraryLabel = activeLibraryLabel,
                                    hasActiveSearch = activeSearchQuery.isNotBlank(),
                                    onSelectTab = { viewModel.selectTab(it) },
                                    onSwitchVideoSubMode = { viewModel.switchVideoSubMode(it) },
                                    onOpenSearch = { showQuickSearchDialog = true },
                                    onOpenLibraryPicker = { showLibraryPickerDialog = true },
                                    onOpenQr = { viewModel.setShowLanQrDialog(true) },
                                    onOpenMusicTimer = { showMusicTimerDialog = true },
                                    onToggleDayNight = { viewModel.toggleLightDarkQuick() },
                                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) }
                                )

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        activeTabContent(Modifier.fillMaxSize())
                                    }
                                    if (showMiniPlayerBar) {
                                        dockedMiniPlayer()
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .then(if (isSettingsOpen) Modifier.navigationBarsPadding() else Modifier)
                                    .padding(innerPadding)
                            ) {
                                if (isSettingsOpen) {
                                    SettingsTopHeaderBar(
                                        appMode = appMode,
                                        videoSubMode = videoSubMode,
                                        onBack = { viewModel.selectTab(AppTab.DISCOVER) }
                                    )
                                } else {
                                    PlanBCompactTopBar(
                                        brandTitle = brandTitle,
                                        appMode = appMode,
                                        videoSubMode = videoSubMode,
                                        isDark = tokens.isDark,
                                        isAiSelected = selectedTab == AppTab.AI_AGENT,
                                        lanRunning = lanStatus.isRunning,
                                        hasActiveMusicTimer = hasActiveMusicTimer,
                                        showLibraryPicker = showLibraryPickerAction,
                                        activeLibraryLabel = activeLibraryLabel,
                                        hasActiveSearch = activeSearchQuery.isNotBlank(),
                                        onSwitchVideoSubMode = { viewModel.switchVideoSubMode(it) },
                                        onOpenSearch = { showQuickSearchDialog = true },
                                        onOpenLibraryPicker = { showLibraryPickerDialog = true },
                                        onOpenQr = { viewModel.setShowLanQrDialog(true) },
                                        onOpenMusicTimer = { showMusicTimerDialog = true },
                                        onOpenAiPage = {
                                            if (selectedTab == AppTab.AI_AGENT) {
                                                viewModel.selectTab(AppTab.DISCOVER)
                                            } else {
                                                viewModel.selectTab(AppTab.AI_AGENT)
                                            }
                                        },
                                        onToggleDayNight = { viewModel.toggleLightDarkQuick() },
                                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) }
                                    )
                                }
                                activeTabContent(Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                }
            }

            // Live AI UI Action Feedback Banner (clean neutral hairline border)
            if (!aiActionBanner.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ObsidianSurfaceElevated,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 12.dp)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(999.dp))
                        .testTag("ai_ui_action_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        Text(aiActionBanner!!, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
            }

            // Utility Dialogs (Subtitle & LAN QR only — AI is now a full-page workspace!)
            SubtitleMountDialog(
                sheetState = subtitleSheet,
                targetSong = subtitleTargetSong,
                onDismiss = { viewModel.closeSubtitleSheet() },
                onQueryChange = { viewModel.updateSubtitleSearchQuery(it) },
                onSearch = { viewModel.searchSubtitles() },
                onMountCandidate = { viewModel.mountSubtitle(it) },
                onAdjustOffset = { viewModel.adjustCurrentSubtitleOffset(it) },
                onRemoveSubtitle = { viewModel.removeCurrentSubtitle(it) }
            )

            LanQrDialog(
                isOpen = showLanQrDialog,
                lanStatus = lanStatus,
                qrBitmap = lanQrBitmap,
                onDismiss = { viewModel.setShowLanQrDialog(false) },
                onToggleServer = { on -> if (on) viewModel.startLanServer() else viewModel.stopLanServer() }
            )

            if (showCreatePlaylistDialog) {
                CreatePlaylistDialog(
                    onDismiss = { showCreatePlaylistDialog = false },
                    onConfirm = { name -> viewModel.createJellyfinPlaylist(name) }
                )
            }

            addToPlaylistTargetTrack?.let { targetTrack ->
                AddToPlaylistDialog(
                    track = targetTrack,
                    playlists = musicState.playlists,
                    onDismiss = { addToPlaylistTargetTrack = null },
                    onSelectPlaylist = { playlist -> viewModel.addTrackToJellyfinPlaylist(playlist, targetTrack) },
                    onCreateAndAdd = { name -> viewModel.createJellyfinPlaylist(name, targetTrack) }
                )
            }

            if (showMusicTimerDialog) {
                MusicTimerAndSpeedDialog(
                    sleepTimerRemainingSec = musicState.sleepTimerRemainingSec,
                    sleepTimerPresetMinutes = musicState.sleepTimerPresetMinutes,
                    playbackSpeed = musicState.playbackSpeed,
                    playbackSchedule = settings.musicPlaybackSchedule,
                    onSelectSleepTimer = { viewModel.setMusicSleepTimer(it) },
                    onSelectPlaybackSpeed = { viewModel.setMusicPlaybackSpeed(it) },
                    onSavePlaybackSchedule = { viewModel.saveMusicPlaybackSchedule(it) },
                    onDismiss = { showMusicTimerDialog = false }
                )
            }

            if (showLibraryPickerDialog) {
                if (appMode == AppMode.MUSIC) {
                    LibraryPickerDialog(
                        title = "切换媒体库",
                        subtitle = "选择当前浏览的 Jellyfin 音乐库或有声书库",
                        libraries = musicState.libraries.map { lib ->
                            com.example.ui.components.LibraryPickerOption(
                                id = lib.id,
                                name = lib.name,
                                collectionType = lib.collectionType,
                                isAudiobook = lib.isAudiobook,
                                isVideo = false
                            )
                        },
                        selectedLibraryId = musicState.selectedLibraryId,
                        allowAllOption = false,
                        isLoading = musicState.isLoading,
                        onSelectLibrary = { viewModel.selectJellyfinLibrary(it) },
                        onRefresh = { viewModel.loadJellyfinLibrary() },
                        onDismiss = { showLibraryPickerDialog = false }
                    )
                } else {
                    LibraryPickerDialog(
                        title = "切换影视媒体库",
                        subtitle = "选择当前浏览的 Jellyfin 电影或剧集库",
                        libraries = videoHubState.jellyfinLibraries.map { lib ->
                            com.example.ui.components.LibraryPickerOption(
                                id = lib.id,
                                name = lib.name,
                                collectionType = lib.collectionType,
                                isAudiobook = false,
                                isVideo = true
                            )
                        },
                        selectedLibraryId = videoHubState.selectedJellyfinLibraryId,
                        allowAllOption = true,
                        allOptionLabel = "全部影视库",
                        isLoading = videoHubState.isLoadingJellyfin,
                        onSelectLibrary = { viewModel.selectJellyfinVideoLibrary(it) },
                        onRefresh = { viewModel.loadJellyfinVideoHub(force = true) },
                        onDismiss = { showLibraryPickerDialog = false }
                    )
                }
            }

            if (showQuickSearchDialog) {
                val (dialogTitle, dialogHint, curQuery) = when {
                    appMode == AppMode.MUSIC -> Triple(
                        "搜索音乐与有声书",
                        "在「${musicState.selectedLibrary?.name ?: "媒体库"}」中搜索歌曲、歌手或专辑...",
                        musicState.searchQuery
                    )
                    isVideoCinema -> when (videoHubState.activeSource) {
                        VideoSourceTab.JELLYFIN -> Triple("搜索 Jellyfin 影视", "输入电影或剧集名称...", videoHubState.jellyfinSearchQuery)
                        VideoSourceTab.OPENLIST -> Triple("搜索网盘视频", "输入片名或关键词...", discoverState.searchQuery)
                        VideoSourceTab.LOCAL -> Triple("搜索本地视频", "输入文件名或关键词...", videoHubState.localSearchQuery)
                    }
                    else -> Triple("搜索 K 歌曲库", "输入歌名、歌手或关键词...", discoverState.searchQuery)
                }
                QuickSearchDialog(
                    title = dialogTitle,
                    placeholder = dialogHint,
                    initialQuery = curQuery,
                    onQueryChange = { q ->
                        when {
                            appMode == AppMode.MUSIC -> {
                                viewModel.updateMusicSearchQuery(q)
                                if (q.isNotBlank() && selectedTab != AppTab.MUSIC_LIBRARY) {
                                    viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                                }
                            }
                            isVideoCinema -> when (videoHubState.activeSource) {
                                VideoSourceTab.JELLYFIN -> viewModel.updateJellyfinVideoSearchQuery(q)
                                VideoSourceTab.OPENLIST -> viewModel.updateSearchQuery(q)
                                VideoSourceTab.LOCAL -> viewModel.updateLocalVideoSearchQuery(q)
                            }
                            else -> viewModel.updateSearchQuery(q)
                        }
                    },
                    onSubmit = { q ->
                        when {
                            appMode == AppMode.MUSIC -> {
                                viewModel.updateMusicSearchQuery(q)
                                if (selectedTab != AppTab.MUSIC_LIBRARY) {
                                    viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                                }
                            }
                            isVideoCinema -> {
                                if (selectedTab != AppTab.DISCOVER) viewModel.selectTab(AppTab.DISCOVER)
                                when (videoHubState.activeSource) {
                                    VideoSourceTab.JELLYFIN -> viewModel.updateJellyfinVideoSearchQuery(q)
                                    VideoSourceTab.OPENLIST -> {
                                        viewModel.updateSearchQuery(q)
                                        viewModel.searchOpenList()
                                    }
                                    VideoSourceTab.LOCAL -> viewModel.updateLocalVideoSearchQuery(q)
                                }
                            }
                            else -> {
                                if (selectedTab != AppTab.DISCOVER) viewModel.selectTab(AppTab.DISCOVER)
                                viewModel.updateSearchQuery(q)
                                viewModel.searchOpenList()
                            }
                        }
                    },
                    onClear = {
                        when {
                            appMode == AppMode.MUSIC -> viewModel.updateMusicSearchQuery("")
                            isVideoCinema -> when (videoHubState.activeSource) {
                                VideoSourceTab.JELLYFIN -> viewModel.updateJellyfinVideoSearchQuery("")
                                VideoSourceTab.OPENLIST -> viewModel.updateSearchQuery("")
                                VideoSourceTab.LOCAL -> viewModel.updateLocalVideoSearchQuery("")
                            }
                            else -> viewModel.updateSearchQuery("")
                        }
                    },
                    onDismiss = { showQuickSearchDialog = false }
                )
            }
        }
    }
}

@Composable
private fun SettingsTopHeaderBar(
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = TextPrimary
                )
            }
            Text(
                text = "应用设置",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = when {
                appMode == AppMode.MUSIC -> "当前：音乐模式"
                videoSubMode == VideoSubMode.KTV -> "当前：视频 · K歌"
                else -> "当前：视频 · 观影"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA) ElectricCyan else NeonMagenta,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(end = 10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    if (appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA) ElectricCyan.copy(alpha = 0.14f)
                    else NeonMagentaSoft
                )
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
    HorizontalDivider(color = ObsidianBorder, thickness = 0.5.dp)
}

@Composable
private fun PlanBSidebarNav(
    brandTitle: String,
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    isDark: Boolean,
    compactHeight: Boolean = false,
    tabs: List<AppTab>,
    selectedTab: AppTab,
    queueCount: Int,
    lanRunning: Boolean,
    guestCount: Int,
    hasActiveMusicTimer: Boolean = false,
    showLibraryPicker: Boolean = false,
    activeLibraryLabel: String = "",
    hasActiveSearch: Boolean = false,
    onSelectTab: (AppTab) -> Unit,
    onSwitchVideoSubMode: (VideoSubMode) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenLibraryPicker: () -> Unit = {},
    onOpenQr: () -> Unit,
    onOpenMusicTimer: () -> Unit = {},
    onToggleDayNight: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val isVideoCinema = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA
    val isVideoKtv = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV
    val modeAccent = if (isVideoCinema) ElectricCyan else NeonMagenta
    val modeAccentSoft = if (isVideoCinema) ElectricCyan.copy(alpha = 0.14f) else NeonMagentaSoft
    val sidebarWidth = if (compactHeight) 186.dp else 204.dp
    val navItemVertPad = if (compactHeight) 8.dp else 11.dp

    Column(
        modifier = Modifier
            .width(sidebarWidth)
            .fillMaxHeight()
            .background(ObsidianSurface)
            .border(width = 0.5.dp, color = ObsidianBorder)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = if (compactHeight) 8.dp else 14.dp)
            .testTag("hd_nav_rail")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = when {
                    appMode == AppMode.MUSIC -> Icons.Default.Headphones
                    isVideoKtv -> Icons.Default.Mic
                    else -> Icons.Default.Movie
                },
                contentDescription = null,
                tint = modeAccent,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = brandTitle,
                    style = if (compactHeight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                if (!compactHeight) {
                    Text(
                        text = when {
                            appMode == AppMode.MUSIC -> "音乐与有声书"
                            isVideoKtv -> "视频 · K歌舞台"
                            else -> "全源观影中心"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        if (appMode == AppMode.VIDEO) {
            Spacer(Modifier.height(if (compactHeight) 8.dp else 12.dp))
            VideoSubModeTogglePill(
                currentSubMode = videoSubMode,
                onSwitch = onSwitchVideoSubMode,
                compact = compactHeight,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_submode_toggle")
            )
        }

        Spacer(Modifier.height(if (compactHeight) 8.dp else 14.dp))

        tabs.forEach { tab ->
            val selected = selectedTab == tab
            val label = tabDisplayLabel(tab, appMode, videoSubMode)
            val icon = tabDisplayIcon(tab, appMode, videoSubMode)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (compactHeight) 1.dp else 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) modeAccentSoft else Color.Transparent)
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 10.dp, vertical = navItemVertPad)
                    .testTag(if (tab == AppTab.AI_AGENT) "header_ai_console_btn" else "hd_nav_${tab.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) modeAccent else TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = label,
                        style = if (compactHeight) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                        color = if (selected) TextPrimary else TextSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
                if (tab == AppTab.QUEUE && queueCount > 0) {
                    Text(
                        text = "$queueCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isVideoCinema) ObsidianBg else tokens.onAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(modeAccent)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = if (compactHeight) 6.dp else 10.dp))

        // Compact Utility Icon Strip (Search + Library Picker + Settings/Theme right beside each other — never clips in landscape!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenSearch,
                modifier = Modifier.testTag("header_search_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "搜索",
                    tint = if (hasActiveSearch) modeAccent else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (showLibraryPicker) {
                IconButton(
                    onClick = onOpenLibraryPicker,
                    modifier = Modifier.testTag("header_library_picker_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                        contentDescription = "切换媒体库${if (activeLibraryLabel.isNotBlank()) "：$activeLibraryLabel" else ""}",
                        tint = modeAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(
                onClick = onToggleDayNight,
                modifier = Modifier.testTag("sidebar_day_night_btn")
            ) {
                Icon(
                    imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = if (isDark) "切换日间模式" else "切换夜间模式",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (isVideoKtv) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenQr)
                    .padding(horizontal = 10.dp, vertical = if (compactHeight) 7.dp else 9.dp)
                    .testTag("header_qr_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Icon(Icons.Default.QrCode2, contentDescription = "扫码点歌", tint = if (lanRunning) EmeraldReady else TextSecondary, modifier = Modifier.size(18.dp))
                Text(
                    text = if (lanRunning) "扫码点歌 ($guestCount)" else "扫码点歌",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lanRunning) EmeraldReady else TextSecondary,
                    maxLines = 1
                )
            }
        } else if (appMode == AppMode.MUSIC) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenMusicTimer)
                    .padding(horizontal = 10.dp, vertical = if (compactHeight) 7.dp else 9.dp)
                    .testTag("sidebar_music_timer_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Icon(
                    Icons.Default.Timer,
                    contentDescription = "定时播放与倍速",
                    tint = if (hasActiveMusicTimer) NeonMagenta else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (hasActiveMusicTimer) "定时任务已开启" else "定时与倍速",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasActiveMusicTimer) NeonMagenta else TextSecondary,
                    fontWeight = if (hasActiveMusicTimer) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }

        val settingsSelected = selectedTab == AppTab.SETTINGS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (settingsSelected) modeAccentSoft else Color.Transparent)
                .clickable(onClick = onOpenSettings)
                .padding(horizontal = 10.dp, vertical = if (compactHeight) 8.dp else 10.dp)
                .testTag("header_settings_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "应用设置与模式切换",
                tint = if (settingsSelected) modeAccent else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = "设置与模式",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (settingsSelected) TextPrimary else TextSecondary,
                    fontWeight = if (settingsSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
                if (showLibraryPicker && activeLibraryLabel.isNotBlank()) {
                    Text(
                        text = "当前库：$activeLibraryLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanBCompactTopBar(
    brandTitle: String,
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    isDark: Boolean,
    isAiSelected: Boolean,
    lanRunning: Boolean,
    hasActiveMusicTimer: Boolean = false,
    showLibraryPicker: Boolean = false,
    activeLibraryLabel: String = "",
    hasActiveSearch: Boolean = false,
    onSwitchVideoSubMode: (VideoSubMode) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenLibraryPicker: () -> Unit = {},
    onOpenQr: () -> Unit,
    onOpenMusicTimer: () -> Unit = {},
    onOpenAiPage: () -> Unit,
    onToggleDayNight: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isVideoCinema = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA
    val isVideoKtv = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV
    val modeAccent = if (isVideoCinema) ElectricCyan else NeonMagenta

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (appMode == AppMode.VIDEO) {
            VideoSubModeTogglePill(
                currentSubMode = videoSubMode,
                onSwitch = onSwitchVideoSubMode,
                compact = true,
                modifier = Modifier.testTag("video_submode_toggle")
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Headphones,
                    contentDescription = null,
                    tint = NeonMagenta,
                    modifier = Modifier.size(21.dp)
                )
                Column {
                    Text(
                        text = brandTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        modifier = Modifier.testTag("header_brand_title")
                    )
                    if (showLibraryPicker && activeLibraryLabel.isNotBlank()) {
                        Text(
                            text = activeLibraryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Search Popup trigger right beside Library & Settings
            IconButton(
                onClick = onOpenSearch,
                modifier = Modifier.testTag("header_search_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "搜索",
                    tint = if (hasActiveSearch) modeAccent else TextSecondary
                )
            }
            // Media Library Picker Popup trigger right beside Settings
            if (showLibraryPicker) {
                IconButton(
                    onClick = onOpenLibraryPicker,
                    modifier = Modifier.testTag("header_library_picker_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                        contentDescription = "切换媒体库",
                        tint = TextSecondary
                    )
                }
            }
            if (isVideoKtv) {
                IconButton(onClick = onOpenQr, modifier = Modifier.testTag("header_qr_btn")) {
                    Icon(Icons.Default.QrCode2, contentDescription = "扫码点歌", tint = if (lanRunning) EmeraldReady else TextSecondary)
                }
                IconButton(onClick = onOpenAiPage, modifier = Modifier.testTag("header_ai_console_btn")) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "AI 对话助手",
                        tint = if (isAiSelected) NeonMagenta else TextSecondary
                    )
                }
            } else if (appMode == AppMode.MUSIC) {
                IconButton(onClick = onOpenMusicTimer, modifier = Modifier.testTag("header_music_timer_btn")) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "定时播放与倍速",
                        tint = if (hasActiveMusicTimer) NeonMagenta else TextSecondary
                    )
                }
            }
            IconButton(onClick = onToggleDayNight, modifier = Modifier.testTag("header_day_night_btn")) {
                Icon(
                    imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = if (isDark) "切换日间模式" else "切换夜间模式",
                    tint = TextSecondary
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("header_settings_btn")) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "应用设置",
                    tint = if (isVideoCinema) ElectricCyan else TextSecondary
                )
            }
        }
    }
}

@Composable
private fun PlanBBottomNavBar(
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    tabs: List<AppTab>,
    selectedTab: AppTab,
    queueCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    val tokens = KtvTheme.tokens
    val isVideoCinema = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA
    val activeAccent = if (isVideoCinema) ElectricCyan else NeonMagenta
    val activeIndicator = if (isVideoCinema) ElectricCyan.copy(alpha = 0.16f) else NeonMagentaSoft

    NavigationBar(
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        modifier = Modifier.testTag("bottom_nav_bar")
    ) {
        tabs.forEach { tab ->
            val label = tabDisplayLabel(tab, appMode, videoSubMode)
            val icon = tabDisplayIcon(tab, appMode, videoSubMode)
            NavigationBarItem(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                icon = {
                    if (tab == AppTab.QUEUE && queueCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = activeAccent,
                                    contentColor = if (isVideoCinema) ObsidianBg else tokens.onAccent
                                ) { Text("$queueCount") }
                            }
                        ) {
                            Icon(icon, contentDescription = label)
                        }
                    } else {
                        Icon(icon, contentDescription = label)
                    }
                },
                label = { Text(label, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = activeAccent,
                    selectedTextColor = activeAccent,
                    indicatorColor = activeIndicator,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted
                ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
            )
        }
    }
}

private fun tabDisplayLabel(tab: AppTab, appMode: AppMode, videoSubMode: VideoSubMode = VideoSubMode.CINEMA): String = when {
    appMode == AppMode.MUSIC && tab == AppTab.DISCOVER -> "发现"
    appMode == AppMode.MUSIC && tab == AppTab.MUSIC_LIBRARY -> "媒体库"
    appMode == AppMode.MUSIC && tab == AppTab.QUEUE -> "播放列表"
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA && tab == AppTab.DISCOVER -> "视频"
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA && tab == AppTab.QUEUE -> "片单"
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV && tab == AppTab.DISCOVER -> "点歌"
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV && tab == AppTab.QUEUE -> "排麦"
    else -> tab.label
}

private fun tabDisplayIcon(tab: AppTab, appMode: AppMode, videoSubMode: VideoSubMode = VideoSubMode.CINEMA): ImageVector = when {
    appMode == AppMode.MUSIC && tab == AppTab.DISCOVER -> Icons.Default.Explore
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA && tab == AppTab.DISCOVER -> Icons.Default.VideoLibrary
    tab == AppTab.MUSIC_LIBRARY -> Icons.Default.LibraryMusic
    tab == AppTab.DISCOVER -> Icons.Default.MusicNote
    tab == AppTab.QUEUE -> Icons.Default.QueueMusic
    tab == AppTab.SINGERS -> Icons.Default.EmojiEvents
    tab == AppTab.CACHE -> Icons.Default.DownloadDone
    tab == AppTab.AI_AGENT -> Icons.Default.AutoAwesome
    else -> Icons.Default.Settings
}
