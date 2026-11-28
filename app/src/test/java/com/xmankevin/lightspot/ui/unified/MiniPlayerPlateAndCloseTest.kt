package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlayerPlateAndCloseTest {

    @Test
    fun plateLeftEdgeShiftKeepsTheGapWithoutUsingSliderScale() {
        val widenedFromCenter = bottomCapsulePlateLeftEdgeDeltaPx(
            widthPx = 400f,
            pivotX = 0.5f,
            scaleX = 1.06f,
            translationX = 0f,
        )
        assertEquals(-12f, widenedFromCenter, 0.01f)
        val pressedAtLeftEdge = bottomCapsulePlateLeftEdgeDeltaPx(
            widthPx = 400f,
            pivotX = 0f,
            scaleX = 1.06f,
            translationX = 8f,
        )
        assertEquals(8f, pressedAtLeftEdge, 0.01f)
        assertEquals(
            0f,
            bottomCapsulePlateLeftEdgeDeltaPx(0f, 0.5f, 1.06f, 4f),
            0.01f,
        )
    }

    @Test
    fun podcastCloseStaysOpaqueForTheSameSpanTheOpenIsOpaque() {
        assertTrue(FluxFrameMotionPolicy.PODCAST_GROW_MS > FluxFrameMotionPolicy.GROW_OPEN_MS)
        val late = FluxEasingEmphasized.transform(0.8f)
        assertTrue(late > 0.95f)
        assertEquals(0f, podcastCloseStyleMix(1f), 0.001f)
        assertEquals(0f, podcastCloseStyleMix(0.5f), 0.001f)
        assertEquals(1f, podcastCloseStyleMix(0f), 0.001f)
        val page = androidx.compose.ui.graphics.Color(0xFF1A1A1A)
        val card = androidx.compose.ui.graphics.Color(0xFF2E2E2E)
        assertEquals(page, podcastCloseCardShell(page, card, 0.5f))
        assertEquals(card, podcastCloseCardShell(page, card, 0f))
        assertTrue(podcastCloseStyleMix(0.1f) > podcastCloseStyleMix(0.3f))
        assertEquals(1f, podcastCloseLayerAlpha(dissolvingGlass = false, dissolve = 0.2f), 0.001f)
        assertEquals(0.35f, podcastCloseLayerAlpha(dissolvingGlass = true, dissolve = 0.35f), 0.001f)
        assertEquals(PodcastGlassDissolveMs, 160)
        assertTrue(miniPlayerRingSeekAnimates(10_000f))
        assertTrue(!miniPlayerRingSeekAnimates(400f))
        val pose = podcastCloseFacePose(
            src = androidx.compose.ui.geometry.Rect(100f, 400f, 180f, 480f),
            hostWidth = 1000f,
            hostHeight = 2000f,
            progress = 0f,
        )
        assertEquals(0f, pose.leftPx, 0.01f)
        assertEquals(0f, pose.topPx, 0.01f)
        assertTrue(pose.sizePx > 80f)
    }
}
