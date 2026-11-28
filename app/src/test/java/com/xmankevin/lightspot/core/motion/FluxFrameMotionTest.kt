package com.xmankevin.lightspot.core.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FluxFrameMotionTest {

    @Test
    fun phoneColumn_skipsTheMiddleTab() {
        val incoming = FluxFrameMotionPolicy.tabPose(offset = 2f, vertical = false, span = 2f, shown = true)
        assertEquals(112f, incoming.travelDp, 0.01f)
        assertEquals(0f, incoming.alpha, 0.01f)
        val hidden = FluxFrameMotionPolicy.tabPose(offset = 0f, vertical = false, span = 2f, shown = false)
        assertEquals(0f, hidden.alpha, 0.01f)
        val halfway = FluxFrameMotionPolicy.tabPose(offset = 1f, vertical = false, span = 2f, shown = true)
        assertEquals(56f, halfway.travelDp, 0.01f)
        assertEquals(0.5f, halfway.alpha, 0.05f)
    }

    @Test
    fun phoneColumn_moves56AndScalesFrom094() {
        val pose = FluxFrameMotionPolicy.tabPose(offset = 1f, vertical = false)
        assertEquals(56f, pose.travelDp, 0.01f)
        assertEquals(0.94f, pose.scale, 0.01f)
        assertEquals(0f, pose.alpha, 0.01f)
        val settled = FluxFrameMotionPolicy.tabPose(offset = 0f, vertical = false)
        assertEquals(0f, settled.travelDp, 0.01f)
        assertEquals(1f, settled.scale, 0.01f)
    }

    @Test
    fun padColumn_movesVerticallyFrom096() {
        val pose = FluxFrameMotionPolicy.tabPose(offset = -1f, vertical = true)
        assertEquals(-56f, pose.travelDp, 0.01f)
        assertEquals(0.96f, pose.scale, 0.01f)
    }

    @Test
    fun coveredParent_followsDepth() {
        assertEquals(1f, FluxFrameMotionPolicy.coveredScale(0), 0.0001f)
        assertEquals(0.97f, FluxFrameMotionPolicy.coveredScale(1), 0.0001f)
        assertEquals(0.97f * 0.97f, FluxFrameMotionPolicy.coveredScale(2), 0.0001f)
        assertEquals(0.48f, FluxFrameMotionPolicy.coveredBrightness(1), 0.0001f)
        assertEquals(0.48f * 0.48f, FluxFrameMotionPolicy.coveredBrightness(2), 0.0001f)
    }

    @Test
    fun backCommitsPast40Percent() {
        assertFalse(FluxFrameMotionPolicy.backShouldCommit(0.39f))
        assertTrue(FluxFrameMotionPolicy.backShouldCommit(0.40f))
        assertEquals(0.88f, FluxFrameMotionPolicy.backFloor(pad = false), 0.01f)
        assertEquals(0.90f, FluxFrameMotionPolicy.backFloor(pad = true), 0.01f)
    }

    @Test
    fun durations_matchTheNamedSpec() {
        assertEquals(500, ArticleTransitionTiming.DETAIL_OPEN_DURATION_MS)
        assertEquals(460, ArticleTransitionTiming.DETAIL_CLOSE_DURATION_MS)
        assertEquals(500, ArticleTransitionTiming.DETAIL_TRANSITION_DURATION_MS)
        assertEquals(560, FluxFrameMotionPolicy.ORIENTATION_MS)
        assertEquals(200, FluxFrameMotionPolicy.PAD_RIGHT_FADE_MS)
        assertTrue(ArticleTransitionTiming.HOME_SNAPSHOT_FREEZE_EXIT_MS >= ArticleTransitionTiming.DETAIL_CLOSE_DURATION_MS)
    }

    @Test
    fun columnSwitch_matchMockupAPg() {
        assertEquals(160, FluxFrameMotionPolicy.TAB_FADE_OUT_MS)
        assertEquals(220, FluxFrameMotionPolicy.TAB_FADE_IN_MS)
        assertEquals(60, FluxFrameMotionPolicy.TAB_FADE_IN_DELAY_MS)
        assertEquals(500, FluxFrameMotionPolicy.COLUMN_SWITCH_MS)
        assertEquals(80, FluxFrameMotionPolicy.PAD_RIGHT_FADE_IN_MS)
        assertEquals(300, FluxFrameMotionPolicy.LAMP_FADE_MS)
    }
}
