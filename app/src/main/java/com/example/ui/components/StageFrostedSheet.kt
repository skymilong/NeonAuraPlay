package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.JellyfinTrack
import com.example.data.model.MusicPlayMode
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Single exclusive overlay sheet state inside [MusicFullscreenStage].
 * Guarantees at most one frosted glass sheet is open at a time and enables
 * deterministic layered [androidx.activity.compose.BackHandler] dismissal.
 */
sealed interface StageOverlaySheet {
    data object Queue : StageOverlaySheet
    data class TimerAndSpeed(val initialTab: MusicTimerTab) : StageOverlaySheet
    data class AddToPlaylist(val track: JellyfinTrack) : StageOverlaySheet
    data class SelectArtist(val artists: List<String>) : StageOverlaySheet
    data class ReplaceSource(val track: JellyfinTrack) : StageOverlaySheet
}

private val GlassFallbackTop = Color(0xFF212430)
private val GlassFallbackBottom = Color(0xFF13151E)

/**
 * Unified album-art-tinted frosted glass bottom sheet (portrait) / right drawer (wide).
 * - Adapts seamlessly to [ambientPalette] and falls back to neutral dark charcoal glass without cover art.
 * - Supports tap-outside scrim dismiss and downward drag gesture on the portrait drag handle/header.
 */
@Composable
fun BoxScope.StageFrostedSheetHost(
    visible: Boolean,
    isWide: Boolean,
    containerHeight: Dp,
    ambientPalette: AlbumBloomPalette?,
    sheetTag: String,
    fixedHeightFraction: Float? = null,
    onDismiss: () -> Unit,
    header: @Composable (MusicOverlayPalette) -> Unit,
    body: @Composable (MusicOverlayPalette) -> Unit
) {
    val fallbackAccent = Color(0xFFF6F7FB)
    val glassPalette = remember(ambientPalette) {
        MusicOverlayPalette.fromImmersiveGlass(ambientPalette, fallbackAccent)
    }

    val targetTop = remember(ambientPalette) {
        if (ambientPalette != null) {
            lerp(GlassFallbackTop, ambientPalette.baseTop, 0.72f)
        } else {
            GlassFallbackTop
        }
    }
    val targetBottom = remember(ambientPalette) {
        if (ambientPalette != null) {
            lerp(GlassFallbackBottom, ambientPalette.baseBottom, 0.72f)
        } else {
            GlassFallbackBottom
        }
    }
    val targetGlow = ambientPalette?.primaryGlow ?: Color(0xFF8C97B5)

    val animTop by animateColorAsState(targetTop, tween(450), label = "glass_sheet_top")
    val animBottom by animateColorAsState(targetBottom, tween(450), label = "glass_sheet_bottom")
    val animGlow by animateColorAsState(targetGlow, tween(450), label = "glass_sheet_glow")

    var dragOffsetPx by remember(visible) { mutableFloatStateOf(0f) }

    // 1. Dark atmospheric scrim
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(190)),
        exit = fadeOut(tween(170))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    // 2. Frosted Glass Sheet Surface
    AnimatedVisibility(
        visible = visible,
        enter = if (isWide) {
            slideInHorizontally(initialOffsetX = { it / 2 }, animationSpec = tween(240)) + fadeIn(tween(200))
        } else {
            slideInVertically(initialOffsetY = { it / 2 }, animationSpec = tween(240)) + fadeIn(tween(200))
        },
        exit = if (isWide) {
            slideOutHorizontally(targetOffsetX = { it / 2 }, animationSpec = tween(200)) + fadeOut(tween(160))
        } else {
            slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(200)) + fadeOut(tween(160))
        },
        modifier = Modifier.align(if (isWide) Alignment.CenterEnd else Alignment.BottomCenter)
    ) {
        val sheetShape = if (isWide) {
            RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp)
        } else {
            RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        }
        val sizeMod = if (isWide) {
            Modifier.width(390.dp).fillMaxHeight()
        } else if (fixedHeightFraction != null) {
            Modifier
                .fillMaxWidth()
                .height((containerHeight * fixedHeightFraction).coerceIn(320.dp, 540.dp))
        } else {
            Modifier
                .fillMaxWidth()
                .heightIn(max = (containerHeight * 0.72f).coerceIn(340.dp, 560.dp))
        }

        Column(
            modifier = sizeMod
                .offset { IntOffset(0, if (!isWide) dragOffsetPx.roundToInt().coerceAtLeast(0) else 0) }
                .clip(sheetShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            animTop.copy(alpha = 0.86f),
                            animBottom.copy(alpha = 0.92f)
                        )
                    )
                )
                .drawBehind {
                    // Subtle album-art radial bloom sheen inside the frosted glass
                    val maxDim = max(size.width, size.height)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                animGlow.copy(alpha = 0.22f),
                                animGlow.copy(alpha = 0.06f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.20f, 0f),
                            radius = maxDim * 0.75f
                        ),
                        radius = maxDim * 0.75f,
                        center = Offset(size.width * 0.20f, 0f)
                    )
                    // Top frosted white reflection sheen
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.09f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height * 0.22f
                        )
                    )
                }
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.07f)
                        )
                    ),
                    shape = sheetShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 16.dp)
                .testTag(sheetTag)
        ) {
            // Draggable handle + header area (vertical swipe-down closes on portrait)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!isWide) {
                            Modifier.pointerInput(onDismiss) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        if (dragOffsetPx > 140f) {
                                            dragOffsetPx = 0f
                                            onDismiss()
                                        } else {
                                            dragOffsetPx = 0f
                                        }
                                    },
                                    onDragCancel = { dragOffsetPx = 0f },
                                    onVerticalDrag = { _, dragAmount ->
                                        dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f)
                                    }
                                )
                            }
                        } else Modifier
                    )
            ) {
                if (!isWide) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.28f))
                    )
                    Spacer(Modifier.height(10.dp))
                }
                header(glassPalette)
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = glassPalette.divider, thickness = 0.7.dp)
            Spacer(Modifier.height(12.dp))

            if (fixedHeightFraction != null || isWide) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    body(glassPalette)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    body(glassPalette)
                }
            }
        }
    }
}

