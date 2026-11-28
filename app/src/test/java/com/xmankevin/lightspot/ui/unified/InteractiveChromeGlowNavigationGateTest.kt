package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import com.xmankevin.lightspot.ui.navigation.NavTransitions
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayActiveRegistry
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayCoordinator
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowGlPrepare
import com.xmankevin.lightspot.ui.unified.hdr.GlowPointParams
import com.xmankevin.lightspot.ui.unified.hdr.interactiveChromeGlowFadeIn
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowNavigationGate
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowNavigationReleaseMs
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowPressCoreMaxStartPx
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowPressCoreSpreadFactor
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowPressInMs
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowReleaseMs
import com.xmankevin.lightspot.ui.unified.chrome.interactiveChromeGlowPressExpandT
import com.xmankevin.lightspot.ui.unified.chrome.interactiveChromeGlowPressSpreadRadius
class InteractiveChromeGlowNavigationGateTest {

    @Before
    @After
    fun resetGlowPrepareAndCover() {
        HdrGlowGlPrepare.resetForTest()
        HdrGlowOverlayActiveRegistry.resetNavigationCoverForTest()
    }

    @Test
    fun pressInMsUnchanged() {
        assertEquals(140, UnifiedInteractiveChromeGlowPressInMs)
    }

    @Test
    fun defaultReleaseStaysAtBaseline() {
        assertEquals(640, UnifiedInteractiveChromeGlowReleaseMs)
    }

    @Test
    fun onlyNavigationReleaseShorterThanTypicalEnter() {
        assertTrue(InteractiveChromeGlowNavigationGate.releaseUsuallyFinishesBeforeEnter())
        assertTrue(
            UnifiedInteractiveChromeGlowNavigationReleaseMs <
                NavTransitions.DETAIL_TRANSITION_DURATION_MS,
        )
        assertTrue(UnifiedInteractiveChromeGlowNavigationReleaseMs < UnifiedInteractiveChromeGlowReleaseMs)
        assertEquals(FluxFrameMotionPolicy.GROW_OPEN_MS, NavTransitions.DETAIL_TRANSITION_DURATION_MS)
    }

    @Test
    fun fadeInReachesExistingPeakWithoutRaising() {
        assertEquals(0f, interactiveChromeGlowFadeIn(0f), 1e-5f)
        assertEquals(1f, interactiveChromeGlowFadeIn(1f), 1e-5f)
        assertTrue(interactiveChromeGlowFadeIn(0.35f) > 0.35f)
        assertTrue(interactiveChromeGlowFadeIn(0.35f) <= 1f)
    }

    @Test
    fun safetyTimeoutIsOnlySlack() {
        assertTrue(
            InteractiveChromeGlowNavigationGate.safetyTimeoutMs() >
                UnifiedInteractiveChromeGlowNavigationReleaseMs,
        )
        assertTrue(
            InteractiveChromeGlowNavigationGate.safetyTimeoutMs() <
                UnifiedInteractiveChromeGlowReleaseMs,
        )
    }

    @Test
    fun navigateCoveringGlow_runsNavigateImmediatelyWithoutClearingOverlay() {
        val c = HdrGlowOverlayCoordinator()
        HdrGlowOverlayActiveRegistry.attach(c)
        try {
            c.register(
                "a",
                GlowPointParams(
                    colorR = 1f, colorG = 1f, colorB = 1f, colorA = 1f,
                    centerX = 10f, centerY = 10f,
                    radiusPx = 40f, peak = 4f, featherMul = 1f, cornerRadiusPx = 0f,
                    componentLeft = 0f, componentTop = 0f, componentWidth = 100f, componentHeight = 100f,
                ),
            )
            assertTrue(c.isActive())
            var navigated = false
            InteractiveChromeGlowNavigationGate.navigateCoveringGlow { navigated = true }
            assertTrue(navigated)
            // 进页瞬间不得抹掉光晕：由 Compose 盖住；延迟后再清
            assertTrue(c.isActive())
            assertFalse(c.glowPoints.isEmpty())
            assertTrue(HdrGlowOverlayActiveRegistry.isComposeCoverActive())
            assertFalse(HdrGlowOverlayActiveRegistry.isPublishingSuppressed())
        } finally {
            HdrGlowOverlayActiveRegistry.detach(c)
            HdrGlowOverlayActiveRegistry.resetNavigationCoverForTest()
        }
    }

    @Test
    fun pressCoreSpreadStartsNearPointForGrowIn() {
        assertTrue(UnifiedInteractiveChromeGlowPressCoreSpreadFactor < 0.02f)
        assertTrue(UnifiedInteractiveChromeGlowPressCoreSpreadFactor > 0f)
    }

    @Test
    fun pressExpandHoldsPointThenGrows() {
        assertEquals(0f, interactiveChromeGlowPressExpandT(0f), 1e-5f)
        assertEquals(0f, interactiveChromeGlowPressExpandT(0.04f), 1e-5f)
        assertTrue(interactiveChromeGlowPressExpandT(0.40f) < interactiveChromeGlowPressExpandT(0.70f))
        assertEquals(1f, interactiveChromeGlowPressExpandT(1f), 1e-5f)
        // 同 reveal 下尺寸进度应明显落后于强度淡入，避免「一下子满晕」
        assertTrue(interactiveChromeGlowPressExpandT(0.40f) < interactiveChromeGlowFadeIn(0.40f))
    }

    @Test
    fun appearRevealUsesSharedPressInDuration() {
        // 出现时钟唯一入口：rememberInteractiveChromePressReveal → 本常量
        assertEquals(140, UnifiedInteractiveChromeGlowPressInMs)
    }

    @Test
    fun pressSpreadRadiusCapsCoreOnLargePanelEdge() {
        val largeEdge = 800f
        val fullFactor = 0.48f
        val atStart = interactiveChromeGlowPressSpreadRadius(
            edgeRadius = largeEdge,
            expandT = 0f,
            fullSpreadFactor = fullFactor,
        )
        assertTrue(atStart <= UnifiedInteractiveChromeGlowPressCoreMaxStartPx + 1e-3f)
        val atEnd = interactiveChromeGlowPressSpreadRadius(
            edgeRadius = largeEdge,
            expandT = 1f,
            fullSpreadFactor = fullFactor,
        )
        assertEquals(largeEdge * fullFactor, atEnd, 1e-2f)
        assertTrue(
            interactiveChromeGlowPressSpreadRadius(largeEdge, 0.3f, fullFactor) <
                interactiveChromeGlowPressSpreadRadius(largeEdge, 0.8f, fullFactor),
        )
    }
}
