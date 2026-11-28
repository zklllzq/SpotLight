package com.xmankevin.lightspot.data.llm.aisearch
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.coroutines.coroutineContext

import com.xmankevin.lightspot.data.llm.engine.MnnEmbedding
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbeddingSearchException
import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.llm.getInferenceTaskId
/** KNN 检索 top-k，扩大以配合轻量规则重排后仍有足够优质结果 */
const val SEMANTIC_SEARCH_TOP_K = 100

/** 全推理流程日志 tag，与 SearchHelper 统一，便于基于 log 分析端侧/云侧推理速度、质量、负载。 */
private const val TAG_AI_SEMANTIC = "LightSpot/AiSemanticSearch"
/** 预向量化分块日志 tag：统一前缀，便于与其它预向量化日志按会话关联分析。 */
private const val TAG_PREVEC = "LightSpot/VectorPrecompute"

/**
 * 预向量化 batch encode 结果解析：
 * null = gate 让路可重试；非 null = 成功；[OnDeviceEmbeddingSearchException] = 已加载但 encode 失败。
 */
internal fun resolvePreVecEncodeBatch(
    deferred: Boolean,
    vectors: List<FloatArray>?,
    expectedSize: Int,
): List<FloatArray>? {
    if (deferred) return null
    if (vectors == null || vectors.size != expectedSize) {
        throw OnDeviceEmbeddingSearchException.encodeFailed()
    }
    return vectors
}

/**
 * 语义搜索入口：使用端侧 Embedding + 向量存储做 KNN 检索与本地缓存向量化。
 * 当 Embedding 或 VectorStore 不可用时返回空列表，调用方退化为关键词/列表顺序。
 */
