package com.xmankevin.lightspot.ui.screens.home

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SummaryCollapsePlacementPolicyTest {

    @Test
    fun collapseWindowFollowsSummaryHeight() {
        assertTrue(SummaryCollapsePlacementPolicy.shouldFollowSummaryHeightPlacement(true))
        assertFalse(SummaryCollapsePlacementPolicy.shouldFollowSummaryHeightPlacement(false))
    }

    @Test
    fun homeScreenPassesCollapseFlagAndKeepsAnimateItem() {
        val src = locate("HomeScreen.kt")
        assertTrue(src.hasCode("SummaryCollapsePlacementPolicy"))
        assertTrue(src.hasCode("recentlySwitchedSummaryPage"))
        assertTrue(src.hasCode("cardListSoftAnimateItemModifier"))
        assertFalse("禁止改 chip 边距铁律", src.hasCode("contentPadding = PaddingValues(start = 20"))
    }

    private fun locate(name: String): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/$name"),
        File("../app/src/main/java/com/xmankevin/lightspot/ui/screens/$name"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 $name")
}
