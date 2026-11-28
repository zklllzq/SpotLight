package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryHeightFollowLockTest {
    @Test
    fun summaryHeightAndListShareOneMotion_noSecondPlacementClock() {
        val home = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt",
        ).readCode()
        val motion = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/CardListSoftMotion.kt",
        ).readCode()
        assertTrue(home.hasCode("onSummaryHeightMotion = { summaryHeightMoving = it }"))
        assertTrue(home.hasCode("recentlySwitchedSummaryPage || summaryHeightMoving"))
        assertTrue(home.hasCode("animationSpec = tween(durationMillis = 0)"))
        assertTrue(
            motion.hasCode("if (followContentHeight && lazyKey !in newEnterKeys && lazyKey !in leavingKeys)"),
        )
        assertTrue(motion.hasCode("return cardListSoftSettledSpecs()"))
    }
}
