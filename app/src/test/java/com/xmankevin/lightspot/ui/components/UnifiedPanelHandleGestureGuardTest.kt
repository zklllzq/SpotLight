package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedPanelHandleGestureGuardTest {

    @Test
    fun offsetToFraction_mapsExpandedAndCollapsedAnchors() {
        assertEquals(
            1f,
            unifiedPanelOffsetToFraction(
                offsetPx = 200f,
                minObservedOffsetPx = 200f,
                maxObservedOffsetPx = 800f,
                containerHeightPx = 900f,
            ),
            0.001f,
        )
        assertEquals(
            0f,
            unifiedPanelOffsetToFraction(
                offsetPx = 800f,
                minObservedOffsetPx = 200f,
                maxObservedOffsetPx = 800f,
                containerHeightPx = 900f,
            ),
            0.001f,
        )
    }

    @Test
    fun handleReleaseShouldExpand_whenPartiallyCollapsedAndUpwardFling() {
        assertTrue(
            unifiedPanelHandleReleaseShouldExpand(
                visibleFraction = 0.45f,
                releaseVelocityYPxPerSec = -400f,
                upwardSegmentDy = 0f,
            ),
        )
    }

    @Test
    fun handleReleaseShouldExpand_whenPartiallyCollapsedAndUpwardDragSegment() {
        assertTrue(
            unifiedPanelHandleReleaseShouldExpand(
                visibleFraction = 0.6f,
                releaseVelocityYPxPerSec = 0f,
                upwardSegmentDy = -12f,
            ),
        )
    }

    @Test
    fun handleReleaseShouldNotExpand_whenFullyExpandedOrFullyHidden() {
        assertFalse(
            unifiedPanelHandleReleaseShouldExpand(
                visibleFraction = 1f,
                releaseVelocityYPxPerSec = -500f,
                upwardSegmentDy = -20f,
            ),
        )
        assertFalse(
            unifiedPanelHandleReleaseShouldExpand(
                visibleFraction = 0f,
                releaseVelocityYPxPerSec = -500f,
                upwardSegmentDy = -20f,
            ),
        )
    }

    @Test
    fun handleReleaseShouldNotExpand_whenPartialButDownwardRelease() {
        assertFalse(
            unifiedPanelHandleReleaseShouldExpand(
                visibleFraction = 0.5f,
                releaseVelocityYPxPerSec = 400f,
                upwardSegmentDy = 0f,
            ),
        )
    }

    @Test
    fun offsetRangeTracker_doesNotRequireComposeState() {
        val tracker = UnifiedPanelOffsetRangeTracker()
        assertEquals(null, tracker.minOrNull())
        tracker.observe(800f)
        tracker.observe(200f)
        tracker.observe(500f)
        assertEquals(200f, tracker.minOrNull()!!, 0.001f)
        assertEquals(800f, tracker.maxOrNull()!!, 0.001f)
        tracker.reset()
        assertEquals(null, tracker.minOrNull())
    }

    @Test
    fun headerBar_appliesSheetChromeGestureAndBodiesUseAbsorb() {
        val source = SourceGuard.readFamily("ui/components/UnifiedPanel.kt")
        assertTrue(source.hasCode("LocalUnifiedPanelSheetChromeGestureModifier"))
        assertTrue(source.hasCode(".then(sheetChromeGesture)"))
        assertTrue(source.hasCode("fun UnifiedPanelBody("))
        val panelBodies = listOf(
            "ui/business/panel/TagSelectionPanelContent.kt",
            "ui/business/panel/InfoSelectionPanelContent.kt",
            "ui/business/panel/AiInsightScopePanelContent.kt",
            "ui/business/panel/HeapIndexPanelContent.kt",
            "ui/business/panel/HiddenTagsPanelContent.kt",
        ).sumOf { path ->
            Regex("""UnifiedPanelBody\s*\{""").findAll(SourceGuard.readFamily(path)).count()
        }
        // 现网五处面板正文均包在 Body 内，避免列表区误触收起
        assertEquals(5, panelBodies)
    }

    @Test
    fun offsetToFraction_degenerateRange_treatsNearMinAsExpanded() {
        // 空内容面板首帧 min≈max 时，贴近展开位应视为满开（遮罩不应迟到）
        val f = unifiedPanelOffsetToFraction(
            offsetPx = 100f,
            minObservedOffsetPx = 100f,
            maxObservedOffsetPx = 102f,
            containerHeightPx = 2000f,
        )
        assertEquals(1f, f, 0.001f)
        val hidden = unifiedPanelOffsetToFraction(
            offsetPx = 1900f,
            minObservedOffsetPx = 1880f,
            maxObservedOffsetPx = 1900f,
            containerHeightPx = 2000f,
        )
        assertEquals(0f, hidden, 0.001f)
    }

    @Test
    fun openFraction_topPlacementDoesNotFlashFullThenFollowsRise() {
        val fraction = UnifiedPanelOpenFractionGate()
        val expanded = 400f
        val hidden = 3000f
        val container = 3200f
        assertEquals(
            0f,
            fraction.displayed(0f, expanded, hidden, container, rawFraction = 1f),
            0.001f,
        )
        assertEquals(
            0f,
            fraction.contentAlpha(0f, expanded, hidden, container),
            0.001f,
        )
        assertEquals(
            0f,
            fraction.displayed(hidden, expanded, hidden, container, rawFraction = 0f),
            0.001f,
        )
        assertEquals(
            0.5f,
            fraction.displayed(1700f, expanded, hidden, container, rawFraction = 0.5f),
            0.001f,
        )
        assertEquals(
            1f,
            fraction.displayed(expanded, expanded, hidden, container, rawFraction = 1f),
            0.001f,
        )
        assertEquals(1f, fraction.contentAlpha(expanded, expanded, hidden, container), 0.001f)
    }

    @Test
    fun decorReady_requiresRealSmallestWidth() {
        assertFalse(unifiedPanelDecorReadyToShow(0, 0, 0))
        assertFalse(unifiedPanelDecorReadyToShow(1440, 3168, 0))
        assertTrue(unifiedPanelDecorReadyToShow(1440, 3168, 411))
    }

    @Test
    fun openFraction_missingAnchorsStayClosed() {
        val fraction = UnifiedPanelOpenFractionGate()
        assertEquals(
            0f,
            fraction.displayed(Float.NaN, Float.NaN, Float.NaN, 2000f, rawFraction = 1f),
            0.001f,
        )
        assertEquals(0f, fraction.contentAlpha(Float.NaN, Float.NaN, Float.NaN, 2000f), 0.001f)
    }

}
