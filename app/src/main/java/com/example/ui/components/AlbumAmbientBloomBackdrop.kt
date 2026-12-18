package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class AlbumBloomPalette(
    val baseTop: Color,
    val baseBottom: Color,
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val accentGlow: Color
)

/**
 * Lightweight zero-dependency album artwork color extractor that produces harmonious,
 * high-contrast ambient bloom colors tailored for dark-mode music player backgrounds.
 */
object AlbumArtColorExtractor {

    private val cache = LruCache<String, AlbumBloomPalette>(48)

    suspend fun loadFromImageUrl(context: Context, imageUrl: String): AlbumBloomPalette? {
        if (imageUrl.isBlank()) return null
        cache.get(imageUrl)?.let { return it }

        return withContext(Dispatchers.IO) {
            val bitmap = runCatching {
                val request = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(64, 64)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
                val drawable = result.drawable
                when (drawable) {
                    is BitmapDrawable -> drawable.bitmap
                    else -> {
                        val w = drawable.intrinsicWidth.coerceIn(16, 64)
                        val h = drawable.intrinsicHeight.coerceIn(16, 64)
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                            val canvas = AndroidCanvas(bmp)
                            drawable.setBounds(0, 0, w, h)
                            drawable.draw(canvas)
                        }
                    }
                }
            }.getOrNull() ?: return@withContext null

            withContext(Dispatchers.Default) {
                extractFromBitmap(bitmap)?.also { palette ->
                    cache.put(imageUrl, palette)
                }
            }
        }
    }

    fun extractFromBitmap(bitmap: Bitmap): AlbumBloomPalette? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null

        val binCount = 24
        val binWeight = FloatArray(binCount)
        val binR = FloatArray(binCount)
        val binG = FloatArray(binCount)
        val binB = FloatArray(binCount)

        var totalPixels = 0
        var sumR = 0f
        var sumG = 0f
        var sumB = 0f

        val stepX = max(1, w / 28)
        val stepY = max(1, h / 28)
        val hsv = FloatArray(3)

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val pixel = bitmap.getPixel(x, y)
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha >= 64) {
                    val r = ((pixel ushr 16) and 0xFF) / 255f
                    val g = ((pixel ushr 8) and 0xFF) / 255f
                    val b = (pixel and 0xFF) / 255f
                    totalPixels++
                    sumR += r
                    sumG += g
                    sumB += b

                    android.graphics.Color.RGBToHSV(
                        (pixel ushr 16) and 0xFF,
                        (pixel ushr 8) and 0xFF,
                        pixel and 0xFF,
                        hsv
                    )
                    val hue = hsv[0]
                    val sat = hsv[1]
                    val value = hsv[2]

                    // Favor colorful mid-tone pixels over pure black/white margins
                    if (sat >= 0.14f && value in 0.10f..0.96f) {
                        val lumComfort = 1f - abs(value - 0.56f) * 0.75f
                        val weight = (0.35f + sat * sat * 2.2f) * lumComfort.coerceAtLeast(0.25f)
                        val bin = ((hue / 360f) * binCount).toInt().coerceIn(0, binCount - 1)
                        binWeight[bin] += weight
                        binR[bin] += r * weight
                        binG[bin] += g * weight
                        binB[bin] += b * weight
                    }
                }
                x += stepX
            }
            y += stepY
        }

        if (totalPixels == 0) return null

        val avgR = (sumR / totalPixels).coerceIn(0f, 1f)
        val avgG = (sumG / totalPixels).coerceIn(0f, 1f)
        val avgB = (sumB / totalPixels).coerceIn(0f, 1f)

        var primaryBin = -1
        var bestWeight = 0f
        for (i in 0 until binCount) {
            if (binWeight[i] > bestWeight) {
                bestWeight = binWeight[i]
                primaryBin = i
            }
        }

        val primaryRaw = if (primaryBin >= 0 && bestWeight > 0.25f) {
            Triple(
                binR[primaryBin] / binWeight[primaryBin],
                binG[primaryBin] / binWeight[primaryBin],
                binB[primaryBin] / binWeight[primaryBin]
            )
        } else {
            Triple(avgR, avgG, avgB)
        }

        // Find a secondary hue that has meaningful hue separation (>= 30 deg) for lush multi-tone bloom
        var secondaryBin = -1
        var secondWeight = 0f
        if (primaryBin >= 0) {
            for (i in 0 until binCount) {
                val dist = min(abs(i - primaryBin), binCount - abs(i - primaryBin))
                if (dist >= 2 && binWeight[i] > secondWeight) {
                    secondWeight = binWeight[i]
                    secondaryBin = i
                }
            }
        }

        val secondaryRaw = if (secondaryBin >= 0 && secondWeight > bestWeight * 0.16f) {
            Triple(
                binR[secondaryBin] / binWeight[secondaryBin],
                binG[secondaryBin] / binWeight[secondaryBin],
                binB[secondaryBin] / binWeight[secondaryBin]
            )
        } else {
            // Synthesize a tasteful analogous companion hue so monochrome/duotone covers still bloom richly
            shiftHue(primaryRaw, deltaDeg = 32f)
        }

        val accentRaw = shiftHue(secondaryRaw, deltaDeg = -22f)

        return AlbumBloomPalette(
            baseTop = tuneAtmosphereColor(primaryRaw, minSat = 0.22f, maxSat = 0.52f, targetVal = 0.22f),
            baseBottom = tuneAtmosphereColor(secondaryRaw, minSat = 0.20f, maxSat = 0.45f, targetVal = 0.10f),
            primaryGlow = tuneAtmosphereColor(primaryRaw, minSat = 0.36f, maxSat = 0.78f, targetVal = 0.56f),
            secondaryGlow = tuneAtmosphereColor(secondaryRaw, minSat = 0.34f, maxSat = 0.74f, targetVal = 0.48f),
            accentGlow = tuneAtmosphereColor(accentRaw, minSat = 0.30f, maxSat = 0.70f, targetVal = 0.44f)
        )
    }

    private fun shiftHue(rgb: Triple<Float, Float, Float>, deltaDeg: Float): Triple<Float, Float, Float> {
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV(
            (rgb.first * 255f).toInt().coerceIn(0, 255),
            (rgb.second * 255f).toInt().coerceIn(0, 255),
            (rgb.third * 255f).toInt().coerceIn(0, 255),
            hsv
        )
        hsv[0] = (hsv[0] + deltaDeg + 360f) % 360f
        val shifted = android.graphics.Color.HSVToColor(hsv)
        return Triple(
            ((shifted ushr 16) and 0xFF) / 255f,
            ((shifted ushr 8) and 0xFF) / 255f,
            (shifted and 0xFF) / 255f
        )
    }

    private fun tuneAtmosphereColor(
        rgb: Triple<Float, Float, Float>,
        minSat: Float,
        maxSat: Float,
        targetVal: Float
    ): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV(
            (rgb.first * 255f).toInt().coerceIn(0, 255),
            (rgb.second * 255f).toInt().coerceIn(0, 255),
            (rgb.third * 255f).toInt().coerceIn(0, 255),
            hsv
        )
        // Preserve low saturation only for near-achromatic grayscale album covers
        hsv[1] = if (hsv[1] < 0.08f) {
            hsv[1].coerceAtMost(0.12f)
        } else {
            (hsv[1] * 1.15f).coerceIn(minSat, maxSat)
        }
        hsv[2] = ((hsv[2] * 0.35f) + (targetVal * 0.65f)).coerceIn(targetVal * 0.72f, targetVal * 1.18f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }
}

