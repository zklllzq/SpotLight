package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
import com.xmankevin.lightspot.data.insight.store.InsightInputKind
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
class ArticleInsightRepositoryTest {

    @Test
    fun `正文不足阈值时不应调用模型 shouldRunLlm 为 false`() {
        // 拉丁字母为主：英文阈值 10000 字
        assertFalse(ArticleInsightLlmPolicy.shouldRunLlm("x".repeat(9999)))
        assertTrue(ArticleInsightLlmPolicy.shouldRunLlm("x".repeat(10000)))
        assertFalse(ArticleInsightLlmPolicy.shouldRunLlm("x".repeat(9999), InsightInputKind.FULL_BODY))
        // 汉字为主：5000 字
        assertFalse(ArticleInsightLlmPolicy.shouldRunLlm("字".repeat(4999)))
        assertTrue(ArticleInsightLlmPolicy.shouldRunLlm("字".repeat(5000)))
    }

    @Test
    fun `buildTriageSkipInsight 写入分流可跳过占位标记`() {
        val item = FeedItem(
            title = "泛资讯",
            link = "https://example.com/skip",
            description = "重复报道。",
            pubDate = "Tue, 31 Mar 2026 10:00:00 +0800",
            source = "测试源",
        )
        val insight = ArticleInsightRepository.buildTriageSkipInsight(item, InsightInputKind.RSS)
        assertEquals(ArticleInsightLlmPolicy.STALENESS_SKIPPED_TRIAGE, insight.meta.stalenessHint)
        assertTrue(insight.meta.inputSignature.contains("triage_skip"))
        assertEquals("", insight.quickConclusion)
    }

    @Test
    fun `buildShortContentSkipInsight 写入短正文跳过标记`() {
        val item = FeedItem(
            title = "短讯",
            link = "https://example.com/b",
            description = "很短。",
            pubDate = "Tue, 31 Mar 2026 10:00:00 +0800",
            source = "测试源"
        )
        val insight = ArticleInsightRepository.buildShortContentSkipInsight(item, InsightInputKind.RSS, 120)
        assertEquals(ArticleInsightLlmPolicy.STALENESS_SKIPPED_SHORT, insight.meta.stalenessHint)
        assertEquals("", insight.quickConclusion)
    }

    @Test
    fun `buildFromFeedItem 生成稳定速读结构`() {
        val item = FeedItem(
            title = "AI 芯片供应链出现新变化",
            link = "https://example.com/a",
            description = "多家厂商上调产能预期，市场对下半年需求分歧加大。",
            pubDate = "Tue, 31 Mar 2026 10:00:00 +0800",
            source = "测试源"
        )
        val insight = runBlocking { ArticleInsightRepository.buildFromFeedItem(item) }
        assertTrue(insight.quickConclusion.isNotBlank())
        assertTrue(insight.keyPoints.isEmpty())
        assertTrue(insight.estimatedReadMinutes >= 1)
        assertTrue(insight.trustBadges.isEmpty())
    }

    @Test
    fun `生成失败占位不应复用 应允许后续重试`() {
        val failedRss = sampleInsight(
            insightInputKind = InsightInputKind.RSS,
            stalenessHint = "生成失败",
        )
        val okRss = sampleInsight(
            insightInputKind = InsightInputKind.RSS,
            stalenessHint = "模型已生成",
        )
        val failedFullBody = sampleInsight(
            insightInputKind = InsightInputKind.FULL_BODY,
            stalenessHint = "生成失败",
        )

        assertFalse(
            ArticleInsightRepository.shouldReuseExistingInsight(
                existing = failedRss,
                currentInputKind = InsightInputKind.RSS,
            )
        )
        assertTrue(
            ArticleInsightRepository.shouldReuseExistingInsight(
                existing = okRss,
                currentInputKind = InsightInputKind.RSS,
            )
        )
        assertFalse(
            ArticleInsightRepository.shouldReuseExistingInsight(
                existing = failedFullBody,
                currentInputKind = InsightInputKind.FULL_BODY,
            )
        )
    }

    @Test
    fun `能力禁用占位不应复用 re-enable 后应重新入队`() {
        val disabledStub = sampleInsight(
            insightInputKind = InsightInputKind.FULL_BODY,
            stalenessHint = ArticleInsightLlmPolicy.STALENESS_CAPABILITY_DISABLED,
        )
        assertFalse(
            ArticleInsightRepository.shouldReuseExistingInsight(
                existing = disabledStub,
                currentInputKind = InsightInputKind.FULL_BODY,
            )
        )
    }

    @Test
    fun `任何输入下都复用 等于全文与RSS两种当前输入下都复用`() {
        val hints = listOf(
            "模型已生成",
            ArticleInsightRepository.INSIGHT_STALENESS_GENERATION_FAILED,
            ArticleInsightLlmPolicy.STALENESS_SKIPPED_TRIAGE,
            ArticleInsightLlmPolicy.STALENESS_CAPABILITY_DISABLED,
        )
        for (kind in listOf(InsightInputKind.FULL_BODY, InsightInputKind.RSS, "")) {
            for (hint in hints) {
                val existing = sampleInsight(insightInputKind = kind, stalenessHint = hint)
                val both = ArticleInsightRepository.shouldReuseExistingInsight(existing, InsightInputKind.FULL_BODY) &&
                    ArticleInsightRepository.shouldReuseExistingInsight(existing, InsightInputKind.RSS)
                assertEquals("$kind/$hint", both, ArticleInsightRepository.shouldReuseExistingInsightForAnyInput(existing))
            }
        }
    }

