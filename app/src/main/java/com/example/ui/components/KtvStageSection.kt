package com.example.ui.components

import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicVideo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.ai.AiNodeType
import com.example.ai.VoiceEngineState
import com.example.ai.VoiceUiStatus
import com.example.ai.aiControllable
import com.example.data.local.CachedSongEntity
import com.example.data.local.QueueItemEntity
import com.example.data.model.AppMode
import com.example.data.model.DownloadStatus
import com.example.data.model.JellyfinTrack
import com.example.data.model.LanServerStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicPlayMode
import com.example.data.model.RemoteMediaItem
import com.example.data.model.SubtitleCue
import com.example.data.model.UnifiedVideoItem
import com.example.data.model.VideoResizeMode
import com.example.data.model.VideoSubMode
import com.example.data.subtitle.SubtitleParser
import com.example.player.PlayerUiState
import com.example.viewmodel.formatVideoSpeedLabel
import com.example.ui.screens.AlbumArtThumb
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

/**
 * Plan B Docked Frosted Mini Player Bar (Apple Music / QQ Music TV style).
 * Works seamlessly for both KTV Mode and Jellyfin Music Mode.
 * Tapping the track area or fullscreen button opens the immersive Fullscreen Stage.
 */
@Composable
fun DockedMiniPlayerBar(
    appMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    playerState: PlayerUiState,
    currentVideo: UnifiedVideoItem? = null,
    currentQueueItem: QueueItemEntity?,
    currentSong: CachedSongEntity?,
    currentMusicTrack: JellyfinTrack?,
    musicPlayMode: MusicPlayMode,
    voiceStatus: VoiceUiStatus,
    isWideScreen: Boolean,
    queueCount: Int = 0,
    onTogglePlayPause: () -> Unit,
    onSkipPreviousOrReplay: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleVocalOrPlayMode: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onOpenQueue: () -> Unit = {},
    onOpenQr: () -> Unit = {},
    onVoiceClick: () -> Unit = {},
    onOpenAiConsole: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isVideoCinema = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA
    val isVideoKtv = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV
    val isDownloadingKtv = isVideoKtv &&
        currentSong != null &&
        currentSong.downloadStatus == DownloadStatus.DOWNLOADING.name

    val titleText = when {
        isVideoCinema -> currentVideo?.title ?: currentQueueItem?.title ?: "未在播放 · 从视频库选择影片"
        isVideoKtv -> currentQueueItem?.title ?: currentVideo?.title ?: "暂未点歌 · 点击点歌开唱"
        else -> currentMusicTrack?.title ?: "未在播放 · 从 Jellyfin 选择歌曲"
    }

    val subtitleText = when {
        isVideoCinema -> currentVideo?.let { video ->
            buildList {
                add(video.sourceType.label)
                if (video.subtitle.isNotBlank()) add(video.subtitle)
                add(formatVideoSpeedLabel(playerState.playbackSpeed))
            }.joinToString(" · ")
        } ?: "支持 Jellyfin 影视 · OpenList 秒播 · 本地视频"

        isVideoKtv -> when {
            isDownloadingKtv -> "正在本地缓存 ${currentSong?.downloadProgress ?: 0}% · ${currentQueueItem?.orderedBy.orEmpty()}"
            currentQueueItem != null -> "${currentQueueItem.orderedBy} · ${playerState.activeAudioLabel}"
            else -> "K歌子模式 · 离线缓存防卡顿"
        }

        else -> currentMusicTrack?.let { track ->
            val parts = buildList {
                if (track.isAudiobook) add("有声书")
                if (track.artist.isNotBlank()) add(track.artist)
                if (track.album.isNotBlank()) add(track.album)
            }
            parts.joinToString(" · ").ifBlank { "Jellyfin 无损直连" }
        } ?: "连接 Jellyfin 发现好音乐与有声书"
    }

    val progress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else if (isDownloadingKtv) {
        ((currentSong?.downloadProgress ?: 0) / 100f).coerceIn(0f, 1f)
    } else 0f

    val tokens = KtvTheme.tokens
    val accentColor = tokens.accent

    val voiceActive = voiceStatus.state == VoiceEngineState.LISTENING ||
        voiceStatus.state == VoiceEngineState.THINKING ||
        voiceStatus.state == VoiceEngineState.EXECUTING

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianSurface.copy(alpha = 0.96f))
            .testTag("ktv_mini_player_bar")
    ) {
        // Ultra-thin top progress track
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp),
            color = accentColor,
            trackColor = ObsidianBorder
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left: Clickable Thumbnail + Track Info -> Enter Fullscreen Stage (whole bar left area)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onEnterFullscreen)
                    .padding(vertical = 3.dp)
                    .testTag("mini_player_open_fullscreen_area")
                    .aiControllable("stage_fullscreen", if (appMode == AppMode.MUSIC) "展开播放详情页" else "进入全屏播放", AiNodeType.BUTTON, "STAGE", onClick = onEnterFullscreen),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (appMode == AppMode.MUSIC) {
                    AlbumArtThumb(imageUrl = currentMusicTrack?.imageUrl, sizeDp = 42, cornerDp = 8)
                } else {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(tokens.buttonCorner.coerceAtMost(10.dp)))
                            .background(
                                when {
                                    playerState.isPlaying -> tokens.accentSoft
                                    else -> ObsidianSurfaceElevated
                                }
                            )
                            .border(tokens.borderWidth.coerceAtMost(1.dp), ObsidianBorder, RoundedCornerShape(tokens.buttonCorner.coerceAtMost(10.dp))),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isDownloadingKtv) {
                            CircularProgressIndicator(
                                progress = { (currentSong?.downloadProgress ?: 0) / 100f },
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = accentColor
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MusicVideo,
                                contentDescription = "进入全屏播放舞台",
                                tint = if (playerState.isPlaying) accentColor else TextSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDownloadingKtv) accentColor else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Center Playback Controls
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isWideScreen) {
                    IconButton(
                        onClick = onSkipPreviousOrReplay,
                        modifier = Modifier.testTag("mini_prev_replay_btn")
                    ) {
                        Icon(
                            imageVector = if (isVideoKtv) Icons.Default.Replay else Icons.Default.SkipPrevious,
                            contentDescription = if (isVideoKtv) "重唱" else "上一个",
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .testTag("mini_play_pause_btn")
                        .aiControllable("stage_play_pause", "播放或暂停", AiNodeType.BUTTON, "STAGE", onClick = onTogglePlayPause)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "播放或暂停",
                            tint = tokens.onAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier
                        .testTag("mini_next_btn")
                        .aiControllable("stage_next", "下一个", AiNodeType.BUTTON, "STAGE", onClick = onSkipNext)
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "下一个", tint = TextPrimary, modifier = Modifier.size(24.dp))
                }

                if (isWideScreen) {
                    if (isVideoKtv) {
                        Surface(
                            onClick = onToggleVocalOrPlayMode,
                            shape = RoundedCornerShape(999.dp),
                            color = ObsidianSurfaceElevated,
                            modifier = Modifier
                                .testTag("mini_vocal_btn")
                                .aiControllable("stage_vocal", "切换原唱伴奏", AiNodeType.BUTTON, "STAGE", currentValue = playerState.activeAudioLabel, onClick = onToggleVocalOrPlayMode)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = "原唱伴奏", tint = ElectricCyan, modifier = Modifier.size(15.dp))
                                Text(playerState.activeAudioLabel.take(6), style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            }
                        }
                    } else if (appMode == AppMode.MUSIC) {
                        IconButton(onClick = onToggleVocalOrPlayMode, modifier = Modifier.testTag("mini_music_mode_btn")) {
                            Icon(
                                imageVector = when (musicPlayMode) {
                                    MusicPlayMode.LOOP_ALL -> Icons.Default.Repeat
                                    MusicPlayMode.SHUFFLE -> Icons.Default.Shuffle
                                    MusicPlayMode.LOOP_ONE -> Icons.Default.RepeatOne
                                },
                                contentDescription = musicPlayMode.label,
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Right Actions: Playback Queue Sheet button (replaces standalone Queue tab; Fullscreen & Voice buttons removed)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isWideScreen && isVideoKtv) {
                    IconButton(onClick = onOpenQr, modifier = Modifier.testTag("mini_qr_btn")) {
                        Icon(Icons.Default.QrCode2, contentDescription = "扫码点歌", tint = TextSecondary, modifier = Modifier.size(20.dp))
                    }
                }

                if (queueCount > 0) {
                    Surface(
                        onClick = onOpenQueue,
                        shape = RoundedCornerShape(999.dp),
                        color = tokens.accentSoft,
                        contentColor = accentColor,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("mini_queue_btn")
                            .aiControllable("stage_open_queue", "打开当前播放列表", AiNodeType.BUTTON, "STAGE", onClick = onOpenQueue)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "当前播放列表",
                                tint = accentColor,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = if (queueCount > 99) "99+" else "$queueCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = onOpenQueue,
                        modifier = Modifier
                            .testTag("mini_queue_btn")
                            .aiControllable("stage_open_queue", "打开当前播放列表", AiNodeType.BUTTON, "STAGE", onClick = onOpenQueue)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "当前播放列表",
                            tint = TextSecondary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Mature Commercial KTV Fullscreen Singing Stage + Collapsible Translucent Queue & Quick-Order Drawer.
 */
@OptIn(UnstableApi::class)
@Composable
fun KtvFullscreenStage(
    exoPlayer: ExoPlayer,
    playerState: PlayerUiState,
    currentQueueItem: QueueItemEntity?,
    currentSong: CachedSongEntity?,
    activeQueue: List<QueueItemEntity>,
    discoverItems: List<RemoteMediaItem>,
    quickSearchQuery: String,
    lanStatus: LanServerStatus,
    subtitleCues: List<SubtitleCue>,
    subtitleFontSizeSp: Float,
    voiceStatus: VoiceUiStatus,
    onExitFullscreen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onReplay: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onToggleVocal: () -> Unit,
    onCycleResizeMode: () -> Unit,
    onOpenSubtitles: () -> Unit,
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
    val isLocallyReady = currentSong != null &&
        currentSong.downloadStatus == DownloadStatus.COMPLETED.name &&
        !playerState.loadedLocalPath.isNullOrBlank()

    var showHud by remember { mutableStateOf(true) }
    var showQueueDrawer by remember { mutableStateOf(false) }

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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("ktv_stage_section")
    ) {
        val isWide = maxWidth >= 720.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Left / Fullscreen Video Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { showHud = !showHud },
                contentAlignment = Alignment.Center
            ) {
                if (isLocallyReady) {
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
                        contentDescription = "NeonAuraPlay 舞台背景",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.65f))
                    )
                    if (currentQueueItem != null && currentSong != null) {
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
                                FilledTonalButton(onClick = { onRetryDownload(currentSong.id) }) {
                                    Text("重试下载到本地")
                                }
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        progress = { currentSong.downloadProgress.coerceIn(0, 100) / 100f },
                                        modifier = Modifier.size(64.dp),
                                        color = NeonMagenta,
                                        trackColor = ObsidianSurfaceElevated,
                                        strokeWidth = 5.dp
                                    )
                                    Text("${currentSong.downloadProgress}%", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                                }
                                Spacer(Modifier.height(12.dp))
                                Text("正在下载到本地：${currentQueueItem.title}", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.height(4.dp))
                                val speed = if (currentSong.downloadSpeedBytesPerSec > 0) {
                                    "${MediaFileParser.formatFileSize(currentSong.downloadSpeedBytesPerSec)}/s"
                                } else "准备传输..."
                                Text("${currentQueueItem.orderedBy} · $speed", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("暂未点歌", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text("点左上角返回点歌台，或点右下角「已点抽屉」快速搜歌", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                // Audio / playback diagnostic warning banner
                val diagWarning = playerState.playbackError ?: playerState.audioWarning
                if (!diagWarning.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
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

                // Dual-Line Karaoke Synchronized Lyrics Overlay
                if (isLocallyReady && subtitleCues.isNotEmpty()) {
                    val activeText = subtitleCues.getOrNull(activeCueIndex)?.text
                    val nextText = subtitleCues.getOrNull(activeCueIndex + 1)?.text
                    if (!activeText.isNullOrBlank() || !nextText.isNullOrBlank()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                    )
                                )
                                .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = 24.dp,
                                    bottom = if (showHud) 104.dp else 28.dp
                                )
                                .testTag("karaoke_subtitle_overlay"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (!activeText.isNullOrBlank()) {
                                Text(
                                    text = activeText,
                                    color = Color.White,
                                    fontSize = (subtitleFontSizeSp + 6f).sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        shadow = Shadow(
                                            color = NeonMagenta,
                                            offset = Offset(0f, 2f),
                                            blurRadius = 16f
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

                // Top Translucent HUD Header
                androidx.compose.animation.AnimatedVisibility(
                    visible = showHud,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Surface(
                                onClick = onExitFullscreen,
                                shape = RoundedCornerShape(999.dp),
                                color = ObsidianSurface.copy(alpha = 0.8f),
                                modifier = Modifier.testTag("stage_fullscreen_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回点歌台", tint = Color.White, modifier = Modifier.size(18.dp))
                                    Text("返回点歌", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            if (currentQueueItem != null) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentQueueItem.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "点歌人：${currentQueueItem.orderedBy} · ${playerState.activeAudioLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.72f)
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = { showQueueDrawer = !showQueueDrawer },
                            shape = RoundedCornerShape(999.dp),
                            color = if (showQueueDrawer) NeonMagenta else ObsidianSurface.copy(alpha = 0.8f),
                            modifier = Modifier.testTag("stage_queue_drawer_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "已点抽屉", tint = Color.White, modifier = Modifier.size(18.dp))
                                Text("已点 (${activeQueue.size})", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }
                    }
                }

                // Bottom Floating Translucent KTV Dock
                androidx.compose.animation.AnimatedVisibility(
                    visible = showHud,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        if (isLocallyReady && playerState.durationMs > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(MediaFileParser.formatDurationMs(playerState.positionMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                Slider(
                                    value = playerState.positionMs.toFloat().coerceIn(0f, playerState.durationMs.toFloat().coerceAtLeast(1f)),
                                    onValueChange = { onSeek(it.toLong()) },
                                    valueRange = 0f..playerState.durationMs.toFloat().coerceAtLeast(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = NeonMagenta,
                                        activeTrackColor = NeonMagenta,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                    ),
                                    modifier = Modifier.weight(1f).height(28.dp).padding(horizontal = 8.dp)
                                )
                                Text(MediaFileParser.formatDurationMs(playerState.durationMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(onClick = onTogglePlayPause, modifier = Modifier.testTag("stage_play_pause_btn")) {
                                Icon(if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "播停", tint = NeonMagenta)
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
                                    tint = if (playerState.isRepeatOne) EmeraldReady else Color.White.copy(alpha = 0.75f)
                                )
                            }
                            StageDockPill(
                                icon = Icons.Default.RecordVoiceOver,
                                label = playerState.activeAudioLabel.take(8),
                                tint = ElectricCyan,
                                onClick = onToggleVocal,
                                tag = "stage_vocal_btn"
                            )
                            StageDockPill(
                                icon = Icons.Default.AspectRatio,
                                label = playerState.videoResizeMode.label,
                                tint = Color.White,
                                onClick = onCycleResizeMode,
                                tag = "stage_resize_btn"
                            )
                            StageDockPill(
                                icon = Icons.Default.Subtitles,
                                label = if (subtitleCues.isNotEmpty()) "字幕" else "挂字幕",
                                tint = if (subtitleCues.isNotEmpty()) EmeraldReady else Color.White,
                                onClick = onOpenSubtitles,
                                tag = "stage_subtitle_btn"
                            )
                            StageDockPill(
                                icon = Icons.Default.Mic,
                                label = if (voiceStatus.state == VoiceEngineState.LISTENING) "聆听中" else "语音",
                                tint = if (voiceStatus.state == VoiceEngineState.LISTENING) NeonMagenta else Color.White,
                                onClick = onVoiceClick,
                                tag = "stage_voice_btn"
                            )
                            StageDockPill(
                                icon = Icons.Default.GraphicEq,
                                label = "日志/AI",
                                tint = TextSecondary,
                                onClick = onOpenAiConsole,
                                tag = "stage_ai_console_btn"
                            )
                        }
                    }
                }
            }

            // Collapsible Right Translucent Slide-Over Queue + Quick Search Drawer (wide screen side pane)
            if (showQueueDrawer && isWide) {
                StageQueueDrawerPanel(
                    activeQueue = activeQueue,
                    discoverItems = discoverItems,
                    quickSearchQuery = quickSearchQuery,
                    lanStatus = lanStatus,
                    onQuickSearchChange = onQuickSearchChange,
                    onQuickOrderRemote = onQuickOrderRemote,
                    onPinQueueItem = onPinQueueItem,
                    onRemoveQueueItem = onRemoveQueueItem,
                    onOpenQr = onOpenQr,
                    onClose = { showQueueDrawer = false },
                    modifier = Modifier
                        .width(310.dp)
                        .fillMaxHeight()
                )
            }
        }

        // Narrow screen overlay drawer
        if (showQueueDrawer && !isWide) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showQueueDrawer = false }
            ) {
                StageQueueDrawerPanel(
                    activeQueue = activeQueue,
                    discoverItems = discoverItems,
                    quickSearchQuery = quickSearchQuery,
                    lanStatus = lanStatus,
                    onQuickSearchChange = onQuickSearchChange,
                    onQuickOrderRemote = onQuickOrderRemote,
                    onPinQueueItem = onPinQueueItem,
                    onRemoveQueueItem = onRemoveQueueItem,
                    onOpenQr = onOpenQr,
                    onClose = { showQueueDrawer = false },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(0.84f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun StageDockPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = ObsidianSurface.copy(alpha = 0.82f),
        modifier = Modifier
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
internal fun StageQueueDrawerPanel(
    activeQueue: List<QueueItemEntity>,
    discoverItems: List<RemoteMediaItem>,
    quickSearchQuery: String,
    lanStatus: LanServerStatus,
    onQuickSearchChange: (String) -> Unit,
    onQuickOrderRemote: (RemoteMediaItem, Boolean) -> Unit,
    onPinQueueItem: (Long) -> Unit,
    onRemoveQueueItem: (Long) -> Unit,
    onOpenQr: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val itemShape = RoundedCornerShape(tokens.buttonCorner)
    Column(
        modifier = modifier
            .background(ObsidianBg.copy(alpha = 0.94f))
            .border(tokens.borderWidth.coerceAtMost(1.dp), ObsidianBorder)
            .padding(12.dp)
            .testTag("stage_queue_drawer")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("已点歌单 (${activeQueue.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "收起抽屉", tint = TextSecondary)
            }
        }

        // Inline Quick Search inside Stage Drawer
        OutlinedTextField(
            value = quickSearchQuery,
            onValueChange = onQuickSearchChange,
            placeholder = { Text("不退全屏快速搜歌...", style = MaterialTheme.typography.labelSmall, color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp)) },
            trailingIcon = {
                if (quickSearchQuery.isNotEmpty()) {
                    IconButton(onClick = { onQuickSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "清空", tint = TextSecondary, modifier = Modifier.size(15.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(tokens.inputCorner.coerceAtMost(16.dp)),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = tokens.accent,
                unfocusedBorderColor = ObsidianBorder,
                focusedContainerColor = ObsidianSurface,
                unfocusedContainerColor = ObsidianSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        if (quickSearchQuery.isNotBlank()) {
            val videoMatches = discoverItems.filter { !it.isDirectory && it.isVideo }.take(25)
            Text("快速点歌结果 (${videoMatches.size})", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
            Spacer(Modifier.height(4.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(videoMatches, key = { it.remotePath }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(itemShape)
                            .background(ObsidianSurface)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.artist, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
                        }
                        Button(
                            onClick = { onQuickOrderRemote(item, false) },
                            shape = itemShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("点歌", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(activeQueue, key = { _, it -> it.id }) { idx, item ->
                    val isPlaying = idx == 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(itemShape)
                            .background(if (isPlaying) tokens.accentSoft else ObsidianSurface)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isPlaying) "唱" else "${idx + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPlaying) tokens.accent else TextMuted,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${item.orderedBy} · 第${item.roundIndex}轮", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        if (!isPlaying) {
                            IconButton(onClick = { onPinQueueItem(item.id) }) {
                                Icon(Icons.Default.VerticalAlignTop, contentDescription = "置顶", tint = SpotlightGold, modifier = Modifier.size(17.dp))
                            }
                            IconButton(onClick = { onRemoveQueueItem(item.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "移除", tint = TextMuted, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 8.dp))

        Surface(
            onClick = onOpenQr,
            shape = itemShape,
            color = ObsidianSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(tokens.borderWidth, ObsidianBorder, itemShape)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(20.dp))
                    Column {
                        Text("手机扫码点歌", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        Text(
                            text = if (lanStatus.isRunning) lanStatus.url else "点击开启局域网扫码",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }
                Text("放大", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
            }
        }
    }
}
