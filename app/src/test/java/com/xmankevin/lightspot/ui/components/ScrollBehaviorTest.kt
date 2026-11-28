package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMs
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMsReduced
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMsSearch
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMsSearchReduced
import com.xmankevin.lightspot.ui.unified.buildBackToTopScrollPlan
import com.xmankevin.lightspot.ui.unified.computeLazyListScrollDistanceToTopPx
import com.xmankevin.lightspot.ui.unified.estimateLazyListScrollDistanceToTopPx
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import com.xmankevin.lightspot.ui.unified.resolveFastScrollingState
import com.xmankevin.lightspot.ui.unified.resolveListItemPlacementDurationMs
import com.xmankevin.lightspot.ui.unified.shouldProcessFastScrollSample
import com.xmankevin.lightspot.ui.unified.shouldShowBackToTopForLazyList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollBehaviorTest {

    @Test
    fun shouldShowBackToTopForLazyList_staysHiddenNearTop() {
        assertFalse(
            shouldShowBackToTopForLazyList(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 120,
                viewportHeightPx = 600
            )
        )
    }

    @Test
    fun shouldShowBackToTopForLazyList_showsWhenViewportUnknownButScrolledDown() {
        assertTrue(
            shouldShowBackToTopForLazyList(
                firstVisibleItemIndex = 1,
                firstVisibleItemScrollOffset = 0,
                viewportHeightPx = 0,
            ),
        )
    }

    @Test
    fun shouldShowBackToTopForLazyList_showsWhenViewportUnknownButFirstItemScrolled() {
        assertTrue(
            shouldShowBackToTopForLazyList(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 800,
                viewportHeightPx = 0,
            ),
        )
    }

    @Test
    fun shouldShowBackToTopForLazyList_showsAfterHalfScreenOrSecondItem() {
        assertTrue(
            shouldShowBackToTopForLazyList(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 320,
                viewportHeightPx = 600
            )
        )
        assertTrue(
            shouldShowBackToTopForLazyList(
                firstVisibleItemIndex = 1,
                firstVisibleItemScrollOffset = 0,
                viewportHeightPx = 600
            )
        )
    }

    @Test
    fun computeLazyListScrollDistanceToTopPx_subtractsBeforeContentPadding() {
        val layoutInfo = object : LazyListLayoutInfo {
            override val visibleItemsInfo: List<LazyListItemInfo> = listOf(
                object : LazyListItemInfo {
                    override val index = 12
                    override val key = "block_12"
                    override val offset = 4800
                    override val size = 320
                    override val contentType: Any? = null
                },
            )
            override val viewportStartOffset: Int = 0
            override val viewportEndOffset: Int = 2400
            override val totalItemsCount: Int = 40
            override val beforeContentPadding: Int = 376
            override val afterContentPadding: Int = 0
            override val mainAxisItemSpacing: Int = 0
        }
        assertEquals(
            4604,
            computeLazyListScrollDistanceToTopPx(
                layoutInfo = layoutInfo,
                firstVisibleItemIndex = 12,
                firstVisibleItemScrollOffset = 180,
                targetScrollOffsetPx = 0,
            ),
        )
    }

    @Test
    fun estimateLazyListScrollDistanceToTopPx_includesItemsAboveFirstVisible() {
        val layoutInfo = object : LazyListLayoutInfo {
            override val visibleItemsInfo: List<LazyListItemInfo> = listOf(
                object : LazyListItemInfo {
                    override val index = 7
                    override val key = "block_7"
                    override val offset = 480
                    override val size = 320
                    override val contentType: Any? = null
                },
            )
            override val viewportStartOffset: Int = 0
            override val viewportEndOffset: Int = 2400
            override val totalItemsCount: Int = 40
            override val beforeContentPadding: Int = 261
            override val afterContentPadding: Int = 0
            override val mainAxisItemSpacing: Int = 0
        }
        assertEquals(
            261 + 7 * 320 + 449,
            estimateLazyListScrollDistanceToTopPx(
                layoutInfo = layoutInfo,
                firstVisibleItemIndex = 7,
                firstVisibleItemScrollOffset = 449,
                targetScrollOffsetPx = 0,
            ),
        )
        assertEquals(
            261 + 900 + 6 * 320 + 449,
            estimateLazyListScrollDistanceToTopPx(
                layoutInfo = layoutInfo,
                firstVisibleItemIndex = 7,
                firstVisibleItemScrollOffset = 449,
                targetScrollOffsetPx = 0,
                firstItemSizePx = 900,
            ),
        )
        assertEquals(
            261 + 80 + 40 + 5 * 200 + 449,
            estimateLazyListScrollDistanceToTopPx(
                layoutInfo = layoutInfo,
                firstVisibleItemIndex = 7,
                firstVisibleItemScrollOffset = 449,
                targetScrollOffsetPx = 0,
                firstItemSizePx = 900,
                recordedItemSizePx = { index ->
                    when (index) {
                        0 -> 80
                        1 -> 40
                        else -> 200
                    }
                },
            ),
        )
    }

    @Test
    fun estimateLazyListScrollDistanceToTopPx_addsBeforeContentPaddingOncePastFirstItem() {
        val layoutInfo = object : LazyListLayoutInfo {
            override val visibleItemsInfo: List<LazyListItemInfo> = listOf(
                object : LazyListItemInfo {
                    override val index = 3
                    override val key = "card_3"
                    override val offset = 0
                    override val size = 180
                    override val contentType: Any? = null
                },
            )
            override val viewportStartOffset: Int = 0
            override val viewportEndOffset: Int = 2400
            override val totalItemsCount: Int = 40
            override val beforeContentPadding: Int = 200
            override val afterContentPadding: Int = 0
            override val mainAxisItemSpacing: Int = 0
        }
        assertEquals(
            200 + 3 * 180,
            estimateLazyListScrollDistanceToTopPx(
                layoutInfo = layoutInfo,
                firstVisibleItemIndex = 3,
                firstVisibleItemScrollOffset = 0,
                targetScrollOffsetPx = 0,
            ),
        )
    }

    @Test
    fun buildBackToTopScrollPlan_preJumpsFromFarAway() {
        val plan = buildBackToTopScrollPlan(
            firstVisibleItemIndex = 40,
            firstVisibleItemScrollOffset = 180,
            targetItemScrollOffsetPx = 16
        )

        assertEquals(8, plan.preJumpIndex)
        assertEquals(0, plan.targetIndex)
        assertEquals(16, plan.targetScrollOffsetPx)
        assertEquals(16, plan.preJumpScrollOffsetPx)
    }

    @Test
    fun buildBackToTopScrollPlan_preJumpsAtBoundaryAboveTrigger() {
        val plan = buildBackToTopScrollPlan(
            firstVisibleItemIndex = 9,
            firstVisibleItemScrollOffset = 0,
            targetItemScrollOffsetPx = 0
        )
        assertEquals(8, plan.preJumpIndex)
        assertEquals(0, plan.targetIndex)
    }

    @Test
    fun buildBackToTopScrollPlan_skipsPreJumpAtExactThreshold() {
        val plan = buildBackToTopScrollPlan(
            firstVisibleItemIndex = 8,
            firstVisibleItemScrollOffset = 200,
            targetItemScrollOffsetPx = 0
        )
        assertEquals(null, plan.preJumpIndex)
        assertEquals(0, plan.targetIndex)
    }

    @Test
    fun buildBackToTopScrollPlan_skipsPreJumpWhenAlreadyNearTop() {
        val plan = buildBackToTopScrollPlan(
            firstVisibleItemIndex = 4,
            firstVisibleItemScrollOffset = 180,
            targetItemScrollOffsetPx = 0
        )

        assertEquals(null, plan.preJumpIndex)
        assertEquals(0, plan.targetIndex)
    }

    @Test
    fun buildBackToTopScrollPlan_preservesCurrentOffsetWhenAlreadyAtTop() {
        // 已经在顶部但 offset 小于 target（例如首项内轻微上推）：保留当前 offset，
        // 避免「回到顶」按钮触发一次无意义的下滑。
        val plan = buildBackToTopScrollPlan(
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 4,
            targetItemScrollOffsetPx = 16
        )
        assertEquals(null, plan.preJumpIndex)
        assertEquals(0, plan.targetIndex)
        assertEquals(4, plan.targetScrollOffsetPx)
    }

    @Test
    fun resolveListItemPlacementDurationMs_reducedDuringProgrammaticScroll() {
        val normal = resolveListItemPlacementDurationMs(
            searchMode = false,
            programmaticScrollInProgress = false
        )
        val reduced = resolveListItemPlacementDurationMs(
            searchMode = false,
            programmaticScrollInProgress = true
        )
        assertEquals(ListItemPlacementDurationMs, normal)
        assertEquals(ListItemPlacementDurationMsReduced, reduced)
        assertTrue(reduced < normal)
    }

    @Test
    fun resolveListItemPlacementDurationMs_searchModeReducedDuringProgrammaticScroll() {
        val searchNormal = resolveListItemPlacementDurationMs(
            searchMode = true,
            programmaticScrollInProgress = false
        )
        val searchReduced = resolveListItemPlacementDurationMs(
            searchMode = true,
            programmaticScrollInProgress = true
        )
        assertEquals(ListItemPlacementDurationMsSearch, searchNormal)
        assertEquals(ListItemPlacementDurationMsSearchReduced, searchReduced)
        assertTrue(searchReduced < searchNormal)
    }

    @Test
    fun resolveFastScrollingState_usesHysteresisToAvoidThrashing() {
        assertTrue(
            resolveFastScrollingState(
                previous = false,
                speedPxPerMs = 8.5f,
                thresholdPxPerMs = 8f
            )
        )
        assertTrue(
            resolveFastScrollingState(
                previous = true,
                speedPxPerMs = 5.2f,
                thresholdPxPerMs = 8f
            )
        )
        assertFalse(
            resolveFastScrollingState(
                previous = true,
                speedPxPerMs = 4.6f,
                thresholdPxPerMs = 8f
            )
        )
    }

    @Test
    fun shouldProcessFastScrollSample_skipsOverDenseSamples() {
        assertFalse(
            shouldProcessFastScrollSample(
                lastSampleElapsedMs = 100L,
                nowElapsedMs = 116L
            )
        )
        assertTrue(
            shouldProcessFastScrollSample(
                lastSampleElapsedMs = 100L,
                nowElapsedMs = 136L
            )
        )
    }

    @Test
    fun unifiedBackToTop_waitsFrameForLiteBeforePreJump() {
        val source = readMain("ui/unified/UnifiedButton.kt")
        val region = source.substringAfter("fun UnifiedBackToTop(")
        val lite = region.indexOf("onBackToTopScrollInProgressChange?.invoke(true)")
        val apply = region.indexOf("Snapshot.sendApplyNotifications()")
        val frame = region.indexOf("withFrameNanos { }")
        val jump = region.indexOf("plan.preJumpIndex?.let")
        assertTrue("须先写 Lite 标志", lite >= 0)
        assertTrue("须 flush Snapshot 让 CompositionLocal 立刻可见", apply > lite)
        assertTrue("须等一帧让 Lite 卡进树", frame > apply)
        assertTrue("preJump scrollToItem 必须在 withFrameNanos 之后", jump > frame)
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
