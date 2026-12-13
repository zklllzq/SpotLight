package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryHeightFollowLockTest {
    @Test
    fun summaryFrameIsTheAnimatedViewport_notAnUnboundedChild() {
        val file = KotlinAst.parseMain("ui/business/SummaryCardBodyBlocks.kt")
        val box = KotlinAst.function(file, "SummaryContentCardBox")
        assertEquals(1, KotlinAst.callCount(box, "UnifiedExpandableViewport"))
        assertEquals(1, KotlinAst.callCount(box, "UnifiedCircleButton"))
        assertEquals(0, KotlinAst.callCount(file, "animateIntAsState"))
        assertEquals(0, KotlinAst.callCount(file, "SubcomposeLayout"))
        assertTrue(box.text.hasCode("collapsedHeight = SummaryContentCollapsedHeight"))
        assertTrue(box.text.hasCode("modifier = Modifier.fillMaxWidth().clip(shape).background("))
        val viewport = KotlinAst.function(KotlinAst.parseMain("ui/unified/ExpandableContentMotion.kt"), "UnifiedExpandableViewport")
        assertEquals(1, KotlinAst.callCount(viewport, "animateIntAsState"))
        assertTrue(viewport.text.hasCode("ExpandableContentMotion.heightSpec"))
        assertTrue(viewport.text.hasCode("layout(constraints.maxWidth, viewport)"))
    }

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
