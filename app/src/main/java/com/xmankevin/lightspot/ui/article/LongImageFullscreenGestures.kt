package com.xmankevin.lightspot.ui.article

import androidx.compose.ui.geometry.Offset

internal const val FULLSCREEN_DOUBLE_TAP_ZOOM = 2.5f
internal const val FULLSCREEN_ZOOM_THRESHOLD = 1.01f

internal fun longImageTranslationRange(viewport: Float, content: Float, scale: Float): ClosedFloatingPointRange<Float> {
    val min = minOf(0f, viewport - content * scale.coerceAtLeast(0.01f))
    return min..0f
}

/** 未放大时只吃纵向拖动，横向留给画廊翻页。放大后单指两个方向都移动画面。 */
internal fun longImageConsumeDrag(scale: Float, dx: Float, dy: Float): Boolean {
    if (scale > FULLSCREEN_ZOOM_THRESHOLD) return true
    return kotlin.math.abs(dy) >= kotlin.math.abs(dx)
}

/** 两下之间用双击间距，不用按压抖动间距。按压抖动只有几 dp，双击通常会错开更多。 */
internal fun isLongImageDoubleTap(
    now: Long,
    lastTapUptime: Long,
    distance: Float,
    timeoutMillis: Long,
    maxDistance: Float,
): Boolean =
    lastTapUptime > 0L &&
        now > lastTapUptime &&
        now - lastTapUptime <= timeoutMillis &&
        distance <= maxDistance

/** 缩放后仍让手指下的那一点留在原处。变换原点是内容左上角。 */
internal fun longImageZoomTranslation(
    scale: Float,
    nextScale: Float,
    translation: Offset,
    focal: Offset,
): Offset {
    val safe = scale.coerceAtLeast(0.01f)
    val contentPoint = (focal - translation) / safe
    return focal - contentPoint * nextScale
}
