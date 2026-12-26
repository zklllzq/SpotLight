package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingInsightDisclosureMergeTest {

    @Test
    fun habitPage_keepsTendencyAsOwnSection() {
        val screen = SourceGuard.read("ui/screens/MyAiProfileScreen.kt")
        assertFalse(screen.hasText("关注主题"))
        assertFalse(screen.hasText("关注标签"))
        assertFalse(screen.hasText("排斥主题"))
        assertFalse(screen.hasText("不感兴趣样例"))
        val insight = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        assertTrue(insight.hasCode("UnifiedInsightDisclosureCard"))
        assertFalse(insight.hasText("insight_period_gap"))
        assertFalse(insight.hasText("insight_disclosure_gap"))
        assertTrue(insight.hasText("tendency_spacer"))
        assertTrue(insight.hasText("tendency_label"))
        assertTrue(insight.hasText("关注和排斥倾向"))
        assertTrue(insight.hasCode("UnifiedSectionLabelItem"))
        assertTrue(insight.hasCode("UnifiedSectionLabelSpacerItem"))
        assertFalse(insight.hasCode("followTopics + disclosure.followTags + disclosure.niThemes"))
        val card = SourceGuard.read("ui/unified/UnifiedInsightDisclosureCard.kt")
        assertTrue(card.hasText("关注主题"))
        assertTrue(card.hasText("关注标签"))
        assertTrue(card.hasText("排斥主题"))
        assertTrue(card.hasCode("Canvas("))
        assertTrue(card.hasCode("insightTopicIcon"))
        assertTrue(card.hasCode("UnifiedInsightRelationCluster"))
        assertTrue(card.hasCode("insightRelationClusterRows"))
        assertTrue(card.hasCode("rowMids"))
        assertFalse(card.hasCode("InsightRelationElbow"))
        assertFalse(card.hasText("标签关系"))
        assertTrue(card.hasCode("KeyboardArrowRight"))
        assertFalse(card.hasCode("anchors["))
        assertFalse(card.hasCode("buildInsightStarNodes"))
        assertFalse(card.hasCode("projectInsightStar"))
        assertFalse(card.hasCode("drawInsightStarPoint"))
        assertFalse(card.hasCode("placeInsightStarLabels"))
        assertFalse(card.hasCode("insightStarMapHeightPx"))
        assertFalse(card.hasCode("rememberInfiniteTransition"))
        assertFalse(card.hasCode("InsightStarSky"))
        assertFalse(card.hasCode("drawRect"))
        assertFalse(card.hasText("不感兴趣样例"))
        assertFalse(card.hasCode("UnifiedInsightMetricGrid"))
        assertFalse(card.hasCode("UnifiedInsightSignalCard"))
        assertFalse(card.hasCode("UnifiedTag("))
        assertFalse(card.hasText("还在跟"))
        assertFalse(card.hasText("你在看什么"))
        val insightItems = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        assertFalse(insightItems.hasCode("samples = disclosure.samples"))
        assertTrue(insightItems.hasCode("insightRelationGraph"))
        assertTrue(insightItems.hasCode("mergeReadingInsightDisclosure").not())
        val vm = SourceGuard.read("ui/screens/MyAiProfileViewModel.kt")
        assertTrue(vm.hasCode("buildReadingInsightRelationGraph"))
        assertTrue(vm.hasCode("tagPhraseVectors"))
        assertFalse(vm.hasCode("ensureEmbeddingLoaded"))
    }

    @Test
    fun merge_dedupsTopicsAndTags_andDropsHalfPhrases() {
        val merged = mergeReadingInsightDisclosure(
            followTopics = listOf("芯片", "芯片产业观察报告全文"),
            followTags = listOf("芯片", "光刻"),
            niThemes = listOf("娱乐", "芯片"),
            sourceTitles = listOf("芯片产业观察报告全文"),
        )
        assertEquals(listOf("芯片", "芯片产业观察报告全文"), merged.followTopics)
        assertEquals(listOf("光刻"), merged.followTags)
        assertEquals(listOf("娱乐"), merged.niThemes)
        assertTrue((merged.followTopics + merged.followTags + merged.niThemes).all { it.length <= 16 })
        assertFalse(merged.followTopics.any { it.contains("…") || it.contains("...") })
    }
}
