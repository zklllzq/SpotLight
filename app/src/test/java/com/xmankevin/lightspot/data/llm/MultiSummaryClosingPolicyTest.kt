package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.llm.summary.MultiSummaryClosingPolicy
class MultiSummaryClosingPolicyTest {

    @Test
    fun closingModeFromSearchPrefix_emptyIsSummary() {
        assertEquals(
            MultiSummaryClosingPolicy.ClosingMode.SUMMARY,
            MultiSummaryClosingPolicy.closingModeFromSearchPrefix(""),
        )
    }

    @Test
    fun closingModeFromSearchPrefix_nonEmptyIsOutlook() {
        assertEquals(
            MultiSummaryClosingPolicy.ClosingMode.OUTLOOK,
            MultiSummaryClosingPolicy.closingModeFromSearchPrefix("根据以下联网检索结果"),
        )
    }

    @Test
    fun buildClosingSearchQuery_picksKeywordWithMostHits() {
        val query = MultiSummaryClosingPolicy.buildClosingSearchQuery(
            keywords = listOf("冷门", "人工智能"),
            existingSummary = "",
            corpusTexts = listOf("冷门一次", "人工智能出现。人工智能再出现"),
        )
        assertEquals("人工智能", query)
    }

    @Test
    fun buildClosingSearchQuery_picksHottestDomainNotTheFirst() {
        val summary = "【商业与政策】\n短\n【科技】\n" + "要点".repeat(30)
        assertEquals(
            "科技",
            MultiSummaryClosingPolicy.buildClosingSearchQuery(emptyList(), summary),
        )
    }

    @Test
    fun buildClosingSearchQuery_joinsMostHitKeywordAndHottestDomain() {
        val summary = "【科技】\n" + "芯片".repeat(20)
        val query = MultiSummaryClosingPolicy.buildClosingSearchQuery(
            keywords = listOf("冷门", "人工智能"),
            existingSummary = summary,
            corpusTexts = listOf("人工智能 人工智能"),
        )
        assertEquals("人工智能 科技", query)
    }

    @Test
    fun buildClosingSearchQuery_defaultWhenEmpty() {
        assertEquals("未来行业趋势", MultiSummaryClosingPolicy.buildClosingSearchQuery(emptyList(), "无标签"))
    }
}
