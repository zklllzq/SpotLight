package com.xmankevin.lightspot.ui.screens

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import kotlin.math.roundToInt

/** hero 容器像素级定位，避免 dp 往返舍入导致宽度比正文 ImageBlock 窄。 */
internal fun Modifier.heroGalleryPlacement(heroRect: IntRect): Modifier =
    layout { measurable, constraints ->
        val width = heroRect.width.coerceAtLeast(0)
        val height = heroRect.height.coerceAtLeast(0)
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(heroRect.left, heroRect.top)
        }
    }

/** 进入全屏：略慢、Material 常用缓动。 */
internal const val ArticleFullscreenGalleryEnterMs = 320

/** 退回正文：与进入对称，便于回到原图位置。 */
internal const val ArticleFullscreenGalleryExitMs = 320

/** 进出共用同一条曲线；退场须等这段动画跑完再拆全屏层。 */
internal fun articleFullscreenGalleryHeroSpec(durationMs: Int): AnimationSpec<Float> =
    tween(durationMillis = durationMs, easing = FastOutSlowInEasing)

internal fun lerpHeroFloat(start: Float, end: Float, progress: Float): Float =
    start + (end - start) * progress.coerceIn(0f, 1f)

/**
 * [ContentScale.Fit] / PhotoView FIT_CENTER 在 [container] 内的可见内容矩形。
 */
internal fun computeFitCenterContentRect(
    container: IntRect,
    contentAspectRatio: Float,
): IntRect {
    if (container.width <= 0 || container.height <= 0) return container
    val aspect = contentAspectRatio.takeIf { it.isFinite() && it > 0f }
        ?: (container.width.toFloat() / container.height.coerceAtLeast(1))
    val containerAspect = container.width.toFloat() / container.height
    return if (containerAspect > aspect) {
        val contentH = container.height
        val contentW = (contentH * aspect).roundToInt().coerceAtLeast(1)
        val left = container.left + (container.width - contentW) / 2
        IntRect(left, container.top, left + contentW, container.bottom)
    } else {
        val contentW = container.width
        val contentH = (contentW / aspect).roundToInt().coerceAtLeast(1)
        val top = container.top + (container.height - contentH) / 2
        IntRect(container.left, top, container.right, top + contentH)
    }
}

/** 圆角 morph 与位置共用 hero 进度，并叠加 Material 缓动使四角过渡更明显（对齐 Main）。 */
internal fun computeHeroCornerMorphProgress(heroProgress: Float): Float =
    FastOutSlowInEasing.transform(heroProgress.coerceIn(0f, 1f))

/** 全屏图最大放大：图片显示宽度可达屏宽的倍数。 */
internal const val FULLSCREEN_MAX_IMAGE_WIDTH_SCREEN_MULTIPLIER = 3f

internal const val FULLSCREEN_PHOTO_MAX_SCALE_CAP = 96f

/** PhotoView 要求严格 min < medium < max（不可相等）。 */
internal const val FULLSCREEN_PHOTO_ZOOM_EPSILON = 0.01f

internal fun normalizePhotoZoomLevels(
    minScale: Float,
    midScale: Float,
    maxScale: Float,
): Triple<Float, Float, Float> {
    var min = minScale.coerceAtLeast(0.001f)
    var max = maxScale.coerceAtLeast(min + FULLSCREEN_PHOTO_ZOOM_EPSILON * 2f)
    var mid = midScale.coerceIn(min + FULLSCREEN_PHOTO_ZOOM_EPSILON, max - FULLSCREEN_PHOTO_ZOOM_EPSILON)
    if (mid <= min) mid = min + FULLSCREEN_PHOTO_ZOOM_EPSILON
    if (max <= mid) max = mid + FULLSCREEN_PHOTO_ZOOM_EPSILON
    return Triple(min, mid, max)
}

/**
 * PhotoView 缩放语义：base matrix 负责 FIT_CENTER；[getScale] 为附加倍数，完整展示时 = 1。
 * max 附加倍数 = (屏宽×倍数) / fit 时图片显示宽度。
 */
