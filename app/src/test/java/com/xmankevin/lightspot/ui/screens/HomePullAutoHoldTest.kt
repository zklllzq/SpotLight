package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePullAutoHoldTest {
    @Test
    fun autoRefreshAtTopParksTheList() {
        assertEquals(
            HomePullAutoHold.ParkNow,
            homePullAutoHold(
                manualRefresh = false,
                holding = false,
                previewing = false,
                pulling = false,
                rawPx = 0f,
                atTop = true,
            ),
        )
    }

    @Test
    fun autoRefreshAwayFromTopShowsCapsuleWithoutShiftingTheList() {
        assertEquals(
            HomePullAutoHold.ShowWithoutShift,
            homePullAutoHold(
                manualRefresh = false,
                holding = false,
                previewing = false,
                pulling = false,
                rawPx = 0f,
                atTop = false,
            ),
        )
    }

    @Test
    fun standaloneTriageAtTopParksLikeAutoRefresh() {
        assertEquals(
            HomePullAutoHold.ParkNow,
            homePullStandaloneTriageHold(
                enabled = true,
                followPending = false,
                follow = false,
                running = true,
                tip = null,
                failed = false,
                holding = false,
                pulling = false,
                previewing = false,
                closing = false,
                rawPx = 0f,
                atTop = true,
            ),
        )
    }

    @Test
    fun standaloneTriageAwayFromTopShowsCapsuleWithoutShifting() {
        assertEquals(
            HomePullAutoHold.ShowWithoutShift,
            homePullStandaloneTriageHold(
                enabled = true,
                followPending = false,
                follow = false,
                running = false,
                tip = "正在刷新分流",
                failed = false,
                holding = false,
                pulling = false,
                previewing = false,
                closing = false,
                rawPx = 0f,
                atTop = false,
            ),
        )
    }

    @Test
    fun pullRefreshFollowDoesNotOpenASecondCapsule() {
        assertEquals(
            HomePullAutoHold.None,
            homePullStandaloneTriageHold(
                enabled = true,
                followPending = false,
                follow = true,
                running = true,
                tip = "正在刷新分流",
                failed = false,
                holding = false,
                pulling = false,
                previewing = false,
                closing = false,
                rawPx = 0f,
                atTop = true,
            ),
        )
    }

    @Test
    fun manualPullIsNotTakenOver() {
        assertEquals(
            HomePullAutoHold.None,
            homePullAutoHold(
                manualRefresh = true,
                holding = false,
                previewing = false,
                pulling = true,
                rawPx = 40f,
                atTop = true,
            ),
        )
    }

    @Test
    fun pinnedCapsuleSitsBelowTheTopBarWhileTheListStaysPut() {
        val listTop = 200
        val pinned = homePullCapsuleTopPx(
            listTopPx = listTop,
            contentOffsetPx = 0f,
            capsulePinned = true,
            restGapPx = 56,
            gapPx = 12,
            heightPx = 40,
        )
        val hidden = homePullCapsuleTopPx(
            listTopPx = listTop,
            contentOffsetPx = 0f,
            capsulePinned = false,
            restGapPx = 56,
            gapPx = 12,
            heightPx = 40,
        )
        assertTrue(pinned >= listTop)
        assertTrue(hidden < listTop)
    }

    @Test
    fun returningToTopWhileCapsuleIsPinnedAdoptsThePulledPosition() {
        assertTrue(
            homePullShouldAdoptPulledPosition(
                capsulePinned = true,
                holding = true,
                pulling = false,
                rawPx = 0f,
                atTop = true,
                closing = false,
            ),
        )
        assertEquals(
            false,
            homePullShouldAdoptPulledPosition(
                capsulePinned = true,
                holding = true,
                pulling = false,
                rawPx = 0f,
                atTop = false,
                closing = false,
            ),
        )
    }

    @Test
    fun returningToTopWhileClosingDoesNotPushTheListDown() {
        assertFalse(
            homePullShouldAdoptPulledPosition(
                capsulePinned = true,
                holding = true,
                pulling = false,
                rawPx = 0f,
                atTop = true,
                closing = true,
            ),
        )
    }

    @Test
    fun interruptedParkResumesSoTheCapsuleIsNotLeftBehindTheTopBar() {
        val restPx = 168f
        // 停开被打断后位移还是 0：胶囊顶边在列表顶之上，压在顶栏后面。
        assertTrue(
            homePullCapsuleTopPx(
                listTopPx = 200,
                contentOffsetPx = 0f,
                capsulePinned = false,
                restGapPx = 168,
                gapPx = 36,
                heightPx = 120,
            ) < 200,
        )
        assertTrue(resumePark(contentOffsetPx = 0f, restPx = restPx))
        assertTrue(resumePark(contentOffsetPx = 60f, restPx = restPx))
        assertFalse(resumePark(contentOffsetPx = restPx, restPx = restPx))
    }

    @Test
    fun resumeParkLeavesActiveMotionAndPinnedCapsuleAlone() {
        assertFalse(resumePark(contentOffsetPx = 0f, restPx = 168f, holding = false))
        assertFalse(resumePark(contentOffsetPx = 0f, restPx = 168f, capsulePinned = true))
        assertFalse(resumePark(contentOffsetPx = 0f, restPx = 168f, pulling = true))
        assertFalse(resumePark(contentOffsetPx = 0f, restPx = 168f, rawPx = 12f))
        assertFalse(resumePark(contentOffsetPx = 0f, restPx = 168f, closing = true))
        assertFalse(resumePark(contentOffsetPx = 0f, restPx = 168f, parking = true))
    }

    private fun resumePark(
        contentOffsetPx: Float,
        restPx: Float,
        holding: Boolean = true,
        capsulePinned: Boolean = false,
        pulling: Boolean = false,
        rawPx: Float = 0f,
        closing: Boolean = false,
        parking: Boolean = false,
    ): Boolean = homePullShouldResumePark(
        holding = holding,
        capsulePinned = capsulePinned,
        pulling = pulling,
        rawPx = rawPx,
        closing = closing,
        parking = parking,
        contentOffsetPx = contentOffsetPx,
        restPx = restPx,
    )
}
