package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.article.buildMergedArticleInsightDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleInsightMergeCardTest {

    @Test
    fun buildMergedArticleInsightDisplay_separatesBodyMetaAndRelevance() {
        val insight = ArticleInsight(
            link = "https://example.com/a",
            quickConclusion = "美联储偏鹰，风险资产短期承压",
            relevanceReason = "你最近连续阅读了美债与美元主题",
            changeSummary = "相比上周，市场对降息预期再度后移",
            trustExplanation = "",
            trustBadges = emptyList(),
            estimatedReadMinutes = 5,
            suitableFor = "深读",
        )

        val display = buildMergedArticleInsightDisplay(
            insight,
            relevanceAnchorTagToTopic = mapOf("美债" to "宏观", "美元" to "外汇"),
            relevanceAnchorCustomTopics = emptySet(),
        )

        assertEquals("AI 速览", display.title)
        val bodyJoined = display.bodyLines.joinToString("")
        assertFalse(bodyJoined.contains("结论："))
        assertFalse(bodyJoined.contains("理由："))
        assertTrue(display.bodyLines.any { it.contains("美联储偏鹰，风险资产短期承压") })
        assertFalse(bodyJoined.contains("你最近连续阅读了美债与美元主题"))
        assertFalse(bodyJoined.contains("相比上周"))
        assertNotNull(display.relevanceLines)
        assertTrue(display.relevanceLines!![0].contains("你最近连续阅读了美债与美元主题"))
        assertTrue(display.relevanceLines[1].contains("相比上周"))
        assertTrue(display.metaTags.any { it.contains("分钟") })
        assertTrue(display.metaTags.any { it.contains("深读") })
    }

    @Test
    fun buildMergedArticleInsightDisplay_fallbackWhenFieldsBlank() {
        val insight = ArticleInsight(
            link = "https://example.com/b",
            quickConclusion = "",
            relevanceReason = "",
            changeSummary = "",
            trustExplanation = "",
            trustBadges = emptyList()
        )

        val display = buildMergedArticleInsightDisplay(insight)

        assertTrue(display.bodyLines.any { it.contains("正在生成速览") })
        assertTrue(display.metaTags.isEmpty())
        assertNull(display.relevanceLines)
    }

    @Test
    fun buildMergedArticleInsightDisplay_deduplicatesRepeatedSignalsAndKeepsCompact() {
        val insight = ArticleInsight(
            link = "https://example.com/c",
            quickConclusion = "美元走强，风险资产承压",
            relevanceReason = "美元走强，风险资产承压",
            changeSummary = "美元走强，风险资产承压",
            trustExplanation = "",
            trustBadges = emptyList()
        )

        val display = buildMergedArticleInsightDisplay(
            insight,
            relevanceAnchorTagToTopic = mapOf("美元" to "外汇"),
            relevanceAnchorCustomTopics = emptySet(),
        )

        assertTrue(display.bodyLines.any { it.contains("美元走强，风险资产承压") })
        assertEquals(
            1,
            display.bodyLines.count { it.contains("美元走强，风险资产承压") }
        )
        assertTrue(display.metaTags.isEmpty())
    }

    @Test
    fun buildMergedArticleInsightDisplay_prefersNarrativeBodyForMainParagraph() {
        val narrative =
            "该稿来自机构研报转述，引用了两家第三方数据，整体偏事实梳理，信息较完整；事件仍在政策博弈期，结论需跟踪后续落地。"
        val insight = ArticleInsight(
            link = "https://example.com/n",
            narrativeBody = narrative,
            quickConclusion = "这句在正文模式下作为后备",
            relevanceReason = "",
            trustBadges = emptyList()
        )
        val display = buildMergedArticleInsightDisplay(insight)
        assertEquals(2, display.bodyLines.size)
        assertTrue(display.bodyLines[0].contains("该稿来自机构研报"))
        assertTrue(display.bodyLines[1].contains("事件仍在政策博弈期"))
        assertTrue(display.metaTags.isEmpty())
    }

    @Test
    fun buildMergedArticleInsightDisplay_relevanceLineAndMetaTagsForTimeline() {
        val insight = ArticleInsight(
            link = "https://example.com/e",
            narrativeBody = "英伟达把下一代推理芯片发布时间提前，云厂商采购节奏也随之上修，短期内算力链条情绪继续偏强。",
            relevanceReason = "延续你昨天读过的英伟达与算力链条",
            changeSummary = "相比上周，厂商下单预期进一步前移",
            trustExplanation = "",
            estimatedReadMinutes = 4,
            suitableFor = "深读"
        )

        val display = buildMergedArticleInsightDisplay(
            insight,
            relevanceAnchorTagToTopic = mapOf("英伟达" to "芯片"),
            relevanceAnchorCustomTopics = setOf("算力链条"),
        )

        assertTrue(display.bodyLines.any { it.contains("英伟达把下一代推理芯片发布时间提前") })
        assertFalse(display.bodyLines.joinToString().contains("延续你昨天读过的"))
        assertFalse(display.bodyLines.joinToString().contains("相比上周"))
        assertFalse(display.bodyLines.joinToString().contains("预计需要4分钟"))
        assertNotNull(display.relevanceLines)
        assertTrue(display.relevanceLines!![0].contains("延续你昨天读过的"))
        assertTrue(display.relevanceLines[1].contains("相比上周"))
        assertTrue(display.metaTags.any { it.startsWith("约") && it.contains("分钟") })
        assertTrue(display.metaTags.any { it.contains("深读") })
    }

    @Test
    fun buildMergedArticleInsightDisplay_metaTagsOnlyReadCostNotTrust() {
        val insight = ArticleInsight(
            link = "https://example.com/d",
            quickConclusion = "测试",
            relevanceReason = "",
            changeSummary = "",
            trustExplanation = "",
            trustBadges = listOf("待补充证据", " 多源一致 "),
            estimatedReadMinutes = 4,
            suitableFor = "深读",
        )
        val display = buildMergedArticleInsightDisplay(insight)
        assertTrue(display.metaTags.any { it.contains("分钟") })
        assertTrue(display.metaTags.any { it.contains("深读") })
        assertFalse(display.metaTags.any { it.contains("待补充证据") })
        assertFalse(display.metaTags.any { it.contains("多源一致") })
    }

    @Test
    fun buildMergedArticleInsightDisplay_hidesCrossBrandChangeSummaryWhenCurrentContextGiven() {
        val insight = ArticleInsight(
            link = "https://example.com/car",
            quickConclusion = "奥迪新车上市要点",
            relevanceReason = "延续你读过的智能电动车上市节奏",
            changeSummary = "相比昨天《别克至境E7 SUV展车已到店》，本文主体为奥迪A6L e-tron。",
            trustExplanation = "",
            trustBadges = emptyList(),
        )
        val withContext = buildMergedArticleInsightDisplay(
            insight,
            relevanceAnchorTagToTopic = mapOf("电动车" to "汽车"),
            relevanceAnchorCustomTopics = emptySet(),
            currentTitle = "一汽奥迪 A6L e-tron 车型正式上市",
            currentDescription = "",
        )
        assertNotNull(withContext.relevanceLines)
        assertEquals(1, withContext.relevanceLines!!.size)
        assertTrue(withContext.relevanceLines[0].contains("延续你读过的"))
        assertFalse(withContext.relevanceLines.joinToString().contains("别克"))

        val withoutContext = buildMergedArticleInsightDisplay(
            insight,
            relevanceAnchorTagToTopic = mapOf("电动车" to "汽车"),
            relevanceAnchorCustomTopics = emptySet(),
        )
        assertNotNull(withoutContext.relevanceLines)
        assertEquals(2, withoutContext.relevanceLines!!.size)
        assertTrue(withoutContext.relevanceLines[1].contains("别克"))
    }
}