/**
 * Renders a fluid album-art color-bloom (晕染) atmospheric backdrop around the fullscreen music player.
 * When [imageUrl] is null/blank or fails to decode, seamlessly falls back to the classic dark stage gradient.
 */
@Composable
fun AlbumAmbientBloomBackdrop(
    imageUrl: String?,
    isPlaying: Boolean,
    fallbackTop: Color,
    fallbackMid: Color,
    fallbackBottom: Color,
    modifier: Modifier = Modifier,
    onPaletteChanged: (AlbumBloomPalette?) -> Unit = {}
) {
    val context = LocalContext.current
    var extractedPalette by remember { mutableStateOf<AlbumBloomPalette?>(null) }

    LaunchedEffect(imageUrl) {
        if (imageUrl.isNullOrBlank()) {
            extractedPalette = null
            onPaletteChanged(null)
        } else {
            val loaded = AlbumArtColorExtractor.loadFromImageUrl(context, imageUrl)
            extractedPalette = loaded
            onPaletteChanged(loaded)
        }
    }

    val hasBloom = extractedPalette != null
    val bloomAlpha by animateFloatAsState(
        targetValue = if (hasBloom) 1f else 0f,
        animationSpec = tween(durationMillis = 750),
        label = "album_bloom_presence"
    )

    val animBaseTop by animateColorAsState(
        targetValue = extractedPalette?.baseTop ?: fallbackTop,
        animationSpec = tween(durationMillis = 900),
        label = "bloom_base_top"
    )
    val animBaseBottom by animateColorAsState(
        targetValue = extractedPalette?.baseBottom ?: fallbackBottom,
        animationSpec = tween(durationMillis = 900),
        label = "bloom_base_bottom"
    )
    val animPrimaryGlow by animateColorAsState(
        targetValue = extractedPalette?.primaryGlow ?: fallbackTop,
        animationSpec = tween(durationMillis = 900),
        label = "bloom_primary"
    )
    val animSecondaryGlow by animateColorAsState(
        targetValue = extractedPalette?.secondaryGlow ?: fallbackMid,
        animationSpec = tween(durationMillis = 900),
        label = "bloom_secondary"
    )
    val animAccentGlow by animateColorAsState(
        targetValue = extractedPalette?.accentGlow ?: fallbackBottom,
        animationSpec = tween(durationMillis = 900),
        label = "bloom_accent"
    )

    // Subtle organic breathing drift while playing so the ambient ink bloom feels alive
    val infiniteTransition = rememberInfiniteTransition(label = "bloom_drift")
    val driftPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bloom_phase"
    )
    val driftAmp = if (isPlaying && hasBloom) 1f else 0f

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(if (hasBloom) "music_album_bloom_active" else "music_album_bloom_fallback")
    ) {
        // Layer 1: Base canvas (album-tinted deep canvas when artwork exists, else classic dark fallback)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(animBaseTop, fallbackMid.copy(alpha = 1f - bloomAlpha * 0.65f), animBaseBottom)
                    )
                )
        )

        // Layer 2: Soft zoomed blurred album cover bleed underneath for organic color texture
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.32f
                        scaleY = 1.32f
                    }
                    .blur(76.dp)
                    .alpha(0.36f * bloomAlpha.coerceAtLeast(0.55f))
            )
        }

        // Layer 3: Multi-source radial ink-bloom (晕染) canvas derived from the album cover
        if (bloomAlpha > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val maxDim = max(w, h)
                val dx = cos(driftPhase) * w * 0.055f * driftAmp
                val dy = sin(driftPhase) * h * 0.045f * driftAmp

                // Top-left primary ambient wash
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animPrimaryGlow.copy(alpha = 0.72f * bloomAlpha),
                            animPrimaryGlow.copy(alpha = 0.28f * bloomAlpha),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.22f + dx, h * 0.20f + dy),
                        radius = maxDim * 0.76f
                    ),
                    radius = maxDim * 0.76f,
                    center = Offset(w * 0.22f + dx, h * 0.20f + dy)
                )

                // Mid-right secondary color bleed
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animSecondaryGlow.copy(alpha = 0.64f * bloomAlpha),
                            animSecondaryGlow.copy(alpha = 0.24f * bloomAlpha),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.82f - dx, h * 0.44f - dy),
                        radius = maxDim * 0.72f
                    ),
                    radius = maxDim * 0.72f,
                    center = Offset(w * 0.82f - dx, h * 0.44f - dy)
                )

                // Center-turntable soft luminous halo radiating outward from behind the disc
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animAccentGlow.copy(alpha = 0.44f * bloomAlpha),
                            animPrimaryGlow.copy(alpha = 0.16f * bloomAlpha),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.50f + dx * 0.4f, h * 0.40f - dy * 0.35f),
                        radius = maxDim * 0.54f
                    ),
                    radius = maxDim * 0.54f,
                    center = Offset(w * 0.50f + dx * 0.4f, h * 0.40f - dy * 0.35f)
                )

                // Bottom-left deep ambient wash grounding the transport bar
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animSecondaryGlow.copy(alpha = 0.42f * bloomAlpha),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.26f - dx * 0.5f, h * 0.86f + dy * 0.4f),
                        radius = maxDim * 0.62f
                    ),
                    radius = maxDim * 0.62f,
                    center = Offset(w * 0.26f - dx * 0.5f, h * 0.86f + dy * 0.4f)
                )
            }
        }

        // Layer 4: Balanced readability veil — lighter when bloom is active so colors shine vividly,
        // classic dark vignette when falling back to no-artwork mode
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            fallbackTop.copy(alpha = 0.72f - 0.50f * bloomAlpha),
                            fallbackMid.copy(alpha = 0.80f - 0.52f * bloomAlpha),
                            fallbackBottom.copy(alpha = 0.94f - 0.36f * bloomAlpha)
                        )
                    )
                )
        )

        // Subtle fallback spotlight only when no artwork bloom is active
        if (bloomAlpha < 0.99f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.06f * (1f - bloomAlpha)),
                                Color.Transparent
                            ),
                            radius = 720f
                        )
                    )
            )
        }
    }
}
