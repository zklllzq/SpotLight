package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GeometrySize
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.ui.unified.chrome.FrostedChromeBlurRadius
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PodcastPalette(val colors: List<Color>)

private val builtinPodcastPalettes = listOf(
    listOf(Color(0xFF1B3A4B), Color(0xFF3D6B7A), Color(0xFFC4A35A)),
    listOf(Color(0xFF2C1810), Color(0xFF8C4A2F), Color(0xFFE6C9A8)),
    listOf(Color(0xFF1A1A2E), Color(0xFF4A3F6B), Color(0xFF9B8EC4)),
    listOf(Color(0xFF0F2F2F), Color(0xFF1F6F6A), Color(0xFFB7E4E0)),
    listOf(Color(0xFF3B1D2A), Color(0xFF8E3D5A), Color(0xFFF0C9D6)),
)

private data class Hsl(val h: Float, val s: Float, val l: Float)

/** 没取到封面时的稳定套数。同一集 id 永远同一套。 */
internal fun podcastPaletteFor(entry: PodcastEntry): PodcastPalette {
    val index = entry.id.hashCode().absoluteValue % builtinPodcastPalettes.size
    return PodcastPalette(builtinPodcastPalettes[index])
}

/**
 * 按色相挑出互相分开的封面色，再铺成深、主、辅三块，避免整页被平均成一块纯色。
 * 像素不可用时返回 null，调用方改用 [podcastPaletteFor]。
 */
internal fun paletteFromCoverPixels(pixels: IntArray, width: Int, height: Int): PodcastPalette? {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return null
    val bucketCount = 12
    val weight = FloatArray(bucketCount)
    val sumR = FloatArray(bucketCount)
    val sumG = FloatArray(bucketCount)
    val sumB = FloatArray(bucketCount)
    var fallbackR = 0L
    var fallbackG = 0L
    var fallbackB = 0L
    var fallbackCount = 0L
    val stepX = (width / 16).coerceAtLeast(1)
    val stepY = (height / 16).coerceAtLeast(1)
    var y = 0
    while (y < height) {
        var x = 0
        while (x < width) {
            val pixel = pixels[y * width + x]
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha >= 16) {
                val red = (pixel ushr 16) and 0xFF
                val green = (pixel ushr 8) and 0xFF
                val blue = pixel and 0xFF
                fallbackR += red
                fallbackG += green
                fallbackB += blue
                fallbackCount++
                val hsl = rgbToHsl(red, green, blue)
                if (hsl.s >= 0.14f && hsl.l in 0.08f..0.92f) {
                    val bucket = ((hsl.h / 360f) * bucketCount).toInt().coerceIn(0, bucketCount - 1)
                    weight[bucket] += hsl.s
                    sumR[bucket] += red * hsl.s
                    sumG[bucket] += green * hsl.s
                    sumB[bucket] += blue * hsl.s
                }
            }
            x += stepX
        }
        y += stepY
    }
    val seeds = ArrayList<Hsl>(3)
    for (bucket in weight.indices.sortedByDescending { weight[it] }) {
        if (weight[bucket] <= 0f) continue
        val hsl = rgbToHsl(
            (sumR[bucket] / weight[bucket]).toInt(),
            (sumG[bucket] / weight[bucket]).toInt(),
            (sumB[bucket] / weight[bucket]).toInt(),
        )
        if (seeds.all { hueDelta(it.h, hsl.h) >= 48f }) seeds += hsl
        if (seeds.size == 3) break
    }
    if (seeds.isEmpty()) {
        if (fallbackCount == 0L) return null
        val average = rgbToHsl(
            (fallbackR / fallbackCount).toInt(),
            (fallbackG / fallbackCount).toInt(),
            (fallbackB / fallbackCount).toInt(),
        )
        seeds += average.copy(s = average.s.coerceAtLeast(0.45f), l = average.l.coerceIn(0.28f, 0.55f))
    }
    return PodcastPalette(flowColorsFromSeeds(seeds))
}

internal fun flowFieldColors(colors: List<Color>): List<Color> {
    if (colors.size >= 4 && colors.map { it.value }.distinct().size >= 3) return colors.take(4)
    if (colors.isEmpty()) return colors
    return flowColorsFromSeeds(colors.map { it.toHsl() })
}

private fun flowColorsFromSeeds(seeds: List<Hsl>): List<Color> {
    val primary = seeds.first()
    val secondHue = seeds.getOrNull(1)?.h?.let { hue ->
        if (hueDelta(primary.h, hue) < 52f) primary.h + 78f else hue
    } ?: (primary.h + 78f)
    val thirdHue = seeds.getOrNull(2)?.h?.let { hue ->
        if (hueDelta(primary.h, hue) < 52f && hueDelta(secondHue, hue) < 52f) primary.h - 68f else hue
    } ?: (primary.h - 68f)
    return listOf(
        Hsl(primary.h, 0.82f, 0.22f),
        Hsl(primary.h, 0.94f, 0.62f),
        Hsl(secondHue, 0.9f, 0.42f),
        Hsl(thirdHue, 0.86f, 0.74f),
    ).map { it.toColor() }
}

