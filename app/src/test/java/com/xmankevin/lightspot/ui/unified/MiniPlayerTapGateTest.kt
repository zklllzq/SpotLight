package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Test

class MiniPlayerTapGateTest {

    @Test
    fun firstTapWaits_secondTapStops_windowElapsedToggles() {
        val arbiter = MiniPlayerTapGate(windowMs = 300L)
        assertEquals(MiniPlayerTapOutcome.Pending, arbiter.onTap(1_000L))
        assertEquals(MiniPlayerTapOutcome.Stop, arbiter.onTap(1_200L))

        assertEquals(MiniPlayerTapOutcome.Pending, arbiter.onTap(2_000L))
        assertEquals(MiniPlayerTapOutcome.TogglePlayback, arbiter.onWindowElapsed(2_300L))
        assertEquals(MiniPlayerTapOutcome.Pending, arbiter.onWindowElapsed(2_400L))
    }

    @Test
    fun cancelDropsThePendingTap() {
        val arbiter = MiniPlayerTapGate(windowMs = 300L)
        arbiter.onTap(1_000L)
        arbiter.cancel()
        assertEquals(MiniPlayerTapOutcome.Pending, arbiter.onWindowElapsed(1_300L))
    }
}
