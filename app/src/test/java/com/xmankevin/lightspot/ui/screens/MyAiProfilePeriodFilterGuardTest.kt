package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyAiProfilePeriodFilterGuardTest {

    @Test
    fun insightPeriod_usesSectionTrailingMenu_notLargeTagRow() {
        val insight = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        assertTrue(insight.hasCode("trailingMenuLabel"))
        assertTrue(insight.hasCode("trailingMenuLoading"))
        assertTrue(insight.hasCode("insightPeriodRefreshing"))
        assertTrue(insight.hasText("刷新中"))
        assertFalse(insight.hasCode("UnifiedSelectableLargeTag"))
        assertFalse(insight.hasText("insight_period_tabs"))
        assertFalse(insight.hasText("insight_period_gap"))
        val vm = SourceGuard.read("ui/screens/MyAiProfileViewModel.kt")
        val select = KotlinAst.functionTail(vm, "selectInsightPeriod")
        assertTrue(select.hasCode("insightPeriodRefreshing = true"))
        assertFalse(select.hasCode("selectedInsightPeriod ="))
        val refresh = KotlinAst.functionTail(vm, "refreshInsightDerived")
        assertTrue(refresh.hasCode("deriveReadingInsight("))
        assertTrue(refresh.hasCode("loadReadingInsightFillLinks("))
        assertTrue(refresh.hasCode("insightPeriodRefreshing = false"))
        assertTrue(refresh.hasCode("insightJob?.cancel()"))
    }

    @Test
    fun insightPeriodCard_keepsListPlacementMotionWithoutHeightMorph() {
        val insight = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        assertTrue(insight.hasText("insight_period_card"))
        assertFalse(insight.hasText("insight_period_card_"))
        assertTrue(insight.hasCode("insightItemMotion()"))
        assertTrue(insight.hasCode("ListItemPlacementAnimationSpec"))
        assertFalse(insight.hasCode("InsightCardHeightMorph"))
        assertFalse(insight.hasCode("UnifiedAnimateFilledContentHeight"))
        assertFalse(insight.hasCode("fillIncomingHeight = true"))
        // 每一张统一卡片都要关掉默认高度形变；漏一张，换周期后下方卡片又要滑一下才到位。
        assertEquals(
            KotlinAst.callCount(KotlinAst.parseMain("ui/screens/MyAiProfileInsightItems.kt"), "UnifiedCard"),
            Regex("""animateContentSize\s*=\s*false""").findAll(insight).count(),
        )
        assertFalse(insight.hasCode("UnifiedInsightSignalCard"))
        assertFalse(insight.hasText("insight_drift_blind_gap"))
        assertFalse(insight.hasCode("forceChildHeight"))
        assertFalse(insight.hasCode("minIntrinsicHeight"))
        val profile = SourceGuard.read("ui/screens/MyAiProfileScreen.kt")
        assertTrue(profile.hasCode("skipInitialListMotion"))
        assertTrue(profile.hasCode("skipInitialListMotion = false"))
        val bar = SourceGuard.read("ui/unified/UnifiedInsightTopicBar.kt")
        assertTrue(bar.hasCode("animateFloatAsState"))
        val drift = SourceGuard.read("ui/unified/UnifiedInsightSignalCard.kt")
        assertFalse(drift.hasCode("UnifiedAnimateFilledContentHeight"))
        assertFalse(drift.hasCode("forceChildHeight"))
        assertFalse(drift.hasCode("minIntrinsicHeight"))
        assertTrue(drift.hasCode("fillMaxHeight()"))
        val motion = SourceGuard.read("ui/unified/UnifiedListAnimations.kt")
        assertFalse(motion.hasCode("UnifiedAnimateFilledContentHeight"))
        assertFalse(motion.hasCode("LocalFilledContentHeightReporter"))
        assertFalse(motion.hasCode("forceChildHeight"))
        assertFalse(motion.hasCode("minIntrinsicHeight"))
        val card = SourceGuard.read("ui/unified/UnifiedCard.kt")
        assertFalse(card.hasCode("LocalFilledContentHeightReporter.current"))
        val disclosure = SourceGuard.read("ui/unified/UnifiedInsightDisclosureCard.kt")
        assertFalse(disclosure.hasCode("fillIncomingHeight = true"))
        val screen = SourceGuard.read("ui/screens/MyAiProfileScreen.kt")
        assertTrue(screen.hasCode("insightItemMotion()"))
        val vm = SourceGuard.read("ui/screens/MyAiProfileViewModel.kt")
        assertTrue(vm.hasCode("refreshRelationGraph"))
        assertTrue(vm.hasCode("enrichInsightRelationGraph"))
        assertFalse(vm.hasCode("alreadyShownTopics"))
        assertFalse(vm.hasCode("alreadyShownBlindSpots"))
        assertTrue(insight.hasText("关注和排斥倾向"))
    }
}
