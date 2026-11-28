package com.xmankevin.lightspot.core.startup

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColdStartFeedGateTest {

    @Test
    fun feedListStableWindow_isOneSecond() {
        assertEquals(1_000L, ColdStartFeedGate.FEED_LIST_STABLE_MS)
    }

    @Test
    fun homeScreenAutoRefresh_startsWithoutStableWindowDelay() {
        val screen = SourceGuard.read("ui/screens/HomeScreen.kt")
        val launch = KotlinAst.function(
            KotlinAst.parseMain("ui/screens/HomeFeedRefresh.kt"),
            "autoRefreshOnLaunch",
        ).text
        assertTrue(screen.hasCode("viewModel.autoRefreshOnLaunch()"))
        assertTrue(launch.hasCode("autoRefreshOnLaunchDelayMs()"))
        for (src in listOf(screen, launch)) {
            assertTrue(!src.hasCode("delay(ColdStartFeedGate.FEED_LIST_STABLE_MS)"))
            assertTrue(!src.hasCode("delay(3800)"))
            assertTrue(!src.hasCode("delay(8_000"))
        }
    }
}