private fun rgbToHsl(red: Int, green: Int, blue: Int): Hsl {
    val r = red / 255f
    val g = green / 255f
    val b = blue / 255f
    val maxChannel = max(r, max(g, b))
    val minChannel = min(r, min(g, b))
    val lightness = (maxChannel + minChannel) / 2f
    val delta = maxChannel - minChannel
    if (delta < 0.001f) return Hsl(0f, 0f, lightness)
    val saturation = if (lightness > 0.5f) {
        delta / (2f - maxChannel - minChannel)
    } else {
        delta / (maxChannel + minChannel)
    }
    val hue = when (maxChannel) {
        r -> ((g - b) / delta + if (g < b) 6f else 0f)
        g -> ((b - r) / delta + 2f)
        else -> ((r - g) / delta + 4f)
    } * 60f
    return Hsl((hue % 360f + 360f) % 360f, saturation, lightness)
}

private fun Color.toHsl(): Hsl = rgbToHsl(
    (red * 255f).toInt().coerceIn(0, 255),
    (green * 255f).toInt().coerceIn(0, 255),
    (blue * 255f).toInt().coerceIn(0, 255),
)

private fun Hsl.toColor(): Color = Color.hsl(
    hue = (h % 360f + 360f) % 360f,
    saturation = s.coerceIn(0.62f, 0.96f),
    lightness = l.coerceIn(0.18f, 0.78f),
)

private fun hueDelta(first: Float, second: Float): Float {
    val delta = (first - second).absoluteValue % 360f
    return min(delta, 360f - delta)
}

private fun paletteFromBitmap(bitmap: Bitmap): PodcastPalette? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    return paletteFromCoverPixels(pixels, width, height)
}

/** 玻璃模糊核会伸出页面这么远（模糊半径 × 2，与 Kyant 效果位图外扩一致）。 */
private val PodcastSandSampleOverscan = FrostedChromeBlurRadius * 2

@Composable
internal fun PodcastFullscreenColorField(
    entry: PodcastEntry,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val cover = entry.articleImageUrl?.takeIf { it.isNotBlank() }
    val fallback = podcastPaletteFor(entry)
    var held by remember { mutableStateOf(fallback) }
    val context = LocalContext.current
    LaunchedEffect(entry.id, entry.type, cover) {
        val next = if (entry.type == PodcastType.ARTICLE && cover != null) {
            withContext(Dispatchers.IO) { loadCoverPalette(context, cover) } ?: fallback
        } else {
            fallback
        }
        held = next
    }
    val target = flowFieldColors(held.colors)
    val sand0 by animateColorAsState(target[0], tween(700), label = "podcastSand0")
    val sand1 by animateColorAsState(target[1], tween(700), label = "podcastSand1")
    val sand2 by animateColorAsState(target[2], tween(700), label = "podcastSand2")
    val sand3 by animateColorAsState(target[3], tween(700), label = "podcastSand3")
    val shown = listOf(sand0, sand1, sand2, sand3)
    val turn = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        while (true) {
            turn.animateTo(1f, tween(36_000, easing = LinearEasing))
            turn.snapTo(0f)
        }
    }
    val turns = turn.value
    // 往外多画一圈流沙：玻璃模糊核伸到页外时读到的仍是流动的颜色，边缘不会冻成一圈固定色。
    // 这一圈只进采样录制；屏上由播客页外壳裁掉，不会画进另一栏。
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                val over = PodcastSandSampleOverscan.toPx()
                translate(-over, -over) {
                    drawSandField(shown, turns, GeometrySize(size.width + over * 2f, size.height + over * 2f))
                }
            },
    )
}

private suspend fun loadCoverPalette(context: Context, url: String): PodcastPalette? {
    val bitmap = runCatching {
        SingletonImageLoader.get(context).execute(
            ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(Size(128, 128))
                .build(),
        ).image?.toBitmap()
    }.getOrNull() ?: return null
    return paletteFromBitmap(bitmap)
}

private const val PodcastFlowTau = 6.2831855f

private data class SandDrift(
    val xA: Int,
    val xB: Int,
    val yA: Int,
    val yB: Int,
    val phaseX: Float,
    val phaseY: Float,
)

/** 横竖频率故意错开，路径是乱的，不是绕一个圈转。 */
private val sandDrifts = listOf(
    SandDrift(1, 4, 2, 5, 0.2f, 1.1f),
    SandDrift(3, 1, 5, 2, 2.4f, 0.7f),
    SandDrift(2, 5, 1, 4, 4.0f, 2.2f),
    SandDrift(5, 2, 3, 1, 1.5f, 3.6f),
)

/** 有封面用封面里抽出的颜色，没封面用内置套色。画法同一套：几种颜色各自乱飘，叠在一起像流沙。 */
private fun DrawScope.drawSandField(colors: List<Color>, turns: Float, area: GeometrySize) {
    if (colors.isEmpty()) return
    drawRect(colors[colors.size / 2], size = area)
    val reach = max(area.width, area.height)
    sandDrifts.forEachIndexed { index, drift ->
        val color = colors[index % colors.size]
        val time = turns * PodcastFlowTau
        val x = 0.5f +
            0.24f * sin(time * drift.xA + drift.phaseX) +
            0.12f * sin(time * drift.xB + drift.phaseY)
        val y = 0.5f +
            0.22f * cos(time * drift.yA + drift.phaseY) +
            0.13f * sin(time * drift.yB + drift.phaseX)
        val center = Offset(area.width * x, area.height * y)
        val radius = reach * (0.78f + (index % 3) * 0.06f)
        drawCircle(
            brush = Brush.radialGradient(
                0f to color.copy(alpha = 0.9f),
                0.42f to color.copy(alpha = 0.55f),
                1f to color.copy(alpha = 0f),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
}
