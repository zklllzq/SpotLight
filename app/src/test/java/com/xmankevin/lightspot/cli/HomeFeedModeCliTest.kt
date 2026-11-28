package com.xmankevin.lightspot.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedModeCliTest {

    @Test
    fun alreadyInAi_mustNotFlipOff() {
        assertTrue(CliHomeFeedMode.alreadyThere(nowAi = true, desiredAi = true))
        assertFalse(CliHomeFeedMode.alreadyThere(nowAi = true, desiredAi = false))
    }

    @Test
    fun alreadyOrdinary_mustNotFlipOn() {
        assertTrue(CliHomeFeedMode.alreadyThere(nowAi = false, desiredAi = false))
        assertFalse(CliHomeFeedMode.alreadyThere(nowAi = false, desiredAi = true))
    }

    @Test
    fun enabledArgResolvesToSwitchTowardRequestedMode() {
        val on = CliUserPath.resolve("home.feed.mode", mapOf("enabled" to "1"))
        assertEquals(CliHitKind.SWITCH, on?.steps?.single()?.kind)
        assertEquals(true, on?.steps?.single()?.toOn)
        val off = CliUserPath.resolve("home.feed.mode", mapOf("enabled" to "0"))
        assertEquals(CliHitKind.SWITCH, off?.steps?.single()?.kind)
        assertEquals(false, off?.steps?.single()?.toOn)
    }
}
