package com.xmankevin.lightspot.data.insight.article
import android.util.Log
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.ceil

import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
import com.xmankevin.lightspot.data.insight.store.InsightInputKind
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
import com.xmankevin.lightspot.data.insight.store.insightInputKindOrRss
internal class ArticleInsightEnsure(
    private val store: ArticleInsightDataStore,
    private val readLinksStore: ReadLinksDataStore,
    private val runtime: ArticleInsightRepositoryRuntime,
    private val tag: String,
) {
    suspend fun ensureFromFeedItem(
        item: FeedItem,
        suppressInferenceTaskList: Boolean = false,
        pruneExpiredReadLinks: Boolean = true,
    ): ArticleInsight {
        if (item.link in ArticleInsightBuilders.resolveTriageSkipLinksForFeed(listOf(item))) {
            store.get(item.link)?.let { return it }
            Log.d(tag, "ensureFromFeedItem: triage skip bucket link=${item.link}")
            val stub = ArticleInsightBuilders.buildTriageSkipInsight(item, InsightInputKind.RSS)
            store.upsert(stub)
            return stub
        }
        if (runtime.llmTaskRouter.isCapabilityDisabled(AiCapability.ARTICLE_QUICK_READ)) {
            val existingEarly = store.get(item.link)
            when (existingEarly?.meta?.stalenessHint) {
                "模型已生成", ArticleInsightLlmPolicy.STALENESS_SKIPPED_SHORT,
                ArticleInsightLlmPolicy.STALENESS_SKIPPED_TRIAGE,
                ArticleInsightLlmPolicy.STALENESS_CAPABILITY_DISABLED,
                -> return existingEarly
                else -> { }
            }
            val articlePagePlainEarly = resolveArticlePagePlainBodyForInsightThreshold(
                item,
                runtime.feedRepository,
            )
            val (_, inputKindEarly) = resolveLlmContent(item)
            val stub = ArticleInsightBuilders.buildCapabilityDisabledInsight(
                item,
                inputKindEarly,
                articlePagePlainEarly.length,
            )
            store.upsert(stub)
            return stub
        }
        val articlePagePlain = resolveArticlePagePlainBodyForInsightThreshold(
            item,
            runtime.feedRepository,
        )
        val (content, inputKind) = resolveLlmContent(item)
        val existing = store.get(item.link)
        if (!shouldRunInsightLlmForArticlePagePlainBody(articlePagePlain)) {
            if (existing != null) {
                val cachedKind = existing.meta.insightInputKindOrRss()
                if (cachedKind == InsightInputKind.FULL_BODY &&
                    existing.meta.stalenessHint != ArticleInsightLlmPolicy.STALENESS_SKIPPED_SHORT &&
                    existing.meta.stalenessHint != ArticleInsightLlmPolicy.STALENESS_SKIPPED_TRIAGE
                ) {
                    return existing
                }
                if (existing.meta.stalenessHint == ArticleInsightLlmPolicy.STALENESS_SKIPPED_SHORT ||
                    existing.meta.stalenessHint == ArticleInsightLlmPolicy.STALENESS_SKIPPED_TRIAGE
                ) {
                    return existing
                }
            }
            val skipped = ArticleInsightBuilders.buildShortContentSkipInsight(
                item,
                inputKind,
                articlePagePlain.length,
            )
            store.upsert(skipped)
            return skipped
        }
        if (existing != null && ArticleInsightBuilders.shouldReuseExistingInsight(existing, inputKind)) {
            return existing
        }
        val generated = runCatching {
            val tagToTopic = runtime.topicClassificationDataStore.getTagToTopic()
            val customTopics = runtime.topicClassificationDataStore.getCustomTopics()
            val bundle = AiUserProfileConsumer.resolveForConsumption()
            val profile = bundle.profile
            val slice = bundle.slice
            val followTerms = if (slice.topicNamesForMatch.isNotEmpty() || slice.tagsForMatch.isNotEmpty()) {
                (slice.topicNamesForMatch + slice.tagsForMatch)
                    .map { it.trim() }
                    .filter { it.length >= 2 }
                    .toSet()
            } else {
                buildArticleInsightFollowTerms(tagToTopic, customTopics)
            }
            val insightOnDevice = runtime.llmTaskRouter.willUseOnDeviceForCapability(AiCapability.ARTICLE_QUICK_READ)
            val readerContextMode = if (insightOnDevice) {
                ArticleInsightReaderContextMode.FollowSliceOnly
            } else {
                ArticleInsightReaderContextMode.Full
            }
            val changeEligible = if (insightOnDevice) {
                false
            } else {
                try {
                    buildArticleChangeFallbackLineFromSnapshot(
                        currentItem = item,
                        cachedFeedItems = runtime.feedRepository.getCachedOnly(),
                        favoriteLinks = runtime.favoritesDataStore.getFavoriteLinks(),
                        favoriteSummaries = runtime.favoriteAutoSummaryDataStore.getAll(),
                        followTerms = followTerms,
                    ).isNotBlank()
                } catch (_: Throwable) {
                    false
                }
            }
            val readerContextLine = buildArticleInsightReaderContextBlock(
                currentItem = item,
                topicClassificationDataStore = runtime.topicClassificationDataStore,
                readLinksDataStore = readLinksStore,
                feedRepository = runtime.feedRepository,
                favoritesDataStore = runtime.favoritesDataStore,
                favoriteAutoSummaryDataStore = runtime.favoriteAutoSummaryDataStore,
                pruneExpiredReadLinks = pruneExpiredReadLinks,
                mode = readerContextMode,
            )
            val followContextLine = buildString {
                append(readerContextLine)
                if (changeEligible) {
                    appendLine()
                    append("【同类信息补充】请仅在有可核验同类样本时输出 changeSummary，否则置空。")
                }
            }
            val relevanceEligible = AiUserProfileConsumer.articleInsightRelevanceEligible(
                item = item,
                profile = profile,
                slice = slice,
                tagToTopic = tagToTopic,
                customTopics = customTopics,
            )
            val payload = runtime.aiRunners.articleInsight.generateArticleInsight(
                item.title,
                content,
                item.link,
                followContextLine = followContextLine,
                insightInputKind = inputKind,
                reportToInferenceTaskList = !suppressInferenceTaskList,
                requestRelevanceReason = relevanceEligible,
                requestChangeSummary = changeEligible,
            ).getOrThrow()
            val generationSide = if (insightOnDevice) {
                ArticleInsightLlmPolicy.INSIGHT_GENERATION_SIDE_ON_DEVICE
            } else {
                ArticleInsightLlmPolicy.INSIGHT_GENERATION_SIDE_CLOUD
            }
            val quick = payload["quickConclusion"] as? String ?: item.title.take(ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS)
            val keyPoints = (payload["keyPoints"] as? List<*>)?.mapNotNull { it?.toString() }?.filter { it.isNotBlank() }?.take(3)
                ?: listOf(quick)
            val readMinutes = (payload["estimatedReadMinutes"] as? Number)?.toInt()
                ?: ceil((content.length.coerceAtLeast(120) / 320.0)).toInt().coerceIn(1, 15)
            val chRaw = (payload["changeSummary"] as? String)?.trim().orEmpty()
            val relevanceReason = (payload["relevanceReason"] as? String)?.trim().orEmpty()
            val changeSummary = when {
                !changeEligible -> ""
                chRaw.isNotBlank() && shouldSuppressChangeSummaryCrossBrand(item.title, item.description, chRaw) -> ""
                chRaw.isNotBlank() && !shouldSuppressChangeSummaryLine(chRaw) -> chRaw
                else -> ""
            }
            val narrativeBodyRaw = (payload["narrativeBody"] as? String)?.trim().orEmpty()
            val narrativeBody = narrativeBodyRaw.takeIf { it.isNotBlank() }
            val inputSignature = "${item.link}|$inputKind|${content.length}"
            ArticleInsight(
                link = item.link,
                quickConclusion = quick,
                keyPoints = keyPoints,
                estimatedReadMinutes = readMinutes,
                suitableFor = if (readMinutes <= 3) "快速浏览" else "深读",
                factOrOpinion = "",
                relevanceReason = relevanceReason,
                changeSummary = changeSummary,
                trustBadges = emptyList(),
                trustExplanation = "",
                narrativeBody = narrativeBody,
                questionHints = listOf("这篇结论背后的关键依据是什么？", "文中还有哪些细节值得展开？"),
                meta = InsightStatusMeta(
                    generatedAt = System.currentTimeMillis(),
                    sourceWindow = if (item.pubDate.isBlank()) "近期" else item.pubDate,
                    inputSignature = inputSignature,
                    confidence = 0.68f,
                    needsRefresh = false,
                    stalenessHint = "模型已生成",
                    insightGenerationSide = generationSide,
                    insightInputKind = inputKind,
                    recentFailureCount = 0,
                    lastFailureAt = 0L,
                )
            )
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            val nowMs = System.currentTimeMillis()
            val prev = store.get(item.link)?.meta
            val prevFailures = prev?.recentFailureCount ?: 0
            val prevLastFailure = prev?.lastFailureAt ?: 0L
            ArticleInsightBuilders.buildFromFeedItem(
                item,
                insightInputKind = inputKind,
                recentFailureCount = prevFailures + 1,
                lastFailureAt = nowMs,
            )
        }
        store.upsert(generated)
        return generated
    }
    /**
     * RSS 摘要 vs 已缓存正文块：返回 (prompt 正文, [InsightInputKind])。
     */
    internal suspend fun resolveLlmContent(item: FeedItem): Pair<String, String> {
        val resolved = resolveArticleBodyPlainText(item, runtime.feedRepository, unlimited = true)
        val rssOnly = listOf(item.title, item.description).joinToString("\n").trim()
        return when (resolved.sourceKind) {
            ArticleBodySourceKind.BLOCK_FULL, ArticleBodySourceKind.HTML -> {
                "${item.title}\n\n${resolved.bodyPlainText}" to InsightInputKind.FULL_BODY
            }
            ArticleBodySourceKind.RSS -> {
                rssOnly to InsightInputKind.RSS
            }
        }
    }

}
