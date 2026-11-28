package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.insight.article.buildArticleInsightBodyLines
import com.xmankevin.lightspot.data.insight.article.resolveFavoriteInsightCardLines
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
import com.xmankevin.lightspot.data.insight.article.isSummaryReusedFromArticleInsight
import com.xmankevin.lightspot.data.insight.favorite.reusableOneLineSummaryForFavorite
class FavoriteInsightDisplayTest {

    private fun insight(
        narrative: String? = null,
        quick: String = "",
        keyPoints: List<String> = emptyList(),
        relevanceReason: String = "",
        changeSummary: String = "",
    ) = ArticleInsight(
        link = "https://example.com/a",
        quickConclusion = quick,
        narrativeBody = narrative,
        keyPoints = keyPoints,
        relevanceReason = relevanceReason,
        changeSummary = changeSummary,
        meta = InsightStatusMeta(stalenessHint = "模型已生成"),
    )

    @Test
    fun resolveFavoriteInsightCardLines_reusedFromInsight_preservesBodyBulletsAndKeyPoints() {
        val narrative = "第一段要点；第二段要点；第三段要点"
        val ins = insight(
            narrative = narrative,
            keyPoints = listOf("补充要点一", "补充要点二"),
        )
        val reusable = ins.reusableOneLineSummaryForFavorite()!!
        val entry = FavoriteAutoSummaryEntry(reusable, listOf("标签"), 1L)
        val (body, relevance) = resolveFavoriteInsightCardLines(entry, ins)
        assertEquals(listOf("第一段要点。", "第二段要点。", "第三段要点。", "补充要点一。", "补充要点二。"), body)
        assertNull(relevance)
    }

    @Test
    fun resolveFavoriteInsightCardLines_reusedFromInsight_excludesRelevanceAndChangeSummary() {
        val narrative = "正文足够长用于收藏复用验证优先级与展示同源逻辑。"
        val ins = insight(
            narrative = narrative,
            relevanceReason = "延续你昨天读过的英伟达与算力链条",
            changeSummary = "相较上周同类报道，设备国产化进度有新信号。",
        )
        val entry = FavoriteAutoSummaryEntry(ins.reusableOneLineSummaryForFavorite()!!, emptyList(), 1L)
        val (body, relevance) = resolveFavoriteInsightCardLines(entry, ins)
        assertEquals(buildArticleInsightBodyLines(ins), body)
        assertNull(relevance)
    }

    @Test
    fun resolveFavoriteInsightCardLines_nonReused_fallsBackToSingleLine() {
        val ins = insight(narrative = "速览正文")
        val entry = FavoriteAutoSummaryEntry("模型另写的一句话总结", listOf("标签"), 1L)
        val (body, relevance) = resolveFavoriteInsightCardLines(entry, ins)
        assertEquals(listOf("模型另写的一句话总结"), body)
        assertNull(relevance)
    }

    @Test
    fun isSummaryReusedFromArticleInsight_matchesStoredPrefilledSummary() {
        val ins = insight(narrative = "可复用的速览正文，长度足够用于测试。")
        val reusable = ins.reusableOneLineSummaryForFavorite()!!
        val entry = FavoriteAutoSummaryEntry(reusable, emptyList(), 1L)
        assertEquals(true, entry.isSummaryReusedFromArticleInsight(ins))
        assertEquals(false, entry.copy(oneLineSummary = "不同文案").isSummaryReusedFromArticleInsight(ins))
    }
}
