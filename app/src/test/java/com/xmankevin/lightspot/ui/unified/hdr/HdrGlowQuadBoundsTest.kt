package com.xmankevin.lightspot.ui.unified.hdr

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * D21：quad 影响范围必须包住全部可见像素并留余量，含最大羽化 + 最长拖尾。
 * 裁掉光晕边缘的唯一合法处置是放大本矩形，不得缩小羽化或拖尾去贴合。
 */
class HdrGlowQuadBoundsTest {

    @Test
    fun extremeFeatherAndTrailStayInsideTheRect() {
        val radius = 80f
        val feather = 1.85f
        val dirX = 0.6f
        val dirY = -0.8f
        val rect = glowInfluenceRect(
            centerX = 400f,
            centerY = 300f,
            radiusPx = radius,
            featherMul = feather,
            motionDirX = dirX,
            motionDirY = dirY,
            motionStrength = 1f,
            componentLeft = 360f,
            componentTop = 260f,
            componentWidth = 80f,
            componentHeight = 40f,
        )
        val outer = radius * feather * GlowCombinedEnvelopeOuterReach
        val trail = radius * GlowMotionTrailMaxLengthOfRadius
        // 主球外缘
        assertTrue(rect.left <= 400f - outer)
        assertTrue(rect.right >= 400f + outer)
        assertTrue(rect.top <= 300f - outer)
        assertTrue(rect.bottom >= 300f + outer)
        // 拖尾落点（运动反方向）
        val tx = 400f - dirX * trail
        val ty = 300f - dirY * trail
        assertTrue("拖尾点须在矩形内", rect.contains(androidx.compose.ui.geometry.Offset(tx, ty)))
        assertTrue(hypot(rect.width, rect.height) > outer * 2f)
    }
}
