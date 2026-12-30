package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStudyHabitGuardTest {

    @Test
    fun settingsScreen_usesUnifiedTopBarAndDurationSubtitle() {
        val src = SourceGuard.readExact("ui/screens/SettingsScreen.kt")
        assertTrue(src.hasCode("UnifiedTopBar("))
        assertTrue(src.hasText("书房"))
        assertTrue(src.hasCode("SettingsViewModel"))
        assertFalse(src.hasCode("AppContainer."))
        assertFalse(src.hasText("阅读洞察"))
    }

    @Test
    fun habitEntry_isFirstAndCardOnlyAfterGeneration() {
        val src = SourceGuard.readExact("ui/screens/SettingsScreen.kt")
        val habit = src.indexOf("my_ai_profile")
        val llm = src.indexOf("section_llm")
        assertTrue(habit >= 0 && llm >= 0 && habit < llm)
        assertTrue(src.hasCode("UnifiedHabitSummaryCard") || src.hasCode("habitSummary"))
        assertTrue(src.hasCode("UnifiedHabitSummaryCard("))
        assertTrue(src.hasCode("unifiedAuroraLegendColor(item.colorIndex)"))
    }

    @Test
    fun generatedHabitCard_registersGrowAnchor() {
        val card = SourceGuard.readExact("ui/unified/UnifiedHabitSummaryCard.kt")
        assertTrue(card.hasCode("anchorKey = \"my_ai_profile\"") || card.hasText("my_ai_profile"))
        val aurora = SourceGuard.readExact("ui/unified/UnifiedAuroraHabitCard.kt")
        assertTrue(aurora.hasCode("anchorKey"))
        assertFalse(aurora.hasCode("UnifiedAuroraShelfHeight"))
        assertFalse(aurora.hasCode("height(UnifiedAuroraShelfHeight)"))
        assertTrue(aurora.hasCode("matchParentSize"))
        assertTrue(aurora.hasCode("typography.bodySmall"))
    }

    @Test
    fun habitHero_usesReaderSummaryAndInsightUsesPeriodConclusion() {
        val hero = SourceGuard.readExact("ui/screens/MyAiProfileHeroCard.kt")
        assertTrue(hero.hasCode("readerSummary"))
        assertTrue(hero.hasCode("UnifiedAuroraHabitLayout.Hero"))
        val insight = SourceGuard.readExact("ui/screens/MyAiProfileInsightItems.kt")
        assertTrue(insight.hasCode("trailingMenuLabel"))
        assertTrue(SourceGuard.readExact("ui/screens/MyAiProfileViewModel.kt").hasCode("mergeReadingInsightDisclosure"))
        assertTrue(insight.hasCode("insightDriftRows"))
        assertFalse(insight.hasText("补一篇"))
        assertFalse(insight.hasCode("UnifiedCapsuleButton"))
        assertTrue(insight.hasCode("showTrailingArrow"))
        assertTrue(insight.hasText("settings.profile.insight.fill"))
        assertFalse(SourceGuard.readExact("cli/CliSettingsUserActions.kt").hasText("settings.habit.fill"))
        assertFalse(insight.hasText("认知快照"))
        assertFalse(insight.hasText("周期关注主题"))
        assertFalse(insight.hasText("兴趣漂移与盲点"))
        assertTrue(insight.hasCode("ListItemPlacementAnimationSpec"))
        assertTrue(insight.hasCode("UnifiedInsightMetricGrid"))
        assertFalse(insight.hasCode("UnifiedInsightSignalCard"))
        assertTrue(insight.hasCode("UnifiedInsightDisclosureCard"))
        assertTrue(insight.hasText("insight.blind."))
        assertTrue(insight.hasCode("animateContentSize = false"))
        assertFalse(insight.hasText("这个周期的阅读还没覆盖到这里"))
        assertFalse(insight.hasCode("readingInsightBlindSpotTitle"))
        assertTrue(insight.hasText("这个周期没有阅读"))
        assertTrue(insight.hasCode("availableInsightPeriods"))
        val profile = SourceGuard.readExact("ui/screens/MyAiProfileScreen.kt")
        assertTrue(profile.hasText("查看更多"))
        assertTrue(profile.hasCode("onOpenReadingMore"))
        val aurora = SourceGuard.readExact("ui/unified/UnifiedAuroraHabitCard.kt")
        assertTrue(aurora.hasCode("typography.bodySmall"))
        assertTrue(aurora.hasCode("AiUserProfile"))
        val vm = SourceGuard.readExact("ui/screens/MyAiProfileViewModel.kt")
        assertTrue(vm.hasCode("withContext(computeDispatcher)"))
        assertTrue(vm.hasCode("deriveReadingInsight("))
        val derived = SourceGuard.readExact("data/insight/profile/ReadingInsightDerived.kt")
        assertTrue(derived.hasCode("readingInsightPeriodConclusion("))
        assertFalse(vm.hasCode("insightConclusion = snapshot?.suggestions"))
    }
}
