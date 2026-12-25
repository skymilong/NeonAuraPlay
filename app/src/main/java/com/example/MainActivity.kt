package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.LocalAiUiRegistry
import com.example.data.model.AppMode
import com.example.data.model.AppTab
import com.example.data.model.HomeConnectionStatus
import com.example.data.model.JellyfinTrack
import com.example.data.model.RemoteMediaItem
import com.example.data.model.SearchHistoryCodec
import com.example.data.model.SidebarDisplayMode
import com.example.data.model.VideoSourceTab
import com.example.data.model.VideoSubMode
import com.example.player.MusicPlaybackService
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.AppNavigationDrawerSheet
import com.example.ui.components.AppUpdatePromptDialog
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.DockedMiniPlayerBar
import com.example.ui.components.LanQrDialog
import com.example.ui.components.LibraryPickerDialog
import com.example.ui.components.MusicFullscreenStage
import com.example.ui.components.MusicTimerAndSpeedDialog
import com.example.ui.components.PlaybackQueueBottomSheet
import com.example.ui.components.SubscriptionUpdatesBottomSheet
import com.example.ui.components.SubtitleMountDialog
import com.example.ui.components.VideoFullscreenStage
import com.example.ui.components.VideoSubModeTogglePill
import com.example.ui.components.WhatsNewDialog
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AudiobookDetailScreen
import com.example.ui.screens.AudiobookShelfScreen
import com.example.ui.screens.PodcastCatalogScreen
import com.example.ui.screens.CacheScreen
import com.example.ui.screens.ChartDetailScreen
import com.example.ui.screens.ChartImportTasksScreen
import com.example.ui.screens.CinemaQueueAndHistoryScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.JellyfinMusicScreen
import com.example.ui.screens.MediaSearchScreen
import com.example.ui.screens.MusicDiscoverScreen
import com.example.ui.screens.MusicQueueScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SingersScreen
import com.example.ui.screens.VideoHubScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonKtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.StylePackManager
import com.example.ui.theme.StyleVisualTuning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ktvAppBackground
import com.example.viewmodel.KtvViewModel
import com.example.viewmodel.approveChartImportTask
import com.example.viewmodel.cancelChartImportTask
import com.example.viewmodel.clearAllMusicLocalCache
import com.example.viewmodel.clearChartBridgeConfig
import com.example.viewmodel.clearChartBridgeTestStatus
import com.example.viewmodel.clearFinishedChartImportTasks
import com.example.viewmodel.closeChartImportTasksScreen
import com.example.viewmodel.markAllSubscriptionUpdatesRead
import com.example.viewmodel.openSubscriptionUpdateAlbum
import com.example.viewmodel.playAllOfflineCachedTracks
import com.example.viewmodel.playOfflineCachedTrack
import com.example.viewmodel.playSubscriptionUpdate
import com.example.viewmodel.refreshAudioCacheStats
import com.example.viewmodel.refreshHomeAll
import com.example.viewmodel.refreshSubscriptionUpdates
import com.example.viewmodel.removeCachedMusicTrack
import com.example.viewmodel.toggleAlbumSubscription
import com.example.viewmodel.updateAudioCacheMaxMb
import com.example.viewmodel.closeMusicChart
import com.example.viewmodel.loadMusicCharts
import com.example.viewmodel.openChartImportTasksScreen
import com.example.viewmodel.openMusicChart
import com.example.viewmodel.playAllChartTracks
import com.example.viewmodel.playChartTrack
import com.example.viewmodel.playCompletedImportTask
import com.example.viewmodel.playExternalSearchTrack
import com.example.viewmodel.refreshAllChartImportTasks
import com.example.viewmodel.resolveChartImportConflict
import com.example.viewmodel.refreshSelectedChart
import com.example.viewmodel.requestChartTrackImport
import com.example.viewmodel.requestExternalTrackImport
import com.example.viewmodel.retryChartImportTask
import com.example.viewmodel.searchExternalMusicTracks
import com.example.viewmodel.searchReplacementCandidates
import com.example.viewmodel.selectExternalSearchSourceGroup
import com.example.viewmodel.selectReplaceSourceGroup
import com.example.viewmodel.submitTrackSourceReplacement
import com.example.viewmodel.syncChartMatchedToJellyfinPlaylist
import com.example.viewmodel.testAndSaveChartBridgeConfig
import com.example.viewmodel.toggleChartOnlyMatchedFilter
import com.example.viewmodel.togglePreviewReplacementCandidate
import com.example.viewmodel.updateReplaceSourceQuery
import com.example.viewmodel.openTrackSourceReplaceSheet
import com.example.viewmodel.closeTrackSourceReplaceSheet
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val _remoteVoiceBargeInEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val remoteVoiceBargeInEvents: SharedFlow<Unit> = _remoteVoiceBargeInEvents.asSharedFlow()

    private val _openMusicStageEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val openMusicStageEvents: SharedFlow<Unit> = _openMusicStageEvents.asSharedFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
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
                },
                onSetImmersiveFullscreen = { immersive ->
                    val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                    insetsController.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (immersive) {
                        insetsController.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        insetsController.show(WindowInsetsCompat.Type.systemBars())
                    }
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
    onApplySystemBarTheme: (Boolean) -> Unit = {},
    onSetImmersiveFullscreen: (Boolean) -> Unit = {}
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val customStylePacks = remember(settings.customStylePacksJson) {
        StylePackManager.parseCustomPacksList(settings.customStylePacksJson)
    }
    val styleVisualTuning = remember(settings.styleVisualTuningJson) {
        StyleVisualTuning.fromJson(settings.styleVisualTuningJson)
    }

    NeonKtvTheme(
        appearanceMode = settings.themeAppearanceMode,
        stylePackId = settings.activeStylePackId,
        customStylePacks = customStylePacks,
        styleVisualTuning = styleVisualTuning
    ) {
        val tokens = KtvTheme.tokens
        val isStageFullscreen by viewModel.isStageFullscreen.collectAsStateWithLifecycle()
        LaunchedEffect(tokens.isDark, isStageFullscreen) {
            // Fullscreen playback stages always use dark backdrops, so use light status icons on them
            onApplySystemBarTheme(if (isStageFullscreen) true else tokens.isDark)
        }
        LaunchedEffect(isStageFullscreen) {
            onSetImmersiveFullscreen(isStageFullscreen)
        }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, viewModel) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> viewModel.onAppForegrounded()
                    Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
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
    val isPlaybackActive by remember(viewModel) {
        viewModel.playerState.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val lanStatus by viewModel.lanStatus.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
    val pendingWhatsNewRelease by viewModel.pendingWhatsNewRelease.collectAsStateWithLifecycle()
    val pendingUpdatePromptRelease by viewModel.pendingUpdatePromptRelease.collectAsStateWithLifecycle()
    val currentQueueItem by viewModel.currentQueueItem.collectAsStateWithLifecycle()
    val currentStageSong by viewModel.currentStageSong.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isStageFullscreen by viewModel.isStageFullscreen.collectAsStateWithLifecycle()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val indexStatus by viewModel.indexStatus.collectAsStateWithLifecycle()
    val discoverState by viewModel.discoverState.collectAsStateWithLifecycle()
    val musicState by viewModel.musicState.collectAsStateWithLifecycle()
    val musicCacheState by viewModel.musicCacheState.collectAsStateWithLifecycle()
    val chartHubState by viewModel.chartHubState.collectAsStateWithLifecycle()
    val subscriptionHubState by viewModel.subscriptionHubState.collectAsStateWithLifecycle()
    val musicSearchState by viewModel.musicSearchState.collectAsStateWithLifecycle()
    val audiobookDetailState by viewModel.audiobookDetailState.collectAsStateWithLifecycle()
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
    val serverTestState by viewModel.serverTestState.collectAsStateWithLifecycle()
    val aiTestStatus by viewModel.aiTestStatus.collectAsStateWithLifecycle()
    val aiTestState by viewModel.aiTestState.collectAsStateWithLifecycle()
    val aiActionBanner by viewModel.aiUiRegistry.lastActionBanner.collectAsStateWithLifecycle()

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var addToPlaylistTargetTrack by remember { mutableStateOf<JellyfinTrack?>(null) }
    var showMusicTimerDialog by remember { mutableStateOf(false) }
    var showLibraryPickerDialog by remember { mutableStateOf(false) }
    var showSearchScreen by remember { mutableStateOf(false) }
    var showPlaybackQueueSheet by remember { mutableStateOf(false) }
    var showSubscriptionUpdatesSheet by remember { mutableStateOf(false) }
    var lastPrimaryTab by remember { mutableStateOf(AppTab.DISCOVER) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val searchHistory = remember(settings.searchHistoryJson) {
        SearchHistoryCodec.decode(settings.searchHistoryJson)
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab != AppTab.SETTINGS && selectedTab != AppTab.AI_AGENT && selectedTab != AppTab.QUEUE) {
            lastPrimaryTab = selectedTab
        }
    }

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

    val toastSeq by viewModel.toastSeq.collectAsStateWithLifecycle()
    LaunchedEffect(toastMessage, toastSeq) {
        val msg = toastMessage ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1_800L)
        if (viewModel.toastMessage.value == msg && viewModel.toastSeq.value == toastSeq) {
            viewModel.clearToast()
        }
    }

    BackHandler(
        enabled = drawerState.isOpen ||
            showPlaybackQueueSheet ||
            showSearchScreen ||
            isStageFullscreen ||
            (selectedTab == AppTab.DISCOVER && (chartHubState.showImportTasksScreen || chartHubState.selectedChart != null)) ||
            selectedTab != AppTab.DISCOVER
    ) {
        when {
            drawerState.isOpen -> drawerScope.launch { drawerState.close() }
            showPlaybackQueueSheet -> showPlaybackQueueSheet = false
            showSearchScreen -> showSearchScreen = false
            isStageFullscreen -> viewModel.setStageFullscreen(false)
            selectedTab == AppTab.DISCOVER && chartHubState.showImportTasksScreen -> viewModel.closeChartImportTasksScreen()
            selectedTab == AppTab.DISCOVER && chartHubState.selectedChart != null -> viewModel.closeMusicChart()
            selectedTab == AppTab.SETTINGS || selectedTab == AppTab.AI_AGENT -> viewModel.selectTab(lastPrimaryTab)
            else -> viewModel.selectTab(AppTab.DISCOVER)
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

    LaunchedEffect(isPlaybackActive, settings.appMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            isPlaybackActive &&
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
        appMode == AppMode.MUSIC -> settings.jellyfinConfig.effectiveUserDisplayName.ifBlank { "NeonAuraPlay" }
        isVideoKtv -> "NeonAuraPlay · K歌"
        else -> "NeonAuraPlay"
    }
    val hasActiveMusicTimer = musicState.sleepTimerRemainingSec > 0 || settings.musicPlaybackSchedule.hasActiveRule
    val musicTimerSummary = when {
        musicState.sleepTimerRemainingSec > 0 -> {
            val mins = (musicState.sleepTimerRemainingSec + 59) / 60
            "睡眠定时剩余约 $mins 分钟"
        }
        settings.musicPlaybackSchedule.hasActiveRule -> "定时计划已开启：${settings.musicPlaybackSchedule.shortBadgeLabel()}"
        kotlin.math.abs(musicState.playbackSpeed - 1.0f) > 0.02f -> "当前倍速 ${String.format("%.2gx", musicState.playbackSpeed)}"
        else -> ""
    }
    val isAudiobookLibraryActive = appMode == AppMode.MUSIC &&
        musicState.selectedLibrary?.let { lib ->
            lib.isAudiobook || lib.name.contains("书") || lib.name.contains("听")
        } == true
    val isMusicHomeRefreshing = musicState.isLoading ||
        (settings.chartBridgeConfig.isConfigured && (chartHubState.isLoadingCharts || subscriptionHubState.isLoading))
    // Primary mode-exclusive navigation tabs (Queue lives on Mini Player Bar; AI lives in top-right; Settings/Timer in left drawer)
    val wideSidebarTabs = remember(appMode, videoSubMode, isAudiobookLibraryActive) {
        when {
            appMode == AppMode.MUSIC && isAudiobookLibraryActive ->
                listOf(AppTab.DISCOVER, AppTab.PODCASTS, AppTab.MUSIC_LIBRARY, AppTab.AI_AGENT)
            appMode == AppMode.MUSIC -> listOf(AppTab.DISCOVER, AppTab.MUSIC_LIBRARY, AppTab.AI_AGENT)
            videoSubMode == VideoSubMode.KTV -> listOf(AppTab.DISCOVER, AppTab.SINGERS, AppTab.CACHE, AppTab.AI_AGENT)
            else -> listOf(AppTab.DISCOVER, AppTab.CACHE, AppTab.AI_AGENT)
        }
    }
    val compactBottomTabs = remember(appMode, videoSubMode, isAudiobookLibraryActive) {
        when {
            appMode == AppMode.MUSIC && isAudiobookLibraryActive ->
                listOf(AppTab.DISCOVER, AppTab.PODCASTS, AppTab.MUSIC_LIBRARY)
            appMode == AppMode.MUSIC -> listOf(AppTab.DISCOVER, AppTab.MUSIC_LIBRARY)
            videoSubMode == VideoSubMode.KTV -> listOf(AppTab.DISCOVER, AppTab.SINGERS, AppTab.CACHE)
            else -> listOf(AppTab.DISCOVER, AppTab.CACHE)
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
                .ktvAppBackground(tokens)
        ) {
            if (isStageFullscreen) {
                val fullscreenPlayerState by viewModel.playerState.collectAsStateWithLifecycle()
                if (appMode == AppMode.VIDEO) {
                    VideoFullscreenStage(
                        exoPlayer = viewModel.playerController.exoPlayer,
                        videoSubMode = videoSubMode,
                        playerState = fullscreenPlayerState,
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
                        onTogglePlayPause = { viewModel.toggleMusicOrActivePlayPause() },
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
                        onSeek = { viewModel.seekActivePlayback(it) },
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
                    val trackSourceReplaceState by viewModel.trackSourceReplaceState.collectAsStateWithLifecycle()
                    val activeMusicTrack = musicState.currentTrack
                    val canReplaceSource = settings.chartBridgeConfig.isConfigured &&
                        activeMusicTrack != null &&
                        !activeMusicTrack.isAudiobook &&
                        !activeMusicTrack.isChartPreview
                    MusicFullscreenStage(
                        musicState = musicState,
                        playerState = fullscreenPlayerState,
                        onExitFullscreen = { viewModel.setStageFullscreen(false) },
                        onTogglePlayPause = { viewModel.toggleMusicOrActivePlayPause() },
                        onPrevious = { viewModel.playPreviousMusicTrack() },
                        onNext = { viewModel.playNextMusicTrack() },
                        onCyclePlayMode = { viewModel.cycleMusicPlayMode() },
                        onSeek = { viewModel.seekActivePlayback(it) },
                        onPlayQueueIndex = { viewModel.playMusicQueueIndex(it) },
                        onRemoveQueueIndex = { viewModel.removeMusicQueueIndex(it) },
                        onVoiceClick = triggerVoiceInput,
                        onToggleFavorite = { viewModel.toggleTrackFavorite(it) },
                        onStartInstantMix = { viewModel.startInstantMix() },
                        onAddTrackToPlaylist = { pl, tr -> viewModel.addTrackToJellyfinPlaylist(pl, tr) },
                        onCreatePlaylistAndAdd = { req ->
                            viewModel.createJellyfinPlaylist(
                                name = req.name,
                                initialTrack = req.initialTrack,
                                isPublic = req.isPublic,
                                overview = req.overview
                            )
                        },
                        onSelectSleepTimer = { viewModel.setMusicSleepTimer(it) },
                        onSelectPlaybackSpeed = { viewModel.setMusicPlaybackSpeed(it) },
                        playbackSchedule = settings.musicPlaybackSchedule,
                        onSavePlaybackSchedule = { viewModel.saveMusicPlaybackSchedule(it) },
                        onOpenArtist = { viewModel.openArtistByNameFromPlayer(it) },
                        canReplaceSource = canReplaceSource,
                        replaceSourceState = trackSourceReplaceState,
                        onOpenReplaceSource = { viewModel.openTrackSourceReplaceSheet(it) },
                        onCloseReplaceSource = { viewModel.closeTrackSourceReplaceSheet() },
                        onReplaceSourceQueryChange = { viewModel.updateReplaceSourceQuery(it) },
                        onSearchReplaceSources = { viewModel.searchReplacementCandidates(it) },
                        onSelectReplaceSourceGroup = { viewModel.selectReplaceSourceGroup(it) },
                        onTogglePreviewReplaceCandidate = { viewModel.togglePreviewReplacementCandidate(it) },
                        onConfirmReplaceSource = { target, candidate ->
                            viewModel.submitTrackSourceReplacement(target, candidate)
                        }
                    )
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
                                        videoGridLayout = settings.videoGridLayout,
                                        onToggleVideoGridLayout = { viewModel.toggleVideoGridLayout() },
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

                                    else -> when {
                                        chartHubState.showImportTasksScreen -> ChartImportTasksScreen(
                                            chartHubState = chartHubState,
                                            jellyfinConfigured = settings.jellyfinConfig.isConfigured,
                                            onBack = { viewModel.closeChartImportTasksScreen() },
                                            onRefreshAll = { viewModel.refreshAllChartImportTasks() },
                                            onClearFinished = { viewModel.clearFinishedChartImportTasks() },
                                            onPlayCompleted = { viewModel.playCompletedImportTask(it) },
                                            onRetryTask = { viewModel.retryChartImportTask(it) },
                                            onApproveTask = { task, title, artist, album ->
                                                viewModel.approveChartImportTask(task, title, artist, album)
                                            },
                                            onResolveConflict = { task, action, title, artist, album ->
                                                viewModel.resolveChartImportConflict(task, action, title, artist, album)
                                            },
                                            onCancelTask = { viewModel.cancelChartImportTask(it) },
                                            modifier = contentMod
                                        )
                                        chartHubState.selectedChart != null -> ChartDetailScreen(
                                            chartHubState = chartHubState,
                                            currentPlayingTrackId = musicState.currentTrack?.id,
                                            jellyfinConfigured = settings.jellyfinConfig.isConfigured,
                                            onBack = { viewModel.closeMusicChart() },
                                            onRefresh = { viewModel.refreshSelectedChart() },
                                            onOpenImportTasks = { viewModel.openChartImportTasksScreen() },
                                            onToggleOnlyMatched = { viewModel.toggleChartOnlyMatchedFilter() },
                                            onPlayAll = { viewModel.playAllChartTracks() },
                                            onSyncPlaylist = { viewModel.syncChartMatchedToJellyfinPlaylist() },
                                            onPlayTrack = { viewModel.playChartTrack(it) },
                                            onRequestImport = { viewModel.requestChartTrackImport(it) },
                                            modifier = contentMod
                                        )
                                        isAudiobookLibraryActive && audiobookDetailState.album != null -> {
                                            val detailAlbum = audiobookDetailState.album!!
                                            val bridgeReady = settings.chartBridgeConfig.isConfigured && settings.jellyfinConfig.isConfigured
                                            AudiobookDetailScreen(
                                                state = audiobookDetailState,
                                                currentPlayingTrackId = musicState.currentTrack?.id,
                                                onBack = { viewModel.closeAudiobookDetail() },
                                                onToggleSortOrder = { viewModel.toggleAudiobookSortOrder() },
                                                onToggleRangePanel = { viewModel.setAudiobookRangePanelExpanded(it) },
                                                onSelectSegment = { viewModel.selectAudiobookSegment(it) },
                                                onOpenInBookSearch = { viewModel.setAudiobookInBookSearchActive(true) },
                                                onCloseInBookSearch = { viewModel.setAudiobookInBookSearchActive(false) },
                                                onInBookSearchQueryChange = { viewModel.updateAudiobookInBookSearchQuery(it) },
                                                onPlayEpisode = { track, ascIdx ->
                                                    viewModel.playAudiobookEpisode(
                                                        track = track,
                                                        knownAscendingIndex = ascIdx,
                                                        openFullscreen = true
                                                    )
                                                },
                                                showSubscriptionAction = bridgeReady,
                                                isSubscribed = bridgeReady && subscriptionHubState.isAlbumSubscribed(detailAlbum.id),
                                                isTogglingSubscription = detailAlbum.id in subscriptionHubState.togglingAlbumIds,
                                                onToggleSubscription = { viewModel.toggleAlbumSubscription(detailAlbum) },
                                                modifier = contentMod
                                            )
                                        }
                                        else -> MusicDiscoverScreen(
                                            musicState = musicState,
                                            jellyfinConfig = settings.jellyfinConfig,
                                            chartBridgeConfig = settings.chartBridgeConfig,
                                            chartHubState = chartHubState,
                                            subscriptionState = subscriptionHubState,
                                            musicCacheState = musicCacheState,
                                            onOpenSubscriptionUpdates = {
                                                showSubscriptionUpdatesSheet = true
                                                viewModel.refreshSubscriptionUpdates(silent = true)
                                            },
                                            onPlaySubscriptionUpdate = { update ->
                                                viewModel.playSubscriptionUpdate(update)
                                            },
                                            onMarkAllSubscriptionsRead = {
                                                viewModel.markAllSubscriptionUpdatesRead()
                                            },
                                            onGoToPodcastsTab = { viewModel.selectTab(AppTab.PODCASTS) },
                                            onGoToAudiobooksTab = { viewModel.selectTab(AppTab.MUSIC_LIBRARY) },
                                            onOpenChart = { viewModel.openMusicChart(it) },
                                            onRefreshCharts = { viewModel.loadMusicCharts(force = true) },
                                            onOpenImportTasks = { viewModel.openChartImportTasksScreen() },
                                            onSelectLibrary = { viewModel.selectJellyfinLibrary(it) },
                                            onRefreshLibrary = { viewModel.loadJellyfinLibrary(userInitiatedRefresh = true) },
                                            onRefreshAllHome = { viewModel.refreshHomeAll() },
                                            onPlayOfflineCachedTrack = { viewModel.playOfflineCachedTrack(it) },
                                            onPlayAllOfflineCached = { viewModel.playAllOfflineCachedTracks() },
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
                                                if (isAudiobookLibraryActive) {
                                                    viewModel.openAudiobookDetail(album)
                                                } else {
                                                    viewModel.selectJellyfinAlbum(album)
                                                    viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                                                }
                                            },
                                            onOpenFavoritesTab = {
                                                viewModel.selectMusicLibrarySection(MusicLibrarySection.FAVORITES)
                                                viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                                            },
                                            onToggleDisplayLayout = { viewModel.toggleMusicLibraryDisplayLayout() },
                                            onLoadMoreAlbums = { viewModel.loadMoreMusicAlbums() },
                                            onGoToSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                            modifier = contentMod
                                        )
                                    }
                                }
                            }

                            AppTab.PODCASTS -> {
                                val bridgeReady = settings.chartBridgeConfig.isConfigured && settings.jellyfinConfig.isConfigured
                                if (audiobookDetailState.album != null) {
                                    val detailAlbum = audiobookDetailState.album!!
                                    AudiobookDetailScreen(
                                        state = audiobookDetailState,
                                        currentPlayingTrackId = musicState.currentTrack?.id,
                                        onBack = { viewModel.closeAudiobookDetail() },
                                        onToggleSortOrder = { viewModel.toggleAudiobookSortOrder() },
                                        onToggleRangePanel = { viewModel.setAudiobookRangePanelExpanded(it) },
                                        onSelectSegment = { viewModel.selectAudiobookSegment(it) },
                                        onOpenInBookSearch = { viewModel.setAudiobookInBookSearchActive(true) },
                                        onCloseInBookSearch = { viewModel.setAudiobookInBookSearchActive(false) },
                                        onInBookSearchQueryChange = { viewModel.updateAudiobookInBookSearchQuery(it) },
                                        onPlayEpisode = { track, ascIdx ->
                                            viewModel.playAudiobookEpisode(
                                                track = track,
                                                knownAscendingIndex = ascIdx,
                                                openFullscreen = true
                                            )
                                        },
                                        showSubscriptionAction = bridgeReady,
                                        isSubscribed = bridgeReady && subscriptionHubState.isAlbumSubscribed(detailAlbum.id),
                                        isTogglingSubscription = detailAlbum.id in subscriptionHubState.togglingAlbumIds,
                                        onToggleSubscription = { viewModel.toggleAlbumSubscription(detailAlbum) },
                                        modifier = contentMod
                                    )
                                } else {
                                    PodcastCatalogScreen(
                                        musicState = musicState,
                                        chartBridgeConfig = settings.chartBridgeConfig,
                                        subscriptionState = subscriptionHubState,
                                        onToggleDisplayLayout = { viewModel.toggleMusicLibraryDisplayLayout() },
                                        onOpenAlbum = { viewModel.openAudiobookDetail(it) },
                                        onLoadMoreAlbums = { viewModel.loadMoreMusicAlbums() },
                                        modifier = contentMod
                                    )
                                }
                            }

                            AppTab.MUSIC_LIBRARY -> {
                                val bridgeReady = settings.chartBridgeConfig.isConfigured && settings.jellyfinConfig.isConfigured
                                if (audiobookDetailState.album != null) {
                                    val detailAlbum = audiobookDetailState.album!!
                                    AudiobookDetailScreen(
                                        state = audiobookDetailState,
                                        currentPlayingTrackId = musicState.currentTrack?.id,
                                        onBack = { viewModel.closeAudiobookDetail() },
                                        onToggleSortOrder = { viewModel.toggleAudiobookSortOrder() },
                                        onToggleRangePanel = { viewModel.setAudiobookRangePanelExpanded(it) },
                                        onSelectSegment = { viewModel.selectAudiobookSegment(it) },
                                        onOpenInBookSearch = { viewModel.setAudiobookInBookSearchActive(true) },
                                        onCloseInBookSearch = { viewModel.setAudiobookInBookSearchActive(false) },
                                        onInBookSearchQueryChange = { viewModel.updateAudiobookInBookSearchQuery(it) },
                                        onPlayEpisode = { track, ascIdx ->
                                            viewModel.playAudiobookEpisode(
                                                track = track,
                                                knownAscendingIndex = ascIdx,
                                                openFullscreen = true
                                            )
                                        },
                                        showSubscriptionAction = bridgeReady,
                                        isSubscribed = bridgeReady && subscriptionHubState.isAlbumSubscribed(detailAlbum.id),
                                        isTogglingSubscription = detailAlbum.id in subscriptionHubState.togglingAlbumIds,
                                        onToggleSubscription = { viewModel.toggleAlbumSubscription(detailAlbum) },
                                        modifier = contentMod
                                    )
                                } else if (isAudiobookLibraryActive && musicState.selectedArtist == null) {
                                    AudiobookShelfScreen(
                                        musicState = musicState,
                                        chartBridgeConfig = settings.chartBridgeConfig,
                                        subscriptionState = subscriptionHubState,
                                        onToggleDisplayLayout = { viewModel.toggleMusicLibraryDisplayLayout() },
                                        onOpenAlbum = { viewModel.openAudiobookDetail(it) },
                                        onLoadMoreAlbums = { viewModel.loadMoreMusicAlbums() },
                                        modifier = contentMod
                                    )
                                } else {
                                    JellyfinMusicScreen(
                                        musicState = musicState,
                                        jellyfinConfig = settings.jellyfinConfig,
                                        onSelectLibrary = { viewModel.selectJellyfinLibrary(it) },
                                        onSelectSection = { viewModel.selectMusicLibrarySection(it) },
                                        onToggleDisplayLayout = { viewModel.toggleMusicLibraryDisplayLayout() },
                                        onSearchQueryChange = { viewModel.updateMusicSearchQuery(it) },
                                        onOpenSearchPopup = { showSearchScreen = true },
                                        onRefreshLibrary = { viewModel.loadJellyfinLibrary() },
                                        onSelectArtist = { viewModel.selectJellyfinArtist(it) },
                                        onOpenArtistByName = { viewModel.openArtistByNameFromPlayer(it) },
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
                                        onLoadMoreTracks = { viewModel.loadMoreMusicTracks() },
                                        onLoadMoreAlbums = { viewModel.loadMoreMusicAlbums() },
                                        onLoadMoreArtists = { viewModel.loadMoreMusicArtists() },
                                        onDrillDownSearchChange = { viewModel.updateDrillDownSearchQuery(it) },
                                        onSelectCollectionTrackSort = { viewModel.setCollectionTrackSort(it) },
                                        onSelectArtistAlbumSort = { viewModel.setArtistAlbumSort(it) },
                                        onSelectLibraryAlbumSort = { viewModel.setLibraryAlbumSort(it) },
                                        onSelectLibraryArtistSort = { viewModel.setLibraryArtistSort(it) },
                                        onSelectFavoriteTrackSort = { viewModel.setFavoriteTrackSort(it) },
                                        subscribedAlbumIds = if (bridgeReady) subscriptionHubState.subscribedAlbumIds else emptySet(),
                                        unreadCountByAlbumId = if (bridgeReady) subscriptionHubState.unreadCountByAlbumId else emptyMap(),
                                        onGoToSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                        modifier = contentMod
                                    )
                                }
                            }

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
                                serverTestState = serverTestState,
                                jellyfinTestStatus = musicState.testStatus,
                                jellyfinTestState = musicState.testState,
                                isTestingJellyfin = musicState.isTesting,
                                aiTestStatus = aiTestStatus,
                                aiTestState = aiTestState,
                                onSaveServer = { viewModel.saveServer(it) },
                                onTestAndSaveServer = { viewModel.testAndSaveServer(it) },
                                onSetActiveServer = { viewModel.setActiveServer(it) },
                                onDeleteServer = { viewModel.deleteServer(it) },
                                onTestServer = { viewModel.testServerConnection(it) },
                                onClearServerTest = { viewModel.clearServerTestResult() },
                                onRebuildKtvIndex = { viewModel.rebuildKtvIndex() },
                                onTestAndSaveJellyfin = { viewModel.testAndSaveJellyfinConfig(it) },
                                onClearJellyfinTest = { viewModel.clearJellyfinTestStatus() },
                                chartHubState = chartHubState,
                                onTestAndSaveChartBridge = { viewModel.testAndSaveChartBridgeConfig(it) },
                                onClearChartBridge = { viewModel.clearChartBridgeConfig() },
                                onClearChartBridgeTest = { viewModel.clearChartBridgeTestStatus() },
                                onSaveAiConfig = { viewModel.saveAiConfig(it) },
                                onTestAndSaveAiConfig = { viewModel.testAndSaveAiConfig(it) },
                                onTestAiConfig = { viewModel.testAiConnection(it) },
                                onClearAiTest = { viewModel.clearAiTestStatus() },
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
                                onUpdateStyleVisualTuning = { viewModel.updateStyleVisualTuning(it) },
                                onResetStyleVisualTuning = { viewModel.resetStyleVisualTuning() },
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
                                onSetDynamicIslandEnabled = { viewModel.setDynamicIslandEnabled(it) },
                                onSetStatusBarLyricEnabled = { viewModel.setStatusBarLyricEnabled(it) },
                                canPostPromotedLiveUpdates = viewModel.dynamicIslandBridge.canPostPromotedLiveUpdates(),
                                musicCacheState = musicCacheState,
                                onRefreshAudioCacheStats = { viewModel.refreshAudioCacheStats() },
                                onUpdateAudioCacheMaxMb = { viewModel.updateAudioCacheMaxMb(it) },
                                onPlayCachedTrack = { viewModel.playOfflineCachedTrack(it) },
                                onRemoveCachedTrack = { viewModel.removeCachedMusicTrack(it) },
                                onClearAllMusicCache = { viewModel.clearAllMusicLocalCache(includeMetadata = true) },
                                onShowNotice = { viewModel.showToast(it) },
                                modifier = contentMod
                            )
                        }
                    }

                    val dockedMiniPlayer: @Composable () -> Unit = {
                        val miniPlayerState by viewModel.playerState.collectAsStateWithLifecycle()
                        DockedMiniPlayerBar(
                            appMode = appMode,
                            videoSubMode = videoSubMode,
                            playerState = miniPlayerState,
                            currentVideo = videoHubState.currentVideo,
                            currentQueueItem = currentQueueItem,
                            currentSong = currentStageSong,
                            currentMusicTrack = musicState.currentTrack,
                            musicPlayMode = musicState.playMode,
                            voiceStatus = voiceStatus,
                            isWideScreen = isWideLayout,
                            queueCount = queueBadgeCount,
                            onTogglePlayPause = { viewModel.toggleMusicOrActivePlayPause() },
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
                            onOpenQueue = { showPlaybackQueueSheet = true },
                            onOpenQr = { viewModel.setShowLanQrDialog(true) },
                            onVoiceClick = triggerVoiceInput,
                            onOpenAiConsole = { viewModel.selectTab(AppTab.AI_AGENT) }
                        )
                    }

                    val isSettingsOpen = selectedTab == AppTab.SETTINGS
                    val isAiOpen = selectedTab == AppTab.AI_AGENT
                    val isChartSubPageOpen = appMode == AppMode.MUSIC &&
                        selectedTab == AppTab.DISCOVER &&
                        (chartHubState.showImportTasksScreen || chartHubState.selectedChart != null)
                    val isAudiobookDetailOpen = appMode == AppMode.MUSIC &&
                        selectedTab in setOf(AppTab.DISCOVER, AppTab.PODCASTS, AppTab.MUSIC_LIBRARY) &&
                        audiobookDetailState.album != null
                    val isMusicCollectionDetailOpen = appMode == AppMode.MUSIC &&
                        selectedTab == AppTab.MUSIC_LIBRARY &&
                        (musicState.selectedAlbum != null || musicState.selectedPlaylist != null || musicState.selectedArtist != null)
                    val showMiniPlayerBar = !isAiOpen &&
                        !isSettingsOpen &&
                        !isAudiobookDetailOpen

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

                    val mainScaffold: @Composable () -> Unit = {
                        Scaffold(
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            bottomBar = {
                                if (!isWideLayout && !isSettingsOpen && !isAiOpen && !isAudiobookDetailOpen) {
                                    Column(
                                        modifier = Modifier
                                            .background(ObsidianSurface)
                                            .navigationBarsPadding()
                                    ) {
                                        if (showMiniPlayerBar) {
                                            dockedMiniPlayer()
                                        }
                                        PlanBBottomNavBar(
                                            appMode = appMode,
                                            videoSubMode = videoSubMode,
                                            isAudiobookLib = isAudiobookLibraryActive,
                                            tabs = compactBottomTabs,
                                            selectedTab = selectedTab,
                                            queueCount = queueBadgeCount,
                                            podcastUnreadCount = if (settings.chartBridgeConfig.isConfigured) subscriptionHubState.unreadCount else 0,
                                            onSelectTab = { tab ->
                                                viewModel.closeAudiobookDetail()
                                                viewModel.selectTab(tab)
                                            }
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            if (isWideLayout) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                        .testTag("hd_split_layout")
                                ) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        if (settings.sidebarDisplayMode != SidebarDisplayMode.HIDDEN) {
                                            PlanBSidebarNav(
                                                brandTitle = brandTitle,
                                                appMode = appMode,
                                                videoSubMode = videoSubMode,
                                                isAudiobookLib = isAudiobookLibraryActive,
                                                sidebarMode = settings.sidebarDisplayMode,
                                                isDark = tokens.isDark,
                                                compactHeight = isCompactHeight,
                                                tabs = wideSidebarTabs,
                                                selectedTab = selectedTab,
                                                queueCount = queueBadgeCount,
                                                podcastUnreadCount = if (settings.chartBridgeConfig.isConfigured) subscriptionHubState.unreadCount else 0,
                                                lanRunning = lanStatus.isRunning,
                                                guestCount = lanStatus.activeGuestCount,
                                                hasActiveMusicTimer = hasActiveMusicTimer,
                                                showLibraryPicker = showLibraryPickerAction,
                                                activeLibraryLabel = activeLibraryLabel,
                                                hasActiveSearch = activeSearchQuery.isNotBlank(),
                                                showRefreshAction = appMode == AppMode.MUSIC && settings.jellyfinConfig.isConfigured,
                                                connectionStatus = musicState.connectionStatus,
                                                isRefreshingAll = isMusicHomeRefreshing,
                                                onRefreshAll = { viewModel.refreshHomeAll() },
                                                showSubscriptionBell = appMode == AppMode.MUSIC &&
                                                    settings.chartBridgeConfig.isConfigured &&
                                                    settings.jellyfinConfig.isConfigured,
                                                subscriptionUnreadCount = subscriptionHubState.unreadCount,
                                                onOpenSubscriptionUpdates = {
                                                    showSubscriptionUpdatesSheet = true
                                                    viewModel.refreshSubscriptionUpdates(silent = true)
                                                },
                                                onSelectTab = { tab ->
                                                    viewModel.closeAudiobookDetail()
                                                    viewModel.selectTab(tab)
                                                },
                                                onSwitchVideoSubMode = { viewModel.switchVideoSubMode(it) },
                                                onCycleSidebarMode = { viewModel.cycleSidebarDisplayMode() },
                                                onOpenSearch = { showSearchScreen = true },
                                                onOpenLibraryPicker = { showLibraryPickerDialog = true },
                                                onOpenQr = { viewModel.setShowLanQrDialog(true) },
                                                onOpenMusicTimer = { showMusicTimerDialog = true },
                                                onToggleDayNight = { viewModel.toggleLightDarkQuick() },
                                                onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) }
                                            )
                                        }

                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .statusBarsPadding()
                                                .navigationBarsPadding()
                                                .displayCutoutPadding()
                                        ) {
                                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                                activeTabContent(Modifier.fillMaxSize())
                                                if (settings.sidebarDisplayMode == SidebarDisplayMode.HIDDEN) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = ObsidianSurface.copy(alpha = 0.92f),
                                                        modifier = Modifier
                                                            .align(Alignment.TopStart)
                                                            .padding(start = 10.dp, top = 6.dp)
                                                            .border(1.dp, ObsidianBorder, CircleShape)
                                                    ) {
                                                        IconButton(
                                                            onClick = { viewModel.setSidebarDisplayMode(SidebarDisplayMode.EXPANDED) },
                                                            modifier = Modifier.testTag("sidebar_expand_btn")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Menu,
                                                                contentDescription = "展开左侧导航菜单",
                                                                tint = TextPrimary
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (showMiniPlayerBar) {
                                                dockedMiniPlayer()
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .then(if (isSettingsOpen || isAiOpen || isAudiobookDetailOpen) Modifier.navigationBarsPadding() else Modifier)
                                        .padding(innerPadding)
                                ) {
                                    when {
                                        isSettingsOpen -> SettingsTopHeaderBar(
                                            appMode = appMode,
                                            videoSubMode = videoSubMode,
                                            onBack = { viewModel.selectTab(lastPrimaryTab) }
                                        )
                                        isAiOpen -> AiTopHeaderBar(
                                            onBack = { viewModel.selectTab(lastPrimaryTab) }
                                        )
                                        !isAudiobookDetailOpen && !isMusicCollectionDetailOpen && !isChartSubPageOpen -> PlanBCompactTopBar(
                                            brandTitle = brandTitle,
                                            appMode = appMode,
                                            videoSubMode = videoSubMode,
                                            isAiSelected = isAiOpen,
                                            lanRunning = lanStatus.isRunning,
                                            hasActiveMusicTimer = hasActiveMusicTimer,
                                            showLibraryPicker = showLibraryPickerAction,
                                            activeLibraryLabel = activeLibraryLabel,
                                            hasActiveSearch = activeSearchQuery.isNotBlank(),
                                            showRefreshAction = appMode == AppMode.MUSIC && settings.jellyfinConfig.isConfigured,
                                            connectionStatus = musicState.connectionStatus,
                                            isRefreshingAll = isMusicHomeRefreshing,
                                            onRefreshAll = { viewModel.refreshHomeAll() },
                                            showSubscriptionBell = appMode == AppMode.MUSIC &&
                                                settings.chartBridgeConfig.isConfigured &&
                                                settings.jellyfinConfig.isConfigured,
                                            subscriptionUnreadCount = subscriptionHubState.unreadCount,
                                            onOpenSubscriptionUpdates = {
                                                showSubscriptionUpdatesSheet = true
                                                viewModel.refreshSubscriptionUpdates(silent = true)
                                            },
                                            onOpenDrawer = { drawerScope.launch { drawerState.open() } },
                                            onSwitchVideoSubMode = { viewModel.switchVideoSubMode(it) },
                                            onOpenSearch = { showSearchScreen = true },
                                            onOpenLibraryPicker = { showLibraryPickerDialog = true },
                                            onOpenQr = { viewModel.setShowLanQrDialog(true) },
                                            onOpenAiPage = { viewModel.selectTab(AppTab.AI_AGENT) }
                                        )
                                    }
                                    activeTabContent(Modifier.weight(1f).fillMaxWidth())
                                }
                            }
                        }
                    }

                    if (isWideLayout) {
                        mainScaffold()
                    } else {
                        val canSwipeDrawer = !isSettingsOpen &&
                            !isAiOpen &&
                            !isAudiobookDetailOpen &&
                            !isMusicCollectionDetailOpen &&
                            !isChartSubPageOpen &&
                            !showSearchScreen &&
                            !showPlaybackQueueSheet
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            gesturesEnabled = canSwipeDrawer,
                            drawerContent = {
                                AppNavigationDrawerSheet(
                                    brandTitle = brandTitle,
                                    appMode = appMode,
                                    videoSubMode = videoSubMode,
                                    isDark = tokens.isDark,
                                    hasActiveMusicTimer = hasActiveMusicTimer,
                                    musicTimerSummary = musicTimerSummary,
                                    showLibraryPicker = showLibraryPickerAction,
                                    activeLibraryLabel = activeLibraryLabel,
                                    showChartImportTasks = settings.chartBridgeConfig.isConfigured,
                                    inFlightImportCount = chartHubState.activeImportCount,
                                    lanRunning = lanStatus.isRunning,
                                    guestCount = lanStatus.activeGuestCount,
                                    onOpenMusicTimer = {
                                        drawerScope.launch { drawerState.close() }
                                        showMusicTimerDialog = true
                                    },
                                    onOpenLibraryPicker = {
                                        drawerScope.launch { drawerState.close() }
                                        showLibraryPickerDialog = true
                                    },
                                    onOpenChartImportTasks = {
                                        drawerScope.launch { drawerState.close() }
                                        viewModel.selectTab(AppTab.DISCOVER)
                                        viewModel.openChartImportTasksScreen()
                                    },
                                    onOpenQr = {
                                        drawerScope.launch { drawerState.close() }
                                        viewModel.setShowLanQrDialog(true)
                                    },
                                    onToggleDayNight = {
                                        viewModel.toggleLightDarkQuick()
                                    },
                                    onSwitchAppMode = { targetMode ->
                                        drawerScope.launch { drawerState.close() }
                                        viewModel.switchAppMode(targetMode)
                                    },
                                    onOpenAiPage = {
                                        drawerScope.launch { drawerState.close() }
                                        viewModel.selectTab(AppTab.AI_AGENT)
                                    },
                                    onOpenSettings = {
                                        drawerScope.launch { drawerState.close() }
                                        viewModel.selectTab(AppTab.SETTINGS)
                                    }
                                )
                            }
                        ) {
                            mainScaffold()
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

            // Non-blocking top floating pill toast (never covers bottom nav, mini-player, or sheet buttons)
            AnimatedVisibility(
                visible = !toastMessage.isNullOrBlank(),
                enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(
                        top = if (!aiActionBanner.isNullOrBlank()) 56.dp else 10.dp,
                        start = 20.dp,
                        end = 20.dp
                    )
                    .testTag("global_snackbar_host")
            ) {
                val activeToastText = toastMessage.orEmpty()
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isStageFullscreen) Color(0xEB222633) else ObsidianSurfaceElevated.copy(alpha = 0.96f),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .border(
                            width = 0.8.dp,
                            color = if (isStageFullscreen) Color(0x33FFFFFF) else ObsidianBorder,
                            shape = RoundedCornerShape(999.dp)
                        )
                        .clickable { viewModel.clearToast() }
                ) {
                    Text(
                        text = activeToastText,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isStageFullscreen) Color(0xFFF6F7FB) else TextPrimary,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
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
                    onConfirm = { req ->
                        viewModel.createJellyfinPlaylist(
                            name = req.name,
                            initialTrack = req.initialTrack,
                            isPublic = req.isPublic,
                            overview = req.overview
                        )
                    }
                )
            }

            addToPlaylistTargetTrack?.let { targetTrack ->
                AddToPlaylistDialog(
                    track = targetTrack,
                    playlists = musicState.playlists,
                    onDismiss = { addToPlaylistTargetTrack = null },
                    onSelectPlaylist = { playlist -> viewModel.addTrackToJellyfinPlaylist(playlist, targetTrack) },
                    onCreateAndAdd = { req ->
                        viewModel.createJellyfinPlaylist(
                            name = req.name,
                            initialTrack = targetTrack,
                            isPublic = req.isPublic,
                            overview = req.overview
                        )
                    }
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

            // Home-screen one-time What's New popup (shown once per version), followed cleanly by Update Reminder if available
            val whatsNewEntry = pendingWhatsNewRelease
            val updatePromptRelease = pendingUpdatePromptRelease
            if (whatsNewEntry != null) {
                WhatsNewDialog(
                    releaseEntry = whatsNewEntry,
                    onDismissAndMarkSeen = { viewModel.dismissWhatsNewAndMarkSeen() }
                )
            } else if (updatePromptRelease != null) {
                AppUpdatePromptDialog(
                    release = updatePromptRelease,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    allowIgnoreVersion = true,
                    onDismissLater = { viewModel.dismissUpdatePromptForSession() },
                    onIgnoreThisVersion = { tag -> viewModel.ignoreUpdatePromptVersion(tag) },
                    onShowNotice = { viewModel.showToast(it) }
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

            if (showSearchScreen) {
                val initialSearchText = when {
                    appMode == AppMode.MUSIC -> musicSearchState.query.ifBlank { musicState.searchQuery }
                    isVideoCinema -> when (videoHubState.activeSource) {
                        VideoSourceTab.JELLYFIN -> videoHubState.jellyfinSearchQuery
                        VideoSourceTab.OPENLIST -> discoverState.searchQuery
                        VideoSourceTab.LOCAL -> videoHubState.localSearchQuery
                    }
                    else -> discoverState.searchQuery
                }
                val searchGridMode = if (appMode == AppMode.MUSIC) {
                    musicState.libraryDisplayLayout == com.example.viewmodel.MusicLibraryDisplayLayout.GRID
                } else {
                    settings.videoGridLayout
                }
                MediaSearchScreen(
                    appMode = appMode,
                    videoSubMode = videoSubMode,
                    initialQuery = initialSearchText,
                    searchHistory = searchHistory,
                    musicState = musicState,
                    musicSearchState = musicSearchState,
                    videoHubState = videoHubState,
                    discoverState = discoverState,
                    localVideos = localVideos,
                    isGridLayout = searchGridMode,
                    onToggleGridLayout = {
                        if (appMode == AppMode.MUSIC) viewModel.toggleMusicLibraryDisplayLayout()
                        else viewModel.toggleVideoGridLayout()
                    },
                    onMusicLiveSearch = { q ->
                        viewModel.updateMusicSearchInput(q)
                    },
                    onLoadMoreMusicSearchTracks = {
                        viewModel.loadMoreMusicSearchTracks()
                    },
                    onSubmitQuery = { q ->
                        when {
                            appMode == AppMode.MUSIC -> viewModel.confirmMusicSearch(q)
                            isVideoCinema -> {
                                viewModel.addSearchHistory(q)
                                viewModel.updateJellyfinVideoSearchQuery(q)
                                viewModel.updateSearchQuery(q)
                                viewModel.searchOpenList()
                                viewModel.updateLocalVideoSearchQuery(q)
                            }
                            else -> {
                                viewModel.addSearchHistory(q)
                                viewModel.updateSearchQuery(q)
                                viewModel.searchOpenList()
                            }
                        }
                    },
                    onRemoveHistory = { viewModel.removeSearchHistoryItem(it) },
                    onClearHistory = { viewModel.clearSearchHistory() },
                    onPlayMusicTrack = { track, _ ->
                        viewModel.playTrackFromSearch(track)
                        viewModel.setStageFullscreen(true)
                    },
                    onPlayAudiobookEpisode = { track ->
                        viewModel.playAudiobookEpisode(
                            track = track,
                            openFullscreen = true
                        )
                    },
                    onToggleMusicFavorite = { viewModel.toggleTrackFavorite(it) },
                    onAddMusicToQueue = { viewModel.addTrackToMusicQueue(it) },
                    onAddMusicToPlaylist = { addToPlaylistTargetTrack = it },
                    onOpenMusicArtist = { artist ->
                        viewModel.selectJellyfinArtist(artist)
                        viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                    },
                    onOpenMusicAlbum = { album ->
                        viewModel.selectJellyfinAlbum(album)
                        viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                    },
                    onOpenMusicPlaylist = { playlist ->
                        viewModel.selectJellyfinPlaylist(playlist)
                        viewModel.selectTab(AppTab.MUSIC_LIBRARY)
                    },
                    isExternalBridgeConfigured = settings.chartBridgeConfig.isConfigured,
                    externalBridgeServiceName = settings.chartBridgeConfig.serviceName,
                    activeExternalImportCount = chartHubState.activeImportCount,
                    onSearchExternalTracks = { q ->
                        viewModel.searchExternalMusicTracks(rawQuery = q, force = true)
                    },
                    onSelectExternalSourceGroup = { groupKey ->
                        viewModel.selectExternalSearchSourceGroup(groupKey)
                    },
                    onPlayExternalTrack = { extTrack ->
                        viewModel.playExternalSearchTrack(extTrack)
                    },
                    onRequestExternalTrackImport = { extTrack ->
                        viewModel.requestExternalTrackImport(extTrack)
                    },
                    onOpenImportTasks = {
                        showSearchScreen = false
                        viewModel.selectTab(AppTab.DISCOVER)
                        viewModel.openChartImportTasksScreen()
                    },
                    onPlayJellyfinVideo = { item, list ->
                        viewModel.playJellyfinVideo(item, list)
                    },
                    onOpenJellyfinSeries = { series ->
                        viewModel.selectVideoSourceTab(VideoSourceTab.JELLYFIN)
                        viewModel.openJellyfinSeries(series)
                        viewModel.selectTab(AppTab.DISCOVER)
                    },
                    onPlayOpenListVideo = { item, list ->
                        viewModel.playOpenListVideoCinema(item, list)
                    },
                    onBrowseOpenListFolder = { path ->
                        viewModel.selectVideoSourceTab(VideoSourceTab.OPENLIST)
                        viewModel.browseFolder(path)
                        viewModel.selectTab(AppTab.DISCOVER)
                    },
                    onOrderKtvRemote = { item, pin ->
                        viewModel.orderRemoteSong(item, pin)
                    },
                    onPlayLocalVideo = { video, list ->
                        viewModel.playLocalVideo(video, list)
                    },
                    onClose = { showSearchScreen = false }
                )
            }

            if (showPlaybackQueueSheet) {
                PlaybackQueueBottomSheet(
                    appMode = appMode,
                    videoSubMode = videoSubMode,
                    musicState = musicState,
                    videoHubState = videoHubState,
                    ktvQueue = activeQueue,
                    onDismiss = { showPlaybackQueueSheet = false },
                    onPlayMusicIndex = { viewModel.playMusicQueueIndex(it) },
                    onRemoveMusicIndex = { viewModel.removeMusicQueueIndex(it) },
                    onCycleMusicPlayMode = { viewModel.cycleMusicPlayMode() },
                    onClearMusicQueue = { viewModel.clearMusicQueue() },
                    onPlayCinemaIndex = { viewModel.playCinemaPlaylistIndex(it) },
                    onPinKtvItem = { viewModel.pinQueueItem(it) },
                    onRemoveKtvItem = { viewModel.removeQueueItem(it) },
                    onClearKtvQueue = { viewModel.clearQueue() }
                )
            }

            if (showSubscriptionUpdatesSheet && settings.chartBridgeConfig.isConfigured) {
                SubscriptionUpdatesBottomSheet(
                    subscriptionState = subscriptionHubState,
                    jellyfinConfig = settings.jellyfinConfig,
                    onDismiss = { showSubscriptionUpdatesSheet = false },
                    onRefresh = { viewModel.refreshSubscriptionUpdates(silent = false) },
                    onMarkAllRead = { viewModel.markAllSubscriptionUpdatesRead() },
                    onPlayUpdate = { update -> viewModel.playSubscriptionUpdate(update) },
                    onOpenAlbum = { update -> viewModel.openSubscriptionUpdateAlbum(update) }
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
        val tokens = KtvTheme.tokens
        Text(
            text = when {
                appMode == AppMode.MUSIC -> "当前：音乐模式"
                videoSubMode == VideoSubMode.KTV -> "当前：视频 · K歌"
                else -> "当前：视频 · 观影"
            },
            style = MaterialTheme.typography.labelMedium,
            color = tokens.accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(end = 10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(tokens.accentSoft)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
    HorizontalDivider(color = ObsidianBorder, thickness = 0.5.dp)
}

@Composable
private fun AiTopHeaderBar(
    onBack: () -> Unit
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("ai_back_btn")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = TextPrimary
                )
            }
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = tokens.accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "AI 助手",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
    HorizontalDivider(color = ObsidianBorder, thickness = 0.5.dp)
}

@Composable
private fun PlanBSidebarNav(
    brandTitle: String,
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    isAudiobookLib: Boolean = false,
    sidebarMode: SidebarDisplayMode = SidebarDisplayMode.EXPANDED,
    isDark: Boolean,
    compactHeight: Boolean = false,
    tabs: List<AppTab>,
    selectedTab: AppTab,
    queueCount: Int,
    podcastUnreadCount: Int = 0,
    lanRunning: Boolean,
    guestCount: Int,
    hasActiveMusicTimer: Boolean = false,
    showLibraryPicker: Boolean = false,
    activeLibraryLabel: String = "",
    hasActiveSearch: Boolean = false,
    showRefreshAction: Boolean = false,
    connectionStatus: HomeConnectionStatus = HomeConnectionStatus.IDLE,
    isRefreshingAll: Boolean = false,
    onRefreshAll: () -> Unit = {},
    showSubscriptionBell: Boolean = false,
    subscriptionUnreadCount: Int = 0,
    onOpenSubscriptionUpdates: () -> Unit = {},
    onSelectTab: (AppTab) -> Unit,
    onSwitchVideoSubMode: (VideoSubMode) -> Unit = {},
    onCycleSidebarMode: () -> Unit = {},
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
    val modeAccent = tokens.accent
    val modeAccentSoft = tokens.accentSoft
    val navCorner = RoundedCornerShape(tokens.buttonCorner)
    val isCompactRail = sidebarMode == SidebarDisplayMode.COMPACT
    val sidebarWidth = when {
        isCompactRail -> 70.dp
        compactHeight -> 192.dp
        else -> 212.dp
    }
    val navItemVertPad = if (compactHeight) 8.dp else 11.dp

    // Outer container fills 100% edge-to-edge height/left without raw white/black margin gaps;
    // inner content respects status bar, nav bar, and display cutout safely.
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .background(ObsidianSurface)
            .border(width = tokens.borderWidth.coerceAtMost(1.dp), color = ObsidianBorder)
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .width(sidebarWidth)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isCompactRail) 6.dp else 10.dp, vertical = if (compactHeight) 8.dp else 14.dp)
                .testTag("hd_nav_rail"),
            horizontalAlignment = if (isCompactRail) Alignment.CenterHorizontally else Alignment.Start
        ) {
            if (isCompactRail) {
                IconButton(
                    onClick = onCycleSidebarMode,
                    modifier = Modifier.testTag("sidebar_collapse_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuOpen,
                        contentDescription = "隐藏左侧栏",
                        tint = modeAccent
                    )
                }
                if (appMode == AppMode.VIDEO) {
                    IconButton(
                        onClick = {
                            onSwitchVideoSubMode(if (isVideoCinema) VideoSubMode.KTV else VideoSubMode.CINEMA)
                        },
                        modifier = Modifier.testTag("video_submode_toggle")
                    ) {
                        Icon(
                            imageVector = if (isVideoKtv) Icons.Default.Mic else Icons.Default.Movie,
                            contentDescription = if (isVideoCinema) "切换到 K 歌子模式" else "切换到观影子模式",
                            tint = modeAccent
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                tabs.forEach { tab ->
                    val selected = selectedTab == tab
                    val label = tabDisplayLabel(tab, appMode, videoSubMode, isAudiobookLib)
                    val icon = tabDisplayIcon(tab, appMode, videoSubMode, isAudiobookLib)
                    IconButton(
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier
                            .clip(navCorner)
                            .background(if (selected) modeAccentSoft else Color.Transparent)
                            .testTag(if (tab == AppTab.AI_AGENT) "header_ai_console_btn" else "hd_nav_${tab.name.lowercase()}")
                    ) {
                        when {
                            tab == AppTab.QUEUE && queueCount > 0 -> {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = modeAccent,
                                            contentColor = tokens.onAccent
                                        ) { Text("$queueCount") }
                                    }
                                ) {
                                    Icon(icon, contentDescription = label, tint = if (selected) modeAccent else TextSecondary)
                                }
                            }
                            tab == AppTab.PODCASTS && podcastUnreadCount > 0 -> {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = ErrorCrimson,
                                            contentColor = Color.White
                                        ) { Text(if (podcastUnreadCount > 99) "99+" else "$podcastUnreadCount") }
                                    }
                                ) {
                                    Icon(icon, contentDescription = label, tint = if (selected) modeAccent else TextSecondary)
                                }
                            }
                            else -> {
                                Icon(icon, contentDescription = label, tint = if (selected) modeAccent else TextSecondary)
                            }
                        }
                    }
                }
                HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 6.dp))
                if (showRefreshAction) {
                    TopBarStatusRefreshButton(
                        connectionStatus = connectionStatus,
                        isRefreshing = isRefreshingAll,
                        onClick = onRefreshAll
                    )
                }
                IconButton(onClick = onOpenSearch, modifier = Modifier.testTag("header_search_btn")) {
                    Icon(Icons.Default.Search, contentDescription = "搜索", tint = if (hasActiveSearch) modeAccent else TextSecondary)
                }
                if (showLibraryPicker) {
                    IconButton(onClick = onOpenLibraryPicker, modifier = Modifier.testTag("header_library_picker_btn")) {
                        Icon(Icons.AutoMirrored.Filled.LibraryBooks, contentDescription = "切换媒体库", tint = modeAccent)
                    }
                }
                if (showSubscriptionBell) {
                    IconButton(
                        onClick = onOpenSubscriptionUpdates,
                        modifier = Modifier.testTag("header_subscription_bell_btn")
                    ) {
                        if (subscriptionUnreadCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = ErrorCrimson,
                                        contentColor = Color.White
                                    ) {
                                        Text(if (subscriptionUnreadCount > 99) "99+" else "$subscriptionUnreadCount")
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "订阅更新提醒",
                                    tint = modeAccent
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.NotificationsNone,
                                contentDescription = "订阅更新提醒",
                                tint = TextSecondary
                            )
                        }
                    }
                }
                IconButton(onClick = onToggleDayNight, modifier = Modifier.testTag("sidebar_day_night_btn")) {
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
                        tint = if (selectedTab == AppTab.SETTINGS) modeAccent else TextSecondary
                    )
                }
                return@Column
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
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
                IconButton(
                    onClick = onCycleSidebarMode,
                    modifier = Modifier.testTag("sidebar_collapse_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuOpen,
                        contentDescription = "收起左侧菜单",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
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
                val label = tabDisplayLabel(tab, appMode, videoSubMode, isAudiobookLib)
                val icon = tabDisplayIcon(tab, appMode, videoSubMode, isAudiobookLib)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (compactHeight) 1.dp else 2.dp)
                        .clip(navCorner)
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
                    when {
                        tab == AppTab.QUEUE && queueCount > 0 -> {
                            Text(
                                text = "$queueCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.onAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(modeAccent)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        tab == AppTab.PODCASTS && podcastUnreadCount > 0 -> {
                            Text(
                                text = if (podcastUnreadCount > 99) "99+" else "$podcastUnreadCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(ErrorCrimson)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = if (compactHeight) 6.dp else 10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showRefreshAction) {
                    TopBarStatusRefreshButton(
                        connectionStatus = connectionStatus,
                        isRefreshing = isRefreshingAll,
                        onClick = onRefreshAll
                    )
                }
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
                if (showSubscriptionBell) {
                    IconButton(
                        onClick = onOpenSubscriptionUpdates,
                        modifier = Modifier.testTag("header_subscription_bell_btn")
                    ) {
                        if (subscriptionUnreadCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = ErrorCrimson,
                                        contentColor = Color.White
                                    ) {
                                        Text(if (subscriptionUnreadCount > 99) "99+" else "$subscriptionUnreadCount")
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "订阅更新提醒",
                                    tint = modeAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.NotificationsNone,
                                contentDescription = "订阅更新提醒",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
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
                    .clip(navCorner)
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
}

@Composable
private fun TopBarStatusRefreshButton(
    connectionStatus: HomeConnectionStatus,
    isRefreshing: Boolean,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val effectiveStatus = if (isRefreshing) HomeConnectionStatus.SYNCING else connectionStatus
    val statusDotColor = when (effectiveStatus) {
        HomeConnectionStatus.ONLINE -> EmeraldReady
        HomeConnectionStatus.OFFLINE -> Color(0xFFF59E0B)
        HomeConnectionStatus.SYNCING -> tokens.accent
        HomeConnectionStatus.IDLE -> Color.Transparent
    }
    val statusDescription = when (effectiveStatus) {
        HomeConnectionStatus.ONLINE -> "已连接，点击刷新状态"
        HomeConnectionStatus.OFFLINE -> "离线缓存模式，点击重连刷新"
        HomeConnectionStatus.SYNCING -> "正在刷新同步"
        HomeConnectionStatus.IDLE -> "点击刷新状态"
    }
    IconButton(
        onClick = onClick,
        enabled = !isRefreshing,
        modifier = Modifier.testTag("home_overall_refresh_btn")
    ) {
        if (isRefreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = tokens.accent
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = statusDescription,
                    tint = if (effectiveStatus == HomeConnectionStatus.OFFLINE) Color(0xFFF59E0B) else TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                if (statusDotColor != Color.Transparent) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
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
    isAiSelected: Boolean,
    lanRunning: Boolean,
    hasActiveMusicTimer: Boolean = false,
    showLibraryPicker: Boolean = false,
    activeLibraryLabel: String = "",
    hasActiveSearch: Boolean = false,
    showRefreshAction: Boolean = false,
    connectionStatus: HomeConnectionStatus = HomeConnectionStatus.IDLE,
    isRefreshingAll: Boolean = false,
    onRefreshAll: () -> Unit = {},
    showSubscriptionBell: Boolean = false,
    subscriptionUnreadCount: Int = 0,
    onOpenSubscriptionUpdates: () -> Unit = {},
    onOpenDrawer: () -> Unit,
    onSwitchVideoSubMode: (VideoSubMode) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenLibraryPicker: () -> Unit = {},
    onOpenQr: () -> Unit,
    onOpenAiPage: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val isVideoKtv = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV
    val modeAccent = tokens.accent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f)
        ) {
            // Classic Android Top-Left Drawer Menu Button (also accessible via left-edge swipe)
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("header_drawer_btn")
            ) {
                if (hasActiveMusicTimer && appMode == AppMode.MUSIC) {
                    BadgedBox(
                        badge = {
                            Badge(containerColor = modeAccent)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "打开左侧菜单",
                            tint = TextPrimary
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "打开左侧菜单",
                        tint = TextPrimary
                    )
                }
            }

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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (showLibraryPicker) Modifier.clickable(onClick = onOpenLibraryPicker)
                            else Modifier
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("header_library_picker_btn")
                ) {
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = activeLibraryLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "切换媒体库",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showRefreshAction) {
                TopBarStatusRefreshButton(
                    connectionStatus = connectionStatus,
                    isRefreshing = isRefreshingAll,
                    onClick = onRefreshAll
                )
            }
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
            if (showSubscriptionBell) {
                IconButton(
                    onClick = onOpenSubscriptionUpdates,
                    modifier = Modifier.testTag("header_subscription_bell_btn")
                ) {
                    if (subscriptionUnreadCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = ErrorCrimson,
                                    contentColor = Color.White
                                ) {
                                    Text(if (subscriptionUnreadCount > 99) "99+" else "$subscriptionUnreadCount")
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "订阅更新提醒",
                                tint = modeAccent
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.NotificationsNone,
                            contentDescription = "订阅更新提醒",
                            tint = TextSecondary
                        )
                    }
                }
            }
            if (isVideoKtv) {
                IconButton(onClick = onOpenQr, modifier = Modifier.testTag("header_qr_btn")) {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = "扫码点歌",
                        tint = if (lanRunning) EmeraldReady else TextSecondary
                    )
                }
            }
            // AI Assistant placed cleanly at top-right (replacing old Settings slot)
            IconButton(
                onClick = onOpenAiPage,
                modifier = Modifier.testTag("header_ai_console_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "AI 助手",
                    tint = if (isAiSelected) modeAccent else TextSecondary
                )
            }
        }
    }
}

@Composable
private fun PlanBBottomNavBar(
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    isAudiobookLib: Boolean = false,
    tabs: List<AppTab>,
    selectedTab: AppTab,
    queueCount: Int,
    podcastUnreadCount: Int = 0,
    onSelectTab: (AppTab) -> Unit
) {
    val tokens = KtvTheme.tokens
    val activeAccent = tokens.accent
    val activeIndicator = tokens.accentSoft

    NavigationBar(
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.testTag("bottom_nav_bar")
    ) {
        tabs.forEach { tab ->
            val label = tabDisplayLabel(tab, appMode, videoSubMode, isAudiobookLib)
            val icon = tabDisplayIcon(tab, appMode, videoSubMode, isAudiobookLib)
            NavigationBarItem(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                icon = {
                    when {
                        tab == AppTab.QUEUE && queueCount > 0 -> {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = activeAccent,
                                        contentColor = tokens.onAccent
                                    ) { Text("$queueCount") }
                                }
                            ) {
                                Icon(icon, contentDescription = label)
                            }
                        }
                        tab == AppTab.PODCASTS && podcastUnreadCount > 0 -> {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = ErrorCrimson,
                                        contentColor = Color.White
                                    ) { Text(if (podcastUnreadCount > 99) "99+" else "$podcastUnreadCount") }
                                }
                            ) {
                                Icon(icon, contentDescription = label)
                            }
                        }
                        else -> {
                            Icon(icon, contentDescription = label)
                        }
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

private fun tabDisplayLabel(
    tab: AppTab,
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    isAudiobookLib: Boolean = false
): String = when {
    appMode == AppMode.MUSIC && isAudiobookLib && tab == AppTab.DISCOVER -> "首页"
    appMode == AppMode.MUSIC && isAudiobookLib && tab == AppTab.PODCASTS -> "播客"
    appMode == AppMode.MUSIC && isAudiobookLib && tab == AppTab.MUSIC_LIBRARY -> "有声书"
    appMode == AppMode.MUSIC && tab == AppTab.DISCOVER -> "发现"
    appMode == AppMode.MUSIC && tab == AppTab.PODCASTS -> "播客"
    appMode == AppMode.MUSIC && tab == AppTab.MUSIC_LIBRARY -> "媒体库"
    appMode == AppMode.MUSIC && tab == AppTab.QUEUE -> "播放列表"
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA && tab == AppTab.DISCOVER -> "视频"
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA && tab == AppTab.QUEUE -> "片单"
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV && tab == AppTab.DISCOVER -> "点歌"
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV && tab == AppTab.QUEUE -> "排麦"
    else -> tab.label
}

private fun tabDisplayIcon(
    tab: AppTab,
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    isAudiobookLib: Boolean = false
): ImageVector = when {
    appMode == AppMode.MUSIC && isAudiobookLib && tab == AppTab.DISCOVER -> Icons.Default.Home
    appMode == AppMode.MUSIC && isAudiobookLib && tab == AppTab.PODCASTS -> Icons.Default.Podcasts
    appMode == AppMode.MUSIC && isAudiobookLib && tab == AppTab.MUSIC_LIBRARY -> Icons.AutoMirrored.Filled.MenuBook
    appMode == AppMode.MUSIC && tab == AppTab.DISCOVER -> Icons.Default.Explore
    tab == AppTab.PODCASTS -> Icons.Default.Podcasts
    appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA && tab == AppTab.DISCOVER -> Icons.Default.VideoLibrary
    tab == AppTab.MUSIC_LIBRARY -> Icons.Default.LibraryMusic
    tab == AppTab.DISCOVER -> Icons.Default.MusicNote
    tab == AppTab.QUEUE -> Icons.AutoMirrored.Filled.QueueMusic
    tab == AppTab.SINGERS -> Icons.Default.EmojiEvents
    tab == AppTab.CACHE -> Icons.Default.DownloadDone
    tab == AppTab.AI_AGENT -> Icons.Default.AutoAwesome
    else -> Icons.Default.Settings
}
