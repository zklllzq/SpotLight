package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.graphics.Color
import com.xmankevin.lightspot.ui.unified.hdr.ReturnContentFadeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildPageShellColorTest {
    @Test
    fun openPageUsesPageColor() {
        val page = Color(0xFFF0F1F2)
        val card = Color.White
        assertEquals(page, childPageShellColor(page, card, openProgress = 1f))
    }

    @Test
    fun returnLandsOnEntryCardColor() {
        val page = Color(0xFF000000)
        val card = Color(0xFF1A1A1A)
        assertEquals(card, childPageShellColor(page, card, openProgress = 0f))
    }

    @Test
    fun halfwayFollowsTheColorBlend() {
        val page = Color.Black
        val card = Color.White
        assertEquals(
            androidx.compose.ui.graphics.lerp(card, page, 0.5f),
            childPageShellColor(page, card, openProgress = 0.5f),
        )
    }

    @Test
    fun closingContentStaysClippedUntilItFades() {
        assertEquals(0.4f, childPageContentDrawAlpha(0.4f), 0.001f)
        assertTrue(childPageFadeUsesClip(0.4f))
        assertFalse(childPageFadeUsesClip(1f))
    }

    @Test
    fun unmeasuredLayerDoesNotDraw() {
        assertEquals(0f, childPageLayerAlpha(1f, boundsReady = false), 0.001f)
        assertEquals(1f, childPageLayerAlpha(1f, boundsReady = true), 0.001f)
    }

    @Test
    fun cornerFollowsTheCardYouSee() {
        assertEquals(1f, childPageCornerScale(visualWidth = 200f, layoutWidth = 200f), 0.001f)
        assertEquals(0.8f, childPageCornerScale(visualWidth = 160f, layoutWidth = 200f), 0.001f)
        assertEquals(1f, childPageCornerScale(visualWidth = 20f, layoutWidth = 200f), 0.001f)
    }

    @Test
    fun shellRingFollowsTheParentShowingThroughAHalfGrownPage() {
        val w = 1000f
        val h = 2000f
        val shell = 0.9f
        val far = androidx.compose.ui.geometry.Rect(100f, 400f, 900f, 1600f)
        val strips = coveredParentRingStrips(far, shell, w, h)
        val ringArea = w * h - (w * shell) * (h * shell)
        assertEquals(ringArea, strips.sumOf { (it.rect.width * it.rect.height).toDouble() }.toFloat(), 1f)
        assertTrue(strips.all { it.weight == 1f })
    }

    @Test
    fun ringNextToThePageLightensWholeWithTheSeamAndVanishesWhenThePageTouches() {
        val w = 1000f
        val h = 2000f
        val shell = 0.9f
        val ringX = (w - w * shell) / 2f
        val gap = 10f
        val page = androidx.compose.ui.geometry.Rect(gap, 400f, w - gap, 1600f)
        val besideLeft = coveredParentRingStrips(page, shell, w, h)
            .single { it.rect.left == 0f && kotlin.math.abs(it.rect.right - ringX) < 0.01f && it.rect.top > 400f && it.rect.bottom < 1700f }
        assertEquals(gap * shell / ringX, besideLeft.weight, 0.001f)
        val touching = androidx.compose.ui.geometry.Rect(0f, 0f, w, h)
        assertTrue(coveredParentRingStrips(touching, shell, w, h).isEmpty())
    }

    @Test
    fun coveredColumnHandsItsDimToTheShellAsTheShellRecedes() {
        val ring = FluxCoverCoordinator()
        assertEquals(0f, ring.shellRecede(), 0.001f)
        val covered = com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy.coveredScale(1)
        ring.shellScale = { 1f }
        assertEquals(0f, ring.shellRecede(), 0.001f)
        ring.shellScale = { (1f + covered) / 2f }
        assertEquals(0.5f, ring.shellRecede(), 0.001f)
        ring.shellScale = { covered }
        assertEquals(1f, ring.shellRecede(), 0.001f)
    }

    @Test
    fun pageEndCornersFollowTheShellAwayFromTheScreenCorners() {
        val ring = FluxCoverCoordinator()
        assertEquals(1f, ring.endCornerScale(), 0.001f)
        val covered = com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy.coveredScale(1)
        ring.shellScale = { 1f }
        assertEquals(1f, ring.endCornerScale(), 0.001f)
        ring.shellScale = { covered }
        assertEquals(0f, ring.endCornerScale(), 0.001f)
        ring.shellScale = { (1f + covered) / 2f }
        assertEquals(0.5f, ring.endCornerScale(), 0.001f)
    }

    @Test
    fun growShadowRunsOutExactlyWhenThePageTouchesItsEdges() {
        assertEquals(84f, growShadowElevation(progress = 1f, gapToHost = 400f, travel = 84f, cardRest = 0f), 0.001f)
        assertEquals(42f, growShadowElevation(progress = 1f, gapToHost = 42f, travel = 84f, cardRest = 0f), 0.001f)
        assertEquals(0f, growShadowElevation(progress = 1f, gapToHost = 0f, travel = 84f, cardRest = 0f), 0.001f)
        assertEquals(0f, growShadowElevation(progress = 1f, gapToHost = -3f, travel = 84f, cardRest = 0f), 0.001f)
    }

    @Test
    fun growShadowDeepensAwayFromTheCardAndLightensBackOntoIt() {
        assertEquals(8f, growShadowElevation(progress = 0f, gapToHost = 400f, travel = 84f, cardRest = 8f), 0.001f)
        assertEquals(46f, growShadowElevation(progress = 0.5f, gapToHost = 400f, travel = 84f, cardRest = 8f), 0.001f)
        assertEquals(84f, growShadowElevation(progress = 1f, gapToHost = 400f, travel = 84f, cardRest = 8f), 0.001f)
        assertEquals(0f, growShadowElevation(progress = 0.5f, gapToHost = 0f, travel = 84f, cardRest = 8f), 0.001f)
    }

    @Test
    fun grownRectReachesTheHostAtTheEnd() {
        val src = androidx.compose.ui.geometry.Rect(49f, 822f, 1391f, 996f)
        assertEquals(src, growVisualRect(src, 1440f, 3168f, 0f))
        assertEquals(androidx.compose.ui.geometry.Rect(0f, 0f, 1440f, 3168f), growVisualRect(src, 1440f, 3168f, 1f))
    }

    @Test
    fun restingHomeDoesNotAttachTheCoverShell() {
        assertFalse(coverShellAttached(shown = false, settled = true))
        assertFalse(coverMotionLeavesRest(shown = false, scale = 1f, dim = 0f))
        assertTrue(coverSettledAtRest(shown = false, scale = 1f, dim = 0f))
    }

    @Test
    fun coverAndReturnKeepTheShellUntilTheScaleIsHome() {
        assertTrue(coverShellAttached(shown = true, settled = true))
        assertTrue(coverShellAttached(shown = false, settled = false))
        assertTrue(coverMotionLeavesRest(shown = false, scale = 0.97f, dim = 0.4f))
        assertFalse(coverSettledAtRest(shown = true, scale = 0.97f, dim = 0.48f))
        assertFalse(coverSettledAtRest(shown = false, scale = 0.99f, dim = 0f))
        assertTrue(coverSettledAtRest(shown = false, scale = 1f, dim = 0f))
    }

    @Test
    fun settingsSelectionBlendsTowardTheTint() {
        val mixed = settingsEntryContainerColor(Color.White, Color.Black, 0.5f)
        assertEquals(
            androidx.compose.ui.graphics.lerp(Color.White, Color.Black, 0.5f),
            mixed,
        )
    }

    @Test
    fun returnGlowFadeIsOnlyResetByTheFadingPage() {
        val fadingPage = Any()
        val idlePage = Any()
        ReturnContentFadeStore.publish(fadingPage, 0.4f)
        ReturnContentFadeStore.release(idlePage)
        assertEquals(0.4f, ReturnContentFadeStore.alpha, 0f)
        ReturnContentFadeStore.release(fadingPage)
        assertEquals(1f, ReturnContentFadeStore.alpha, 0f)
    }
}
