package com.xmankevin.lightspot.ui.unified.hdr

import androidx.compose.ui.geometry.Rect
import kotlin.math.max
import kotlin.math.min

/**
 * 光点在 overlay 上的影响矩形（D18 / D21）。
 *
 * GL 只画这块（或 scissor 到这块），不得改成缩小羽化/拖尾去「贴合」quad。
 * 必须包住：主层+次级 halo 外缘、运动拖尾、自身组件 AABB。
 */
const val GlowInfluenceRectPadPx = 8f

fun glowInfluenceRect(
    centerX: Float,
    centerY: Float,
    radiusPx: Float,
    featherMul: Float,
    motionDirX: Float = 0f,
    motionDirY: Float = 0f,
    motionStrength: Float = 0f,
    componentLeft: Float = 0f,
    componentTop: Float = 0f,
    componentWidth: Float = 0f,
    componentHeight: Float = 0f,
): Rect {
    val outer = radiusPx.coerceAtLeast(1f) * featherMul.coerceAtLeast(1f) *
        GlowCombinedEnvelopeOuterReach
    val pad = GlowInfluenceRectPadPx
    var left = centerX - outer - pad
    var top = centerY - outer - pad
    var right = centerX + outer + pad
    var bottom = centerY + outer + pad

    val trail = radiusPx * GlowMotionTrailMaxLengthOfRadius * motionStrength.coerceIn(0f, 1f)
    if (trail > 0.5f) {
        val bx = centerX - motionDirX * trail
        val by = centerY - motionDirY * trail
        left = min(left, bx - outer - pad)
        top = min(top, by - outer - pad)
        right = max(right, bx + outer + pad)
        bottom = max(bottom, by + outer + pad)
    }

    if (componentWidth > 0f && componentHeight > 0f) {
        left = min(left, componentLeft - pad)
        top = min(top, componentTop - pad)
        right = max(right, componentLeft + componentWidth + pad)
        bottom = max(bottom, componentTop + componentHeight + pad)
    }
    return Rect(left, top, right, bottom)
}

fun GlowPointParams.influenceRect(): Rect =
    glowInfluenceRect(
        centerX = centerX,
        centerY = centerY,
        radiusPx = radiusPx,
        featherMul = featherMul,
        motionDirX = neighborhood?.motionDirX ?: 0f,
        motionDirY = neighborhood?.motionDirY ?: 0f,
        motionStrength = neighborhood?.motionStrength ?: 0f,
        componentLeft = componentLeft,
        componentTop = componentTop,
        componentWidth = componentWidth,
        componentHeight = componentHeight,
    )
