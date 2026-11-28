package com.xmankevin.lightspot.data.llm.summary
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.MAX_PROMPT_TOKENS
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.util.summary.MultiSummarySourceFormatter
import com.xmankevin.lightspot.util.summary.MultiSummaryLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.MAP_CHUNK_MAX_NEW_TOKENS_FALLBACK
import com.xmankevin.lightspot.data.llm.PREFIX_CACHE_KEY_SUMMARY
import com.xmankevin.lightspot.data.llm.REDUCE_MAX_NEW_TOKENS_DAILY
import com.xmankevin.lightspot.data.llm.REDUCE_MAX_NEW_TOKENS_FAVORITE
import com.xmankevin.lightspot.data.llm.REDUCE_MAX_NEW_TOKENS_WEEKLY
import com.xmankevin.lightspot.data.llm.SummaryGuardKind
import com.xmankevin.lightspot.data.llm.estimateLlmTokenCount
import com.xmankevin.lightspot.data.llm.inference.AiTaskLatencyTracker
import com.xmankevin.lightspot.data.llm.isPromptSuspectTruncation
import com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
import com.xmankevin.lightspot.data.llm.splitPromptTextIntoChunks
import com.xmankevin.lightspot.data.llm.withAiSummaryNativeOccupancy
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.engine.safeUnloadForRetry
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
class MultiSummaryRunner(
    private val llm: LlmTaskRouter,
) {
    private val rt get() = AiRunnerGraph.require()
    /**
     * 将文本按段落优先、字数兜底拆分为多个 chunk，每个 chunk 估算不超过 [maxTokens] tokens。
     * 优先按 `\n\n` 段落边界拆分，不在 HTML 标签中间断开。
     */
    fun splitIntoChunks(text: String, maxTokens: Int = MAX_PROMPT_TOKENS): List<String> {
        val chunks = splitPromptTextIntoChunks(text, maxTokens)
        Log.i(TAG, "splitIntoChunks: ${text.length} chars -> ${chunks.size} chunks")
        return chunks
    }

    /**
     * 译文截断判定：同一 load 内的第 2+ 次 generate 偶发「正常 EOS 但输出远短于输入」。
     *
     * 阈值说明：
     * - 纯文本：译文 token 不应少于输入的 ~35%（跨语言信息密度下限经验值）。
     * - HTML：正文含标签，翻译后标签原样保留，译文 token 数通常 ≥ 输入的 ~60%。
     *
     * 命中此判定（且 status=NORMAL_FINISHED、输出确实短）即视为会话状态污染导致的早停，
     * 需要外层 unload+reload 后重试。
     *
     * **禁止**把 [TranslationChunkQuality.isUnusable] 算进截断：灌水/串台/缺证据走内容质量重试，
     * 否则日志误报「suspected truncation」，且与内容重试路径缠在一起。
     */
    fun isSuspectTruncation(
        inputText: String,
        outputText: String,
        isHtmlChunk: Boolean,
    ): Boolean {
        val hit = isPromptSuspectTruncation(inputText, outputText, isHtmlChunk)
        if (hit) {
            val inTok = estimateLlmTokenCount(inputText).coerceAtLeast(1)
            val outTok = estimateLlmTokenCount(outputText)
            val ratio = outTok.toDouble() / inTok.toDouble()
            val threshold = if (isHtmlChunk) 0.60 else 0.35
            Log.w(
                TAG,
                "isSuspectTruncation: inTok=$inTok outTok=$outTok ratio=${"%.2f".format(ratio)} threshold=$threshold html=$isHtmlChunk",
            )
        }
        return hit
    }

    /**
     * 与 [com.xmankevin.lightspot.data.llm.translate.TranslationCoordinator] 落库前 [TranslationBodyHealth] 对齐，
     * 在路由层对 sanitize 后的正文做同一套健康度校验，不通过则返回 null 以触发重试，避免浪费 success/finalize。
     */
    internal suspend fun generateChunkedSummary(
        fullInput: String,
        systemPrompt: String,
        chunkUserPromptTemplate: (chunk: String) -> String,
        mergeUserPromptTemplate: (partialSummaries: String) -> String,
        sessionId: String? = null,
        prefixCacheKey: String? = null,
        reduceMaxNewTokens: Int,
        summaryGuardKind: SummaryGuardKind? = null,
        freeformSummaryGreedyDecode: Boolean = false,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("MultiSummaryRunner.generateChunkedSummary") {
        return withAiSummaryNativeOccupancy(rt.engineAccess.activeAiSummaryTaskCount) {
            Log.i(TAG, "PerfK: aiSummaryChunked enter guard=${summaryGuardKind ?: "none"} active=${rt.engineAccess.activeAiSummaryTaskCount.get()}")
            val tPerfChunk = SystemClock.elapsedRealtime()
            AiTaskLatencyTracker.recordTaskStart(AiTaskLatencyTracker.LABEL_CHUNKED_SUMMARY)
            val rawChunks = splitIntoChunks(fullInput)
            val mapBudgetFor: (String) -> Int = { chunk ->
                summaryGuardKind?.let { dynamicMapMaxNewTokens(chunk, it) } ?: MAP_CHUNK_MAX_NEW_TOKENS_FALLBACK
            }
            val reduceBudgetFor: (String) -> Int = { merged ->
                summaryGuardKind?.let { dynamicReduceMaxNewTokens(merged, it).coerceAtMost(reduceMaxNewTokens) } ?: reduceMaxNewTokens
            }
            if (rawChunks.size <= 1) {
                llm.reportPhase("生成中")
                val singleBudget = reduceBudgetFor(fullInput)
                val singleResult = llm.generateWithTimeout(
                    systemPrompt,
                    chunkUserPromptTemplate(fullInput),
                    prefixCacheKey,
                    singleBudget,
                    freeformSummaryGreedyDecode = freeformSummaryGreedyDecode,
                )
                val guarded = if (summaryGuardKind != null && singleResult.isSuccess) {
                    runCatching { validateAiSummaryOutput(singleResult.getOrThrow(), summaryGuardKind) }
                        .fold(
                            onSuccess = { Result.success(it) },
                            onFailure = { Result.failure(it) },
                        )
                } else singleResult
                return@withAiSummaryNativeOccupancy guarded.also {
                    Log.i(
                        TAG,
                        "PerfK: generateChunkedSummary path=single budget=$singleBudget guard=${summaryGuardKind ?: "none"} " +
                            "greedy=$freeformSummaryGreedyDecode wall_ms=${SystemClock.elapsedRealtime() - tPerfChunk} ok=${it.isSuccess}",
                    )
                    Log.i(TAG, "PerfK: generateChunkedSummary path=single wall_ms=${SystemClock.elapsedRealtime() - tPerfChunk}")
                }
            }

            // 分段 Map-Reduce：不再做 embedding 去重（1.4.6.05 移除）。
            val chunks = rawChunks

            // 缓解体感：embedding 阶段结束后让出主线程，便于 UI 更新「正在生成…」等状态
            // 3.2: embedding 与 LLM Map 串行执行，无并发 GPU 推理
            withContext(Dispatchers.Main.immediate) { delay(0) }

            Log.i(TAG, "generateChunkedSummary: ${chunks.size} chunks, map phase (sessionId=$sessionId)")
            llm.reportPhase("分段摘要中")
            val partials = mutableListOf<String>()
            var mapFailureCount = 0
            var mapGuardRejectCount = 0
            var mapGuardRetrySuccessCount = 0
            for ((idx, chunk) in chunks.withIndex()) {
                val mapBudget = mapBudgetFor(chunk)
                val r = llm.generateWithTimeout(
                    systemPrompt,
                    chunkUserPromptTemplate(chunk),
                    prefixCacheKey,
                    maxNewTokens = mapBudget,
                    freeformSummaryGreedyDecode = freeformSummaryGreedyDecode,
                )
                if (r.isFailure) {
                    mapFailureCount++
                    Log.w(TAG, "generateChunkedSummary: map chunk ${idx + 1}/${chunks.size} failed, skipping")
                    yield()
                    continue
                }
                val rawPartial = r.getOrThrow()
                if (summaryGuardKind != null) {
                    val valid = runCatching { validateAiSummaryOutput(rawPartial, summaryGuardKind) }.getOrNull()
                    if (valid == null) {
                        mapGuardRejectCount++
                        Log.w(TAG, "generateChunkedSummary: map chunk ${idx + 1}/${chunks.size} guard rejected, retry once")
                        val retryBudget = (mapBudget * 0.75).toInt().coerceAtLeast(48)
                        val retry = llm.generateWithTimeout(
                            systemPrompt,
                            chunkUserPromptTemplate(chunk),
                            prefixCacheKey,
                            maxNewTokens = retryBudget,
                            freeformSummaryGreedyDecode = true,
                        )
                        val retryValid = retry.getOrNull()?.let { runCatching { validateAiSummaryOutput(it, summaryGuardKind) }.getOrNull() }
                        if (retryValid == null) {
                            Log.w(TAG, "generateChunkedSummary: map chunk ${idx + 1}/${chunks.size} retry guard failed, skipping")
                            yield()
                            continue
                        }
                        mapGuardRetrySuccessCount++
                        partials.add(retryValid)
                    } else {
                        partials.add(valid)
                    }
                } else {
                    partials.add(rawPartial)
                }
                Log.i(TAG, "generateChunkedSummary: map chunk ${idx + 1}/${chunks.size} done budget=$mapBudget")
                yield()
            }
            if (partials.isEmpty()) {
                Log.i(TAG, "PerfK: generateChunkedSummary path=all_map_fail wall_ms=${SystemClock.elapsedRealtime() - tPerfChunk}")
                return@withAiSummaryNativeOccupancy Result.failure(RuntimeException("所有分段摘要均失败"))
            }

            // Reduce: 合并，使用与任务匹配的 reduceMaxNewTokens 上限，避免 -1 导致 native 8192 造成端侧耗时过长
            val merged = partials.joinToString("\n\n")
            val reduceBudget = reduceBudgetFor(merged)
            Log.i(
                TAG,
                "generateChunkedSummary: reduce phase, merged ${merged.length} chars budget=$reduceBudget " +
                    "mapFail=$mapFailureCount mapGuardReject=$mapGuardRejectCount mapGuardRetrySuccess=$mapGuardRetrySuccessCount",
            )
            llm.reportPhase("合并摘要中")
            val reduceResult = llm.generateWithTimeout(
                systemPrompt,
                mergeUserPromptTemplate(merged),
                prefixCacheKey,
                maxNewTokens = reduceBudget,
                freeformSummaryGreedyDecode = freeformSummaryGreedyDecode,
            )
            val guardedReduce = if (summaryGuardKind != null && reduceResult.isSuccess) {
                runCatching { validateAiSummaryOutput(reduceResult.getOrThrow(), summaryGuardKind) }
                    .fold(
                        onSuccess = { Result.success(it) },
                        onFailure = { Result.failure(it) },
                    )
            } else reduceResult
            guardedReduce.also {
                Log.i(
                    TAG,
                    "PerfK: generateChunkedSummary path=reduce chunks=${chunks.size} budget=$reduceBudget " +
                        "guard=${summaryGuardKind ?: "none"} greedy=$freeformSummaryGreedyDecode " +
                        "mapFail=$mapFailureCount mapGuardReject=$mapGuardRejectCount mapGuardRetrySuccess=$mapGuardRetrySuccessCount " +
                        "wall_ms=${SystemClock.elapsedRealtime() - tPerfChunk} ok=${it.isSuccess}",
                )
            }
        }.also {
            Log.i(TAG, "PerfK: aiSummaryChunked exit guard=${summaryGuardKind ?: "none"} active=${rt.engineAccess.activeAiSummaryTaskCount.get()}")
        }
    }

    private suspend fun <T> runWithinAiSummaryTask(taskName: String, block: suspend () -> T): T {
        Log.i(TAG, "PerfK: aiSummaryTask start name=$taskName")
        return try {
            block()
        } finally {
            Log.i(TAG, "PerfK: aiSummaryTask end name=$taskName")
            DeferredBackgroundWorkResume.notifyInferenceWorkStateChanged("ai-summary-task-end")
        }
    }

    private suspend fun generateDailySummaryText(
        items: List<FeedItem>,
        keywords: List<String> = emptyList(),
        themeConstraintTags: List<String> = emptyList(),
        apiKey: String? = null,
        taskIdOverride: String? = null,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("MultiSummaryRunner.generateDailySummary") {
        return runWithinAiSummaryTask("daily") {
            val perfDaily = SystemClock.elapsedRealtime()
            AiTaskLatencyTracker.recordTaskStart(AiTaskLatencyTracker.LABEL_DAILY_SUMMARY)
            if (llm.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
                return@runWithinAiSummaryTask Result.failure(AiCapabilityDisabledException())
            }
            val choice = rt.engineAccess.dataStore.modelChoiceMultiSummary.first()
            val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
            if (useOnDevice) {
                val fl = llm.resolveForcedLevel(AiCapability.MULTI_SUMMARY)
                if (!llm.ensureEngineLoaded(
                        ModelSlot.SUMMARY,
                        includeDraft = false,
                        taskType = TaskType.DAILY_SUMMARY,
                        forcedLevel = fl,
                        capability = AiCapability.MULTI_SUMMARY,
                    )
                ) {
                    return@runWithinAiSummaryTask Result.failure(RuntimeException("端侧模型加载失败，请确认已部署并重试"))
                }
                llm.setDraftLengthForTaskType(TaskType.DAILY_SUMMARY)
                llm.configureThinkingForTaskType(TaskType.DAILY_SUMMARY)
            }
            if (!useOnDevice) {
                return@runWithinAiSummaryTask llm.reportCloudTask(
                    "每日简报",
                    cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.MULTI_SUMMARY),
                    taskIdOverride = taskIdOverride,
                ) {
                    llm.invokeCloudLlmForCapability(
                        capability = AiCapability.MULTI_SUMMARY,
                        systemPrompt = dailyCloudSystemPrompt(),
                        userPrompt = dailyCloudUserPrompt(items, keywords, themeConstraintTags),
                        maxTokens = 1280,
                        output = CloudLlmOutput.TEXT,
                        temperature = 0.6f,
                    )
                }.map { validateAiSummaryOutput(it, SummaryGuardKind.DAILY) }.also {
                    Log.i(TAG, "PerfK: generateDailySummary wall_ms=${SystemClock.elapsedRealtime() - perfDaily} ok=${it.isSuccess}")
                }
            }
            val cardLines = MultiSummarySourceFormatter.formatTitleDescription(items)
            // 合并 topicPart 和 themePart 为一句
            val topicInstruction = when {
                keywords.isNotEmpty() && themeConstraintTags.isNotEmpty() -> "围绕主题「${keywords.joinToString("、")}」并参考标签「${themeConstraintTags.joinToString("、")}」进行摘要，需基于全部文章卡片综合提炼。\n\n"
                keywords.isNotEmpty() -> "围绕主题「${keywords.joinToString("、")}」进行摘要，需基于全部文章卡片综合提炼。\n\n"
                themeConstraintTags.isNotEmpty() -> "参考标签「${themeConstraintTags.joinToString("、")}」侧重内容，需基于全部文章卡片综合提炼。\n\n"
                else -> "需基于下列全部文章卡片综合提炼，覆盖主要领域与要点。\n\n"
            }
            val charInstruction = MultiSummaryLimits.PROMPT_CHAR_INSTRUCTION
            val systemPrompt =
                "资讯摘要助手。按领域分段：每段第一行仅写【分类名】（全角中括号），该行禁止•、·、-；段内要点每行以•或-开头。基于提供的全部文章卡片生成每日简报，${charInstruction}覆盖主要资讯。${NO_THINK}"

        val summaryPrefixKey = PREFIX_CACHE_KEY_SUMMARY
            var result = generateChunkedSummary(
                fullInput = cardLines,
                systemPrompt = systemPrompt,
                chunkUserPromptTemplate = { chunk ->
                    """${topicInstruction}文章卡片：
$chunk

每段第一行仅【分类名】，勿在【】行前加•、·、-；段内要点每行•或-，覆盖上述卡片中的主要资讯。"""
                },
                mergeUserPromptTemplate = { partialSummaries ->
                    """合并去重后输出全文：每个分类段首行仍为单独一行【分类名】（勿加列表符号），段内要点用•或-；文末另起一段以「总结：」开头写一句话总结，确保覆盖各局部摘要中的要点。

局部摘要：
$partialSummaries"""
                },
                prefixCacheKey = summaryPrefixKey,
                reduceMaxNewTokens = REDUCE_MAX_NEW_TOKENS_DAILY,
                summaryGuardKind = SummaryGuardKind.DAILY,
                freeformSummaryGreedyDecode = true,
            )
            if (result.isFailure && rt.engineAccess.engine.isLoaded()) {
                Log.w(TAG, "generateDailySummary: first attempt failed, unloading and retrying with CPU")
                llm.safeUnloadForRetry(forceUnload = true)
                try {
                    if (llm.ensureEngineLoadedForCpuParseRetry(AiCapability.MULTI_SUMMARY, TaskType.DAILY_SUMMARY)) {
                        llm.configureThinkingForTaskType(TaskType.DAILY_SUMMARY)
                        result = generateChunkedSummary(
                            fullInput = cardLines,
                            systemPrompt = systemPrompt,
                            chunkUserPromptTemplate = { chunk ->
                                """${topicInstruction}文章卡片：
$chunk

每段第一行仅【分类名】，勿在【】行前加•、·、-；段内要点每行•或-，覆盖上述卡片中的主要资讯。"""
                            },
                            mergeUserPromptTemplate = { partialSummaries ->
                                """合并去重后输出全文：每个分类段首行仍为单独一行【分类名】（勿加列表符号），段内要点用•或-；文末另起一段以「总结：」开头写一句话总结，确保覆盖各局部摘要中的要点。

局部摘要：
$partialSummaries"""
                            },
                            prefixCacheKey = summaryPrefixKey,
                            reduceMaxNewTokens = REDUCE_MAX_NEW_TOKENS_DAILY,
                            summaryGuardKind = SummaryGuardKind.DAILY,
                            freeformSummaryGreedyDecode = true,
                        )
                    }
                } finally { }
            }
            return@runWithinAiSummaryTask result.map { validateAiSummaryOutput(it, SummaryGuardKind.DAILY) }.also {
                Log.i(TAG, "PerfK: generateDailySummary wall_ms=${SystemClock.elapsedRealtime() - perfDaily} ok=${it.isSuccess}")
            }
        }
    }

    suspend fun generateDailySummary(
        items: List<FeedItem>,
        keywords: List<String> = emptyList(),
        themeConstraintTags: List<String> = emptyList(),
        apiKey: String? = null,
        taskIdOverride: String? = null,
    ): Result<SummaryGeneration> =
        generateDailySummaryText(items = items, keywords = keywords, themeConstraintTags = themeConstraintTags, apiKey = apiKey, taskIdOverride = taskIdOverride).map { SummaryGeneration(it) }

    private suspend fun generateWeeklySummaryText(
        items: List<FeedItem>,
        keywords: List<String> = emptyList(),
        themeConstraintTags: List<String> = emptyList(),
        apiKey: String? = null,
        taskIdOverride: String? = null,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("MultiSummaryRunner.generateWeeklySummary") {
        val perfWeekly = SystemClock.elapsedRealtime()
        AiTaskLatencyTracker.recordTaskStart(AiTaskLatencyTracker.LABEL_WEEKLY_SUMMARY)
        if (llm.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val choice = rt.engineAccess.dataStore.modelChoiceMultiSummary.first()
        val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
        if (useOnDevice) {
            val fl = llm.resolveForcedLevel(AiCapability.MULTI_SUMMARY)
            if (!llm.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.WEEKLY_SUMMARY,
                    forcedLevel = fl,
                    capability = AiCapability.MULTI_SUMMARY,
                )
            ) {
                return Result.failure(RuntimeException("端侧模型加载失败，请确认已部署并重试"))
            }
            llm.setDraftLengthForTaskType(TaskType.WEEKLY_SUMMARY)
            llm.configureThinkingForTaskType(TaskType.WEEKLY_SUMMARY)
        }
        if (!useOnDevice) {
            return llm.reportCloudTask(
                "7 天档案",
                cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.MULTI_SUMMARY),
                taskIdOverride = taskIdOverride,
            ) {
                llm.invokeCloudLlmForCapability(
                    capability = AiCapability.MULTI_SUMMARY,
                    systemPrompt = weeklyCloudSystemPrompt(),
                    userPrompt = weeklyCloudUserPrompt(items, keywords, themeConstraintTags),
                    maxTokens = 1024,
                    output = CloudLlmOutput.TEXT,
                    temperature = 0.6f,
                )
            }.map { validateAiSummaryOutput(it, SummaryGuardKind.WEEKLY) }.also {
                Log.i(TAG, "PerfK: generateWeeklySummary wall_ms=${SystemClock.elapsedRealtime() - perfWeekly} ok=${it.isSuccess}")
            }
        }
        val cardLines = MultiSummarySourceFormatter.formatTitleDescription(items)
        val topicInstruction = when {
            keywords.isNotEmpty() && themeConstraintTags.isNotEmpty() -> "围绕主题「${keywords.joinToString("、")}」并参考标签「${themeConstraintTags.joinToString("、")}」进行概览。\n\n"
            keywords.isNotEmpty() -> "围绕主题「${keywords.joinToString("、")}」进行概览。\n\n"
            themeConstraintTags.isNotEmpty() -> "参考标签「${themeConstraintTags.joinToString("、")}」侧重内容。\n\n"
            else -> ""
        }
        val charInstruction = MultiSummaryLimits.PROMPT_CHAR_INSTRUCTION
        val systemPrompt =
            "资讯摘要助手。按领域分段：每段第一行仅写【分类名】（全角中括号），该行禁止•、·、-；段内要点每行以•或-开头。${charInstruction}${NO_THINK}"

        val summaryPrefixKey = PREFIX_CACHE_KEY_SUMMARY
        var result = generateChunkedSummary(
            fullInput = cardLines,
            systemPrompt = systemPrompt,
            chunkUserPromptTemplate = { chunk ->
                """${topicInstruction}文章卡片：
$chunk

每段第一行仅【分类名】，勿在【】行前加•、·、-；段内要点每行•或-。同事件可按发展做档案描述。正文不要写总结或未来展望。"""
            },
            mergeUserPromptTemplate = { partialSummaries ->
                """合并去重后输出全文：每个分类段首行仍为单独一行【分类名】（勿加列表符号），段内要点用•或-；不要输出「总结：」或「未来展望：」段。

局部摘要：
$partialSummaries"""
            },
            prefixCacheKey = summaryPrefixKey,
            reduceMaxNewTokens = REDUCE_MAX_NEW_TOKENS_WEEKLY,
            summaryGuardKind = SummaryGuardKind.WEEKLY,
            freeformSummaryGreedyDecode = true,
        )
        if (result.isFailure && rt.engineAccess.engine.isLoaded()) {
            Log.w(TAG, "generateWeeklySummary: first attempt failed, unloading and retrying with CPU")
            llm.safeUnloadForRetry(forceUnload = true)
            try {
                if (llm.ensureEngineLoadedForCpuParseRetry(AiCapability.MULTI_SUMMARY, TaskType.WEEKLY_SUMMARY)) {
                    llm.configureThinkingForTaskType(TaskType.WEEKLY_SUMMARY)
                    result = generateChunkedSummary(
                        fullInput = cardLines,
                        systemPrompt = systemPrompt,
                        chunkUserPromptTemplate = { chunk ->
                            """${topicInstruction}文章卡片：
$chunk

每段第一行仅【分类名】，勿在【】行前加•、·、-；段内要点每行•或-。同事件可按发展做档案描述。正文不要写总结或未来展望。"""
                        },
                        mergeUserPromptTemplate = { partialSummaries ->
                            """合并去重后输出全文：每个分类段首行仍为单独一行【分类名】（勿加列表符号），段内要点用•或-；不要输出「总结：」或「未来展望：」段。

局部摘要：
$partialSummaries"""
                        },
                        prefixCacheKey = summaryPrefixKey,
                        reduceMaxNewTokens = REDUCE_MAX_NEW_TOKENS_WEEKLY,
                        summaryGuardKind = SummaryGuardKind.WEEKLY,
                        freeformSummaryGreedyDecode = true,
                    )
                }
            } finally { }
        }
        return result.map { validateAiSummaryOutput(it, SummaryGuardKind.WEEKLY) }.also {
            Log.i(TAG, "PerfK: generateWeeklySummary wall_ms=${SystemClock.elapsedRealtime() - perfWeekly} ok=${it.isSuccess}")
        }
    }

    suspend fun generateWeeklySummary(
        items: List<FeedItem>,
        keywords: List<String> = emptyList(),
        themeConstraintTags: List<String> = emptyList(),
        apiKey: String? = null,
        taskIdOverride: String? = null,
    ): Result<SummaryGeneration> =
        generateWeeklySummaryText(items = items, keywords = keywords, themeConstraintTags = themeConstraintTags, apiKey = apiKey, taskIdOverride = taskIdOverride).map { SummaryGeneration(it) }

    /** 后处理兜底：当周报缺少「未来展望」段时，用已有摘要做一次短生成并返回补全段落。 */
    private suspend fun generateFutureOutlookOnlyText(existingSummary: String): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("MultiSummaryRunner.generateFutureOutlookOnly") {
        if (llm.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val userPrompt = multiSummaryOutlookUserPrompt(existingSummary)
        val choice = rt.engineAccess.dataStore.modelChoiceMultiSummary.first()
        if (!llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)) {
            return llm.invokeCloudLlmForCapability(
                capability = AiCapability.MULTI_SUMMARY,
                systemPrompt = "你是资讯摘要助手。",
                userPrompt = userPrompt,
                maxTokens = 160,
                output = CloudLlmOutput.TEXT,
                temperature = 0.4f,
            )
        }
        if (!llm.ensureEngineLoaded(ModelSlot.SUMMARY, includeDraft = false, capability = AiCapability.MULTI_SUMMARY)) {
            return Result.failure(RuntimeException("端侧模型未加载"))
        }
        return llm.generateWithTimeout(
            systemPrompt = "资讯摘要助手。${NO_THINK}",
            userPrompt = userPrompt,
            prefixCacheKey = PREFIX_CACHE_KEY_SUMMARY,
            maxNewTokens = 160
        )
    }

    suspend fun generateFutureOutlookOnly(existingSummary: String): Result<SummaryGeneration> =
        generateFutureOutlookOnlyText(existingSummary = existingSummary).map { SummaryGeneration(it) }

    /** 联网增强：基于已有正文 + 检索前缀生成「未来展望：」段（closing 专用）。 */
    private suspend fun generateWebAugmentedFutureOutlookText(
        existingSummary: String,
        searchPrefix: String,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("MultiSummaryRunner.generateWebAugmentedFutureOutlook") {
        if (searchPrefix.isBlank()) {
            return Result.failure(IllegalArgumentException("searchPrefix empty"))
        }
        if (llm.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val userPrompt = multiSummaryWebOutlookUserPrompt(existingSummary, searchPrefix)
        val choice = rt.engineAccess.dataStore.modelChoiceMultiSummary.first()
        if (!llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)) {
            return llm.invokeCloudLlmForCapability(
                capability = AiCapability.MULTI_SUMMARY,
                systemPrompt = "你是资讯摘要助手。",
                userPrompt = userPrompt,
                maxTokens = 160,
                output = CloudLlmOutput.TEXT,
                temperature = 0.4f,
            )
        }
        if (!llm.ensureEngineLoaded(ModelSlot.SUMMARY, includeDraft = false, capability = AiCapability.MULTI_SUMMARY)) {
            return Result.failure(RuntimeException("端侧模型未加载"))
        }
        return llm.generateWithTimeout(
            systemPrompt = "资讯摘要助手。${NO_THINK}",
            userPrompt = userPrompt,
            prefixCacheKey = PREFIX_CACHE_KEY_SUMMARY,
            maxNewTokens = 160
        )
    }

    suspend fun generateWebAugmentedFutureOutlook(
        existingSummary: String,
        searchPrefix: String,
    ): Result<SummaryGeneration> =
        generateWebAugmentedFutureOutlookText(existingSummary = existingSummary, searchPrefix = searchPrefix).map { SummaryGeneration(it) }

    /** 后处理兜底：当每日简报缺少「总结」段时，用已有摘要做一次短生成并返回基于内容的一句话总结段。 */
    private suspend fun generateDailyClosingOnlyText(existingSummary: String): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("MultiSummaryRunner.generateDailyClosingOnly") {
        if (llm.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val userPrompt = multiSummaryDailyClosingUserPrompt(existingSummary)
        val choice = rt.engineAccess.dataStore.modelChoiceMultiSummary.first()
        if (!llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)) {
            return llm.invokeCloudLlmForCapability(
                capability = AiCapability.MULTI_SUMMARY,
                systemPrompt = "你是资讯摘要助手。",
                userPrompt = userPrompt,
                maxTokens = 160,
                output = CloudLlmOutput.TEXT,
                temperature = 0.4f,
            )
        }
        if (!llm.ensureEngineLoaded(ModelSlot.SUMMARY, includeDraft = false, capability = AiCapability.MULTI_SUMMARY)) {
            return Result.failure(RuntimeException("端侧模型未加载"))
        }
        return llm.generateWithTimeout(
            systemPrompt = "资讯摘要助手。${NO_THINK}",
            userPrompt = userPrompt,
            prefixCacheKey = PREFIX_CACHE_KEY_SUMMARY,
            maxNewTokens = 160
        )
    }

    suspend fun generateDailyClosingOnly(existingSummary: String): Result<SummaryGeneration> =
        generateDailyClosingOnlyText(existingSummary = existingSummary).map { SummaryGeneration(it) }

    private suspend fun generateFavoriteSummaryText(
        items: List<FeedItem>,
        keywords: List<String> = emptyList(),
        themeConstraintTags: List<String> = emptyList(),
        apiKey: String? = null,
        existingSummaries: Map<String, FavoriteAutoSummaryEntry> = emptyMap(),
        taskIdOverride: String? = null,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("MultiSummaryRunner.generateFavoriteSummary") {
        AiTaskLatencyTracker.recordTaskStart(AiTaskLatencyTracker.LABEL_FAVORITE_SUMMARY)
        if (llm.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val choice = rt.engineAccess.dataStore.modelChoiceMultiSummary.first()
        val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
        if (useOnDevice) {
            val fl = llm.resolveForcedLevel(AiCapability.MULTI_SUMMARY)
            if (!llm.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.FAVORITE_SUMMARY,
                    forcedLevel = fl,
                    capability = AiCapability.MULTI_SUMMARY,
                )
            ) {
                return Result.failure(RuntimeException("端侧模型加载失败，请确认已部署并重试"))
            }
            llm.setDraftLengthForTaskType(TaskType.FAVORITE_SUMMARY)
            llm.configureThinkingForTaskType(TaskType.FAVORITE_SUMMARY)
        }
        if (!useOnDevice) {
            return llm.reportCloudTask(
                "收藏摘要",
                cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.MULTI_SUMMARY),
                taskIdOverride = taskIdOverride,
            ) {
                llm.invokeCloudLlmForCapability(
                    capability = AiCapability.MULTI_SUMMARY,
                    systemPrompt = favoriteAggregateCloudSystemPrompt(),
                    userPrompt = favoriteAggregateCloudUserPrompt(items, keywords, themeConstraintTags, existingSummaries),
                    maxTokens = 1024,
                    output = CloudLlmOutput.TEXT,
                    temperature = 0.6f,
                )
            }.map { validateAiSummaryOutput(it, SummaryGuardKind.FAVORITE) }
        }
        val headlines = MultiSummarySourceFormatter.formatFavoriteSummarySource(items, existingSummaries)
        val topicInstruction = when {
            keywords.isNotEmpty() && themeConstraintTags.isNotEmpty() -> "必须围绕用户主题「${keywords.joinToString("、")}」并参考标签「${themeConstraintTags.joinToString("、")}」进行分析，输出须紧扣下列收藏资讯内容。\n\n"
            keywords.isNotEmpty() -> "必须围绕用户主题「${keywords.joinToString("、")}」进行分析，输出须紧扣下列收藏资讯内容。\n\n"
            themeConstraintTags.isNotEmpty() -> "参考标签「${themeConstraintTags.joinToString("、")}」侧重内容，输出须基于下列收藏资讯。\n\n"
            else -> "输出须严格基于下列收藏资讯内容提炼，不要泛化。\n\n"
        }
        val topicHeader = if (keywords.isNotEmpty()) keywords.joinToString("、") else "主题/关键词"
        val charInstruction = MultiSummaryLimits.PROMPT_CHAR_INSTRUCTION
        val systemPrompt = "资讯分析助手。只根据用户提供的收藏资讯列表和主题提炼发展轨迹与行业分析，输出必须紧扣这些资讯内容。段首【主题/关键词】，段内分点 • 或 -。${charInstruction}${NO_THINK}"

        val summaryPrefixKey = PREFIX_CACHE_KEY_SUMMARY
        var result = generateChunkedSummary(
            fullInput = headlines,
            systemPrompt = systemPrompt,
            chunkUserPromptTemplate = { chunk ->
                """${topicInstruction}收藏资讯：
$chunk

段首第一行仅【$topicHeader】；从第二行起提取发展轨迹与行业分析，每点 • 或 -。正文不要写总结或未来展望。"""
            },
            mergeUserPromptTemplate = { partialSummaries ->
                """合并去重，按时间线整理，突出趋势变化；段首保留【$topicHeader】；不要输出「总结：」或「未来展望：」段。

局部摘要：
$partialSummaries"""
            },
            prefixCacheKey = summaryPrefixKey,
            reduceMaxNewTokens = REDUCE_MAX_NEW_TOKENS_FAVORITE,
            summaryGuardKind = SummaryGuardKind.FAVORITE,
            freeformSummaryGreedyDecode = true,
        )
        if (result.isFailure && rt.engineAccess.engine.isLoaded()) {
            Log.w(TAG, "generateFavoriteSummary: first attempt failed, unloading and retrying with CPU")
            llm.safeUnloadForRetry(forceUnload = true)
            try {
                if (llm.ensureEngineLoadedForCpuParseRetry(AiCapability.MULTI_SUMMARY, TaskType.FAVORITE_SUMMARY)) {
                    llm.configureThinkingForTaskType(TaskType.FAVORITE_SUMMARY)
                    result = generateChunkedSummary(
                        fullInput = headlines,
                        systemPrompt = systemPrompt,
                        chunkUserPromptTemplate = { chunk ->
                            """${topicInstruction}收藏资讯：
$chunk

段首第一行仅【$topicHeader】；从第二行起提取发展轨迹与行业分析，每点 • 或 -。正文不要写总结或未来展望。"""
                        },
                        mergeUserPromptTemplate = { partialSummaries ->
                            """合并去重，按时间线整理，突出趋势变化；段首保留【$topicHeader】；不要输出「总结：」或「未来展望：」段。

局部摘要：
$partialSummaries"""
                        },
                        prefixCacheKey = summaryPrefixKey,
                        reduceMaxNewTokens = REDUCE_MAX_NEW_TOKENS_FAVORITE,
                        summaryGuardKind = SummaryGuardKind.FAVORITE,
                        freeformSummaryGreedyDecode = true,
                    )
                }
            } finally { }
        }
        return result.map { validateAiSummaryOutput(it, SummaryGuardKind.FAVORITE) }
    }

    suspend fun generateFavoriteSummary(
        items: List<FeedItem>,
        keywords: List<String> = emptyList(),
        themeConstraintTags: List<String> = emptyList(),
        apiKey: String? = null,
        existingSummaries: Map<String, FavoriteAutoSummaryEntry> = emptyMap(),
        taskIdOverride: String? = null,
    ): Result<SummaryGeneration> =
        generateFavoriteSummaryText(items = items, keywords = keywords, themeConstraintTags = themeConstraintTags, apiKey = apiKey, existingSummaries = existingSummaries, taskIdOverride = taskIdOverride).map { SummaryGeneration(it) }

    private fun dailyCloudSystemPrompt(): String =
        "你是资讯摘要助手。按领域分段输出：每段第一行仅能为【分类名】（全角中括号），禁止在该行及段首使用•、·、-；段内要点每行以•或-开头。涵盖时政、财经、科技、文化等各领域。每日简报须基于提供的全部文章卡片综合提炼，覆盖主要领域与要点。"

    private fun dailyCloudUserPrompt(
        items: List<FeedItem>,
        keywords: List<String>,
        themeConstraintTags: List<String>,
    ): String {
        val cardLines = MultiSummarySourceFormatter.formatTitleDescription(items)
        val topicPart = if (keywords.isNotEmpty()) "请围绕以下主题进行摘要：${keywords.joinToString("、")}。\n\n" else ""
        val themePart = if (themeConstraintTags.isNotEmpty()) "可参考以下标签侧重内容：${themeConstraintTags.joinToString("、")}。\n\n" else ""
        val charLimit = MultiSummaryLimits.PROMPT_CHAR_INSTRUCTION
        return """你是一位资讯编辑。以下是指定日期内多源渠道汇总的文章卡片内容（标题、来源、摘要），请基于全部列表内容生成简报。${topicPart}${themePart}请用简洁的中文生成每日简报，${charLimit}
要求：
1. 按行业或领域分类展示：每个分类单独一段；段首第一行仅写主题/话题标题，且必须用全角中括号包裹，如【商业与政策】【科技】。该行禁止出现 •、·、- 等列表符号，也不得写成「·【…】」等形式。
2. 从段内第二行起再列举该分类要点，每行前加 • 或 -。
3. 不要列举原始标题，用概括性要点呈现，突出重要事件和趋势；需覆盖上述卡片中的主要资讯，不要遗漏重要领域。不限于科技领域，涵盖各领域重要资讯。
4. 文末另起一段，以「总结：」开头，写一句每日简报的一句话总结（可逗号分句）。

文章卡片内容：
$cardLines

请直接输出摘要内容，格式示例：
【商业与政策】
• 要点一
【科技】
• 要点二
总结：一句话总结。"""
    }

    private fun weeklyCloudSystemPrompt(): String =
        "你是资讯摘要助手。按领域分段输出：每段第一行仅能为【分类名】（全角中括号），禁止在该行及段首使用•、·、-；段内要点每行以•或-开头。涵盖时政、财经、科技、文化等各领域。"

    private fun weeklyCloudUserPrompt(
        items: List<FeedItem>,
        keywords: List<String>,
        themeConstraintTags: List<String>,
    ): String {
        val cardLines = MultiSummarySourceFormatter.formatTitleDescription(items)
        val topicPart = if (keywords.isNotEmpty()) "请围绕以下主题进行概览：${keywords.joinToString("、")}。\n\n" else ""
        val themePart = if (themeConstraintTags.isNotEmpty()) "可参考以下标签侧重内容：${themeConstraintTags.joinToString("、")}。\n\n" else ""
        val charLimit = MultiSummaryLimits.PROMPT_CHAR_INSTRUCTION
        return """你是一位资讯编辑。以下是最近 7 天多源渠道汇总的文章卡片内容（标题、来源、摘要）。${topicPart}${themePart}请用简洁的中文生成 7 天档案概览，${charLimit}
要求：
1. 按行业或领域分类展示：每个分类单独一段；段首第一行仅写主题/话题标题，且必须用全角中括号包裹，如【商业与政策】【科技】。该行禁止出现 •、·、- 等列表符号，也不得写成「·【…】」等形式。
2. 从段内第二行起再列举该分类要点，每行前加 • 或 -；同分类内若存在相同公司或同一事件，可按 7 天内发展做档案式描述。
3. 不要列举原始标题，用概括性要点呈现，突出重要事件、趋势和变化。不限于科技领域，涵盖各领域重要资讯。
4. 正文仅输出【领域】与档案要点，不要在正文末尾写「总结：」或「未来展望：」（结尾段由后续步骤补全）。

文章卡片内容：
$cardLines

请直接输出概览内容，格式示例：
【商业与政策】
• 要点或档案描述
【科技】
• 要点"""
    }

    private fun favoriteAggregateCloudSystemPrompt(): String =
        "你是资讯分析助手。你只根据用户提供的收藏资讯列表和主题/关键词，提炼发展轨迹与行业分析，输出必须紧扣这些资讯内容。段首【主题/关键词】，段内分点列举，每行以 • 或 - 开头。"

    private fun favoriteAggregateCloudUserPrompt(
        items: List<FeedItem>,
        keywords: List<String>,
        themeConstraintTags: List<String>,
        existingSummaries: Map<String, FavoriteAutoSummaryEntry>,
    ): String {
        val headlines = MultiSummarySourceFormatter.formatFavoriteSummarySource(items, existingSummaries)
        val topicPart = if (keywords.isNotEmpty()) "必须围绕用户给出的主题/关键词进行分析：${keywords.joinToString("、")}。\n\n" else ""
        val themePart = if (themeConstraintTags.isNotEmpty()) "可参考以下标签侧重内容：${themeConstraintTags.joinToString("、")}。\n\n" else ""
        val topicHeader = if (keywords.isNotEmpty()) keywords.joinToString("、") else "主题/关键词"
        val charLimit = MultiSummaryLimits.PROMPT_CHAR_INSTRUCTION
        return """你是一位资讯分析编辑。以下是用户收藏的资讯列表（含标题与内容摘要）。${topicPart}${themePart}请严格基于上述收藏资讯的内容和时间线，用简洁的中文生成与这些资讯直接相关的发展轨迹要点与行业分析，${charLimit}
要求：
1. 段首第一行仅写【$topicHeader】（全角中括号包裹主题/关键词）。
2. 从第二行起分点列举发展轨迹与行业分析（每点前加 • 或 -）。
3. 发展轨迹和行业分析必须来源于下列资讯本身，并体现用户指定的主题/关键词；不要输出与所列资讯无关的泛化内容。
4. 正文不要在末尾写「总结：」或「未来展望：」（结尾段由后续步骤补全）。

收藏资讯：
$headlines

请直接输出摘要内容，格式示例：
【$topicHeader】
• 发展轨迹要点
• 行业分析要点"""
    }

    private fun articleCloudSystemPrompt(): String =
        "你是资讯摘要助手，用简洁专业的中文概括文章要点，输出格式为分点列举，每行一个要点，以 • 或 - 开头。"

    private fun articleCloudUserPrompt(articlePlainText: String): String = """你是一位资讯编辑。以下是文章正文内容。请用简洁的中文生成文章内容摘要，200字以内，分点列举（每点前加 • 或 -），突出核心要点。

文章正文：
${articlePlainText.take(8000)}

请直接输出摘要内容，格式示例：
• 要点一
• 要点二"""

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

/** 摘要生成结果：正文 + 生成时的提示词版本（只记录，不参与缓存命中）。 */
data class SummaryGeneration(
    val text: String,
    val promptVersion: Int = MultiSummaryRunner.PROMPT_VERSION,
)
