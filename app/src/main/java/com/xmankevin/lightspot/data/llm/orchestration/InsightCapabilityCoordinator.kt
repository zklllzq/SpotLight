package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log
import com.xmankevin.lightspot.data.insight.store.BriefDraftEntry
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.insight.store.TopicInsight
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.BriefBuilderDataStore
import com.xmankevin.lightspot.data.prefs.ReadingInsightsDataStore
import com.xmankevin.lightspot.data.prefs.TopicInsightDataStore
import java.util.UUID

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
/**
 * 主题分析 / 读后回顾 / 简报 / 关注对象：何时跑 + 落库。
 * 推理只订 [AiCapabilityRunners]，不订 Router 的 generate/build。
 */
class InsightCapabilityCoordinator(
    private val runners: AiCapabilityRunners,
    private val router: LlmTaskRouter,
    private val topicInsightStore: TopicInsightDataStore,
    private val readingInsightsStore: ReadingInsightsDataStore,
    private val briefBuilderStore: BriefBuilderDataStore,
) {
    suspend fun refreshTopicInsight(topicKey: String, items: List<FeedItem>): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InsightCapabilityCoordinator.refreshTopicInsight") {
        if (topicKey.isBlank() || topicKey == "全部") return
        val signature = topicSignature(topicKey, items)
        val current = topicInsightStore.getAll()[topicKey]
        if (current != null &&
            current.meta.inputSignature == signature &&
            current.meta.generatedAt > 0L &&
            System.currentTimeMillis() - current.meta.generatedAt < STALE_MS
        ) {
            return
        }
        val timeline = runIfEnabled(AiCapability.TOPIC_TIMELINE) {
            runners.topicTimeline.buildTopicTimeline(topicKey, items).getOrNull().orEmpty()
        }
        val disagreement = runIfEnabled(AiCapability.TOPIC_DISAGREEMENT) {
            runners.topicDisagreement.buildDisagreementCard(topicKey, items).getOrNull().orEmpty()
        }
        val missing = runIfEnabled(AiCapability.TOPIC_MISSING_PERSPECTIVE) {
            runners.topicMissingPerspective.buildMissingPerspectiveHint(topicKey).getOrNull().orEmpty()
        }
        if (timeline.isNullOrEmpty() && disagreement.isNullOrEmpty() && missing.isNullOrEmpty()) return
        val consensus = disagreement?.get("共识").orEmpty()
        val disagreements = disagreement?.get("分歧").orEmpty()
        val unknowns = disagreement?.get("未决").orEmpty()
        val timelineLines = timeline.orEmpty()
        topicInsightStore.upsert(
            TopicInsight(
                topicKey = topicKey,
                timelineSummary = timelineLines.joinToString("；"),
                latestChange = timelineLines.firstOrNull().orEmpty(),
                consensus = consensus,
                disagreements = disagreements,
                unknowns = unknowns,
                missingPerspectives = missing.orEmpty(),
                meta = InsightStatusMeta(
                    generatedAt = System.currentTimeMillis(),
                    inputSignature = signature,
                ),
            ),
        )
    }

    suspend fun refreshReadingInsights(highlights: List<String>, topics: List<String>): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InsightCapabilityCoordinator.refreshReadingInsights") {
        val usableHighlights = highlights.map { it.trim() }.filter { it.isNotBlank() }
        val usableTopics = topics.map { it.trim() }.filter { it.isNotBlank() }
        if (usableHighlights.isEmpty() && usableTopics.isEmpty()) return
        val period = "近期"
        val existing = readingInsightsStore.getAll().firstOrNull { it.periodLabel == period }
        if (existing != null && System.currentTimeMillis() - existing.generatedAt < STALE_MS) return
        val review = runIfEnabled(AiCapability.HOME_AI_REVIEW) {
            runners.homeAiReview.generateDailyReview(usableHighlights.ifEmpty { usableTopics }).getOrNull().orEmpty()
        }
        val map = runIfEnabled(AiCapability.COGNITIVE_MAP) {
            runners.cognitiveMap.buildCognitiveMapSummary(usableTopics.ifEmpty { usableHighlights }).getOrNull().orEmpty()
        }
        val drift = runIfEnabled(AiCapability.INTEREST_DRIFT) {
            runners.interestDrift.buildInterestDriftInsight(usableTopics.ifEmpty { usableHighlights }).getOrNull().orEmpty()
        }
        if (review.isNullOrEmpty() && map.isNullOrEmpty() && drift.isNullOrEmpty()) return
        val driftLines = drift.orEmpty()
        readingInsightsStore.append(
            ReadingInsightSnapshot(
                id = UUID.randomUUID().toString(),
                periodLabel = period,
                generatedAt = System.currentTimeMillis(),
                focusTopics = map?.takeIf { it.isNotEmpty() } ?: usableTopics.take(6),
                driftTopics = driftLines.take(2),
                blindSpots = driftLines.drop(2),
                suggestions = review.orEmpty(),
            ),
        )
    }

    suspend fun generateBrief(topic: String, items: List<FeedItem>): BriefDraftEntry? = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InsightCapabilityCoordinator.generateBrief") {
        if (router.isCapabilityDisabled(AiCapability.BRIEF_BUILDER)) return null
        val parts = runners.briefBuilder.buildBrief(topic, items).getOrNull() ?: return null
        val entry = BriefDraftEntry(
            id = UUID.randomUUID().toString(),
            title = "$topic 研究简报",
            topic = topic,
            keyFindings = parts["关键发现"].orEmpty(),
            disagreements = parts["分歧点"].orEmpty(),
            unknowns = emptyList(),
            actionItems = parts["建议下一步"].orEmpty(),
        )
        briefBuilderStore.upsert(entry)
        return entry
    }

    suspend fun analyzeWatchlist(names: List<String>): List<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InsightCapabilityCoordinator.analyzeWatchlist") {
        if (router.isCapabilityDisabled(AiCapability.TOPIC_WATCHLIST_ANALYSIS)) return emptyList()
        val usable = names.map { it.trim() }.filter { it.isNotBlank() }
        if (usable.isEmpty()) return emptyList()
        return runners.topicWatchlistAnalysis.analyze(usable).getOrNull().orEmpty()
    }

    private suspend fun <T> runIfEnabled(capability: AiCapability, block: suspend () -> T): T? {
        if (router.isCapabilityDisabled(capability)) return null
        return runCatching { block() }.onFailure { e ->
            if (e is AiCapabilityDisabledException) return null
            Log.w(TAG, "insight runner failed capability=$capability", e)
        }.getOrNull()
    }

    private fun topicSignature(topicKey: String, items: List<FeedItem>): String =
        "$topicKey|${items.size}|${items.firstOrNull()?.link.orEmpty()}|${items.lastOrNull()?.link.orEmpty()}"

    companion object {
        private const val TAG = "LightSpot/InsightCoord"
        private const val STALE_MS = 6L * 60 * 60 * 1000
    }
}
