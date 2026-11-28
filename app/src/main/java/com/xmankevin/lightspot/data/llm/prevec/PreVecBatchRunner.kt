package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.PreVecStageEvents
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.search.buildDocumentTextEnhancementOnly
import com.xmankevin.lightspot.data.search.buildDocumentTextForSemanticSearch
import com.xmankevin.lightspot.data.search.semanticTextNeedsDescriptionHtml
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import kotlinx.coroutines.yield

/**
 * 单批预向量化执行：标准批（候选收窄 → NI 优先编排 → Embedding 加载 → encode → NI 副本同步）
 * 与增强批（收藏 / 当天译文加权融合）。只做「一批」的事，不管车道循环、让路与看门狗
 * （那些归 [PreVecLaneExecutor]）；依赖面经 [PreVecLaneExecutorPort] 注入。
 */
internal class PreVecBatchRunner(private val port: PreVecLaneExecutorPort) {
    private val stores get() = port.stores
    private val notifier get() = port.notifier

    /** 标准批：动态小批 encode；有收藏一句话与标签时用于增强文本。null 表示无待处理。 */
    suspend fun runStandardBatch(candidates: List<FeedItem>): PreVecBatchResult? = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PreVecBatchRunner.runStandardBatch") {
        yield()
        if (port.isRunModePaused()) {
            Log.i(PREVEC_TAG, "runStandardBatch: skipped (paused-interactive)")
            return null
        }
        if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) return null
        yield()
        val favoriteLinks = stores.favoritesDataStore.getFavoriteLinks()
        val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        val cached = stores.feedRepository.getCachedOnly()
        val awaitingEncode = port.linksAwaitingNiBackgroundPreVectorization()
        val niPriorityLinks = port.niPreVectorizationPriorityLinksSnapshot()
        val effectiveNiEncodeLinks = port.resolveEffectiveNiEncodeLinks(awaitingEncode)
        val niBoost = port.resolveNiBoostFeedItems(cached, effectiveNiEncodeLinks)
        val baseNarrowed = standardBatchEligibleNarrowed(candidates, favoriteLinks, todayCutoff)
        val narrowed = mergeStandardBatchNarrowed(baseNarrowed, niBoost)
        if (candidates.isEmpty() && niBoost.isEmpty() && effectiveNiEncodeLinks.isEmpty()) return null
        if (BuildConfig.DEBUG) {
            val excluded = candidates.size - baseNarrowed.size
            if (excluded > 0) {
                val excludedItems = candidates.filter { it !in baseNarrowed }
                excludedItems.take(3).forEach { item ->
                    Log.d(
                        PREVEC_TAG,
                        "runStandardBatch excluded: link=${item.link.take(60)} source=${item.source} " +
                            "pubDate_raw=${item.pubDate} parsed=${parsePubDateForLabelWithFallback(item.pubDate)}",
                    )
                }
                if (excludedItems.size > 3) Log.d(PREVEC_TAG, "runStandardBatch excluded: total=$excluded (showing first 3)")
            }
        }
        val regularExistingIds = if (narrowed.isEmpty()) {
            emptySet()
        } else {
            stores.vectorStore.containsIds(narrowed.map { it.link }.toSet())
        }
        val regularUnvectorized = excludeNiPriorityFromRegularUnvectorized(
            narrowed.filter { it.link !in regularExistingIds },
            niPriorityLinks,
        )
        val batchLimit = port.currentPreVectorizationBatchLimit()
        val plan = planStandardBatchVectorization(
            regularUnvectorized = regularUnvectorized,
            niBoostItems = niBoost,
            effectiveNiEncodeLinks = effectiveNiEncodeLinks,
            favoriteLinks = favoriteLinks,
            batchLimit = batchLimit,
        )
        Log.i(
            PREVEC_TAG,
            "runStandardBatch: audit priority=${niPriorityLinks.size} repoAwaiting=${awaitingEncode.size} " +
                "effectiveNi=${effectiveNiEncodeLinks.size} plan=${plan.mode} " +
                "niBoostResolved=${plan.niBoostResolvedCount} toVectorize=${plan.toVectorize.size}",
        )
        if (plan.mode == StandardBatchVectorizationMode.DEFER_REGULAR_AWAITING_FEED) {
            Log.w(
                PREVEC_TAG,
                "runStandardBatch: defer regular batch — NI awaiting but no FeedItem (pinned/cache lookup failed)",
            )
            return null
        }
        if (plan.toVectorize.isEmpty()) return null
        val toVectorize = plan.toVectorize
        if (plan.mode == StandardBatchVectorizationMode.NI_PRIORITY_ONLY) {
            Log.i(
                PREVEC_TAG,
                "runStandardBatch: NI-priority-only links=" +
                    toVectorize.joinToString { it.link.take(48) },
            )
        }
        val toVectorizeFavoriteCount = toVectorize.count { it.link in favoriteLinks }
        Log.i(
            PREVEC_TAG,
            "runStandardBatch: narrowed=${narrowed.size} unvectorized=${regularUnvectorized.size} " +
                "toVectorize=${toVectorize.size} (其中收藏=$toVectorizeFavoriteCount 含超7天收藏)",
        )
        yield()
        val loadStart = System.currentTimeMillis()
        if (!port.ensureEmbeddingForPreVectorization(PreVecLane.STANDARD)) {
            return null
        }
        val embeddingLoadMs = (System.currentTimeMillis() - loadStart).coerceAtLeast(0L)
        notifier.setPreVectorizationEmbeddingLoadActive(false)
        notifier.refreshPreVectorizationNotificationIfKeepAlive()
        yield()
        val summaryByLink = stores.favoriteAutoSummaryDataStore.getAll()
        val withHtml = stores.feedRepository
            .withDescriptionHtml(toVectorize.filter { it.semanticTextNeedsDescriptionHtml() })
            .associateBy { it.link }
        val textForItem: (FeedItem) -> String = {
            buildDocumentTextForSemanticSearch(withHtml[it.link] ?: it, summaryByLink[it.link])
        }
        val t0 = System.currentTimeMillis()
        val batchId = "std_${t0}_${toVectorize.size}"
        stores.semanticSearchHelper.ensureVectorsForItems(
            items = toVectorize,
            textForItem = textForItem,
            phase = SemanticSearchHelper.PreVecPhase.STANDARD,
            batchId = batchId,
        )
        val durationMs = System.currentTimeMillis() - t0
        val chunkTimings = stores.semanticSearchHelper.drainChunkTimingsForBatch(batchId)
        val encodedCount = chunkTimings.sumOf { it.chunkSize }
        val encodeStageEvents = buildList {
            if (embeddingLoadMs > 0L) {
                add(
                    InferenceStageEvent(
                        stageId = "load_model_$batchId",
                        label = "加载 Embedding",
                        durationMs = embeddingLoadMs,
                        detail = "本批",
                    ),
                )
            }
            addAll(
                PreVecStageEvents.buildEncodeChunkStageEvents(
                    chunkTimings,
                    SemanticSearchHelper.PreVecPhase.STANDARD,
                ),
            )
        }
        if (encodedCount <= 0) {
            Log.w(PREVEC_TAG, "runStandardBatch: encode produced 0 items batchId=$batchId toVectorize=${toVectorize.size}")
            return null
        }
        toVectorize.filter { it.link in effectiveNiEncodeLinks }.forEach { item ->
            port.clearNiPendingPreVectorizationFeedItem(item.link)
        }
        if (effectiveNiEncodeLinks.isNotEmpty()) {
            val copied = port.syncNiPendingCopiesFromMain()
            if (copied > 0) {
                Log.i(PREVEC_TAG, "runStandardBatch: NI encode 后复制至不感兴趣库 copied=$copied")
            }
        }
        port.pruneNiPreVectorizationPriorityLinks()
        Log.i(PREVEC_TAG, "runStandardBatch: vectorized=$encodedCount (favorites=$toVectorizeFavoriteCount)")
        val translationByLink = stores.feedRepository.getTranslationsForLinks(toVectorize.map { it.link })
        val coveredByBaseVector = toVectorize.mapNotNull { item ->
            val hasSummary = favoriteSummaryHasEnhancementText(summaryByLink[item.link])
            val hasTranslation = translationHasEnhancementText(translationByLink[item.link])
            if (hasSummary || hasTranslation) item.link else null
        }.toSet()
        if (coveredByBaseVector.isNotEmpty()) {
            stores.vectorizedLinksDataStore.addEnhancedLinks(coveredByBaseVector)
        }
        port.touchLastPreVecEncodeProgress()
        return PreVecBatchResult(
            processed = encodedCount,
            durationMs = durationMs,
            embeddingLoadMs = embeddingLoadMs,
            encodeStageEvents = encodeStageEvents,
            captureBatchId = batchId,
        )
    }

    /**
     * 增强批：对已有向量且后续获得译文/收藏一句话的文章做加权向量融合（alpha=0.65，不覆盖原向量）。
     * 返回 (本批结果, 本批处理的 link 集合)；无待处理时 (null, emptySet())。
     */
    suspend fun runEnhancementBatch(
        candidates: List<FeedItem>,
        excludedLinks: Set<String>,
    ): Pair<PreVecBatchResult?, Set<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PreVecBatchRunner.runEnhancementBatch") {
        yield()
        if (port.isRunModePaused()) {
            Log.i(PREVEC_TAG, "runEnhancementBatch: skipped (paused-interactive)")
            return Pair(null, emptySet())
        }
        if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) return Pair(null, emptySet())
        if (candidates.isEmpty()) return Pair(null, emptySet())
        val favoriteLinks = stores.favoritesDataStore.getFavoriteLinks()
        val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        // B1 issue-1：只读候选 link 的译文分片，不再全量
        val translationMap = stores.feedRepository.getTranslationsForLinks(candidates.map { it.link })
        val favoriteCandidates = candidates.filter { it.link in favoriteLinks }
        val todayWithTranslation = candidates.filter {
            parsePubDateForLabelWithFallback(it.pubDate) >= todayCutoff && it.link in translationMap
        }
        val enhancementEligible = (favoriteCandidates + todayWithTranslation).distinctBy { it.link }
        Log.i(
            PREVEC_TAG,
            "runEnhancementBatch: favoriteCandidates=${favoriteCandidates.size} " +
                "todayWithTranslation=${todayWithTranslation.size} enhancementEligible=${enhancementEligible.size}",
        )
        if (enhancementEligible.isEmpty()) return Pair(null, emptySet())
        val existingIds = stores.vectorStore.containsIds(enhancementEligible.map { it.link }.toSet())
        val summaryByLink = stores.favoriteAutoSummaryDataStore.getAll()
        val enhancedLinks = stores.vectorizedLinksDataStore.getEnhancedLinks()
        val updatedAt = stores.vectorStore.updatedAtByIds(existingIds)
        val selection = selectEnhancement(
            items = enhancementEligible,
            existingIds = existingIds,
            enhancedLinks = enhancedLinks,
            summaryByLink = summaryByLink,
            translationByLink = translationMap,
            vectorUpdatedAtMs = updatedAt,
        )
        if (selection.coveredByBaseVector.isNotEmpty()) {
            stores.vectorizedLinksDataStore.addEnhancedLinks(selection.coveredByBaseVector)
        }
        val toEnhance = selection.needsBlend
            .filter { it.link !in excludedLinks }
            .take(port.currentPreVectorizationBatchLimit())
        if (toEnhance.isEmpty()) return Pair(null, emptySet())
        Log.i(
            PREVEC_TAG,
            "runEnhancementBatch: toEnhance=${toEnhance.size} (收藏+当天译文增强，已排除已增强=${enhancedLinks.size}条)",
        )
        yield()
        val loadStart = System.currentTimeMillis()
        if (!port.ensureEmbeddingForPreVectorization(PreVecLane.ENHANCEMENT)) {
            return Pair(null, emptySet())
        }
        port.refreshPreVectorizationBackendLabels(PreVecLane.ENHANCEMENT)
        val embeddingLoadMs = (System.currentTimeMillis() - loadStart).coerceAtLeast(0L)
        notifier.setPreVectorizationEmbeddingLoadActive(false)
        notifier.refreshPreVectorizationNotificationIfKeepAlive()
        yield()
        val getEnhancementText: (FeedItem) -> String = { item ->
            buildDocumentTextEnhancementOnly(summaryByLink[item.link], translationMap[item.link])
        }
        val t0 = System.currentTimeMillis()
        val batchId = "enh_${t0}_${toEnhance.size}"
        stores.semanticSearchHelper.ensureVectorsForItemsBlendEnhancement(
            items = toEnhance,
            getEnhancementTextForItem = getEnhancementText,
            phase = SemanticSearchHelper.PreVecPhase.ENHANCEMENT,
            batchId = batchId,
        )
        val durationMs = System.currentTimeMillis() - t0
        val chunkTimings = stores.semanticSearchHelper.drainChunkTimingsForBatch(batchId)
        val encodedCount = chunkTimings.sumOf { it.chunkSize }
        val encodeStageEvents = buildList {
            if (embeddingLoadMs > 0L) {
                add(
                    InferenceStageEvent(
                        stageId = "load_model_$batchId",
                        label = "加载 Embedding",
                        durationMs = embeddingLoadMs,
                        detail = "本批",
                    ),
                )
            }
            addAll(
                PreVecStageEvents.buildEncodeChunkStageEvents(
                    chunkTimings,
                    SemanticSearchHelper.PreVecPhase.ENHANCEMENT,
                ),
            )
        }
        if (encodedCount <= 0) {
            Log.w(PREVEC_TAG, "runEnhancementBatch: encode produced 0 items batchId=$batchId toEnhance=${toEnhance.size}")
            return Pair(null, emptySet())
        }
        val processedLinks = toEnhance.map { it.link }.toSet()
        if (processedLinks.isNotEmpty()) {
            stores.vectorizedLinksDataStore.addEnhancedLinks(processedLinks)
        }
        port.touchLastPreVecEncodeProgress()
        return Pair(
            PreVecBatchResult(
                processed = encodedCount,
                durationMs = durationMs,
                embeddingLoadMs = embeddingLoadMs,
                encodeStageEvents = encodeStageEvents,
                captureBatchId = batchId,
            ),
            processedLinks,
        )
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}
