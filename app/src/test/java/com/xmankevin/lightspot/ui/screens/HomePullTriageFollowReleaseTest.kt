package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePullTriageFollowReleaseTest {

    @Test
    fun finishedGenerationReleasesTheFollowEvenIfUiMissedTheRunningEdge() {
        assertFalse(pullTriageFollowGenerationFinished(finishedGeneration = 10L, generationAfter = 11L))
        assertTrue(pullTriageFollowGenerationFinished(finishedGeneration = 11L, generationAfter = 11L))
        assertTrue(pullTriageFollowGenerationFinished(finishedGeneration = 12L, generationAfter = 11L))
        assertFalse(pullTriageFollowGenerationFinished(finishedGeneration = 11L, generationAfter = 0L))
    }

    @Test
    fun onlyTheArmedFollowMayClearItself() {
        assertTrue(shouldClearPullTriageFollow(arm = 3L, currentArm = 3L, followStillArmed = true))
        assertFalse(shouldClearPullTriageFollow(arm = 3L, currentArm = 4L, followStillArmed = true))
        assertFalse(shouldClearPullTriageFollow(arm = 3L, currentArm = 3L, followStillArmed = false))
    }

    @Test
    fun releaseOnlyTheGenerationThisFollowIsBoundTo() {
        assertTrue(
            shouldReleasePullTriageFollow(
                finishedGeneration = 11L,
                boundGeneration = 11L,
                boundArm = 3L,
                currentArm = 3L,
                followStillArmed = true,
            ),
        )
        assertFalse(
            shouldReleasePullTriageFollow(
                finishedGeneration = 10L,
                boundGeneration = 11L,
                boundArm = 3L,
                currentArm = 3L,
                followStillArmed = true,
            ),
        )
        assertFalse(
            shouldReleasePullTriageFollow(
                finishedGeneration = 11L,
                boundGeneration = 11L,
                boundArm = 3L,
                currentArm = 4L,
                followStillArmed = true,
            ),
        )
    }

    @Test
    fun conflatedLaterGenerationStillReleasesInTheSameStep() {
        assertTrue(
            "绑第 11 轮、合并后实际跑完第 12 轮，也要在同一步清掉跟随",
            shouldReleasePullTriageFollow(
                finishedGeneration = 12L,
                boundGeneration = 11L,
                boundArm = 3L,
                currentArm = 3L,
                followStillArmed = true,
            ),
        )
        assertTrue(
            "没有触发代号、只等界面空闲的那一类跟随",
            shouldReleasePullTriageFollow(
                finishedGeneration = 0L,
                boundGeneration = 0L,
                boundArm = 3L,
                currentArm = 3L,
                followStillArmed = true,
            ),
        )
    }

    @Test
    fun idleCapsuleAlreadyOnTriageClosesAsTriageSuccess() {
        assertEquals(HomePullCloseKind.TriageDone, homePullCloseAfterTriageFollow(awaitingTriage = true))
        assertEquals(HomePullCloseKind.Success, homePullCloseAfterTriageFollow(awaitingTriage = false))
    }
}