class SemanticSearchHelper(
    private val embedding: OnDeviceEmbedding,
    private val vectorStore: VectorStore, private val runtime: SemanticSearchRuntime,
) {
    enum class PreVecPhase { STANDARD, ENHANCEMENT }

    data class RecentPreVecChunkSummary(
        val chunks: Int,
        val stdChunks: Int,
        val enhChunks: Int,
        val totalMs: Long,
        val maxMs: Long,
        val avgMs: Long,
    )

    /** 单批 encode 分块耗时，供推理历史时间轴还原。 */
    data class PreVecChunkTiming(
        val chunkIndex: Int,
        val totalChunks: Int,
        val chunkSize: Int,
        val durationMs: Long,
        val phase: PreVecPhase = PreVecPhase.STANDARD,
    )

    /** 预向量化 encode：mutex-only 快路径，避免与 SUMMARY load 争用 full gate。 */
    private suspend fun encodeBatchForPreVectorization(texts: List<String>): List<FloatArray>? {
        val mnn = embedding as? MnnEmbedding
        return if (mnn != null) {
            val batch = mnn.encodeBatchForBackgroundPreVectorization(texts)
            resolvePreVecEncodeBatch(batch.deferred, batch.vectors, texts.size)
        } else {
            resolvePreVecEncodeBatch(deferred = false, embedding.encodeBatch(texts), texts.size)
        }
    }

    /**
     * 取消机制（统一为一套）：运行模式变为 [PreVecRunMode.PAUSED_INTERACTIVE] 时，
     * 调度层会 cancel 活跃批协程；encode 侧在每个 chunk 边界协作式检查门控模式并抛出取消。
     * CONCESSION（前台开关开启）不视为取消条件，encode 以低占用档位继续。
     */
    private suspend fun shouldAbortPreVectorizationEncodeInCoroutine(): Boolean {
        if (com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate.isPaused()) return true
        if (com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers.isBlockedByMainLlmModelLoad()) return true
        coroutineContext.ensureActive()
        return false
    }

    private fun shouldStopPreVectorizationEncodeNow(): Boolean =
        com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate.isPaused() ||
            com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers.isBlockedByMainLlmModelLoad()

    /** chunk 边界协作式检查：暂停态直接抛取消（调度层在恢复后重取批，已落库的 chunk 不丢）。 */
    private suspend fun awaitPreVecResumeWindow() {
        if (shouldAbortPreVectorizationEncodeInCoroutine()) {
            throw CancellationException("prevec encode cancelled (paused-interactive)")
        }
    }

    private val chunkTelemetry = SemanticPreVecChunkTelemetry()

    private fun preVecChunkConfig(phase: PreVecPhase, interactive: Boolean): PreVecChunkConfig =
        resolvePreVecChunkConfig(phase, interactive)

    private fun recordPreVecChunkEvent(event: PreVecChunkEvent) = chunkTelemetry.record(event)

    /**
     * 取出并移除指定 [batchId] 的分块事件（与 [ensureVectorsForItems] / 增强批的 batchId 参数对齐）。
     */
    fun drainChunkTimingsForBatch(batchId: String): List<PreVecChunkTiming> =
        chunkTelemetry.drainChunkTimingsForBatch(batchId)

    fun snapshotRecentPreVecChunkSummary(windowMs: Long, nowMs: Long = System.currentTimeMillis()): RecentPreVecChunkSummary =
        chunkTelemetry.snapshotRecentPreVecChunkSummary(windowMs, nowMs)

    /**
     * 按语义相似度检索与 query 最相近的 k 个已存储 id 及余弦分数。
     * 需先对业务数据做向量化并 insert 到 VectorStore；未加载或不可用时返回空列表。
     * 返回 (id, score) 按 score 降序，供 RRF 融合与轻量规则排序使用。
     */
    suspend fun semanticSearchWithScores(query: String, k: Int = SEMANTIC_SEARCH_TOP_K): List<Pair<String, Float>> = withContext(Dispatchers.IO) {
        if (runtime.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
            Log.i(TAG_AI_SEMANTIC, "semanticSearchWithScores_early_return reason=capability_disabled")
            return@withContext emptyList()
        }
        val isLoaded = embedding.isLoaded()
        val isAvailable = vectorStore.isAvailable()
        if (!isLoaded || !isAvailable) {
            Log.i(TAG_AI_SEMANTIC, "semanticSearchWithScores_early_return reason=embed_or_store_unavailable isLoaded=$isLoaded vectorStore_available=$isAvailable")
            if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "semanticSearchWithScores: early return (isLoaded=$isLoaded isAvailable=$isAvailable)")
            return@withContext emptyList()
        }
        val t0 = System.currentTimeMillis()
        val vector = embedding.encode(query)
        val embedQueryMs = System.currentTimeMillis() - t0
        if (vector == null) {
            Log.w(TAG_AI_SEMANTIC, "semanticSearchWithScores_failed reason=encode_query_null embed_ms=$embedQueryMs")
            if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "semanticSearchWithScores: encode(query) null")
            coroutineContext.getInferenceTaskId()?.let { taskId ->
                runtime.inferenceTaskCoordinator.recordStage(
                    taskId = taskId,
                    stageId = "embed_encode_failed",
                    label = "Query 向量编码失败",
                    durationMs = embedQueryMs.coerceAtLeast(1L),
                    status = "failed",
                    detail = "encode_null",
                )
            }
            throw OnDeviceEmbeddingSearchException.encodeFailed()
        }
        val t1 = System.currentTimeMillis()
        val raw = vectorStore.search(vector, k)
        val vectorSearchMs = System.currentTimeMillis() - t1
        val totalMs = System.currentTimeMillis() - t0
        // 三.8：AI 搜索时间轴——Embedding 模型 Query 编码 + KNN 检索分别计时；非任务上下文（taskId 缺失）时跳过。
        coroutineContext.getInferenceTaskId()?.let { taskId ->
            val coordinator = runtime.inferenceTaskCoordinator
            coordinator.recordStage(taskId, "embed_encode_query", "Query 向量编码", embedQueryMs.coerceAtLeast(1L))
            coordinator.recordStage(
                taskId,
                "embed_knn_search",
                "KNN 向量检索",
                vectorSearchMs.coerceAtLeast(1L),
                detail = "top_k=$k 命中=${raw.size}",
            )
        }
        Log.i(TAG_AI_SEMANTIC, "embed_query_ms=$embedQueryMs vector_search_ms=$vectorSearchMs total_ms=$totalMs k=$k results=${raw.size} phase=embed_only")
        if (raw.isEmpty()) {
            Log.i(TAG_AI_SEMANTIC, "semanticSearchWithScores_knn_returned_empty k=$k (store_has_no_matches_or_empty)")
        }
        if (BuildConfig.DEBUG) Log.d("LightSpot.EmbedPerf", "semanticSearchWithScores: embed_query_ms=$embedQueryMs vector_search_ms=$vectorSearchMs total_ms=$totalMs results=${raw.size}")
        raw
    }

    /**
     * 按语义相似度检索与 query 最相近的 k 个已存储 id（便捷方法，丢弃分数）。
     * 需先对业务数据做向量化并 insert 到 VectorStore；未加载或不可用时返回空列表。
     */
    suspend fun semanticSearchIds(query: String, k: Int = SEMANTIC_SEARCH_TOP_K): List<String> =
        semanticSearchWithScores(query, k).map { it.first }

    /**
     * 删除指定 id（如文章 link）的向量记录；在文章缓存删除/自动清理时调用，保持预向量化数据与资讯一致。
     */
    suspend fun removeIds(ids: Set<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        if (!vectorStore.isAvailable()) return@withContext
        vectorStore.removeIds(ids)
    }

    /**
     * 本地缓存向量化：对条目列表做 Embedding 编码并写入 VectorStore。
     * Embedding 未加载或 VectorStore 不可用时跳过；可在部署完成或刷新后后台调用。
     * 为降低并行运行时的前台抖动，内部按小批 encode + 主动 yield 执行，不依赖“文章打开即暂停”。
     * @param textForItem 每条目用于向量化的文本；默认为「标题 + 描述」。调用方可传入在标题与描述基础上追加收藏一句话总结与标签的增强文本以提升检索能力与效率；标题与内容仍参与检索。
     */
    suspend fun ensureVectorsForItems(
        items: List<FeedItem>,
        textForItem: (FeedItem) -> String = { "${it.title} ${it.description}".trim().take(2000) },
        phase: PreVecPhase = PreVecPhase.STANDARD,
        batchId: String = "std_${System.currentTimeMillis()}",
    ) = withContext(Dispatchers.IO) {
        if (com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate.isPaused()) {
            Log.i(TAG_PREVEC, "ensureVectorsForItems: skip paused-interactive")
            return@withContext
        }
        if (runtime.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
            if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "ensureVectorsForItems: skip capability_disabled")
            return@withContext
        }
        val isLoaded = embedding.isLoaded()
        val isAvailable = vectorStore.isAvailable()
        if (BuildConfig.DEBUG) Log.d("LightSpot/VectorPrecompute", "ensureVectorsForItems: start input_count=${items.size} isLoaded=$isLoaded isAvailable=$isAvailable")
        if (!isLoaded || !isAvailable) {
            Log.w(
                TAG_PREVEC,
                "ensureVectorsForItems: skip isLoaded=$isLoaded isAvailable=$isAvailable input=${items.size}",
            )
            return@withContext
        }
        Log.i(
            TAG_PREVEC,
            "ensureVectorsForItems: start input=${items.size} phase=${phase.name.lowercase()} batchId=$batchId",
        )
        val t0 = System.currentTimeMillis()
        // 正文很少或空时用标题+link 兜底，避免条目被跳过导致未执行预向量化
        val pairs = items.map { item ->
            var text = textForItem(item).trim().take(2000)
            if (text.isBlank()) text = "${item.title} ${item.link}".trim().take(2000).ifBlank { " " }
            item.link to text
        }
        if (pairs.isEmpty()) return@withContext
        val (links, texts) = pairs.unzip()
        // 仅对尚未有向量的条目做增量向量化，避免重复计算
        val existingIds = try {
            vectorStore.containsIds(links.toSet())
        } catch (_: Exception) {
            emptySet<String>()
        }
        val indicesToEncode = links.indices.filter { idx -> links[idx] !in existingIds }
        if (BuildConfig.DEBUG) Log.d("LightSpot/VectorPrecompute", "ensureVectorsForItems: existing=${existingIds.size} to_encode=${indicesToEncode.size} input=${links.size}")
        if (indicesToEncode.isEmpty()) {
            if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "ensureVectorsForItems: all ${links.size} items already vectorized, skip")
            return@withContext
        }
        val textsToEncode = indicesToEncode.map { idx -> texts[idx] }
        val linksToEncode = indicesToEncode.map { idx -> links[idx] }
        // totalChunks 仅用于日志展示；按当前运行模式估算，实际 chunkSize 仍可随转场保护窗动态变化。
        val initialChunkSize = preVecChunkConfig(phase = phase, interactive = runtime.uiPerformanceProtected.value).chunkSize
        val totalChunks = (linksToEncode.size + initialChunkSize - 1) / initialChunkSize
        var chunkIndex = 0
        var encodedCount = 0
        var idx = 0
        runtime.setPreVectorizationEncodeActive(true)
        try {
        while (idx < linksToEncode.size) {
            if (shouldAbortPreVectorizationEncodeInCoroutine()) return@withContext
            // 转场期让路：进/退场动画进行中暂停 encode，避免 MNN 抢 CPU 掉帧。
            awaitPreVecResumeWindow()
            val interactiveProtected = runtime.uiPerformanceProtected.value
            val chunkConfig = preVecChunkConfig(phase = phase, interactive = interactiveProtected)
            chunkIndex += 1
            val chunkSize = chunkConfig.chunkSize
            val end = (idx + chunkSize).coerceAtMost(linksToEncode.size)
            val chunkTexts = textsToEncode.subList(idx, end)
            val chunkStart = System.currentTimeMillis()
            Log.i(
                TAG_PREVEC,
                "ensureVectorsForItems: chunk $chunkIndex/$totalChunks start size=${chunkTexts.size} phase=${phase.name.lowercase()} batchId=$batchId",
            )
            runtime.touchPreVectorizationNativeEncodeStarted()
            val vectors = encodeBatchForPreVectorization(chunkTexts)
            if (vectors == null) {
                Log.w(
                    TAG_PREVEC,
                    "ensureVectorsForItems: chunk $chunkIndex/$totalChunks deferred or empty phase=${phase.name.lowercase()} batchId=$batchId",
                )
                return@withContext
            }
            if (shouldStopPreVectorizationEncodeNow()) {
                Log.i(TAG_PREVEC, "ensureVectorsForItems: abort after encodeBatch (paused-interactive)")
                return@withContext
            }
            var local = 0
            while (local < vectors.size) {
                vectorStore.insert(linksToEncode[idx + local], vectors[local])
                local += 1
            }
            val chunkDurationMs = (System.currentTimeMillis() - chunkStart).coerceAtLeast(0L)
            Log.i(
                TAG_PREVEC,
                "ensureVectorsForItems: chunk $chunkIndex/$totalChunks done size=${vectors.size} ms=$chunkDurationMs phase=${phase.name.lowercase()} batchId=$batchId",
            )
            recordPreVecChunkEvent(
                PreVecChunkEvent(
                    tsMs = System.currentTimeMillis(),
                    phase = phase,
                    batchId = batchId,
                    chunkIndex = chunkIndex,
                    totalChunks = totalChunks,
                    chunkSize = vectors.size,
                    durationMs = chunkDurationMs,
                    interactiveProtected = interactiveProtected,
                )
            )
            encodedCount += vectors.size
            runtime.onPreVectorizationItemsEncoded(phase, vectors.size)
            coroutineContext.ensureActive()
            if (shouldAbortPreVectorizationEncodeInCoroutine()) return@withContext
            idx = end
            yield()
            if (idx < linksToEncode.size && chunkConfig.chunkGapMs > 0L) {
                delay(chunkConfig.chunkGapMs)
            }
        }
        } finally {
            runtime.setPreVectorizationEncodeActive(false)
            runtime.refreshPreVectorizationNotificationIfKeepAlive()
        }
        val totalMs = System.currentTimeMillis() - t0
        val count = encodedCount
        val avgMs = if (count > 0) totalMs / count else 0
        // 实际 backend 必须与耗时同行落盘：单看 avg_per_item_ms 无法区分「OpenCL 正常速度」与「静默回落 CPU」，
        // 而后端选择日志只进 logcat，设备默认 256KiB 缓冲区几分钟就冲没了。
        val loadedBackend = runCatching { embedding.loadedBackendLabel() }
            .getOrNull().orEmpty().ifBlank { "unknown" }
        val perfLine = "vectorize_batch items_count=$count total_ms=$totalMs avg_per_item_ms=$avgMs " +
            "backend=$loadedBackend already_vectorized=${existingIds.size}"
        Log.i(TAG_AI_SEMANTIC, perfLine)
        InferenceDiskLog.mirror(Log.INFO, TAG_AI_SEMANTIC, perfLine)
        if (BuildConfig.DEBUG) Log.d("LightSpot/VectorPrecompute", "ensureVectorsForItems: done encoded=$count total_ms=$totalMs avg_per_item_ms=$avgMs already_vectorized=${existingIds.size}")
        if (BuildConfig.DEBUG) Log.d("LightSpot.EmbedPerf", "ensureVectorsForItems: items_count=$count total_ms=$totalMs avg_per_item_ms=$avgMs already_vectorized=${existingIds.size}")
    }

    /**
     * 对已存在向量的条目用「仅增强信息」文本编码后与已有向量加权融合并写入，用于「增强预向量化」。
     * 保留原有基于标题与内容的向量，避免被覆盖（译文/总结可能因二次转化丢失信息）；用 [getEnhancementTextForItem] 编码得到增强向量后，
     * 融合向量 = normalize(alpha * 已有向量 + (1-alpha) * 增强向量)，alpha 默认 0.65。需由调用方保证 Embedding 已加载且遵循后台预向量化规则。
     * 增强批同样采用小批编码与协作式让步，保持后台并行对 UI 的可感影响最小。
     */
    suspend fun ensureVectorsForItemsBlendEnhancement(
        items: List<FeedItem>,
        getEnhancementTextForItem: (FeedItem) -> String,
        blendWeightExisting: Float = 0.65f,
        phase: PreVecPhase = PreVecPhase.ENHANCEMENT,
        batchId: String = "enh_${System.currentTimeMillis()}",
    ) = withContext(Dispatchers.IO) {
        if (com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate.isPaused()) {
            Log.i(TAG_PREVEC, "ensureVectorsForItemsBlendEnhancement: skip paused-interactive")
            return@withContext
        }
        if (runtime.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
            if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "ensureVectorsForItemsBlendEnhancement: skip capability_disabled")
            return@withContext
        }
        if (!embedding.isLoaded() || !vectorStore.isAvailable()) return@withContext
        val links = items.map { it.link }
        val existingMap = try { vectorStore.getVectorsByIds(links.toSet()) } catch (_: Exception) { emptyMap() }
        val toProcess = items.filter { it.link in existingMap }
        if (toProcess.isEmpty()) return@withContext
        val enhancementTexts = toProcess.map { getEnhancementTextForItem(it).trim().take(2000) }
        val hasAnyText = enhancementTexts.any { it.isNotBlank() }
        if (!hasAnyText) return@withContext
        val toEncode = toProcess.zip(enhancementTexts).filter { (_, t) -> t.isNotBlank() }
        if (toEncode.isEmpty()) return@withContext
        val (subItems, texts) = toEncode.unzip()
        val t0 = System.currentTimeMillis()
        // totalChunks 仅用于日志展示；按当前运行模式估算，实际 chunkSize 仍可随转场保护窗动态变化。
        val initialChunkSize = preVecChunkConfig(phase = phase, interactive = runtime.uiPerformanceProtected.value).chunkSize
        val totalChunks = (subItems.size + initialChunkSize - 1) / initialChunkSize
        val blendedPairs = ArrayList<Pair<FeedItem, FloatArray>>(subItems.size)
        var chunkIndex = 0
        var idx = 0
        runtime.setPreVectorizationEncodeActive(true)
        try {
        while (idx < subItems.size) {
            if (shouldAbortPreVectorizationEncodeInCoroutine()) return@withContext
            // 转场期让路：进/退场动画进行中暂停 encode，避免 MNN 抢 CPU 掉帧。
            awaitPreVecResumeWindow()
            val interactiveProtected = runtime.uiPerformanceProtected.value
            val chunkConfig = preVecChunkConfig(phase = phase, interactive = interactiveProtected)
            chunkIndex += 1
            val chunkSize = chunkConfig.chunkSize
            val end = (idx + chunkSize).coerceAtMost(subItems.size)
            val chunkItems = subItems.subList(idx, end)
            val chunkTexts = texts.subList(idx, end)
            val chunkStart = System.currentTimeMillis()
            runtime.touchPreVectorizationNativeEncodeStarted()
            val newVectors = encodeBatchForPreVectorization(chunkTexts)
            if (newVectors == null) {
                return@withContext
            }
            if (shouldStopPreVectorizationEncodeNow()) {
                Log.i(TAG_PREVEC, "ensureVectorsForItemsBlendEnhancement: abort after encodeBatch (paused-interactive)")
                return@withContext
            }
            var local = 0
            while (local < newVectors.size) {
                blendedPairs.add(chunkItems[local] to newVectors[local])
                local += 1
            }
            val chunkDurationMs = (System.currentTimeMillis() - chunkStart).coerceAtLeast(0L)
            recordPreVecChunkEvent(
                PreVecChunkEvent(
                    tsMs = System.currentTimeMillis(),
                    phase = phase,
                    batchId = batchId,
                    chunkIndex = chunkIndex,
                    totalChunks = totalChunks,
                    chunkSize = newVectors.size,
                    durationMs = chunkDurationMs,
                    interactiveProtected = interactiveProtected,
                )
            )
            runtime.onPreVectorizationItemsEncoded(phase, newVectors.size)
            coroutineContext.ensureActive()
            if (shouldAbortPreVectorizationEncodeInCoroutine()) return@withContext
            idx = end
            yield()
            if (idx < subItems.size && chunkConfig.chunkGapMs > 0L) {
                delay(chunkConfig.chunkGapMs)
            }
        }
        } finally {
            runtime.setPreVectorizationEncodeActive(false)
            runtime.refreshPreVectorizationNotificationIfKeepAlive()
        }
        val alpha = blendWeightExisting.coerceIn(0f, 1f)
        val oneMinusAlpha = 1f - alpha
        blendedPairs.forEach { (item, newVec) ->
            // existingVec 来自 VectorStore，已是 L2 归一化（单位）向量；新的增强文本向量同样先归一化，
            // 使融合在单位空间进行：alpha / (1-alpha) 才真正等于「原向量 / 增强信号」的方向占比，
            // 让含收藏总结、标签、摘要、译文的增强信号按既定比例充分参与，而不被各自原始模长稀释。
            val existingVec = existingMap[item.link] ?: return@forEach
            if (existingVec.size != newVec.size) return@forEach
            val existingNorm = normalizeL2(existingVec)
            val newNorm = normalizeL2(newVec)
            val blended = FloatArray(existingNorm.size) { i -> alpha * existingNorm[i] + oneMinusAlpha * newNorm[i] }
            vectorStore.insert(item.link, normalizeL2(blended))
        }
        val totalMs = System.currentTimeMillis() - t0
        Log.i(TAG_AI_SEMANTIC, "vectorize_blend_enhance items_count=${subItems.size} total_ms=$totalMs")
        if (BuildConfig.DEBUG) Log.d("LightSpot/VectorPrecompute", "ensureVectorsForItemsBlendEnhancement: done count=${subItems.size} total_ms=$totalMs")
    }

    private fun normalizeL2(a: FloatArray): FloatArray {
        var sum = 0.0
        for (x in a) sum += x * x
        val norm = kotlin.math.sqrt(sum)
        if (norm <= 0) return a
        return FloatArray(a.size) { (a[it] / norm).toFloat() }
    }
}
