package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.CreatePlaylistRequest
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicChartTrack
import com.example.data.model.MusicPlayMode
import com.example.data.model.MusicPlaybackSchedule
import com.example.data.model.SubtitleCue
import com.example.data.model.TrackSourceReplaceUiState
import com.example.data.model.extractArtistCandidates
import com.example.data.subtitle.SubtitleParser
import com.example.player.PlayerUiState
import com.example.ui.theme.KtvTheme
import com.example.viewmodel.MusicUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val VinylStageDarkTop = Color(0xFF1D202A)
private val VinylStageDarkMid = Color(0xFF13151C)
private val VinylStageDarkBottom = Color(0xFF0B0C11)
private val VinylTextPrimary = Color(0xFFF6F7FB)
private val VinylTextSecondary = Color(0xB3E2E6F0)
private val VinylTextMuted = Color(0x66CBD2E0)

/**
 * NetEase Cloud Music–inspired Fullscreen Jellyfin Music Player:
 * - Atmospheric album-art blurred backdrop with deep vignette
 * - Classic spinning vinyl turntable with animated metallic tonearm (pauses cleanly in place)
 * - Portrait: tap center canvas to crossfade smoothly between Vinyl Disc and Fullscreen Synced Lyrics
 * - Widescreen/Tablet/TV: balanced 2-column showcase (Spinning Vinyl left + Synced Lyrics right)
 * - Ultra-slim custom progress bar + symmetrical 5-icon NetEase transport deck + rounded queue sheet
 */
