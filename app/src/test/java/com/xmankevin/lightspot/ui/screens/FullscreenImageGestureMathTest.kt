package com.xmankevin.lightspot.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.xmankevin.lightspot.ui.article.isLongImageDoubleTap
import com.xmankevin.lightspot.ui.article.longImageConsumeDrag
import com.xmankevin.lightspot.ui.article.longImageTranslationRange
import com.xmankevin.lightspot.ui.article.longImageZoomTranslation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FullscreenImageGestureMathTest {

    @Test
    fun `双击中心点放大时位移应为零`() {
        val offset = computeDoubleTapZoomOffset(
            tapOffset = Offset(50f, 100f),
            containerSize = IntSize(100, 200),
            targetScale = 2.5f
        )

        assertEquals(0f, offset.x, 0.0001f)
        assertEquals(0f, offset.y, 0.0001f)
    }

    @Test
    fun `双击左上区域应把该点移动到中心`() {
        val offset = computeDoubleTapZoomOffset(
            tapOffset = Offset(25f, 50f),
            containerSize = IntSize(100, 200),
            targetScale = 2f
        )

        assertEquals(50f, offset.x, 0.0001f)
        assertEquals(100f, offset.y, 0.0001f)
    }

    @Test
    fun `未放大时允许左右翻页_放大后禁用翻页`() {
        assertTrue(isImagePagerSwipeEnabled(1f, 1f))
        assertTrue(isImagePagerSwipeEnabled(1.01f, 1f))
        assertFalse(isImagePagerSwipeEnabled(1.02f, 1f))
        assertTrue(isImagePagerSwipeEnabled(0.2f, 0.2f))
        assertFalse(isImagePagerSwipeEnabled(0.25f, 0.2f))
    }

    @Test
    fun `远端图全屏解码 key 不含 sourceBlocks`() {
        val key = fullscreenRemoteImageLaunchedEffectKey("https://example.com/a.png", 2)
        assertEquals("https://example.com/a.png" to 2, key)
    }

    @Test
    fun `hero 进度 0 时保持正文内图片窗口边界`() {
        val source = androidx.compose.ui.unit.IntRect(100, 200, 500, 800)
        val rect = computeHeroDisplayRect(source, screenWidth = 1080, screenHeight = 2400, progress = 0f)
        assertEquals(source, rect)
    }

    @Test
    fun `hero 进度 1 时铺满全屏`() {
        val source = androidx.compose.ui.unit.IntRect(100, 200, 500, 800)
        val rect = computeHeroDisplayRect(source, screenWidth = 1080, screenHeight = 2400, progress = 1f)
        assertEquals(androidx.compose.ui.unit.IntRect(0, 0, 1080, 2400), rect)
    }

    @Test
    fun `hero 进度 0_5 时四角线性插值`() {
        val source = androidx.compose.ui.unit.IntRect(0, 0, 200, 200)
        val rect = computeHeroDisplayRect(source, screenWidth = 1000, screenHeight = 1000, progress = 0.5f)
        assertEquals(androidx.compose.ui.unit.IntRect(0, 0, 600, 600), rect)
    }

    @Test
    fun `fitCenter 宽容器内竖图内容区水平居中`() {
        val container = androidx.compose.ui.unit.IntRect(0, 0, 400, 400)
        val content = computeFitCenterContentRect(container, contentAspectRatio = 0.5f)
        assertEquals(100, content.left)
        assertEquals(300, content.right)
        assertEquals(0, content.top)
        assertEquals(400, content.bottom)
    }

    @Test
    fun `顶栏遮挡时 hero 进度 0 仍保持布局外框宽度`() {
        val source = androidx.compose.ui.unit.IntRect(16, -40, 1064, 600)
        val rect = computeHeroDisplayRect(source, screenWidth = 1080, screenHeight = 2400, progress = 0f)
        assertEquals(source, rect)
        assertEquals(1048, rect.width)
    }

    @Test
    fun `hero 进度 0 有 contentAspect 时起点为 Fit 内容区而非更宽外框`() {
        val source = androidx.compose.ui.unit.IntRect(0, 0, 400, 400)
        val rect = computeHeroDisplayRect(
            sourceBounds = source,
            screenWidth = 1080,
            screenHeight = 2400,
            progress = 0f,
            contentAspectRatio = 0.5f,
        )
        assertEquals(100, rect.left)
        assertEquals(300, rect.right)
        assertEquals(0, rect.top)
        assertEquals(400, rect.bottom)
    }

    @Test
    fun `缩放比例满足严格 min 小于 medium 小于 max`() {
        val (min, mid, max) = computeFullscreenPhotoZoomLimits(
            imageWidthPx = 5000,
            imageHeightPx = 7000,
            viewportWidthPx = 1080,
            viewportHeightPx = 2400,
        )
        assertTrue(min < mid)
        assertTrue(mid < max)
    }

    @Test
    fun `双击缩放被屏宽上限卡住时仍保持严格序`() {
        val (min, mid, max) = computeFullscreenPhotoZoomLimits(
            imageWidthPx = 5000,
            imageHeightPx = 5000,
            viewportWidthPx = 1080,
            viewportHeightPx = 2400,
            doubleTapZoomFactor = 2.5f,
        )
        assertTrue(min < mid)
        assertTrue(mid < max)
    }

    @Test
    fun `超长图最大附加缩放使显示宽度可达屏宽 3 倍`() {
        val vw = 1080
        val vh = 2400
        val w = 800
        val h = 12000
        val displayWidthAtFit = computeFullscreenPhotoDisplayedWidthAtFit(w, h, vw, vh)
        val (_, _, max) = computeFullscreenPhotoZoomLimits(w, h, vw, vh)
        assertEquals(1f, computeFullscreenPhotoZoomLimits(w, h, vw, vh).first, 0.0001f)
        assertEquals(vw * 3f / displayWidthAtFit, max, 0.01f)
        assertEquals(displayWidthAtFit * max, vw * 3f, 1f)
    }

    @Test
    fun `宽图 fit 时附加最大缩放为 3`() {
        val (_, _, max) = computeFullscreenPhotoZoomLimits(
            imageWidthPx = 2000,
            imageHeightPx = 1000,
            viewportWidthPx = 1080,
            viewportHeightPx = 2400,
        )
        assertEquals(3f, max, 0.01f)
    }

    @Test
    fun `hero 圆角 morph 进度端点为 0 和 1`() {
        assertEquals(0f, computeHeroCornerMorphProgress(0f), 0.0001f)
        assertEquals(1f, computeHeroCornerMorphProgress(1f), 0.0001f)
    }

    @Test
    fun `hero 圆角 morph 进度越界被 coerce 到 0_1`() {
        assertEquals(0f, computeHeroCornerMorphProgress(-0.5f), 0.0001f)
        assertEquals(1f, computeHeroCornerMorphProgress(1.5f), 0.0001f)
    }

    @Test
    fun `hero 圆角 morph 中段与 Main 一致套用 FastOutSlowIn`() {
        val raw = 0.3f
        val expected = androidx.compose.animation.core.FastOutSlowInEasing.transform(raw)
        assertEquals(expected, computeHeroCornerMorphProgress(raw), 0.0001f)
        val p1 = computeHeroCornerMorphProgress(0.3f)
        val p2 = computeHeroCornerMorphProgress(0.6f)
        assertTrue("p1=$p1 应大于 0", p1 > 0f)
        assertTrue("p2=$p2 应大于 p1", p2 > p1)
        assertTrue("p2=$p2 应小于 1", p2 < 1f)
    }

    @Test
    fun `超长图未放大时纵向拖动被吃掉横向留给翻页`() {
        assertTrue(longImageConsumeDrag(1f, 2f, 30f))
        assertFalse(longImageConsumeDrag(1f, 30f, 2f))
        assertTrue(longImageConsumeDrag(2.5f, 30f, 2f))
    }

    @Test
    fun `超长图纵向可拖过一屏高度`() {
        val range = longImageTranslationRange(viewport = 800f, content = 4000f, scale = 1f)
        assertEquals(-3200f, range.start, 0.01f)
        assertEquals(0f, range.endInclusive, 0.01f)
        val zoomed = longImageTranslationRange(viewport = 800f, content = 1440f, scale = 2.5f)
        assertTrue(zoomed.start < -800f)
    }

    @Test
    fun `双指放大后手指下的点留在原处`() {
        val focal = Offset(100f, 200f)
        val moved = longImageZoomTranslation(
            scale = 1f,
            nextScale = 2f,
            translation = Offset.Zero,
            focal = focal,
        )
        val shown = focal * 2f + moved
        assertEquals(focal.x, shown.x, 0.01f)
        assertEquals(focal.y, shown.y, 0.01f)
    }

    @Test
    fun `双击间距内算放大_超出或超时不算`() {
        assertTrue(
            isLongImageDoubleTap(
                now = 500L,
                lastTapUptime = 300L,
                distance = 80f,
                timeoutMillis = 300L,
                maxDistance = 100f,
            ),
        )
        assertFalse(
            isLongImageDoubleTap(
                now = 500L,
                lastTapUptime = 300L,
                distance = 180f,
                timeoutMillis = 300L,
                maxDistance = 100f,
            ),
        )
        assertFalse(
            isLongImageDoubleTap(
                now = 800L,
                lastTapUptime = 300L,
                distance = 10f,
                timeoutMillis = 300L,
                maxDistance = 100f,
            ),
        )
    }
}
