package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertEquals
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
            ),
        )
    }
}
