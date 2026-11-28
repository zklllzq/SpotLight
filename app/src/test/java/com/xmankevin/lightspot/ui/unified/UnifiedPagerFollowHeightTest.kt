package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.fade.clipVerticalAllowHorizontalOverflow
class UnifiedPagerFollowHeightTest {

    @Test
    fun followHeight_usesCurrentPageAndLerpsTowardNeighbor() {
        val heights = mapOf(0 to 400, 1 to 200)
        assertEquals(400, unifiedPagerFollowHeightPx(heights, currentPage = 0, offsetFraction = 0f))
        assertEquals(200, unifiedPagerFollowHeightPx(heights, currentPage = 1, offsetFraction = 0f))
        assertEquals(300, unifiedPagerFollowHeightPx(heights, currentPage = 0, offsetFraction = 0.5f))
        assertEquals(300, unifiedPagerFollowHeightPx(heights, currentPage = 1, offsetFraction = -0.5f))
        assertEquals(0, unifiedPagerFollowHeightPx(emptyMap(), currentPage = 0, offsetFraction = 0f))
    }

    @Test
    fun sourceLock_summaryPagerFollowsCurrentPageHeight() {
        val pager = locate("UnifiedPager.kt")
        val summary = locateBusiness("UnifiedSummarySection.kt")
        assertTrue(pager.hasCode("heightFollowsCurrentPage: Boolean = false"))
        assertTrue(pager.hasCode("followHeightClipVerticalOverflow: Dp = 0.dp"))
        assertTrue(pager.hasCode("clipVerticalAllowHorizontalOverflow(verticalOverflowPx = clipVerticalOverflowPx)"))
        assertTrue(pager.hasCode("maxHeight = Constraints.Infinity"))
        assertTrue(pager.hasCode("wrapContentHeight()"))
        assertFalse(
            "禁止用 height() 回灌约束把各页摘要卡拉成一样高",
            pager.hasCode("Modifier.height(with(density) { followHeightPx"),
        )
        assertTrue(summary.hasCode("heightFollowsCurrentPage = true"))
        assertTrue(summary.hasCode("beyondViewportPageCount = 0"))
    }

    @Test
    fun followHeight_measuredWhenPagerTracksOrNotYetSettled() {
        assertTrue(
            unclippedContentHeightUseMeasuredHeight(
                skipHomeInitialMotion = false,
                heightSettled = true,
                releaseSkipSnap = false,
                followImmediately = true,
            ),
        )
        assertFalse(
            unclippedContentHeightUseMeasuredHeight(
                skipHomeInitialMotion = false,
                heightSettled = true,
                releaseSkipSnap = false,
                followImmediately = false,
            ),
        )
        assertTrue(
            unclippedContentHeightUseMeasuredHeight(
                skipHomeInitialMotion = true,
                heightSettled = true,
                releaseSkipSnap = false,
                followImmediately = false,
            ),
        )
    }

    @Test
    fun track_immediateOnlyWhileARegisteredSourceIsInMotion() {
        var topicsMoving = false
        var tagsMoving = false
        val topics = { topicsMoving }
        val tags = { tagsMoving }
        val track = UnclippedContentHeightFollowGate(parent = null)
        track.register(topics)
        track.register(tags)
        assertFalse("分页在树上但没滑：照常过渡", track.immediate)
        tagsMoving = true
        assertTrue(track.immediate)
        tagsMoving = false
        topicsMoving = true
        assertTrue(track.immediate)
        track.unregister(topics)
        assertFalse(track.immediate)
    }

    @Test
    fun track_nestedHostForwardsToParent() {
        var moving = false
        val source = { moving }
        val shell = UnclippedContentHeightFollowGate(parent = null)
        val inner = UnclippedContentHeightFollowGate(parent = shell)
        inner.register(source)
        moving = true
        assertTrue("外层壳也须立即跟高", shell.immediate)
        inner.unregister(source)
        assertFalse(shell.immediate)
    }

    @Test
    fun sourceLock_tagPagersFollowCurrentPageHeightLikeSummary() {
        val grid = locate("TopicTagChipWithMenuGrid.kt")
        val panelTags = SourceGuard.read("ui/components/UnifiedPanelPagedTags.kt")
        val panel = SourceGuard.read("ui/components/UnifiedPanel.kt")
        val topic = SourceGuard.read("ui/screens/TopicClassificationScreen.kt")
        val motion = locate("UnifiedListAnimations.kt")
        val pager = locate("UnifiedPager.kt")
        assertTrue(grid.hasCode("heightFollowsCurrentPage = true"))
        assertTrue(grid.hasCode("snapshotFlow { tagPagerState.unifiedPagerHeightInMotion() }"))
        assertTrue(grid.hasCode("followHeightClipVerticalOverflow = DenseTagPagerShadowClipOverflow"))
        assertTrue(panelTags.hasCode("heightFollowsCurrentPage = true"))
        assertTrue(panelTags.hasCode("followHeightClipVerticalOverflow = DenseTagPagerShadowClipOverflow"))
        assertTrue(panel.hasCode("heightIn(max = maxContentHeightDp)"))
        assertTrue(panel.hasCode("clipToAnimatedHeight = true"))
        assertTrue(
            "高度过渡宿主自带登记，调用方无需接线",
            motion.hasCode("LocalUnclippedContentHeightFollowGate provides followGate"),
        )
        assertFalse("禁止残留停手保持帧", motion.hasCode("trackHold"))
        assertTrue(
            "只在横滑中登记，切主题等变化仍走过渡",
            pager.hasCode("val inMotion = { state.unifiedPagerHeightInMotion() }"),
        )
        assertTrue(
            "指示器热区走 dispatchRawDelta：须同时看页偏移",
            pager.hasCode("isScrollInProgress || abs(currentPageOffsetFraction)"),
        )
        assertTrue(topic.hasCode("UnifiedAnimateUnclippedContentHeight(clipToAnimatedHeight = true)"))
        assertTrue(topic.hasCode("followContentHeight = tagPageHeightMoving"))
        assertTrue(topic.hasCode("onPageHeightMotion = { tagPageHeightMoving = it }"))
        assertFalse(topic.hasCode("denseTagFlowContentSize(paged = false)"))
        val tagPanel = SourceGuard.read("ui/business/panel/TagSelectionPanelContent.kt")
        assertFalse(tagPanel.hasCode("denseTagFlowContentSize(paged = false)"))
        assertFalse(
            "标签区单页不再自带高度动画，避免与宿主过渡互相追赶",
            grid.hasCode("denseTagFlowContentSize(paged = false)"),
        )
    }

    private fun locate(name: String): String =
        SourceGuard.read(
            if (name.contains("/")) name else "ui/unified/$name",
        )

    private fun locateBusiness(name: String): String = SourceGuard.read("ui/business/$name")
}