internal fun computeFullscreenPhotoDisplayedWidthAtFit(
    imageWidthPx: Int,
    imageHeightPx: Int,
    viewportWidthPx: Int,
    viewportHeightPx: Int,
): Float {
    val w = imageWidthPx.coerceAtLeast(1)
    val h = imageHeightPx.coerceAtLeast(1)
    val vw = viewportWidthPx.coerceAtLeast(1)
    val vh = viewportHeightPx.coerceAtLeast(1)
    val fitScale = minOf(vw.toFloat() / w, vh.toFloat() / h)
    return w * fitScale
}

/**
 * PhotoView 附加缩放上下限：min=1（FIT 完整展示）；max 使显示宽度可达屏宽 3 倍。
 */
internal fun computeFullscreenPhotoZoomLimits(
    imageWidthPx: Int,
    imageHeightPx: Int,
    viewportWidthPx: Int,
    viewportHeightPx: Int,
    doubleTapZoomFactor: Float = 2.5f,
): Triple<Float, Float, Float> {
    val vw = viewportWidthPx.coerceAtLeast(1)
    val displayWidthAtFit = computeFullscreenPhotoDisplayedWidthAtFit(
        imageWidthPx = imageWidthPx,
        imageHeightPx = imageHeightPx,
        viewportWidthPx = viewportWidthPx,
        viewportHeightPx = viewportHeightPx,
    ).coerceAtLeast(1f)
    val minSuppScale = 1f
    val maxSuppScale = (vw * FULLSCREEN_MAX_IMAGE_WIDTH_SCREEN_MULTIPLIER / displayWidthAtFit)
        .coerceAtMost(FULLSCREEN_PHOTO_MAX_SCALE_CAP)
    val midSuppScale = doubleTapZoomFactor.coerceIn(
        minSuppScale + FULLSCREEN_PHOTO_ZOOM_EPSILON,
        maxSuppScale - FULLSCREEN_PHOTO_ZOOM_EPSILON,
    )
    return normalizePhotoZoomLevels(minSuppScale, midSuppScale, maxSuppScale)
}

/**
 * 将正文内图片 [sourceBounds]（overlay 局部坐标）插值到全屏。
 *
 * 起点：有 [contentAspectRatio] 时用 Fit 内容区（与正文 ContentScale.Fit / PhotoView FIT_CENTER 对齐），
 * 避免布局外框宽于可见图时 hero 从「更宽的图」起放大；终点仍为全屏外框（便于全屏手势视口）。
 */
internal fun computeHeroDisplayRect(
    sourceBounds: IntRect?,
    screenWidth: Int,
    screenHeight: Int,
    progress: Float,
    contentAspectRatio: Float? = null,
): IntRect {
    val p = progress.coerceIn(0f, 1f)
    val targetOuter = IntRect(0, 0, screenWidth, screenHeight)
    val source = sourceBounds?.takeIf { it.width > 0 && it.height > 0 }
    if (source == null) {
        val scale = lerpHeroFloat(0.88f, 1f, p)
        val w = (screenWidth * scale).roundToInt()
        val h = (screenHeight * scale).roundToInt()
        val left = (screenWidth - w) / 2
        val top = (screenHeight - h) / 2
        return IntRect(left, top, left + w, top + h)
    }
    val startRect = contentAspectRatio
        ?.takeIf { it.isFinite() && it > 0f }
        ?.let { computeFitCenterContentRect(source, it) }
        ?: source
    val endRect = targetOuter
    return IntRect(
        left = lerpHeroFloat(startRect.left.toFloat(), endRect.left.toFloat(), p).roundToInt(),
        top = lerpHeroFloat(startRect.top.toFloat(), endRect.top.toFloat(), p).roundToInt(),
        right = lerpHeroFloat(startRect.right.toFloat(), endRect.right.toFloat(), p).roundToInt(),
        bottom = lerpHeroFloat(startRect.bottom.toFloat(), endRect.bottom.toFloat(), p).roundToInt(),
    )
}
