package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.view.LayoutInflater
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.ai.VoiceEngineState
import com.example.ai.VoiceUiStatus
import com.example.data.local.CachedSongEntity
import com.example.data.local.QueueItemEntity
import com.example.data.model.AudioTrackOption
import com.example.data.model.DownloadStatus
import com.example.data.model.LanServerStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.RemoteMediaItem
import com.example.data.model.SubtitleCue
import com.example.data.model.SubtitleTrackOption
import com.example.data.model.VideoResizeMode
import com.example.data.model.VideoSourceType
import com.example.data.model.VideoSubMode
import com.example.data.subtitle.SubtitleParser
import com.example.player.PlayerUiState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.VideoHubUiState
import com.example.viewmodel.formatVideoSpeedLabel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ActiveGestureMode {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK
}

private enum class FullscreenSideDrawer {
    NONE,
    KTV_QUEUE,
    TRACKS_AND_SUBTITLES,
    CINEMA_PLAYLIST
}

/**
 * Unified Dual-Mode Fullscreen Video Player:
 * - Hosts a single stable Media3 [PlayerView] across all three video sources (Jellyfin, OpenList, Local SAF)
 *   and across both [VideoSubMode.CINEMA] and [VideoSubMode.KTV] so switching sub-modes never interrupts playback.
 * - Cinema sub-mode provides brightness/volume/seek gestures, long-press 2x boost, speed selector,
 *   multi-audio & embedded/SAF external subtitle tracks, resize modes, portrait/landscape rotation, and screen lock.
 * - KTV sub-mode provides vocal/accompaniment toggle, glowing dual-line Karaoke lyrics, quick order drawer,
 *   and instant-stream fallback while downloading.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoFullscreenStage(
    exoPlayer: ExoPlayer,
    videoSubMode: VideoSubMode,
    playerState: PlayerUiState,
    videoHubState: VideoHubUiState,
    currentQueueItem: QueueItemEntity?,
    currentSong: CachedSongEntity?,
    activeQueue: List<QueueItemEntity>,
    discoverItems: List<RemoteMediaItem>,
    quickSearchQuery: String,
    lanStatus: LanServerStatus,
    subtitleCues: List<SubtitleCue>,
    subtitleFontSizeSp: Float,
    voiceStatus: VoiceUiStatus,
    onSwitchVideoSubMode: (VideoSubMode) -> Unit,
    onExitFullscreen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onReplay: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onToggleVocal: () -> Unit,
    onCycleResizeMode: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    onSelectSubtitleTrack: (SubtitleTrackOption?) -> Unit,
    onOpenSubtitles: () -> Unit,
    onAttachLocalSubtitleUri: (Uri) -> Unit,
    onCacheCurrentOpenListVideo: () -> Unit,
    onStreamKtvNow: () -> Unit,
    onPlayCinemaPlaylistIndex: (Int) -> Unit,
    onRestartFromBeginning: () -> Unit,
    onDismissResumeNotice: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetryDownload: (Long) -> Unit,
    onQuickSearchChange: (String) -> Unit,
    onQuickOrderRemote: (RemoteMediaItem, Boolean) -> Unit,
    onPinQueueItem: (Long) -> Unit,
    onRemoveQueueItem: (Long) -> Unit,
    onOpenQr: () -> Unit,
    onVoiceClick: () -> Unit,
    onOpenAiConsole: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val tokens = KtvTheme.tokens
    val hudAccent = tokens.accent
    val hudOnAccent = tokens.onAccent
    val hudSurfaceBase = if (tokens.isDark) {
        lerp(tokens.surface, Color(0xFF0A0D12), 0.30f)
    } else {
        lerp(tokens.surface, Color(0xFF0E1118), 0.78f)
    }
    val hudSurface = hudSurfaceBase.copy(alpha = 0.84f)
    val hudSurfaceActive = lerp(hudSurfaceBase, hudAccent, 0.26f).copy(alpha = 0.90f)
    val hudBorder = lerp(tokens.border, Color.White, 0.20f).copy(alpha = 0.24f)
    val hudBorderWidth = tokens.borderWidth.coerceIn(0.5.dp, 1.5.dp)
    val hudPillShape = RoundedCornerShape(tokens.buttonCorner)
    val hudCardShape = RoundedCornerShape(tokens.cardCorner)

    val isCinema = videoSubMode == VideoSubMode.CINEMA
    val hasActiveVideoSurface = !playerState.loadedLocalPath.isNullOrBlank() ||
        !playerState.loadedContentUri.isNullOrBlank() ||
        (!playerState.loadedStreamUrl.isNullOrBlank() && !playerState.isAudioOnlyStream)

    val isDownloadingKtvWithoutSurface = !isCinema &&
        !hasActiveVideoSurface &&
        currentQueueItem != null &&
        currentSong != null

    var showHud by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showUnlockOverlay by remember { mutableStateOf(false) }
    var activeDrawer by remember { mutableStateOf(FullscreenSideDrawer.NONE) }
    var showSpeedRow by remember { mutableStateOf(false) }

    // Gesture states (Cinema sub-mode)
    var gestureMode by remember { mutableStateOf(ActiveGestureMode.NONE) }
    var gestureHudLabel by remember { mutableStateOf("") }
    var gestureHudProgress by remember { mutableFloatStateOf(0f) }
    var gestureSeekPreviewMs by remember { mutableLongStateOf(0L) }
    var gestureSeekDeltaSec by remember { mutableStateOf(0L) }
    var isLongPressBoost by remember { mutableStateOf(false) }
    var speedBeforeBoost by remember { mutableFloatStateOf(1.0f) }
    var doubleTapHint by remember { mutableStateOf<String?>(null) }

    // Local subtitle SAF picker (zero storage permissions)
    val localSubtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { onAttachLocalSubtitleUri(it) }
    }

    // Immersive system bars & clean restoration of orientation/brightness on exit
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (window != null) {
                val params = window.attributes
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = params
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Auto-hide HUD after 4s while playing when no drawer/speed panel is open
    LaunchedEffect(showHud, playerState.isPlaying, activeDrawer, showSpeedRow, isLocked) {
        if (showHud && playerState.isPlaying && activeDrawer == FullscreenSideDrawer.NONE && !showSpeedRow && !isLocked) {
            delay(4_000L)
            showHud = false
        }
    }

    // Auto-hide unlock hint after 3s
    LaunchedEffect(showUnlockOverlay, isLocked) {
        if (showUnlockOverlay && isLocked) {
            delay(3_000L)
            showUnlockOverlay = false
        }
    }

    // Auto-hide double-tap feedback icon
    LaunchedEffect(doubleTapHint) {
        if (doubleTapHint != null) {
            delay(750L)
            doubleTapHint = null
        }
    }

    // Auto-dismiss resume notice banner after 6.5s
    LaunchedEffect(videoHubState.resumeNoticeMs) {
        if (videoHubState.resumeNoticeMs > 0L) {
            delay(6_500L)
            onDismissResumeNotice()
        }
    }

    // Close incompatible drawer when switching between Cinema & KTV
    LaunchedEffect(videoSubMode) {
        if (videoSubMode == VideoSubMode.CINEMA && activeDrawer == FullscreenSideDrawer.KTV_QUEUE) {
            activeDrawer = FullscreenSideDrawer.NONE
        } else if (videoSubMode == VideoSubMode.KTV && activeDrawer == FullscreenSideDrawer.CINEMA_PLAYLIST) {
            activeDrawer = FullscreenSideDrawer.NONE
        }
        showSpeedRow = false
    }

    val activeCueIndex = remember(subtitleCues, playerState.positionMs, currentSong?.subtitleOffsetMs) {
        SubtitleParser.findActiveCueIndex(
            cues = subtitleCues,
            positionMs = playerState.positionMs,
            offsetMs = currentSong?.subtitleOffsetMs ?: 0L
        )
    }

    val media3ResizeMode = when (playerState.videoResizeMode) {
        VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    val displayTitle = when {
        isCinema && videoHubState.currentVideo != null -> videoHubState.currentVideo.title
        !isCinema && currentQueueItem != null -> currentQueueItem.title
        videoHubState.currentVideo != null -> videoHubState.currentVideo.title
        currentQueueItem != null -> currentQueueItem.title
        else -> if (isCinema) "视频播放舞台" else "K歌舞台"
    }

    val displayMeta = when {
        isCinema && videoHubState.currentVideo != null -> buildList {
            add(videoHubState.currentVideo.sourceType.label)
            if (videoHubState.currentVideo.subtitle.isNotBlank()) add(videoHubState.currentVideo.subtitle)
            add(formatVideoSpeedLabel(playerState.playbackSpeed))
        }.joinToString(" · ")
        !isCinema && currentQueueItem != null -> "点歌人：${currentQueueItem.orderedBy} · ${playerState.activeAudioLabel}"
        else -> playerState.activeAudioLabel
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("ktv_stage_section")
    ) {
        val isWide = maxWidth >= 720.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Main Video Stage Surface + Gesture Overlay + HUD
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(isLocked, isCinema, playerState.playbackSpeed, activeDrawer) {
                        detectTapGestures(
                            onTap = {
                                if (isLocked) {
                                    showUnlockOverlay = !showUnlockOverlay
                                } else if (activeDrawer != FullscreenSideDrawer.NONE) {
                                    activeDrawer = FullscreenSideDrawer.NONE
                                } else {
                                    showSpeedRow = false
                                    showHud = !showHud
                                }
                            },
                            onDoubleTap = {
                                if (!isLocked) {
                                    onTogglePlayPause()
                                    doubleTapHint = if (playerState.isPlaying) "已暂停" else "继续播放"
                                }
                            },
                            onLongPress = {
                                if (!isLocked && isCinema && hasActiveVideoSurface && playerState.isPlaying) {
                                    speedBeforeBoost = playerState.playbackSpeed
                                    isLongPressBoost = true
                                    onSetPlaybackSpeed(2.0f)
                                }
                            },
                            onPress = {
                                tryAwaitRelease()
                                if (isLongPressBoost) {
                                    isLongPressBoost = false
                                    onSetPlaybackSpeed(speedBeforeBoost)
                                }
                            }
                        )
                    }
                    .pointerInput(isLocked, isCinema, hasActiveVideoSurface, playerState.durationMs) {
                        if (isLocked || !isCinema) return@pointerInput
                        var startX = 0f
                        var lockedMode = ActiveGestureMode.NONE
                        var accDx = 0f
                        var accDy = 0f
                        var startBrightness = 0.5f
                        var startVolume = 0.5f
                        var startPositionMs = 0L

                        detectDragGestures(
                            onDragStart = { offset ->
                                startX = offset.x
                                lockedMode = ActiveGestureMode.NONE
                                accDx = 0f
                                accDy = 0f
                                startPositionMs = playerState.positionMs

                                val currentWinBright = activity?.window?.attributes?.screenBrightness ?: -1f
                                startBrightness = if (currentWinBright in 0.01f..1f) currentWinBright else 0.5f

                                val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
                                val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
                                startVolume = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                accDx += dragAmount.x
                                accDy += dragAmount.y

                                if (lockedMode == ActiveGestureMode.NONE) {
                                    val threshold = 18f
                                    if (abs(accDx) > threshold || abs(accDy) > threshold) {
                                        lockedMode = when {
                                            abs(accDx) > abs(accDy) * 1.15f && playerState.durationMs > 0L -> ActiveGestureMode.SEEK
                                            startX < size.width / 2f -> ActiveGestureMode.BRIGHTNESS
                                            else -> ActiveGestureMode.VOLUME
                                        }
                                        gestureMode = lockedMode
                                    }
                                }

                                when (lockedMode) {
                                    ActiveGestureMode.BRIGHTNESS -> {
                                        val delta = (-accDy / (size.height.coerceAtLeast(1) * 0.7f))
                                        val nextB = (startBrightness + delta).coerceIn(0.02f, 1.0f)
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = nextB
                                            win.attributes = lp
                                        }
                                        gestureHudProgress = nextB
                                        gestureHudLabel = "亮度 ${(nextB * 100).roundToInt()}%"
                                    }

                                    ActiveGestureMode.VOLUME -> {
                                        val delta = (-accDy / (size.height.coerceAtLeast(1) * 0.7f))
                                        val nextV = (startVolume + delta).coerceIn(0f, 1.0f)
                                        audioManager?.let { am ->
                                            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            val targetIdx = (nextV * maxVol).roundToInt().coerceIn(0, maxVol)
                                            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0)
                                        }
                                        gestureHudProgress = nextV
                                        gestureHudLabel = "音量 ${(nextV * 100).roundToInt()}%"
                                    }

                                    ActiveGestureMode.SEEK -> {
                                        val duration = playerState.durationMs.coerceAtLeast(1L)
                                        val spanMs = duration.coerceAtMost(180_000L).coerceAtLeast(30_000L)
                                        val deltaMs = ((accDx / size.width.coerceAtLeast(1)) * spanMs).toLong()
                                        val targetMs = (startPositionMs + deltaMs).coerceIn(0L, duration)
                                        gestureSeekPreviewMs = targetMs
                                        gestureSeekDeltaSec = (targetMs - startPositionMs) / 1000L
                                        gestureHudProgress = (targetMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                                        val sign = if (gestureSeekDeltaSec >= 0) "+" else ""
                                        gestureHudLabel = "${MediaFileParser.formatDurationMs(targetMs)} / ${MediaFileParser.formatDurationMs(duration)} (${sign}${gestureSeekDeltaSec}s)"
                                    }

                                    ActiveGestureMode.NONE -> Unit
                                }
                            },
                            onDragEnd = {
                                if (lockedMode == ActiveGestureMode.SEEK && playerState.durationMs > 0L) {
                                    onSeek(gestureSeekPreviewMs)
                                }
                                lockedMode = ActiveGestureMode.NONE
                                gestureMode = ActiveGestureMode.NONE
                            },
                            onDragCancel = {
                                lockedMode = ActiveGestureMode.NONE
                                gestureMode = ActiveGestureMode.NONE
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                // Stable Video Surface (kept alive across Cinema <-> KTV switches!)
                if (hasActiveVideoSurface) {
                    AndroidView(
                        factory = { ctx ->
                            (LayoutInflater.from(ctx).inflate(R.layout.view_ktv_player, null) as PlayerView).apply {
                                player = exoPlayer
                                useController = false
                                keepScreenOn = true
                                resizeMode = media3ResizeMode
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) view.player = exoPlayer
                            if (view.resizeMode != media3ResizeMode) view.resizeMode = media3ResizeMode
                        },
                        onRelease = { view -> view.player = null },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_ktv_stage_bg_1797434639771),
                        contentDescription = "视频播放舞台背景",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.68f))
                    )
                    if (isDownloadingKtvWithoutSurface && currentQueueItem != null && currentSong != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            if (currentSong.downloadStatus == DownloadStatus.FAILED.name) {
                                Text(
                                    text = "缓存失败：${currentSong.errorMessage ?: "请检查网络或媒体源"}",
                                    color = ErrorCrimson,
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    FilledTonalButton(onClick = { onRetryDownload(currentSong.id) }) {
                                        Text("重试下载到本地")
                                    }
                                    OutlinedButton(onClick = onStreamKtvNow) {
                                        Text("直接流式试播", color = hudAccent)
                                    }
                                }
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        progress = { currentSong.downloadProgress.coerceIn(0, 100) / 100f },
                                        modifier = Modifier.size(64.dp),
                                        color = hudAccent,
                                        trackColor = ObsidianSurfaceElevated,
                                        strokeWidth = 5.dp
                                    )
                                    Text("${currentSong.downloadProgress}%", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                                Spacer(Modifier.height(12.dp))
                                Text("正在离线缓存防卡顿：${currentQueueItem.title}", color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(4.dp))
                                val speed = if (currentSong.downloadSpeedBytesPerSec > 0) {
                                    "${MediaFileParser.formatFileSize(currentSong.downloadSpeedBytesPerSec)}/s"
                                } else "准备传输..."
                                Text("${currentQueueItem.orderedBy} · $speed", color = Color.White.copy(alpha = 0.74f), style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(14.dp))
                                OutlinedButton(
                                    onClick = onStreamKtvNow,
                                    shape = hudPillShape,
                                    modifier = Modifier.testTag("stage_ktv_stream_now_btn")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = hudAccent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("不等下载，先流式试播", color = hudAccent)
                                }
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = if (isCinema) Icons.Default.Movie else Icons.Default.Mic,
                                contentDescription = null,
                                tint = hudAccent,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (isCinema) "当前未在播放视频" else "暂未点歌",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (isCinema) "返回视频库选择 Jellyfin / OpenList / 本地视频即可秒播" else "返回点歌台或打开右上角「已点抽屉」快速搜歌",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Audio / playback diagnostic warning banner
                val diagWarning = playerState.playbackError ?: playerState.audioWarning
                if (!diagWarning.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ErrorCrimson.copy(alpha = 0.9f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(diagWarning, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 2)
                    }
                }

                // External / Karaoke Synchronized Subtitle Overlay
                if (hasActiveVideoSurface && subtitleCues.isNotEmpty()) {
                    val activeText = subtitleCues.getOrNull(activeCueIndex)?.text
                    val nextText = if (!isCinema) subtitleCues.getOrNull(activeCueIndex + 1)?.text else null
                    if (!activeText.isNullOrBlank() || !nextText.isNullOrBlank()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = if (isCinema) 0.55f else 0.78f))
                                    )
                                )
                                .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = 20.dp,
                                    bottom = if (showHud && !isLocked) 110.dp else 28.dp
                                )
                                .testTag("karaoke_subtitle_overlay"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (!activeText.isNullOrBlank()) {
                                Text(
                                    text = activeText,
                                    color = Color.White,
                                    fontSize = (if (isCinema) subtitleFontSizeSp else subtitleFontSizeSp + 6f).sp,
                                    fontWeight = if (isCinema) FontWeight.SemiBold else FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        shadow = Shadow(
                                            color = if (isCinema) Color.Black else NeonMagenta,
                                            offset = Offset(0f, 2f),
                                            blurRadius = if (isCinema) 8f else 16f
                                        )
                                    )
                                )
                            }
                            if (!nextText.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = nextText,
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = subtitleFontSizeSp.coerceAtLeast(14f).sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Long-press 2.0x boost floating indicator
                androidx.compose.animation.AnimatedVisibility(
                    visible = isLongPressBoost,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 64.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = hudSurface,
                        modifier = Modifier.border(hudBorderWidth, hudAccent.copy(alpha = 0.72f), RoundedCornerShape(999.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.FastForward, contentDescription = null, tint = hudAccent, modifier = Modifier.size(18.dp))
                            Text("2.0x 倍速快进中", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Center Gesture HUD (Brightness / Volume / Horizontal Seek)
                androidx.compose.animation.AnimatedVisibility(
                    visible = gestureMode != ActiveGestureMode.NONE,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Surface(
                        shape = hudCardShape,
                        color = hudSurface,
                        modifier = Modifier
                            .border(hudBorderWidth, hudBorder, hudCardShape)
                            .testTag("video_gesture_hud")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = when (gestureMode) {
                                    ActiveGestureMode.BRIGHTNESS -> Icons.Default.Brightness6
                                    ActiveGestureMode.VOLUME -> Icons.Default.VolumeUp
                                    else -> Icons.Default.FastForward
                                },
                                contentDescription = null,
                                tint = hudAccent,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = gestureHudLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            LinearProgressIndicator(
                                progress = { gestureHudProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .width(150.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = hudAccent,
                                trackColor = Color.White.copy(alpha = 0.25f)
                            )
                        }
                    }
                }

                // Double-tap Play/Pause brief toast
                androidx.compose.animation.AnimatedVisibility(
                    visible = doubleTapHint != null && gestureMode == ActiveGestureMode.NONE,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = hudSurface
                    ) {
                        Text(
                            text = doubleTapHint.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                // Resume Notice Banner ("已从 xx:xx 续播 · 从头播放")
                androidx.compose.animation.AnimatedVisibility(
                    visible = isCinema && videoHubState.resumeNoticeMs > 0L && !isLocked,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .padding(start = 16.dp, bottom = if (showHud) 128.dp else 28.dp)
                ) {
                    Surface(
                        shape = hudPillShape,
                        color = hudSurface,
                        modifier = Modifier
                            .border(hudBorderWidth, hudAccent.copy(alpha = 0.55f), hudPillShape)
                            .testTag("video_resume_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "已从 ${MediaFileParser.formatDurationMs(videoHubState.resumeNoticeMs)} 续播",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                            Surface(
                                onClick = onRestartFromBeginning,
                                shape = RoundedCornerShape(tokens.buttonCorner.coerceAtMost(10.dp)),
                                color = hudAccent.copy(alpha = 0.24f)
                            ) {
                                Text(
                                    text = "从头播放",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = hudAccent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            IconButton(onClick = onDismissResumeNotice) {
                                Icon(Icons.Default.Close, contentDescription = "关闭续播提示", tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Screen-lock floating Unlock Button (48dp touch target)
                androidx.compose.animation.AnimatedVisibility(
                    visible = isLocked && showUnlockOverlay,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .displayCutoutPadding()
                        .padding(start = 20.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = hudSurface,
                        modifier = Modifier.border(hudBorderWidth, hudAccent.copy(alpha = 0.65f), CircleShape)
                    ) {
                        IconButton(
                            onClick = {
                                isLocked = false
                                showUnlockOverlay = false
                                showHud = true
                            },
                            modifier = Modifier.testTag("video_unlock_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "解除屏幕锁定",
                                tint = hudAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Top Translucent HUD Header
                androidx.compose.animation.AnimatedVisibility(
                    visible = showHud && !isLocked,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.80f), Color.Transparent)))
                            .statusBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Back + Title
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onExitFullscreen,
                                modifier = Modifier.testTag("stage_fullscreen_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "退出全屏",
                                    tint = Color.White
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = displayMeta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Right: Clean minimal Orientation + Lock (+ KTV Queue Drawer in KTV mode only; Cinema/KTV switcher stays on Home)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    activity?.requestedOrientation = if (isLandscape) {
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    }
                                },
                                modifier = Modifier.testTag("video_rotate_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScreenRotation,
                                    contentDescription = if (isLandscape) "切换竖屏" else "切换横屏",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    isLocked = true
                                    showHud = false
                                    showSpeedRow = false
                                    activeDrawer = FullscreenSideDrawer.NONE
                                    showUnlockOverlay = true
                                },
                                modifier = Modifier.testTag("video_lock_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LockOpen,
                                    contentDescription = "锁屏防误触",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            if (!isCinema) {
                                val queueActive = activeDrawer == FullscreenSideDrawer.KTV_QUEUE
                                Surface(
                                    onClick = {
                                        activeDrawer = if (queueActive) {
                                            FullscreenSideDrawer.NONE
                                        } else {
                                            FullscreenSideDrawer.KTV_QUEUE
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (queueActive) hudAccent else hudSurface,
                                    modifier = Modifier
                                        .border(hudBorderWidth, if (queueActive) hudAccent else hudBorder, RoundedCornerShape(999.dp))
                                        .testTag("stage_queue_drawer_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.QueueMusic,
                                            contentDescription = "已点抽屉",
                                            tint = if (queueActive) hudOnAccent else Color.White,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Text(
                                            "${activeQueue.size}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (queueActive) hudOnAccent else Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Floating Unified Dark Translucent Dock (adapts to global Style Pack accent/corners while keeping crisp video contrast)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showHud && !isLocked,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))))
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        // Inline Speed Picker Strip (Cinema)
                        androidx.compose.animation.AnimatedVisibility(visible = isCinema && showSpeedRow) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                    val selected = abs(playerState.playbackSpeed - spd) < 0.04f
                                    Surface(
                                        onClick = {
                                            onSetPlaybackSpeed(spd)
                                            showSpeedRow = false
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) hudAccent else hudSurface,
                                        modifier = Modifier.border(
                                            hudBorderWidth,
                                            if (selected) hudAccent else hudBorder,
                                            RoundedCornerShape(999.dp)
                                        )
                                    ) {
                                        Text(
                                            text = formatVideoSpeedLabel(spd),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) hudOnAccent else Color.White,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Progress Slider
                        if (hasActiveVideoSurface && playerState.durationMs > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = MediaFileParser.formatDurationMs(playerState.positionMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                                Slider(
                                    value = playerState.positionMs.toFloat().coerceIn(0f, playerState.durationMs.toFloat().coerceAtLeast(1f)),
                                    onValueChange = { onSeek(it.toLong()) },
                                    valueRange = 0f..playerState.durationMs.toFloat().coerceAtLeast(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = hudAccent,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(28.dp)
                                        .padding(horizontal = 8.dp)
                                )
                                Text(
                                    text = MediaFileParser.formatDurationMs(playerState.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }

                        // Unified Minimal Dark Action Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isCinema) {
                                if (videoHubState.activePlaylist.size > 1) {
                                    IconButton(onClick = onSkipPrevious, modifier = Modifier.testTag("stage_prev_btn")) {
                                        Icon(Icons.Default.SkipPrevious, contentDescription = "上一集", tint = Color.White)
                                    }
                                }
                                IconButton(onClick = onTogglePlayPause, modifier = Modifier.testTag("stage_play_pause_btn")) {
                                    Icon(
                                        imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "播放或暂停",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                if (videoHubState.activePlaylist.size > 1) {
                                    IconButton(onClick = onSkipNext, modifier = Modifier.testTag("stage_next_btn")) {
                                        Icon(Icons.Default.SkipNext, contentDescription = "下一集", tint = Color.White)
                                    }
                                }

                                Spacer(Modifier.width(4.dp))

                                VideoDockPill(
                                    icon = Icons.Default.Speed,
                                    label = formatVideoSpeedLabel(playerState.playbackSpeed),
                                    tint = if (abs(playerState.playbackSpeed - 1.0f) > 0.04f) hudAccent else Color.White,
                                    active = showSpeedRow || abs(playerState.playbackSpeed - 1.0f) > 0.04f,
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = { showSpeedRow = !showSpeedRow },
                                    tag = "stage_speed_btn"
                                )
                                VideoDockPill(
                                    icon = Icons.Default.Subtitles,
                                    label = "音轨/字幕",
                                    tint = if (playerState.subtitleTracks.any { it.isSelected } || subtitleCues.isNotEmpty()) hudAccent else Color.White,
                                    active = activeDrawer == FullscreenSideDrawer.TRACKS_AND_SUBTITLES,
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = {
                                        activeDrawer = if (activeDrawer == FullscreenSideDrawer.TRACKS_AND_SUBTITLES) {
                                            FullscreenSideDrawer.NONE
                                        } else {
                                            FullscreenSideDrawer.TRACKS_AND_SUBTITLES
                                        }
                                    },
                                    tag = "stage_tracks_btn"
                                )
                                VideoDockPill(
                                    icon = Icons.Default.AspectRatio,
                                    label = playerState.videoResizeMode.label,
                                    tint = Color.White,
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = onCycleResizeMode,
                                    tag = "stage_resize_btn"
                                )
                                if (videoHubState.activePlaylist.size > 1) {
                                    VideoDockPill(
                                        icon = Icons.Default.PlaylistPlay,
                                        label = "选集 (${videoHubState.activePlaylist.size})",
                                        tint = Color.White,
                                        active = activeDrawer == FullscreenSideDrawer.CINEMA_PLAYLIST,
                                        surfaceColor = hudSurface,
                                        activeSurfaceColor = hudSurfaceActive,
                                        borderColor = hudBorder,
                                        accentColor = hudAccent,
                                        onClick = {
                                            activeDrawer = if (activeDrawer == FullscreenSideDrawer.CINEMA_PLAYLIST) {
                                                FullscreenSideDrawer.NONE
                                            } else {
                                                FullscreenSideDrawer.CINEMA_PLAYLIST
                                            }
                                        },
                                        tag = "stage_episodes_btn"
                                    )
                                }
                                val currentOpenList = videoHubState.currentVideo
                                if (currentOpenList != null &&
                                    currentOpenList.sourceType == VideoSourceType.OPENLIST &&
                                    currentOpenList.localFilePath.isNullOrBlank()
                                ) {
                                    VideoDockPill(
                                        icon = Icons.Default.CloudDownload,
                                        label = "缓存",
                                        tint = Color.White,
                                        surfaceColor = hudSurface,
                                        activeSurfaceColor = hudSurfaceActive,
                                        borderColor = hudBorder,
                                        accentColor = hudAccent,
                                        onClick = onCacheCurrentOpenListVideo,
                                        tag = "stage_cache_video_btn"
                                    )
                                }
                                VideoDockPill(
                                    icon = Icons.Default.Mic,
                                    label = if (voiceStatus.state == VoiceEngineState.LISTENING) "聆听中" else "语音",
                                    tint = if (voiceStatus.state == VoiceEngineState.LISTENING) hudAccent else Color.White,
                                    active = voiceStatus.state == VoiceEngineState.LISTENING,
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = onVoiceClick,
                                    tag = "stage_voice_btn"
                                )
                            } else {
                                // KTV Sub-Mode Bottom Dock (unified dark translucent)
                                IconButton(onClick = onTogglePlayPause, modifier = Modifier.testTag("stage_play_pause_btn")) {
                                    Icon(
                                        imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "播停",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                IconButton(onClick = onSkipNext, modifier = Modifier.testTag("stage_next_btn")) {
                                    Icon(Icons.Default.SkipNext, contentDescription = "切歌", tint = Color.White)
                                }
                                IconButton(onClick = onReplay, modifier = Modifier.testTag("stage_replay_btn")) {
                                    Icon(Icons.Default.Replay, contentDescription = "重唱", tint = Color.White)
                                }
                                IconButton(onClick = onToggleRepeatOne, modifier = Modifier.testTag("stage_repeat_btn")) {
                                    Icon(
                                        imageVector = if (playerState.isRepeatOne) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                        contentDescription = "单曲循环",
                                        tint = if (playerState.isRepeatOne) hudAccent else Color.White.copy(alpha = 0.78f)
                                    )
                                }
                                VideoDockPill(
                                    icon = Icons.Default.RecordVoiceOver,
                                    label = playerState.activeAudioLabel.take(8),
                                    tint = hudAccent,
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = onToggleVocal,
                                    tag = "stage_vocal_btn"
                                )
                                VideoDockPill(
                                    icon = Icons.Default.AspectRatio,
                                    label = playerState.videoResizeMode.label,
                                    tint = Color.White,
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = onCycleResizeMode,
                                    tag = "stage_resize_btn"
                                )
                                VideoDockPill(
                                    icon = Icons.Default.Subtitles,
                                    label = if (subtitleCues.isNotEmpty()) "字幕" else "挂字幕",
                                    tint = if (subtitleCues.isNotEmpty()) hudAccent else Color.White,
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = onOpenSubtitles,
                                    tag = "stage_subtitle_btn"
                                )
                                VideoDockPill(
                                    icon = Icons.Default.Mic,
                                    label = if (voiceStatus.state == VoiceEngineState.LISTENING) "聆听中" else "语音",
                                    tint = if (voiceStatus.state == VoiceEngineState.LISTENING) hudAccent else Color.White,
                                    active = voiceStatus.state == VoiceEngineState.LISTENING,
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = onVoiceClick,
                                    tag = "stage_voice_btn"
                                )
                                VideoDockPill(
                                    icon = Icons.Default.GraphicEq,
                                    label = "AI",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    surfaceColor = hudSurface,
                                    activeSurfaceColor = hudSurfaceActive,
                                    borderColor = hudBorder,
                                    accentColor = hudAccent,
                                    onClick = onOpenAiConsole,
                                    tag = "stage_ai_console_btn"
                                )
                            }
                        }
                    }
                }
            }

            // Wide-Screen Docked Side Drawer
            if (activeDrawer != FullscreenSideDrawer.NONE && isWide) {
                FullscreenDrawerContent(
                    drawer = activeDrawer,
                    playerState = playerState,
                    videoHubState = videoHubState,
                    activeQueue = activeQueue,
                    discoverItems = discoverItems,
                    quickSearchQuery = quickSearchQuery,
                    lanStatus = lanStatus,
                    onSelectAudioTrack = onSelectAudioTrack,
                    onSelectSubtitleTrack = onSelectSubtitleTrack,
                    onOpenExternalSubtitleSheet = {
                        activeDrawer = FullscreenSideDrawer.NONE
                        onOpenSubtitles()
                    },
                    onPickLocalSubtitle = {
                        localSubtitlePicker.launch(arrayOf("*/*"))
                    },
                    onPlayCinemaPlaylistIndex = { idx ->
                        onPlayCinemaPlaylistIndex(idx)
                        activeDrawer = FullscreenSideDrawer.NONE
                    },
                    onQuickSearchChange = onQuickSearchChange,
                    onQuickOrderRemote = onQuickOrderRemote,
                    onPinQueueItem = onPinQueueItem,
                    onRemoveQueueItem = onRemoveQueueItem,
                    onOpenQr = onOpenQr,
                    onClose = { activeDrawer = FullscreenSideDrawer.NONE },
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                )
            }
        }

        // Narrow-Screen Overlay Drawer
        if (activeDrawer != FullscreenSideDrawer.NONE && !isWide) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable { activeDrawer = FullscreenSideDrawer.NONE }
            ) {
                FullscreenDrawerContent(
                    drawer = activeDrawer,
                    playerState = playerState,
                    videoHubState = videoHubState,
                    activeQueue = activeQueue,
                    discoverItems = discoverItems,
                    quickSearchQuery = quickSearchQuery,
                    lanStatus = lanStatus,
                    onSelectAudioTrack = onSelectAudioTrack,
                    onSelectSubtitleTrack = onSelectSubtitleTrack,
                    onOpenExternalSubtitleSheet = {
                        activeDrawer = FullscreenSideDrawer.NONE
                        onOpenSubtitles()
                    },
                    onPickLocalSubtitle = {
                        localSubtitlePicker.launch(arrayOf("*/*"))
                    },
                    onPlayCinemaPlaylistIndex = { idx ->
                        onPlayCinemaPlaylistIndex(idx)
                        activeDrawer = FullscreenSideDrawer.NONE
                    },
                    onQuickSearchChange = onQuickSearchChange,
                    onQuickOrderRemote = onQuickOrderRemote,
                    onPinQueueItem = onPinQueueItem,
                    onRemoveQueueItem = onRemoveQueueItem,
                    onOpenQr = onOpenQr,
                    onClose = { activeDrawer = FullscreenSideDrawer.NONE },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(0.84f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

/**
 * Reusable one-tap "观影 | K歌" sub-mode toggle pill used in both the Video mode top bar/sidebar
 * and the Fullscreen Video Stage top bar.
 */
@Composable
fun VideoSubModeTogglePill(
    currentSubMode: VideoSubMode,
    onSwitch: (VideoSubMode) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(ObsidianSurface.copy(alpha = 0.90f))
            .border(tokens.borderWidth, ObsidianBorder, RoundedCornerShape(999.dp))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        VideoSubMode.entries.forEach { mode ->
            val selected = currentSubMode == mode
            val activeBg = tokens.accent
            val activeText = tokens.onAccent
            Surface(
                onClick = { if (!selected) onSwitch(mode) },
                shape = RoundedCornerShape(999.dp),
                color = if (selected) activeBg else Color.Transparent,
                modifier = Modifier.testTag("video_submode_${mode.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (compact) 10.dp else 12.dp,
                        vertical = if (compact) 7.dp else 8.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (mode == VideoSubMode.CINEMA) Icons.Default.Movie else Icons.Default.Mic,
                        contentDescription = mode.label,
                        tint = if (selected) activeText else TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) activeText else TextSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoDockPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    active: Boolean = false,
    surfaceColor: Color,
    activeSurfaceColor: Color,
    borderColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
    tag: String
) {
    val tokens = KtvTheme.tokens
    val pillShape = RoundedCornerShape(tokens.buttonCorner)
    Surface(
        onClick = onClick,
        shape = pillShape,
        color = if (active) activeSurfaceColor else surfaceColor,
        modifier = Modifier
            .border(
                tokens.borderWidth.coerceIn(0.5.dp, 1.5.dp),
                if (active) accentColor.copy(alpha = 0.65f) else borderColor,
                pillShape
            )
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

@Composable
private fun FullscreenDrawerContent(
    drawer: FullscreenSideDrawer,
    playerState: PlayerUiState,
    videoHubState: VideoHubUiState,
    activeQueue: List<QueueItemEntity>,
    discoverItems: List<RemoteMediaItem>,
    quickSearchQuery: String,
    lanStatus: LanServerStatus,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    onSelectSubtitleTrack: (SubtitleTrackOption?) -> Unit,
    onOpenExternalSubtitleSheet: () -> Unit,
    onPickLocalSubtitle: () -> Unit,
    onPlayCinemaPlaylistIndex: (Int) -> Unit,
    onQuickSearchChange: (String) -> Unit,
    onQuickOrderRemote: (RemoteMediaItem, Boolean) -> Unit,
    onPinQueueItem: (Long) -> Unit,
    onRemoveQueueItem: (Long) -> Unit,
    onOpenQr: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (drawer) {
        FullscreenSideDrawer.KTV_QUEUE -> StageQueueDrawerPanel(
            activeQueue = activeQueue,
            discoverItems = discoverItems,
            quickSearchQuery = quickSearchQuery,
            lanStatus = lanStatus,
            onQuickSearchChange = onQuickSearchChange,
            onQuickOrderRemote = onQuickOrderRemote,
            onPinQueueItem = onPinQueueItem,
            onRemoveQueueItem = onRemoveQueueItem,
            onOpenQr = onOpenQr,
            onClose = onClose,
            modifier = modifier
        )

        FullscreenSideDrawer.TRACKS_AND_SUBTITLES -> AudioSubtitleTracksDrawer(
            audioTracks = playerState.audioTracks,
            subtitleTracks = playerState.subtitleTracks,
            onSelectAudioTrack = onSelectAudioTrack,
            onSelectSubtitleTrack = onSelectSubtitleTrack,
            onOpenExternalSubtitleSheet = onOpenExternalSubtitleSheet,
            onPickLocalSubtitle = onPickLocalSubtitle,
            onClose = onClose,
            modifier = modifier
        )

        FullscreenSideDrawer.CINEMA_PLAYLIST -> CinemaEpisodesDrawer(
            videoHubState = videoHubState,
            onPlayIndex = onPlayCinemaPlaylistIndex,
            onClose = onClose,
            modifier = modifier
        )

        FullscreenSideDrawer.NONE -> Unit
    }
}

@Composable
private fun AudioSubtitleTracksDrawer(
    audioTracks: List<AudioTrackOption>,
    subtitleTracks: List<SubtitleTrackOption>,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    onSelectSubtitleTrack: (SubtitleTrackOption?) -> Unit,
    onOpenExternalSubtitleSheet: () -> Unit,
    onPickLocalSubtitle: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val buttonShape = RoundedCornerShape(tokens.buttonCorner)
    Column(
        modifier = modifier
            .background(ObsidianBg.copy(alpha = 0.95f))
            .border(tokens.borderWidth.coerceAtMost(1.dp), ObsidianBorder)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp)
            .testTag("tracks_subtitle_drawer")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("音轨与字幕", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "关闭抽屉", tint = TextSecondary)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Audiotrack, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                    Text("内嵌音轨 (${audioTracks.size})", style = MaterialTheme.typography.labelLarge, color = tokens.accent, fontWeight = FontWeight.Bold)
                }
            }
            if (audioTracks.isEmpty()) {
                item {
                    Text("当前影片仅包含默认音轨", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            } else {
                items(audioTracks, key = { "audio_${it.groupIndex}_${it.trackIndex}" }) { track ->
                    TrackOptionRow(
                        label = track.label,
                        selected = track.isSelected,
                        onClick = { onSelectAudioTrack(track) }
                    )
                }
            }

            item {
                HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(16.dp))
                    Text("内嵌字幕 (${subtitleTracks.size})", style = MaterialTheme.typography.labelLarge, color = EmeraldReady, fontWeight = FontWeight.Bold)
                }
            }

            item {
                val noneSelected = subtitleTracks.none { it.isSelected }
                TrackOptionRow(
                    label = "关闭内嵌字幕",
                    selected = noneSelected,
                    onClick = { onSelectSubtitleTrack(null) }
                )
            }

            items(subtitleTracks, key = { "sub_${it.groupIndex}_${it.trackIndex}" }) { sub ->
                TrackOptionRow(
                    label = sub.label,
                    selected = sub.isSelected,
                    onClick = { onSelectSubtitleTrack(sub) }
                )
            }

            item {
                HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 6.dp))
                Text("外挂字幕", style = MaterialTheme.typography.labelLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onPickLocalSubtitle,
                    shape = buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_pick_local_subtitle_btn")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("加载本地字幕 (.srt / .ass / .lrc)")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenExternalSubtitleSheet,
                    shape = buttonShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("搜索云端 / OpenList 字幕")
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val itemShape = RoundedCornerShape(tokens.buttonCorner)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(itemShape)
            .background(if (selected) tokens.accentSoft else ObsidianSurface)
            .border(
                tokens.borderWidth,
                if (selected) tokens.accent.copy(alpha = 0.55f) else ObsidianBorder,
                itemShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) tokens.accent else TextPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = "已选中", tint = tokens.accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun CinemaEpisodesDrawer(
    videoHubState: VideoHubUiState,
    onPlayIndex: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val itemShape = RoundedCornerShape(tokens.buttonCorner)
    Column(
        modifier = modifier
            .background(ObsidianBg.copy(alpha = 0.95f))
            .border(tokens.borderWidth.coerceAtMost(1.dp), ObsidianBorder)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp)
            .testTag("cinema_episodes_drawer")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "当前片单 / 选集 (${videoHubState.activePlaylist.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "关闭选集抽屉", tint = TextSecondary)
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(videoHubState.activePlaylist, key = { idx, item -> "ep_${idx}_${item.mediaKey}" }) { index, item ->
                val isCurrent = index == videoHubState.activePlaylistIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(itemShape)
                        .background(if (isCurrent) tokens.accentSoft else ObsidianSurface)
                        .border(
                            tokens.borderWidth,
                            if (isCurrent) tokens.accent.copy(alpha = 0.55f) else ObsidianBorder,
                            itemShape
                        )
                        .clickable { onPlayIndex(index) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCurrent) tokens.accent else TextMuted,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isCurrent) tokens.accent else TextPrimary,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.subtitle.isNotBlank()) {
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (isCurrent) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "正在播放", tint = tokens.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
