package com.xmankevin.lightspot.ui.unified.field

import com.xmankevin.lightspot.test.guard.hasCode
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [computeInteractiveChromeWindowQuad] 守卫：把原先散在 composition 体里的四次 `localToWindow`
 * 与包围盒取 min/max 抽成纯函数（design D17 / tasks 2.6）。
 *
 * 用变换 lambda 而非 `LayoutCoordinates`，使「形变下窗口包围盒是否正确」可在纯 JVM 断言。
 */
class InteractiveChromeWindowQuadTest {

    /**
     * 1.4.9.08 真机：横屏父级播客卡登记 x=886、实际 641，摘要卡 1311 / 821，差 245 / 490（侧栏宽 × 伸进侧栏的层数）。
     * Compose `localToRoot` 的到根偏移缓存不含布局阶段的负偏移；树外渲染层必须沿坐标链换算。
     */
    @Test
    fun outOfTreeRenderers_mapByCoordinateChain_notCachedLocalToRoot() {
        val glow = com.xmankevin.lightspot.test.guard.SourceGuard
            .readFamily("ui/unified/chrome/UnifiedInteractiveChromePressGlow.kt")
        org.junit.Assert.assertTrue(glow.hasCode("localToWindow = lc::localToWindowByCoordinateChain"))
        org.junit.Assert.assertFalse(glow.hasCode("localToWindow = lc::localToWindow,"))
        val bridge = com.xmankevin.lightspot.test.guard.SourceGuard
            .readFamily("ui/unified/hdr/HdrGlassSampleBridge.kt")
        org.junit.Assert.assertFalse(
            "HDR 玻璃采样槽禁止用 positionInRoot()（读缓存，伸进侧栏的列表会偏一个侧栏宽）",
            Regex("""\.positionInRoot\(\)""").containsMatchIn(bridge),
        )
        org.junit.Assert.assertTrue(bridge.hasCode("positionInRootByCoordinateChain()"))
    }

    @Test
    fun identityTransformYieldsLocalRect() {
        val quad = computeInteractiveChromeWindowQuad(
            widthPx = 100f,
            heightPx = 40f,
            touchPx = Offset(30f, 20f),
            localToWindow = { it },
        )

        assertEquals(0f, quad.left, 0.001f)
        assertEquals(0f, quad.top, 0.001f)
        assertEquals(100f, quad.right, 0.001f)
        assertEquals(40f, quad.bottom, 0.001f)
        assertEquals(30f, quad.centerX, 0.001f)
        assertEquals(20f, quad.centerY, 0.001f)
    }

    @Test
    fun translationMovesQuadAndTouchCenterTogether() {
        val quad = computeInteractiveChromeWindowQuad(
            widthPx = 100f,
            heightPx = 40f,
            touchPx = Offset(30f, 20f),
            localToWindow = { Offset(it.x + 500f, it.y - 250f) },
        )

        assertEquals(500f, quad.left, 0.001f)
        assertEquals(-250f, quad.top, 0.001f)
        assertEquals(600f, quad.right, 0.001f)
        assertEquals(-210f, quad.bottom, 0.001f)
        assertEquals(530f, quad.centerX, 0.001f)
        assertEquals(-230f, quad.centerY, 0.001f)
    }

    @Test
    fun scaleFromCenterExpandsQuadSymmetrically() {
        // 按压缩放：以组件中心为枢轴放大 1.2 倍
        val cx = 50f
        val cy = 20f
        val quad = computeInteractiveChromeWindowQuad(
            widthPx = 100f,
            heightPx = 40f,
            touchPx = Offset(50f, 20f),
            localToWindow = { Offset(cx + (it.x - cx) * 1.2f, cy + (it.y - cy) * 1.2f) },
        )

        assertEquals(-10f, quad.left, 0.001f)
        assertEquals(110f, quad.right, 0.001f)
        assertEquals(-4f, quad.top, 0.001f)
        assertEquals(44f, quad.bottom, 0.001f)
        // 触点在枢轴上：变换后仍在原处
        assertEquals(50f, quad.centerX, 0.001f)
        assertEquals(20f, quad.centerY, 0.001f)
    }

    @Test
    fun shearedTransformTakesOuterBoundsFromAllFourCorners() {
        // 形变可能把四角变成非轴对齐；包围盒须取四角的 min/max，不能只看左上与右下
        val quad = computeInteractiveChromeWindowQuad(
            widthPx = 100f,
            heightPx = 40f,
            touchPx = Offset(0f, 0f),
            localToWindow = { Offset(it.x + it.y * 0.5f, it.y - it.x * 0.25f) },
        )

        // 四角：(0,0) (100,-25) (20,40) (120,15)
        assertEquals(0f, quad.left, 0.001f)
        assertEquals(120f, quad.right, 0.001f)
        assertEquals(-25f, quad.top, 0.001f)
        assertEquals(40f, quad.bottom, 0.001f)
    }

    @Test
    fun zeroSizeYieldsDegenerateQuadWithoutCrashing() {
        val quad = computeInteractiveChromeWindowQuad(
            widthPx = 0f,
            heightPx = 0f,
            touchPx = Offset.Zero,
            localToWindow = { Offset(it.x + 10f, it.y + 10f) },
        )

        assertEquals(10f, quad.left, 0.001f)
        assertEquals(10f, quad.right, 0.001f)
        assertEquals(0f, quad.width, 0.001f)
        assertEquals(0f, quad.height, 0.001f)
    }

    @Test
    fun widthAndHeightAreDerivedFromBounds() {
        val quad = computeInteractiveChromeWindowQuad(
            widthPx = 100f,
            heightPx = 40f,
            touchPx = Offset(0f, 0f),
            localToWindow = { Offset(it.x * 2f, it.y * 3f) },
        )

        assertEquals(200f, quad.width, 0.001f)
        assertEquals(120f, quad.height, 0.001f)
    }

    @Test
    fun firstAttachPublishesOnceSubsequentLayoutsDoNot() {
        assertEquals(true, shouldPublishFirstLayoutAttach(previouslyAttached = false, nowAttached = true))
        assertEquals(false, shouldPublishFirstLayoutAttach(previouslyAttached = true, nowAttached = true))
        assertEquals(false, shouldPublishFirstLayoutAttach(previouslyAttached = false, nowAttached = false))
        assertEquals(false, shouldPublishFirstLayoutAttach(previouslyAttached = true, nowAttached = false))
    }
}