@Composable
fun MusicFullscreenStage(
    musicState: MusicUiState,
    playerState: PlayerUiState,
    onExitFullscreen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCyclePlayMode: () -> Unit,
    onSeek: (Long) -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onVoiceClick: () -> Unit,
    onToggleFavorite: (JellyfinTrack) -> Unit = {},
    onStartInstantMix: () -> Unit = {},
    onAddToPlaylist: (JellyfinTrack) -> Unit = {},
    onAddTrackToPlaylist: (JellyfinPlaylist, JellyfinTrack) -> Unit = { _, _ -> },
    onCreatePlaylistAndAdd: (CreatePlaylistRequest) -> Unit = {},
    onSelectSleepTimer: (Int) -> Unit = {},
    onSelectPlaybackSpeed: (Float) -> Unit = {},
    playbackSchedule: MusicPlaybackSchedule = MusicPlaybackSchedule(),
    onSavePlaybackSchedule: (MusicPlaybackSchedule) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    canReplaceSource: Boolean = false,
    replaceSourceState: TrackSourceReplaceUiState = TrackSourceReplaceUiState(),
    onOpenReplaceSource: (JellyfinTrack) -> Unit = {},
    onCloseReplaceSource: () -> Unit = {},
    onReplaceSourceQueryChange: (String) -> Unit = {},
    onSearchReplaceSources: (String) -> Unit = {},
    onSelectReplaceSourceGroup: (String) -> Unit = {},
    onTogglePreviewReplaceCandidate: (MusicChartTrack) -> Unit = {},
    onConfirmReplaceSource: (JellyfinTrack, MusicChartTrack) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val track = musicState.currentTrack
    var activeSheet by remember { mutableStateOf<StageOverlaySheet?>(null) }
    var showLyricsOnPortrait by remember { mutableStateOf(false) }
    var ambientPalette by remember { mutableStateOf<AlbumBloomPalette?>(null) }
    var playlistAddedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val dismissActiveSheet: () -> Unit = {
        if (activeSheet is StageOverlaySheet.ReplaceSource) {
            onCloseReplaceSource()
        }
        activeSheet = null
    }

    DisposableEffect(Unit) {
        onDispose {
            onCloseReplaceSource()
        }
    }

    val handleOpenArtistClick: () -> Unit = {
        val rawArtist = track?.artist?.trim().orEmpty()
        if (rawArtist.isNotEmpty()) {
            val candidates = extractArtistCandidates(
                rawArtist = rawArtist,
                knownArtistNames = musicState.artists.map { it.name }
            )
            when {
                candidates.size == 1 -> onOpenArtist(candidates.first())
                candidates.size > 1 -> activeSheet = StageOverlaySheet.SelectArtist(candidates)
            }
        }
    }

    // Layered BackHandler: while any frosted bottom sheet (Queue / Timer / Add-to-Playlist / SelectArtist / ReplaceSource) is open,
    // system back gesture ONLY closes the sheet instead of exiting the fullscreen player back to Home.
    BackHandler(enabled = activeSheet != null) {
        dismissActiveSheet()
    }

    val stageDepthBlur by animateDpAsState(
        targetValue = if (activeSheet != null) 14.dp else 0.dp,
        animationSpec = tween(durationMillis = 220),
        label = "stage_sheet_depth_blur"
    )

    val activeLyricIndex = remember(musicState.currentLyrics, playerState.positionMs) {
        SubtitleParser.findActiveCueIndex(musicState.currentLyrics, playerState.positionMs, 0L)
    }
    val lyricsListState = rememberLazyListState()

    // Continuous vinyl disc rotation that pauses smoothly at the exact angle without resetting
    val discRotation = remember { Animatable(0f) }
    LaunchedEffect(track?.id) {
        discRotation.snapTo(0f)
    }
    LaunchedEffect(playerState.isPlaying, track?.id) {
        while (isActive && playerState.isPlaying) {
            val start = discRotation.value % 360f
            discRotation.snapTo(start)
            discRotation.animateTo(
                targetValue = start + 360f,
                animationSpec = tween(durationMillis = 22_000, easing = LinearEasing)
            )
        }
    }

    // Tonearm lifts smoothly off the vinyl when paused and rests onto the groove when playing
    val tonearmAngle by animateFloatAsState(
        targetValue = if (playerState.isPlaying) 2f else -24f,
        animationSpec = tween(durationMillis = 420),
        label = "tonearm_angle"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(VinylStageDarkMid)
            .testTag("music_fullscreen_stage")
    ) {
        val containerWidth = maxWidth
        val containerHeight = maxHeight
        val isCompactLandscape = containerWidth > containerHeight && containerHeight < 560.dp
        val isWide = containerWidth >= 680.dp && containerWidth > containerHeight && !isCompactLandscape

        // 1. Dynamic Album-Art Ambient Bloom Backdrop (gracefully falls back to classic dark stage when no cover art)
        AlbumAmbientBloomBackdrop(
            imageUrl = track?.imageUrl,
            isPlaying = playerState.isPlaying,
            fallbackTop = VinylStageDarkTop,
            fallbackMid = VinylStageDarkMid,
            fallbackBottom = VinylStageDarkBottom,
            onPaletteChanged = { ambientPalette = it }
        )

        val luminousHighlight = remember(ambientPalette, tokens.accent) {
            if (ambientPalette != null) {
                androidx.compose.ui.graphics.lerp(ambientPalette!!.primaryGlow, Color(0xFFF6F7FB), 0.35f)
            } else {
                tokens.accent
            }
        }
        val countdownActive = musicState.sleepTimerRemainingSec > 0
        val scheduleActive = playbackSchedule.hasActiveRule
        val timerActive = countdownActive || scheduleActive
        val timerDeckLabel = when {
            countdownActive -> formatSleepTimerCountdown(musicState.sleepTimerRemainingSec)
            scheduleActive -> playbackSchedule.shortBadgeLabel()
            else -> "定时"
        }
        val speedActive = kotlin.math.abs(musicState.playbackSpeed - 1.0f) > 0.02f
        val shortCodec = remember(track?.container) {
            MediaFileParser.formatShortContainer(track?.container, preferAudio = true)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .then(if (stageDepthBlur > 0.5.dp) Modifier.blur(stageDepthBlur) else Modifier)
        ) {
            // 2. Signature NetEase Cloud Music Minimal Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = if (isCompactLandscape) 2.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onExitFullscreen,
                    modifier = Modifier.testTag("music_stage_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "收起播放页",
                        tint = VinylTextPrimary,
                        modifier = Modifier.size(if (isCompactLandscape) 26.dp else 30.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = if (isWide || isCompactLandscape) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = track?.title ?: "未播放歌曲",
                            style = MaterialTheme.typography.titleMedium,
                            color = VinylTextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isCompactLandscape && shortCodec != null) {
                            Text(
                                text = shortCodec,
                                style = MaterialTheme.typography.labelSmall,
                                color = VinylTextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    val artistName = track?.artist?.trim().orEmpty()
                    val albumName = track?.album?.trim().orEmpty()
                    if (artistName.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = handleOpenArtistClick)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("music_stage_artist_btn")
                            ) {
                                Text(
                                    text = artistName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VinylTextPrimary.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "进入歌手主页",
                                    tint = VinylTextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            if (albumName.isNotEmpty()) {
                                Text(
                                    text = "· $albumName",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VinylTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = albumName.ifEmpty { "请从 Jellyfin 音乐库选曲" },
                            style = MaterialTheme.typography.labelMedium,
                            color = VinylTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (canReplaceSource && track != null) {
                    val isReplacingCurrent = replaceSourceState.isReplacingTrack(track.id)
                    IconButton(
                        onClick = {
                            activeSheet = StageOverlaySheet.ReplaceSource(track)
                            onOpenReplaceSource(track)
                        },
                        modifier = Modifier.testTag("music_stage_replace_source_btn")
                    ) {
                        if (isReplacingCurrent) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = luminousHighlight
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "替换音源",
                                tint = VinylTextPrimary.copy(alpha = 0.90f),
                                modifier = Modifier.size(if (isCompactLandscape) 22.dp else 24.dp)
                            )
                        }
                    }
                } else {
                    // Balanced 48dp spacer keeps title centered when replace-source is unavailable
                    Spacer(Modifier.size(48.dp))
                }
            }

            // Shared 5-Icon Light-Glass Utility Deck
            val utilityDeckRow: @Composable (Modifier) -> Unit = { deckMod ->
                Row(
                    modifier = deckMod,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val cleanTrackId = track?.id?.trim().orEmpty()
                    val isTrackFav = cleanTrackId.isNotEmpty() &&
                        musicState.favoriteTracks.any { it.id.trim() == cleanTrackId }
                    val isTrackAddedToPlaylist = cleanTrackId.isNotEmpty() && cleanTrackId in playlistAddedTrackIds
                    StageUtilityDeckButton(
                        icon = if (isTrackFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        label = if (isTrackFav) "已喜欢" else "喜欢",
                        active = isTrackFav,
                        activeTint = Color(0xFFFF6B7A),
                        enabled = track != null,
                        onClick = { track?.let(onToggleFavorite) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_stage_favorite_btn")
                    )
                    StageUtilityDeckButton(
                        icon = if (isTrackAddedToPlaylist) {
                            Icons.AutoMirrored.Filled.PlaylistAddCheck
                        } else {
                            Icons.AutoMirrored.Filled.PlaylistAdd
                        },
                        label = if (isTrackAddedToPlaylist) "已加歌单" else "歌单",
                        active = isTrackAddedToPlaylist,
                        activeTint = luminousHighlight,
                        enabled = track != null,
                        onClick = {
                            track?.let { current ->
                                activeSheet = StageOverlaySheet.AddToPlaylist(current)
                                onAddToPlaylist(current)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_stage_add_playlist_btn")
                    )
                    StageUtilityDeckButton(
                        icon = Icons.Default.AutoAwesome,
                        label = "漫游",
                        active = false,
                        activeTint = luminousHighlight,
                        onClick = onStartInstantMix,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_stage_roam_btn")
                    )
                    StageUtilityDeckButton(
                        icon = Icons.Default.Timer,
                        label = timerDeckLabel,
                        active = timerActive,
                        activeTint = luminousHighlight,
                        onClick = {
                            val targetTab = if (scheduleActive && !countdownActive) {
                                MusicTimerTab.SCHEDULE
                            } else {
                                MusicTimerTab.COUNTDOWN
                            }
                            activeSheet = StageOverlaySheet.TimerAndSpeed(targetTab)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_stage_timer_btn")
                    )
                    StageUtilityDeckButton(
                        icon = Icons.Default.Speed,
                        label = formatPlaybackSpeedLabel(musicState.playbackSpeed),
                        active = speedActive,
                        activeTint = luminousHighlight,
                        onClick = { activeSheet = StageOverlaySheet.TimerAndSpeed(MusicTimerTab.SPEED) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_stage_speed_btn")
                    )
                }
            }

            if (isCompactLandscape) {
                // Dedicated Landscape Phone 2-Column Layout (Zero vertical crushing on 360dp~500dp tall viewports)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        val safeSide = minOf(maxWidth, maxHeight * 0.84f)
                        val discSize = (safeSide * 0.86f).coerceIn(104.dp, 204.dp)
                        NetEaseVinylTurntable(
                            imageUrl = track?.imageUrl,
                            discSize = discSize,
                            rotationDegrees = discRotation.value,
                            tonearmAngle = tonearmAngle,
                            ambientGlowColor = ambientPalette?.primaryGlow,
                            onTogglePlay = onTogglePlayPause
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.62f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        SyncedLyricsPanel(
                            cues = musicState.currentLyrics,
                            activeIndex = activeLyricIndex,
                            listState = lyricsListState,
                            centered = false,
                            compact = true,
                            onSeek = onSeek,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )

                        Spacer(Modifier.height(4.dp))

                        utilityDeckRow(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 2.dp)
                        )

                        NetEaseTransportDeck(
                            playerState = playerState,
                            playMode = musicState.playMode,
                            onSeek = onSeek,
                            onTogglePlayPause = onTogglePlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onCyclePlayMode = onCyclePlayMode,
                            onOpenQueue = { activeSheet = StageOverlaySheet.Queue },
                            compact = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                        )
                    }
                }
            } else {
                // 3. Main Centerpiece Area (Portrait Phone or Tall Tablet/TV)
                if (isWide) {
                    // Widescreen / Tablet / TV — NetEase Cloud Music Desktop/Pad 2-Column Showcase
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 36.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(36.dp)
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            val safeSide = minOf(maxWidth, maxHeight * 0.82f)
                            val discSize = (safeSide * 0.88f).coerceIn(160.dp, 300.dp)
                            NetEaseVinylTurntable(
                                imageUrl = track?.imageUrl,
                                discSize = discSize,
                                rotationDegrees = discRotation.value,
                                tonearmAngle = tonearmAngle,
                                ambientGlowColor = ambientPalette?.primaryGlow,
                                onTogglePlay = onTogglePlayPause
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .padding(vertical = 8.dp)
                        ) {
                            // Metadata header above lyrics (NetEase PC/Pad feel)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = track?.title ?: "未播放歌曲",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = VinylTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (shortCodec != null) {
                                    Text(
                                        text = shortCodec,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VinylTextSecondary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .border(0.6.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            val wideArtist = track?.artist?.trim().orEmpty()
                            val wideAlbum = track?.album?.trim().orEmpty()
                            if (wideArtist.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = handleOpenArtistClick)
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .testTag("music_stage_wide_artist_btn")
                                    ) {
                                        Text(
                                            text = "歌手：$wideArtist",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = VinylTextPrimary.copy(alpha = 0.88f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "进入歌手主页",
                                            tint = VinylTextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    if (wideAlbum.isNotEmpty()) {
                                        Text(
                                            text = "专辑：$wideAlbum",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = VinylTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = wideAlbum.takeIf { it.isNotEmpty() }?.let { "专辑：$it" } ?: "Jellyfin 原生无损直连",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VinylTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(14.dp))

                            SyncedLyricsPanel(
                                cues = musicState.currentLyrics,
                                activeIndex = activeLyricIndex,
                                listState = lyricsListState,
                                centered = false,
                                onSeek = onSeek,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                } else {
                    // Portrait Phone — Iconic NetEase Cloud Music Tap-to-Toggle Vinyl <-> Fullscreen Lyrics
                    val discSize = (containerWidth * 0.68f).coerceIn(200.dp, 286.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = showLyricsOnPortrait,
                            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(220)) },
                            label = "vinyl_lyrics_switch"
                        ) { showingLyrics ->
                            if (showingLyrics) {
                                SyncedLyricsPanel(
                                    cues = musicState.currentLyrics,
                                    activeIndex = activeLyricIndex,
                                    listState = lyricsListState,
                                    centered = true,
                                    onSeek = onSeek,
                                    onBlankTap = { showLyricsOnPortrait = false },
                                    horizontalEdgePadding = 20.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { showLyricsOnPortrait = true },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    NetEaseVinylTurntable(
                                        imageUrl = track?.imageUrl,
                                        discSize = discSize,
                                        rotationDegrees = discRotation.value,
                                        tonearmAngle = tonearmAngle,
                                        ambientGlowColor = ambientPalette?.primaryGlow,
                                        onTogglePlay = { showLyricsOnPortrait = true }
                                    )

                                    Spacer(Modifier.height(22.dp))

                                    // Compact 1-line active lyric teaser right below the vinyl disc
                                    val currentLyricText = musicState.currentLyrics
                                        .getOrNull(activeLyricIndex)
                                        ?.text
                                        ?: musicState.currentLyrics.firstOrNull()?.text
                                        ?: "点击唱片查看完整同步歌词"
                                    Text(
                                        text = currentLyricText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = VinylTextSecondary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Whisper-light Audio Quality / Audiobook Status + Portrait Lyrics Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isWide) 48.dp else 22.dp)
                        .padding(top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val codecTag = shortCodec ?: "SQ"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (track?.isAudiobook == true) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Headphones,
                                    contentDescription = null,
                                    tint = VinylTextPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "有声书 · 断点续播",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VinylTextPrimary
                                )
                            }
                        } else {
                            Text(
                                text = codecTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = VinylTextSecondary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .border(0.7.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            if (track != null && replaceSourceState.isReplacingTrack(track.id)) {
                                Surface(
                                    onClick = {
                                        activeSheet = StageOverlaySheet.ReplaceSource(track)
                                        if (replaceSourceState.targetTrack?.id != track.id) {
                                            onOpenReplaceSource(track)
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = luminousHighlight.copy(alpha = 0.18f),
                                    modifier = Modifier.testTag("music_stage_replacing_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(11.dp),
                                            strokeWidth = 1.6.dp,
                                            color = luminousHighlight
                                        )
                                        Text(
                                            text = "换源中 · ${replaceSourceState.activeStatus.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = luminousHighlight,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = if (playerState.isPlaying) "直连无损播放中" else "已暂停",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VinylTextMuted
                                )
                            }
                        }
                    }

                    if (!isWide) {
                        Surface(
                            onClick = { showLyricsOnPortrait = !showLyricsOnPortrait },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.10f),
                            modifier = Modifier.testTag("music_toggle_lyrics_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lyrics,
                                    contentDescription = null,
                                    tint = VinylTextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (showLyricsOnPortrait) "唱片" else "歌词",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VinylTextPrimary
                                )
                            }
                        }
                    }
                }

                // 4.5 Symmetrical 5-Icon Light-Glass Utility Deck
                utilityDeckRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isWide) 48.dp else 18.dp)
                        .padding(bottom = 6.dp)
                )

                // 5. NetEase-Style Slim Scrubber + Symmetrical 5-Icon Transport Deck
                NetEaseTransportDeck(
                    playerState = playerState,
                    playMode = musicState.playMode,
                    onSeek = onSeek,
                    onTogglePlayPause = onTogglePlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onCyclePlayMode = onCyclePlayMode,
                    onOpenQueue = { activeSheet = StageOverlaySheet.Queue },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isWide) 48.dp else 18.dp)
                        .padding(top = 2.dp, bottom = 18.dp)
                )
            }
        }

        // 6. Unified Album-Tinted Frosted Glass Bottom Sheets (Queue / Timer & Speed / Add to Playlist)
        val currentSheet = activeSheet
        var renderedSheet by remember { mutableStateOf<StageOverlaySheet>(StageOverlaySheet.Queue) }
        if (currentSheet != null) {
            renderedSheet = currentSheet
        }
        val activeSheetTag = when (renderedSheet) {
            is StageOverlaySheet.Queue -> "music_queue_sheet"
            is StageOverlaySheet.TimerAndSpeed -> "music_timer_sheet"
            is StageOverlaySheet.AddToPlaylist -> "music_add_playlist_sheet"
            is StageOverlaySheet.SelectArtist -> "music_select_artist_sheet"
            is StageOverlaySheet.ReplaceSource -> "music_replace_source_sheet"
        }

        StageFrostedSheetHost(
            visible = currentSheet != null,
            isWide = isWide || isCompactLandscape,
            containerHeight = containerHeight,
            ambientPalette = ambientPalette,
            sheetTag = activeSheetTag,
            fixedHeightFraction = when (renderedSheet) {
                is StageOverlaySheet.Queue -> 0.60f
                is StageOverlaySheet.ReplaceSource -> 0.72f
                else -> null
            },
            onDismiss = dismissActiveSheet,
            header = { glassPalette ->
                when (renderedSheet) {
                    is StageOverlaySheet.Queue -> {
                        StageSheetTitleHeader(
                            title = "当前播放",
                            subtitleCount = "(${musicState.queue.size})",
                            palette = glassPalette,
                            trailing = {
                                StagePlayModeGlassPill(
                                    playMode = musicState.playMode,
                                    palette = glassPalette,
                                    onClick = onCyclePlayMode
                                )
                            },
                            onClose = dismissActiveSheet
                        )
                    }
                    is StageOverlaySheet.TimerAndSpeed -> {
                        StageSheetTitleHeader(
                            title = "定时与倍速",
                            palette = glassPalette,
                            onClose = dismissActiveSheet
                        )
                    }
                    is StageOverlaySheet.AddToPlaylist -> {
                        StageSheetTitleHeader(
                            title = "添加到歌单",
                            palette = glassPalette,
                            onClose = dismissActiveSheet
                        )
                    }
                    is StageOverlaySheet.SelectArtist -> {
                        StageSheetTitleHeader(
                            title = "选择歌手主页",
                            palette = glassPalette,
                            onClose = dismissActiveSheet
                        )
                    }
                    is StageOverlaySheet.ReplaceSource -> {
                        StageSheetTitleHeader(
                            title = "替换音源",
                            subtitleCount = replaceSourceState.candidates.size
                                .takeIf { it > 0 }
                                ?.let { "($it)" },
                            palette = glassPalette,
                            onClose = dismissActiveSheet
                        )
                    }
                }
            },
            body = { glassPalette ->
                when (val sheet = renderedSheet) {
                    is StageOverlaySheet.Queue -> {
                        StageFrostedQueueBody(
                            queue = musicState.queue,
                            currentIndex = musicState.currentIndex,
                            palette = glassPalette,
                            onPlayQueueIndex = onPlayQueueIndex,
                            onRemoveQueueIndex = onRemoveQueueIndex
                        )
                    }
                    is StageOverlaySheet.TimerAndSpeed -> {
                        MusicTimerAndSpeedContent(
                            sleepTimerRemainingSec = musicState.sleepTimerRemainingSec,
                            sleepTimerPresetMinutes = musicState.sleepTimerPresetMinutes,
                            playbackSpeed = musicState.playbackSpeed,
                            playbackSchedule = playbackSchedule,
                            initialTab = sheet.initialTab,
                            palette = glassPalette,
                            onSelectSleepTimer = onSelectSleepTimer,
                            onSelectPlaybackSpeed = onSelectPlaybackSpeed,
                            onSavePlaybackSchedule = onSavePlaybackSchedule
                        )
                    }
                    is StageOverlaySheet.AddToPlaylist -> {
                        AddToPlaylistContent(
                            track = sheet.track,
                            playlists = musicState.playlists,
                            palette = glassPalette,
                            onSelectPlaylist = { pl ->
                                onAddTrackToPlaylist(pl, sheet.track)
                                if (pl.canEdit) {
                                    val tid = sheet.track.id.trim()
                                    if (tid.isNotEmpty() && !sheet.track.isChartPreview) {
                                        playlistAddedTrackIds = playlistAddedTrackIds + tid
                                    }
                                    activeSheet = null
                                }
                            },
                            onCreateAndAdd = { req ->
                                onCreatePlaylistAndAdd(req.copy(initialTrack = sheet.track))
                                val tid = sheet.track.id.trim()
                                if (tid.isNotEmpty() && !sheet.track.isChartPreview) {
                                    playlistAddedTrackIds = playlistAddedTrackIds + tid
                                }
                                activeSheet = null
                            }
                        )
                    }
                    is StageOverlaySheet.SelectArtist -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sheet.artists.forEach { artistName ->
                                Surface(
                                    onClick = {
                                        activeSheet = null
                                        onOpenArtist(artistName)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = glassPalette.cardBg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("music_select_artist_item_$artistName")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(glassPalette.accent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = glassPalette.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = artistName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = glassPalette.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "前往歌手主页",
                                            tint = glassPalette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    is StageOverlaySheet.ReplaceSource -> {
                        TrackSourceReplaceSheetBody(
                            targetTrack = sheet.track,
                            replaceState = replaceSourceState,
                            palette = glassPalette,
                            onQueryChange = onReplaceSourceQueryChange,
                            onSearch = onSearchReplaceSources,
                            onSelectSourceGroup = onSelectReplaceSourceGroup,
                            onTogglePreview = onTogglePreviewReplaceCandidate,
                            onConfirmReplace = onConfirmReplaceSource
                        )
                    }
                }
            }
        )
    }
}

/**
 * Iconic NetEase Cloud Music Spinning Vinyl Record + Pivoting Metallic Tonearm.
 */
@Composable
private fun NetEaseVinylTurntable(
    imageUrl: String?,
    discSize: Dp,
    rotationDegrees: Float,
    tonearmAngle: Float,
    ambientGlowColor: Color? = null,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val armAreaHeight = (discSize * 0.22f).coerceIn(44.dp, 68.dp)
    Box(
        modifier = modifier
            .width(discSize + 24.dp)
            .height(discSize + armAreaHeight),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Subtle ambient bloom ring radiating right behind the vinyl when album art palette is present
        if (ambientGlowColor != null) {
            Canvas(modifier = Modifier.size(discSize + 44.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ambientGlowColor.copy(alpha = 0.42f),
                            ambientGlowColor.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
        }

        // Outer translucent frosted glass halo ring (NetEase signature)
        Box(
            modifier = Modifier
                .size(discSize + 14.dp)
                .clip(CircleShape)
                .background((ambientGlowColor ?: Color.White).copy(alpha = if (ambientGlowColor != null) 0.14f else 0.06f))
                .border(1.dp, (ambientGlowColor ?: Color.White).copy(alpha = if (ambientGlowColor != null) 0.24f else 0.10f), CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTogglePlay
                ),
            contentAlignment = Alignment.Center
        ) {
            // Spinning Black Vinyl Disc with grooves & subtle metallic sheen
            Box(
                modifier = Modifier
                    .size(discSize)
                    .graphicsLayer { rotationZ = rotationDegrees },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Base matte black vinyl body
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF1A1B20),
                                Color(0xFF0E0F13),
                                Color(0xFF191B21),
                                Color(0xFF090A0D)
                            ),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )

                    // Subtle diagonal vinyl light reflection (sweep sheen)
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.09f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.White.copy(alpha = 0.07f),
                                Color.Transparent
                            ),
                            center = center
                        ),
                        radius = radius,
                        center = center
                    )

                    // Fine concentric vinyl grooves
                    val innerR = radius * 0.65f
                    val outerR = radius * 0.96f
                    val grooveCount = 14
                    val step = (outerR - innerR) / grooveCount
                    for (i in 0 until grooveCount) {
                        val r = innerR + step * i
                        drawCircle(
                            color = Color.White.copy(alpha = if (i % 3 == 0) 0.065f else 0.03f),
                            radius = r,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    // Crisp outer bevel
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.7f),
                        radius = radius - 1.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Centered Circular Album Art Label
                val artSize = discSize * 0.63f
                Box(
                    modifier = Modifier
                        .size(artSize)
                        .clip(CircleShape)
                        .background(Color(0xFF232734))
                        .border(2.5.dp, Color(0xFF0B0C10), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = VinylTextMuted,
                        modifier = Modifier.size(artSize * 0.36f)
                    )
                    if (!imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = "专辑封面",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Animated Pivoting Metallic Tonearm (唱针/唱臂) anchored at top-center
        Canvas(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(width = discSize * 0.72f, height = armAreaHeight + discSize * 0.44f)
        ) {
            val pivot = Offset(size.width * 0.5f, 14.dp.toPx())

            rotate(degrees = tonearmAngle, pivot = pivot) {
                val elbow = Offset(pivot.x + size.width * 0.16f, pivot.y + size.height * 0.52f)
                val headStart = Offset(elbow.x - size.width * 0.05f, elbow.y + size.height * 0.24f)
                val headTip = Offset(headStart.x - size.width * 0.03f, headStart.y + size.height * 0.11f)

                // Soft shadow under tonearm
                drawLine(
                    color = Color.Black.copy(alpha = 0.35f),
                    start = pivot + Offset(2.dp.toPx(), 4.dp.toPx()),
                    end = elbow + Offset(2.dp.toPx(), 4.dp.toPx()),
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Upper brushed silver arm shaft
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFE7EAF2), Color(0xFFB3BAC8))
                    ),
                    start = pivot,
                    end = elbow,
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Lower angled arm shaft
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFDCE1EC), Color(0xFF9AA3B5))
                    ),
                    start = elbow,
                    end = headStart,
                    strokeWidth = 4.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Cartridge head
                drawLine(
                    color = Color(0xFFECEFF6),
                    start = headStart,
                    end = headTip,
                    strokeWidth = 10.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF343946),
                    start = headStart,
                    end = headTip,
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Pivot hub base (stays stationary while arm rotates)
            drawCircle(
                color = Color.White.copy(alpha = 0.16f),
                radius = 15.dp.toPx(),
                center = pivot
            )
            drawCircle(
                color = Color(0xFFE5E9F2),
                radius = 10.dp.toPx(),
                center = pivot
            )
            drawCircle(
                color = Color(0xFF565E70),
                radius = 4.5.dp.toPx(),
                center = pivot
            )
        }
    }
}

/**
 * Smoothly fading interactive synced lyrics list:
 * - Tapping anywhere on the lyrics area in portrait mode returns to the vinyl/song page without accidental seeks.
 * - Manually scrolling the lyrics reveals a subtle center hairline with an explicit [▶ MM:SS] seek button
 *   for 3.2 seconds, matching NetEase Cloud Music's zero-misclick lyrics interaction.
 */
@Composable
private fun SyncedLyricsPanel(
    cues: List<SubtitleCue>,
    activeIndex: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    centered: Boolean,
    onSeek: (Long) -> Unit,
    onBlankTap: (() -> Unit)? = null,
    compact: Boolean = false,
    horizontalEdgePadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    var isUserBrowsing by remember(cues) { mutableStateOf(false) }

    LaunchedEffect(listState.isScrollInProgress, cues.size) {
        if (cues.isEmpty()) {
            isUserBrowsing = false
        } else if (listState.isScrollInProgress) {
            isUserBrowsing = true
        } else if (isUserBrowsing) {
            delay(3_200L)
            isUserBrowsing = false
        }
    }

    LaunchedEffect(activeIndex, cues.size, isUserBrowsing) {
        if (!isUserBrowsing && activeIndex >= 0 && activeIndex < cues.size) {
            runCatching {
                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
            }
        }
    }

    val centerCueIndex by remember(listState, cues.size) {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty() || cues.isEmpty()) return@derivedStateOf -1
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            visible.minByOrNull { item ->
                kotlin.math.abs((item.offset + item.size / 2) - viewportCenter)
            }?.index?.coerceIn(0, cues.lastIndex) ?: -1
        }
    }

    Box(
        modifier = modifier.testTag("music_synced_lyrics_panel"),
        contentAlignment = Alignment.Center
    ) {
        if (cues.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(onBlankTap) {
                        if (onBlankTap != null) {
                            detectTapGestures(onTap = { onBlankTap() })
                        }
                    }
                    .padding(horizontal = horizontalEdgePadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "纯音乐，请欣赏",
                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        color = VinylTextSecondary
                    )
                    Spacer(Modifier.height(if (compact) 3.dp else 6.dp))
                    Text(
                        text = if (onBlankTap != null) "轻点此处返回唱片页" else "暂未匹配到时间轴歌词",
                        style = MaterialTheme.typography.labelSmall,
                        color = VinylTextMuted
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    horizontal = horizontalEdgePadding,
                    vertical = if (compact) 28.dp else 112.dp
                ),
                verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 20.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(onBlankTap) {
                        if (onBlankTap != null) {
                            detectTapGestures(onTap = { onBlankTap() })
                        }
                    }
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        // Soft top & bottom fade edge mask (NetEase / Apple Music signature)
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.14f to Color.Black,
                                0.86f to Color.Black,
                                1.0f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            ) {
                itemsIndexed(cues) { idx, cue ->
                    val isActive = idx == activeIndex
                    val isFocusedByScroll = isUserBrowsing && idx == centerCueIndex
                    Text(
                        text = cue.text,
                        color = when {
                            isActive -> VinylTextPrimary
                            isFocusedByScroll -> VinylTextPrimary.copy(alpha = 0.82f)
                            else -> Color.White.copy(alpha = 0.40f)
                        },
                        fontSize = when {
                            compact && isActive -> 18.sp
                            compact -> 14.sp
                            isActive -> if (centered) 20.sp else 23.sp
                            else -> if (centered) 15.sp else 17.sp
                        },
                        lineHeight = when {
                            compact && isActive -> 24.sp
                            compact -> 20.sp
                            isActive -> 30.sp
                            else -> 24.sp
                        },
                        fontWeight = if (isActive || isFocusedByScroll) FontWeight.Bold else FontWeight.Normal,
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Explicit scroll-to-seek center hairline & pill (prevents accidental lyric tap seeks)
            val targetCue = cues.getOrNull(centerCueIndex)
            AnimatedVisibility(
                visible = isUserBrowsing && targetCue != null,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(240)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = horizontalEdgePadding)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(0.8.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.30f)
                                    )
                                )
                            )
                    )
                    Surface(
                        onClick = {
                            targetCue?.let { onSeek(it.startMs) }
                            isUserBrowsing = false
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xCC1E222E),
                        border = androidx.compose.foundation.BorderStroke(
                            0.8.dp,
                            Color.White.copy(alpha = 0.32f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lyrics_center_seek_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "定位到此句歌词播放",
                                tint = VinylTextPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = MediaFileParser.formatDurationMs(targetCue?.startMs ?: 0L),
                                style = MaterialTheme.typography.labelSmall,
                                color = VinylTextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * NetEase Cloud Music–style ultra-slim inline scrubber & symmetrical 5-icon transport bar.
 */
@Composable
private fun NetEaseTransportDeck(
    playerState: PlayerUiState,
    playMode: MusicPlayMode,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCyclePlayMode: () -> Unit,
    onOpenQueue: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val dur = playerState.durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val liveFraction = (playerState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isDragging) dragFraction else liveFraction
    val displayPosMs = if (isDragging) (dragFraction * dur).toLong() else playerState.positionMs

    Column(modifier = modifier) {
        // Ultra-slim inline progress bar: [01:24] ----o------ [04:12]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = MediaFileParser.formatDurationMs(displayPosMs),
                style = MaterialTheme.typography.labelSmall,
                color = VinylTextMuted,
                modifier = Modifier.width(38.dp),
                textAlign = TextAlign.End
            )

            SlimMusicScrubber(
                fraction = displayFraction,
                onScrubChange = { frac ->
                    isDragging = true
                    dragFraction = frac
                },
                onScrubFinished = { frac ->
                    isDragging = false
                    onSeek((frac * dur).toLong())
                },
                modifier = Modifier.weight(1f)
            )

            Text(
                text = MediaFileParser.formatDurationMs(playerState.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = VinylTextMuted,
                modifier = Modifier.width(38.dp),
                textAlign = TextAlign.Start
            )
        }

        Spacer(Modifier.height(if (compact) 4.dp else 14.dp))

        // Symmetrical 5-Icon NetEase Transport Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCyclePlayMode,
                modifier = Modifier.testTag("music_play_mode_btn")
            ) {
                Icon(
                    imageVector = playModeIcon(playMode),
                    contentDescription = playMode.label,
                    tint = VinylTextSecondary,
                    modifier = Modifier.size(if (compact) 20.dp else 22.dp)
                )
            }

            IconButton(
                onClick = onPrevious,
                modifier = Modifier.testTag("music_prev_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "上一首",
                    tint = VinylTextPrimary,
                    modifier = Modifier.size(if (compact) 28.dp else 34.dp)
                )
            }

            // Iconic NetEase Translucent Ring Play/Pause Hero Circle
            Box(
                modifier = Modifier
                    .size(if (compact) 52.dp else 64.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .clickable(onClick = onTogglePlayPause)
                    .testTag("music_play_pause_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playerState.isPlaying) "暂停" else "播放",
                    tint = VinylTextPrimary,
                    modifier = Modifier.size(if (compact) 28.dp else 34.dp)
                )
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier.testTag("music_next_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "下一首",
                    tint = VinylTextPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            IconButton(
                onClick = onOpenQueue,
                modifier = Modifier.testTag("music_open_queue_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.QueueMusic,
                    contentDescription = "播放列表",
                    tint = VinylTextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * Custom ultra-slim draggable progress bar (2.5dp track + crisp 10dp thumb, 36dp vertical hit area).
 */
@Composable
private fun SlimMusicScrubber(
    fraction: Float,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var lastDragFrac by remember { mutableFloatStateOf(fraction) }

    Box(
        modifier = modifier
            .height(36.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                    onScrubFinished(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        lastDragFrac = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                        onScrubChange(lastDragFrac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        lastDragFrac = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                        onScrubChange(lastDragFrac)
                    },
                    onDragEnd = { onScrubFinished(lastDragFrac) },
                    onDragCancel = { onScrubFinished(lastDragFrac) }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(12.dp)) {
            val y = size.height / 2f
            val strokeW = 2.5.dp.toPx()
            val thumbX = (size.width * fraction.coerceIn(0f, 1f)).coerceIn(5.dp.toPx(), size.width - 5.dp.toPx())

            // Background track
            drawLine(
                color = Color.White.copy(alpha = 0.20f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            // Active progress track
            drawLine(
                color = Color.White.copy(alpha = 0.88f),
                start = Offset(0f, y),
                end = Offset(thumbX, y),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            // Crisp white glowing thumb dot
            drawCircle(
                color = Color.White.copy(alpha = 0.28f),
                radius = 7.dp.toPx(),
                center = Offset(thumbX, y)
            )
            drawCircle(
                color = Color.White,
                radius = 4.2.dp.toPx(),
                center = Offset(thumbX, y)
            )
        }
    }
}

private fun playModeIcon(mode: MusicPlayMode) = when (mode) {
    MusicPlayMode.LOOP_ALL -> Icons.Default.Repeat
    MusicPlayMode.SHUFFLE -> Icons.Default.Shuffle
    MusicPlayMode.LOOP_ONE -> Icons.Default.RepeatOne
}
