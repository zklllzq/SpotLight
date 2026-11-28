package com.xmankevin.lightspot.ui.unified.fade

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBottomEdgeFadeTest {

    @Test
    fun overflowUsesContentSpanNotTheFadePadding() {
        assertFalse(pageContentOverflows(1, 0, 0, contentSpanPx = 400, viewportSpanPx = 400))
        assertTrue(pageContentOverflows(1, 0, 0, contentSpanPx = 401, viewportSpanPx = 400))
        assertTrue(pageContentOverflows(3, 1, 2, contentSpanPx = 100, viewportSpanPx = 800))
        assertFalse(scrollRangeOverflows(maxValue = 32, clearancePx = 32))
        assertTrue(scrollRangeOverflows(maxValue = 33, clearancePx = 32))
        assertFalse(
            pageBottomEdgeShouldShow(
                totalItems = 2,
                firstVisibleIndex = 0,
                lastVisibleIndex = 1,
                itemSpanPx = 1700,
                viewportSpanPx = 2400,
                beforeContentPaddingPx = 0,
                afterContentPaddingPx = 0,
                canScrollForward = false,
                canScrollBackward = false,
            ),
        )
        assertTrue(
            "加上顶栏留白才超出一屏时也要出渐隐条",
            pageBottomEdgeShouldShow(
                totalItems = 2,
                firstVisibleIndex = 0,
                lastVisibleIndex = 1,
                itemSpanPx = 1700,
                viewportSpanPx = 2400,
                beforeContentPaddingPx = 800,
                afterContentPaddingPx = 200,
                canScrollForward = false,
                canScrollBackward = false,
            ),
        )
        assertTrue(
            pageBottomEdgeShouldShow(
                totalItems = 4,
                firstVisibleIndex = 0,
                lastVisibleIndex = 3,
                itemSpanPx = 100,
                viewportSpanPx = 2400,
                beforeContentPaddingPx = 0,
                afterContentPaddingPx = 0,
                canScrollForward = true,
                canScrollBackward = false,
            ),
        )
    }

    @Test
    fun fadeBlendsPageBackgroundWithoutANewSampleLayer() {
        val fade = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/fade/PageBottomEdgeFade.kt",
        ).readCode()
        val host = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/glass/TopBarFrostedBackdrop.kt",
        ).readCode()
        val scroll = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedListScroll.kt",
        ).readCode()
        assertFalse(fade.hasCode("layerBackdrop"))
        assertTrue(fade.hasCode("Brush.verticalGradient"))
        assertTrue(fade.hasCode("PageBottomEdgeFadeHeight: Dp = 32.dp"))
        assertTrue(host.hasCode("PageBottomEdgeFadeOverlay("))
        assertTrue(host.hasCode("Modifier.align(Alignment.BottomCenter)"))
        assertTrue(host.hasCode("LocalPageBottomEdgeClearance provides pageBottomClearance"))
        assertTrue(scroll.hasCode("ReportPageBottomEdgeOverflow("))
        assertTrue(
            "溢出必须订阅布局结果，不能停在首帧空结果",
            scroll.hasCode("snapshotFlow { lazyListPageOverflows(listState) }") &&
                scroll.hasCode("snapshotFlow { scrollRangeOverflows(scrollState.maxValue, clearancePx) }"),
        )
        assertFalse(
            "禁止逐帧轮询凑结果：snapshotFlow 已在布局变化时重读",
            scroll.hasCode("withFrameNanos"),
        )
    }
}