    private fun sampleInsight(
        insightInputKind: String,
        stalenessHint: String,
        recentFailureCount: Int = 0,
        lastFailureAt: Long = 0L,
    ): ArticleInsight {
        return ArticleInsight(
            link = "https://example.com/a",
            quickConclusion = "q",
            keyPoints = listOf("k"),
            estimatedReadMinutes = 1,
            suitableFor = "快速浏览",
            factOrOpinion = "",
            relevanceReason = "",
            changeSummary = "",
            trustBadges = emptyList(),
            trustExplanation = "",
            narrativeBody = null,
            questionHints = emptyList(),
            meta = InsightStatusMeta(
                generatedAt = System.currentTimeMillis(),
                sourceWindow = "近期",
                inputSignature = "sig",
                confidence = 0.5f,
                needsRefresh = false,
                stalenessHint = stalenessHint,
                insightInputKind = insightInputKind,
                recentFailureCount = recentFailureCount,
                lastFailureAt = lastFailureAt,
            ),
        )
    }

    private fun feedItem(
        link: String,
        firstSeenAt: Long = 0L,
        pubDate: String = "Tue, 31 Mar 2026 10:00:00 +0800",
    ): FeedItem = FeedItem(
        title = "t-$link",
        link = link,
        description = "",
        pubDate = pubDate,
        source = "测试源",
        firstSeenAt = firstSeenAt,
    )

    // R6: 失败熔断

    @Test
    fun `失败熔断 6h 内不重试 6h 后放回候选`() {
        val now = 1_770_000_000_000L
        // 失败 2 次、1h 前 → 熔断
        val fused = sampleInsight(
            insightInputKind = InsightInputKind.RSS,
            stalenessHint = "生成失败",
            recentFailureCount = 2,
            lastFailureAt = now - 60 * 60 * 1000L,
        )
        assertTrue(ArticleInsightRepository.isFailureFused(fused.meta, now))

        // 失败 2 次、7h 前 → 放回
        val expired = sampleInsight(
            insightInputKind = InsightInputKind.RSS,
            stalenessHint = "生成失败",
            recentFailureCount = 2,
            lastFailureAt = now - 7 * 60 * 60 * 1000L,
        )
        assertFalse(ArticleInsightRepository.isFailureFused(expired.meta, now))

        // 失败 1 次 → 不熔断
        val single = sampleInsight(
            insightInputKind = InsightInputKind.RSS,
            stalenessHint = "生成失败",
            recentFailureCount = 1,
            lastFailureAt = now - 60 * 60 * 1000L,
        )
        assertFalse(ArticleInsightRepository.isFailureFused(single.meta, now))

        // 失败 2 次但 lastFailureAt=0 → 不熔断（旧缓存无字段）
        val noTimestamp = sampleInsight(
            insightInputKind = InsightInputKind.RSS,
            stalenessHint = "生成失败",
            recentFailureCount = 2,
            lastFailureAt = 0L,
        )
        assertFalse(ArticleInsightRepository.isFailureFused(noTimestamp.meta, now))
    }

    // R7: 排序口径统一

    @Test
    fun `sortFeedItemsByNewestFirst 按 firstSeenAt 降序 firstSeenAt_0 回退 pubDate`() {
        // 业务现实：发布当天即收录，firstSeenAt ≈ pubDate；7 天未收藏清理。
        // 用 parsePubDateForLabel 算 pubDate 当天作为 firstSeenAt 基准，避免触发 R10 异常修正（firstSeenAt 比 pubDate 晚 > 24h 才回退）。
        val pubDate = "Tue, 31 Mar 2026 10:00:00 +0800"
        val pubDateMs = parsePubDateForLabel(pubDate)
        assertTrue("pubDateMs=$pubDateMs", pubDateMs > 0L)
        val a = feedItem("a", firstSeenAt = pubDateMs + 1_000) // 发布后 1 秒收录
        val b = feedItem("b", firstSeenAt = pubDateMs + 2_000) // 发布后 2 秒收录
        val c = feedItem("c", firstSeenAt = 0L, pubDate = pubDate)
        val sorted = ArticleInsightRepository.sortFeedItemsByNewestFirst(listOf(a, c, b))
        assertEquals("b", sorted[0].link)
        assertEquals("a", sorted[1].link)
        assertEquals("c", sorted[2].link)
    }

    @Test
    fun `effectiveTimeMs firstSeenAt 优先 回退 pubDate`() {
        // 发布当天收录，firstSeenAt 略晚于 pubDate 但 < 24h，不触发异常修正，返回 firstSeenAt
        val pubDate = "Tue, 31 Mar 2026 10:00:00 +0800"
        val pubDateMs = parsePubDateForLabel(pubDate)
        assertTrue("pubDateMs=$pubDateMs", pubDateMs > 0L)
        val withFirstSeen = feedItem("a", firstSeenAt = pubDateMs + 1_000)
        assertEquals(pubDateMs + 1_000L, ArticleInsightRepository.effectiveTimeMs(withFirstSeen))

        val withoutFirstSeen = feedItem("b", firstSeenAt = 0L, pubDate = pubDate)
        val effective = ArticleInsightRepository.effectiveTimeMs(withoutFirstSeen)
        assertTrue("effective=$effective", effective > 0L)
    }

    // 2.2: FeedItem firstSeenAt 默认 0L 兼容旧缓存

    @Test
    fun `FeedItem firstSeenAt 默认 0L 兼容旧缓存`() {
        val item = FeedItem(
            title = "t",
            link = "https://example.com/d",
            description = "",
            pubDate = "",
            source = "",
        )
        assertEquals(0L, item.firstSeenAt)
    }
}

