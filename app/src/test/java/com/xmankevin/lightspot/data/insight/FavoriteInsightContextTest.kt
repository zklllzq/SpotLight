package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
import com.xmankevin.lightspot.data.insight.favorite.reusableOneLineSummaryForFavorite
class FavoriteInsightContextTest {

    private fun insight(
        quick: String = "",
        narrative: String? = null,
        staleness: String = "模型已生成",
        generationSide: String? = null,
    ) = ArticleInsight(
        link = "https://example.com/a",
        quickConclusion = quick,
        narrativeBody = narrative,
        meta = InsightStatusMeta(
            stalenessHint = staleness,
            insightGenerationSide = generationSide,
        ),
    )

    @Test
    fun `reusableOneLineSummaryForFavorite prefers narrative over short quick`() {
        val longNarrative = "这是文章页主展示用的较长速览段落，超过三十六字用于验证收藏复用优先级。"
        val s = insight(
            quick = "短结论",
            narrative = longNarrative,
        ).reusableOneLineSummaryForFavorite()
        assertEquals(longNarrative.replace("\n", " ").trim(), s)
    }

    @Test
    fun `reusableOneLineSummaryForFavorite uses quick when no narrative`() {
        val s = insight(quick = "仅结论无正文字段").reusableOneLineSummaryForFavorite()
        assertEquals("仅结论无正文字段", s)
    }

    @Test
    fun `reusableOneLineSummaryForFavorite returns null for generation failed staleness`() {
        assertNull(
            insight(quick = "看似有字", narrative = "正文", staleness = "生成失败")
                .reusableOneLineSummaryForFavorite(),
        )
    }

    @Test
    fun `reusableOneLineSummaryForFavorite returns null when quick is unavailable placeholder`() {
        assertNull(
            insight(quick = "速览暂时不可用，请检查网络", narrative = null)
                .reusableOneLineSummaryForFavorite(),
        )
    }

    @Test
    fun `reusableOneLineSummaryForFavorite reuses on-device insight narrative`() {
        // 二.5：端侧收藏总结改为复用已有速览、仅另生成标签，不再因端侧来源 return null。
        val narrative = "端侧速览长正文现在可作为收藏一句话总结复用，避免重复生成。"
        val s = insight(
            quick = "短",
            narrative = narrative,
            generationSide = ArticleInsightLlmPolicy.INSIGHT_GENERATION_SIDE_ON_DEVICE,
        ).reusableOneLineSummaryForFavorite()
        assertEquals(narrative.replace("\n", " ").trim(), s)
    }
}