/**
 * Frosted glass Current Queue list body — auto-scrolls near the active track on open.
 */
@Composable
fun StageFrostedQueueBody(
    queue: List<JellyfinTrack>,
    currentIndex: Int,
    palette: MusicOverlayPalette,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit
) {
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "当前播放列表为空",
                color = palette.textMuted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(queue.size, currentIndex) {
        if (currentIndex in queue.indices) {
            runCatching { listState.scrollToItem((currentIndex - 2).coerceAtLeast(0)) }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(queue, key = { idx, item -> "${idx}_${item.id}" }) { idx, item ->
            val isCurrent = idx == currentIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isCurrent) palette.cardBgSelected else Color.Transparent)
                    .then(
                        if (isCurrent) Modifier.border(0.7.dp, palette.borderSelected, RoundedCornerShape(12.dp))
                        else Modifier
                    )
                    .clickable { onPlayQueueIndex(idx) }
                    .padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCurrent) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "正在播放",
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isCurrent) palette.accent else palette.textPrimary,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.artist.isNotBlank()) {
                        Text(
                            text = " · ${item.artist}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isCurrent) palette.accent.copy(alpha = 0.80f) else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { onRemoveQueueIndex(idx) }) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "从队列移除",
                        tint = palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Symmetrical 1/5-width translucent utility deck action button aligned directly above
 * the 5-icon NetEase transport deck on [MusicFullscreenStage].
 */
@Composable
fun StageUtilityDeckButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeTint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentTint = when {
        !enabled -> Color(0x45CBD2E0)
        active -> activeTint
        else -> Color(0xD6F6F7FB)
    }
    val labelTint = when {
        !enabled -> Color(0x40CBD2E0)
        active -> activeTint
        else -> Color(0x99E2E6F0)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active && enabled) activeTint.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentTint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            color = labelTint,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun StageSheetTitleHeader(
    title: String,
    subtitleCount: String? = null,
    palette: MusicOverlayPalette,
    trailing: (@Composable () -> Unit)? = null,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitleCount.isNullOrBlank()) {
                Text(
                    text = subtitleCount,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trailing != null) {
                trailing()
                Spacer(Modifier.width(2.dp))
            }
            IconButton(onClick = onClose, modifier = Modifier.testTag("stage_sheet_close_btn")) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "关闭面板",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun StagePlayModeGlassPill(
    playMode: MusicPlayMode,
    palette: MusicOverlayPalette,
    onClick: () -> Unit
) {
    val modeIcon = when (playMode) {
        MusicPlayMode.LOOP_ALL -> Icons.Default.Repeat
        MusicPlayMode.SHUFFLE -> Icons.Default.Shuffle
        MusicPlayMode.LOOP_ONE -> Icons.Default.RepeatOne
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = palette.pillBg,
        border = BorderStroke(0.7.dp, palette.border)
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 34.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = modeIcon,
                contentDescription = playMode.label,
                tint = palette.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = playMode.label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textPrimary
            )
        }
    }
}
