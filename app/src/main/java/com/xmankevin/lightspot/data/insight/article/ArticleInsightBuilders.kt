package com.xmankevin.lightspot.data.insight.article
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import kotlin.math.ceil

import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
import com.xmankevin.lightspot.data.insight.store.InsightInputKind
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
import com.xmankevin.lightspot.data.insight.triage.filterTriageSkipLinksForFeed
import com.xmankevin.lightspot.data.insight.triage.resolveInboxTriageSkipLinksForFeed
import com.xmankevin.lightspot.data.insight.store.insightInputKindOrRss
/** 速览占位 / 复用 / 排序，从 [ArticleInsightRepository] companion 抽出。 */
object ArticleInsightBuilders {
        /**
         * 解析 AI 分流「可跳过」桶 link；[triageSkipLinksOverride] 非 null 时优先（handoff 内存态），
         * 否则读 [com.xmankevin.lightspot.data.prefs.InboxTriageDataStore] 展示快照。
         */
        suspend fun resolveTriageSkipLinksForFeed(
            items: List<FeedItem>,
            triageSkipLinksOverride: Set<String>? = null,
        ): Set<String> {
            if (items.isEmpty()) return emptySet()
            if (triageSkipLinksOverride != null) {
                return filterTriageSkipLinksForFeed(items, triageSkipLinksOverride)
            }
            return ArticleInsightRepositoryGraph.require().inboxTriageDataStore.loadHomeDisplaySnapshot()
                ?.let { snap -> resolveInboxTriageSkipLinksForFeed(items, snap.buckets) }
                .orEmpty()
        }
        /** 与 [buildFromFeedItem] 占位一致；供批量任务判断是否重试。 */
        const val INSIGHT_STALENESS_GENERATION_FAILED = "生成失败"
        /**
         * AI 速览统一时间口径：优先 firstSeenAt（LightSpot 收录时间，RSSHub 不再污染窗口）；
         * 旧缓存未填充时回退 pubDate，保证升级后不空。
         *
         * **异常修正**：若 firstSeenAt 比文章发布时间（pubDate）晚超过 24h，说明 firstSeenAt
         * 是老用户升级时被错误填充为"升级后第一次刷新时间"（非真正首次见到时间），回退 pubDate
         * 让判定层用真实发布时间过 24h 窗口。真正全新的 item（firstSeenAt ≈ pubDate ≈ now）不受影响。
         */
        internal fun effectiveTimeMs(item: FeedItem): Long {
            if (item.firstSeenAt > 0L) {
                val pubDateMs = parsePubDateForLabel(item.pubDate)
                if (pubDateMs > 0L && item.firstSeenAt - pubDateMs > 24L * 60L * 60L * 1000L) {
                    return pubDateMs
                }
                return item.firstSeenAt
            }
            return parsePubDateForLabel(item.pubDate)
        }
        /** 失败熔断窗口（6h）；窗口内连续失败 ≥ [FAILURE_FUSE_THRESHOLD] 次的资讯暂不重试。 */
        private const val FAILURE_FUSE_THRESHOLD = 2
        private val failureFuseWindowMs = 6L * 60L * 60L * 1000L
        /**
         * 失败熔断：连续失败 ≥2 次且距最近失败不足 6h → 跳过本次批量生成，避免反复消耗配额。
         */
        internal fun isFailureFused(meta: InsightStatusMeta, nowMs: Long): Boolean {
            if (meta.recentFailureCount < FAILURE_FUSE_THRESHOLD) return false
            if (meta.lastFailureAt <= 0L) return false
            return nowMs - meta.lastFailureAt in 0..failureFuseWindowMs
        }
        /**
         * 是否可直接复用已有速览。
         * 「生成失败」占位不复用，确保应用后台失败后重新回到前台可自动重试。
         */
        internal fun shouldReuseExistingInsight(
            existing: ArticleInsight,
            currentInputKind: String,
        ): Boolean {
            if (existing.meta.stalenessHint == INSIGHT_STALENESS_GENERATION_FAILED) return false
            if (existing.meta.stalenessHint == ArticleInsightLlmPolicy.STALENESS_SKIPPED_TRIAGE) return false
            if (existing.meta.stalenessHint == ArticleInsightLlmPolicy.STALENESS_CAPABILITY_DISABLED) return false
            val cachedKind = existing.meta.insightInputKindOrRss()
            return when {
                cachedKind == InsightInputKind.FULL_BODY -> true
                cachedKind == InsightInputKind.RSS && currentInputKind == InsightInputKind.RSS -> true
                else -> false
            }
        }
        /**
         * 按收录/发布时间由近到远（firstSeenAt 优先，回退 pubDate）；无效时间排在最后，再以 link 稳定排序。
         * 与 [isWithin24HoursForInsight] 共用 [effectiveTimeMs] 口径，保证过滤与排序一致。
         */
        fun sortFeedItemsByNewestFirst(items: List<FeedItem>): List<FeedItem> {
            return items.sortedWith(
                compareByDescending<FeedItem> { effectiveTimeMs(it) }
                    .thenByDescending { it.link }
            )
        }
        /**
         * 正文过短：不调用模型，占位写入以便与「未拉取」区分；文章页不展示速览卡。
         */
        fun buildShortContentSkipInsight(
            item: FeedItem,
            insightInputKind: String,
            contentLength: Int,
        ): ArticleInsight {
            val readMinutes = ceil(
                (listOf(item.title, item.description).joinToString(" ").length.coerceAtLeast(120) / 320.0)
            ).toInt().coerceIn(1, 15)
            val sourceWindow = if (item.pubDate.isBlank()) "近期" else item.pubDate
            return ArticleInsight(
                link = item.link,
                quickConclusion = "",
                keyPoints = emptyList(),
                estimatedReadMinutes = readMinutes,
                suitableFor = if (readMinutes <= 3) "快速浏览" else "深读",
                factOrOpinion = "",
                relevanceReason = "",
                changeSummary = "",
                trustBadges = emptyList(),
                trustExplanation = "",
                narrativeBody = null,
                questionHints = emptyList(),
                meta = InsightStatusMeta(
                    generatedAt = System.currentTimeMillis(),
                    sourceWindow = sourceWindow,
                    inputSignature = "${item.link}|$insightInputKind|$contentLength|short_skip",
                    confidence = 0f,
                    needsRefresh = false,
                    stalenessHint = ArticleInsightLlmPolicy.STALENESS_SKIPPED_SHORT,
                    insightInputKind = insightInputKind
                )
            )
        }
        /**
         * AI 分流「可跳过」：不调用模型，占位写入以便与短正文跳过、未拉取区分；文章页不展示速览卡。
         */
        fun buildTriageSkipInsight(
            item: FeedItem,
            insightInputKind: String,
        ): ArticleInsight {
            val readMinutes = ceil(
                (listOf(item.title, item.description).joinToString(" ").length.coerceAtLeast(120) / 320.0)
            ).toInt().coerceIn(1, 15)
            val sourceWindow = if (item.pubDate.isBlank()) "近期" else item.pubDate
            return ArticleInsight(
                link = item.link,
                quickConclusion = "",
                keyPoints = emptyList(),
                estimatedReadMinutes = readMinutes,
                suitableFor = if (readMinutes <= 3) "快速浏览" else "深读",
                factOrOpinion = "",
                relevanceReason = "",
                changeSummary = "",
                trustBadges = emptyList(),
                trustExplanation = "",
                narrativeBody = null,
                questionHints = emptyList(),
                meta = InsightStatusMeta(
                    generatedAt = System.currentTimeMillis(),
                    sourceWindow = sourceWindow,
                    inputSignature = "${item.link}|$insightInputKind|triage_skip",
                    confidence = 0f,
                    needsRefresh = false,
                    stalenessHint = ArticleInsightLlmPolicy.STALENESS_SKIPPED_TRIAGE,
                    insightInputKind = insightInputKind,
                )
            )
        }
        /**
         * LLM 不可用时的兜底：不再用「标题+摘要按句切分」冒充速览，避免与列表摘要雷同。
         */
        suspend fun buildCapabilityDisabledInsight(
            item: FeedItem,
            insightInputKind: String,
            contentLengthForReadMinutes: Int,
        ): ArticleInsight {
            val readMinutes = ceil(
                (contentLengthForReadMinutes.coerceAtLeast(120) / 320.0)
            ).toInt().coerceIn(1, 15)
            val sourceWindow = if (item.pubDate.isBlank()) "近期" else item.pubDate
            return ArticleInsight(
                link = item.link,
                quickConclusion = "AI 速览已在设置中关闭。",
                keyPoints = emptyList(),
                estimatedReadMinutes = readMinutes,
                suitableFor = if (readMinutes <= 3) "快速浏览" else "深读",
                factOrOpinion = "",
                relevanceReason = "",
                changeSummary = "",
                trustBadges = emptyList(),
                trustExplanation = "",
                narrativeBody = null,
                questionHints = emptyList(),
                meta = InsightStatusMeta(
                    generatedAt = System.currentTimeMillis(),
                    sourceWindow = sourceWindow,
                    inputSignature = "${item.link}|$insightInputKind|disabled",
                    confidence = 0f,
                    needsRefresh = false,
                    stalenessHint = ArticleInsightLlmPolicy.STALENESS_CAPABILITY_DISABLED,
                    insightInputKind = insightInputKind,
                ),
            )
        }
        suspend fun buildFromFeedItem(
            item: FeedItem,
            insightInputKind: String = InsightInputKind.RSS,
            recentFailureCount: Int = 0,
            lastFailureAt: Long = 0L,
        ): ArticleInsight {
            val readMinutes = ceil(
                (listOf(item.title, item.description).joinToString(" ").length.coerceAtLeast(120) / 320.0)
            ).toInt().coerceIn(1, 15)
            val sourceWindow = if (item.pubDate.isBlank()) "近期" else item.pubDate
            return ArticleInsight(
                link = item.link,
                quickConclusion = "速览暂时不可用，请检查网络或稍后重试；正文加载完成后将自动基于全文生成。",
                keyPoints = emptyList(),
                estimatedReadMinutes = readMinutes,
                suitableFor = if (readMinutes <= 3) "快速浏览" else "深读",
                factOrOpinion = "",
                relevanceReason = "",
                changeSummary = "",
                trustBadges = emptyList(),
                trustExplanation = "",
                narrativeBody = null,
                questionHints = listOf("这篇结论背后的关键依据是什么？", "文中还有哪些细节值得展开？"),
                meta = InsightStatusMeta(
                    generatedAt = System.currentTimeMillis(),
                    sourceWindow = sourceWindow,
                    inputSignature = "${item.link}|${item.pubDate}|${item.source}|fallback",
                    confidence = 0.62f,
                    needsRefresh = true,
                    stalenessHint = INSIGHT_STALENESS_GENERATION_FAILED,
                    insightInputKind = insightInputKind,
                    recentFailureCount = recentFailureCount,
                    lastFailureAt = lastFailureAt,
                )
            )
        }

}
