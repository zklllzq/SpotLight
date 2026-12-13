package com.xmankevin.lightspot.data.llm.favoritesummary
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.article.FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS
import com.xmankevin.lightspot.data.insight.article.FAVORITE_ONE_LINE_SUMMARY_MIN_CHARS
import com.xmankevin.lightspot.data.insight.favorite.FavoriteOneLineBatchInput
import com.xmankevin.lightspot.data.insight.favorite.buildFavoriteHiddenTagsExclusionHint
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnNative
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.FAVORITE_ONE_LINE_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
import com.xmankevin.lightspot.data.llm.policy.ForcedBackendStrictLoadPolicy
import com.xmankevin.lightspot.data.llm.engine.autoClearMmapIfGarbage
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.prepareNpuSessionBeforeStructuredGenerate
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.engine.safeUnloadForRetry
import com.xmankevin.lightspot.data.llm.getInferenceTaskId
class FavoriteSummaryRunner(
    private val llm: LlmTaskRouter,
) {
    private val rt get() = AiRunnerGraph.require()
    suspend fun loadFavoriteHiddenTags(): Set<String> =
        withContext(Dispatchers.IO) { rt.topicClassificationDataStore.getHiddenTags() }

    private fun buildFavoriteOneLineUserPrompt(
        title: String,
        finalInput: String,
        insightContext: String?,
        hiddenTags: Set<String> = emptySet(),
    ): String {
        val insightBlock = insightContext?.takeIf { it.isNotBlank() }?.let { "$it\n\n" }.orEmpty()
        val hiddenHint = buildFavoriteHiddenTagsExclusionHint(hiddenTags)
        val hiddenBlock = if (hiddenHint.isNotBlank()) "$hiddenHint\n\n" else ""
        return """${insightBlock}${hiddenBlock}标题：$title
内容：$finalInput

请只抽取关键信息，生成总结（目标${FAVORITE_ONE_LINE_SUMMARY_MIN_CHARS}–${FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS}字）和最多10个标签（2-8字）。摘要禁止仅复述或微调标题，须体现正文信息增量。禁止在摘要里输出字数统计。
严格输出单个 JSON 对象，格式固定为：{"摘要":"...","标签":["...","..."]}"""
    }

    /** 已有 AI 速览一句话时仅抽标签，降低 token；失败时由调用方回退完整「一句话+标签」。 */
    private fun buildFavoriteTagsOnlyUserPrompt(
        title: String,
        finalInput: String,
        fixedSummary: String,
        insightContext: String?,
        hiddenTags: Set<String> = emptySet(),
    ): String {
        val safeSummary = fixedSummary.replace("\r\n", "\n").replace("\n", " ").trim()
        val insightBlock = insightContext?.takeIf { it.isNotBlank() }?.let { "$it\n\n" }.orEmpty()
        val hiddenHint = buildFavoriteHiddenTagsExclusionHint(hiddenTags)
        val hiddenBlock = if (hiddenHint.isNotBlank()) "$hiddenHint\n\n" else ""
        return """${insightBlock}${hiddenBlock}收藏一句话总结已固定为以下「速览结论」（长度与速览一致，不必压缩为${FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS}字内），请勿改写：
「$safeSummary」

请仅根据标题与正文摘要，生成最多 10 个简短标签（以中文短语为主；必要处可用英文专有名词，每个标签约 2–24 个字符），与文章主题相关，按相关性从高到低排序。
严格输出单个 JSON 对象，格式固定为：{"标签":["...","..."]}

标题：$title
内容：$finalInput"""
    }

    suspend fun appendTagsOnlyReuseExecutionLog(tagsCount: Int): Unit {
        val taskId = coroutineContext.getInferenceTaskId() ?: return
        InferenceTaskExecutionLogCapture.append(
            taskId,
            Log.INFO,
            TAG,
            "success_mode=tags_only_reuse source=ai_insight tags=$tagsCount pipeline=速览结论复用·仅生成标签",
        )
    }

    suspend fun tryGenerateFavoriteTagsOnlyAfterInsight(
        title: String,
        descriptionOrContent: String,
        fixedSummary: String,
        apiKey: String?,
        articleLink: String?,
        insightContext: String?,
        useOnDevice: Boolean,
        forcedLevel: Int
    ): Result<Pair<String, List<String>>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteSummaryRunner.tryGenerateFavoriteTagsOnlyAfterInsight") {
        val hiddenTags = loadFavoriteHiddenTags()
        if (!useOnDevice) {
            return llm.reportCloudTask(
                "收藏标签（速览复用）",
                articleTitle = title,
                articleLink = articleLink,
                cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.FAVORITE_SUMMARY),
            ) {
                for (emptyAttempt in 0..2) {
                    if (emptyAttempt > 0) {
                        Log.i(TAG, "tryGenerateFavoriteTagsOnlyAfterInsight(cloud): retry $emptyAttempt/2")
                    }
                    val raw = llm.invokeCloudLlmForCapability(
                        capability = AiCapability.FAVORITE_SUMMARY,
                        systemPrompt = CLOUD_TAGS_ONLY_SYSTEM,
                        userPrompt = cloudTagsOnlyUserPrompt(title, descriptionOrContent, fixedSummary, insightContext, hiddenTags),
                        maxTokens = 384,
                        articleLink = articleLink,
                        output = CloudLlmOutput.JSON,
                        temperature = 0.4f,
                        jsonRetryCap = 576,
                    )
                    if (raw.isFailure) {
                        if (emptyAttempt == 2) {
                            return@reportCloudTask Result.failure(
                                raw.exceptionOrNull() ?: RuntimeException("云端失败"),
                            )
                        }
                        continue
                    }
                    val tags = parseCloudFavoriteTagsOnly(raw.getOrThrow(), hiddenTags)
                    if (tags.isSuccess) {
                        val list = tags.getOrThrow()
                        if (list.isNotEmpty()) {
                            appendTagsOnlyReuseExecutionLog(list.size)
                            return@reportCloudTask Result.success(fixedSummary to list)
                        }
                    }
                    if (emptyAttempt == 2) return@reportCloudTask Result.failure(RuntimeException("生成内容为空"))
                }
                Result.failure(RuntimeException("生成内容为空"))
            }
        }
        if (!llm.ensureEngineLoaded(
                ModelSlot.SUMMARY,
                includeDraft = false,
                taskType = TaskType.FAVORITE_TAGS,
                forcedLevel = forcedLevel,
                capability = AiCapability.FAVORITE_SUMMARY,
            )
        ) {
            return Result.failure(RuntimeException("端侧模型加载失败，请确认已部署并重试"))
        }
        coroutineContext.getInferenceTaskId()?.let { taskId ->
            llm.reportModelPipelineForTask(taskId)
        }
        val input = capFavoriteStylePromptBody(descriptionOrContent)
        val userPrompt = buildFavoriteTagsOnlyUserPrompt(title, input, fixedSummary, insightContext, hiddenTags)
        val systemPrompt =
            "你是结构化信息抽取助手。只能输出一个 JSON 对象，首字符必须是{，末字符必须是}。禁止 markdown、禁止解释、禁止额外文本。字段仅允许 标签(字符串数组，最多10项)。${NO_THINK}"
        // 与云端 0..2 重试对齐：端侧 tags-only 仅一次时，会话残留或首包截断易导致解析失败后再走「全量 summary+tags」，
        // 徒增一轮大 prompt 与 emptyAttempt。此处最多 2 次：每次均 resetSession（见 llm.prepareNpuSessionBeforeStructuredGenerate）。
        for (attempt in 0..1) {
            if (attempt > 0) {
                Log.i(TAG, "tryGenerateFavoriteTagsOnlyAfterInsight(on-device): retry $attempt/1 after tags-only failure")
                llm.reportPhase("生成中（速览标签重试）")
            } else {
                llm.reportPhase("生成中")
            }
            llm.setDraftLengthForTaskType(TaskType.FAVORITE_TAGS)
            llm.configureThinkingForTaskType(TaskType.FAVORITE_TAGS)
            llm.prepareNpuSessionBeforeStructuredGenerate()
            val rawResult =
                llm.generateWithTimeout(systemPrompt, userPrompt, maxNewTokens = 192, structuredJsonDecode = true)
            if (rawResult.isFailure) {
                if (attempt == 1) return Result.failure(rawResult.exceptionOrNull()!!)
                Log.w(
                    TAG,
                    "tryGenerateFavoriteTagsOnlyAfterInsight(on-device): generate failed attempt=$attempt, " +
                        "${rawResult.exceptionOrNull()?.message}",
                )
                continue
            }
            val raw = rawResult.getOrThrow()
            val parsed = parseFavoriteTagsOnlyResult(raw, hiddenTags)
            if (parsed.isSuccess) {
                val tags = parsed.getOrThrow()
                if (tags.isNotEmpty()) {
                    appendTagsOnlyReuseExecutionLog(tags.size)
                    return Result.success(fixedSummary to tags)
                }
            }
            if (BuildConfig.DEBUG) {
                Log.w(
                    TAG,
                    "tryGenerateFavoriteTagsOnlyAfterInsight(on-device): parse/tags empty attempt=$attempt, " +
                        "rawSnippet=${raw.take(400)}",
                )
            }
        }
        return Result.failure(RuntimeException("端侧标签解析失败"))
    }

    /**
     * @param prefilledOneLineSummary 若已有 AI 速览可用结论，直接作为一句话总结，仅向模型请求标签（省推理）。
     * @param articleTitle 任务展示与复述检查用的原始标题；PDF 不将 RSS 标题送入模型。
     */
    suspend fun generateFavoriteOneLineSummaryAndTags(
        title: String,
        descriptionOrContent: String,
        apiKey: String? = null,
        articleLink: String? = null,
        insightContext: String? = null,
        prefilledOneLineSummary: String? = null,
        articleTitle: String = title,
    ): Result<Pair<String, List<String>>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteSummaryRunner.generateFavoriteOneLineSummaryAndTags") {
        if (llm.isCapabilityDisabled(AiCapability.FAVORITE_SUMMARY)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val choice = rt.engineAccess.dataStore.modelChoiceFavoriteSummary.first()
        val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
        val fl = llm.resolveForcedLevel(AiCapability.FAVORITE_SUMMARY)
        val hiddenTags = loadFavoriteHiddenTags()
        val prefilled = prefilledOneLineSummary?.trim()?.takeIf { it.isNotBlank() }
        if (prefilled != null) {
            val tagsOnly = tryGenerateFavoriteTagsOnlyAfterInsight(
                title = title,
                descriptionOrContent = descriptionOrContent,
                fixedSummary = prefilled,
                apiKey = apiKey,
                articleLink = articleLink,
                insightContext = insightContext,
                useOnDevice = useOnDevice,
                forcedLevel = fl
            )
            if (tagsOnly.isSuccess) {
                Log.i(TAG, "generateFavoriteOneLineSummaryAndTags: success_mode=tags_only_reuse")
                return tagsOnly
            }
            Log.i(TAG, "generateFavoriteOneLineSummaryAndTags: tags-only (insight reuse) failed, falling back to full summary+tags")
        }
        if (useOnDevice) {
            // 尽早刷新 phase：冷启动 load 可能数十秒，须在已 taskStarted 的上下文中可见
            llm.reportPhase("加载模型中")
            if (!llm.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.FAVORITE_TAGS,
                    forcedLevel = fl,
                    capability = AiCapability.FAVORITE_SUMMARY,
                )
            ) {
                return if (prefilled != null) {
                    favoriteNoTagsWithPrefilledFailure()
                } else {
                    Result.failure(RuntimeException("端侧模型加载失败，请确认已部署并重试"))
                }
            }
            llm.setDraftLengthForTaskType(TaskType.FAVORITE_TAGS)
            llm.configureThinkingForTaskType(TaskType.FAVORITE_TAGS)
            llm.prepareNpuSessionBeforeStructuredGenerate()
        }
        if (!useOnDevice) {
            return llm.reportCloudTask(
                "收藏一句话+标签",
                articleTitle = articleTitle,
                articleLink = articleLink,
                cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.FAVORITE_SUMMARY),
            ) {
                for (emptyAttempt in 0..2) {
                    if (emptyAttempt > 0) {
                        Log.i(TAG, "generateFavoriteOneLineSummaryAndTags(cloud): empty content, retry $emptyAttempt/2")
                    }
                    val raw = llm.invokeCloudLlmForCapability(
                        capability = AiCapability.FAVORITE_SUMMARY,
                        systemPrompt = CLOUD_ONE_LINE_SYSTEM,
                        userPrompt = cloudOneLineUserPrompt(title, descriptionOrContent, insightContext, hiddenTags),
                        maxTokens = 384,
                        articleLink = articleLink,
                        output = CloudLlmOutput.JSON,
                        temperature = 0.4f,
                        jsonRetryCap = 576,
                    )
                    if (raw.isFailure) {
                        return@reportCloudTask if (prefilled != null) {
                            favoriteNoTagsWithPrefilledFailure()
                        } else {
                            raw.map { _ -> "" to emptyList() }
                        }
                    }
                    val parsed = parseCloudFavoriteOneLine(raw.getOrThrow(), articleTitle, hiddenTags)
                    if (parsed.isSuccess) {
                        val (summary, tags) = parsed.getOrThrow()
                        if (summary.isNotBlank() || tags.isNotEmpty()) {
                            val merged = favoritePairWithPrefilledInsightSummary(prefilled, summary to tags)
                            Log.i(
                                TAG,
                                "generateFavoriteOneLineSummaryAndTags: success_mode=${if (prefilled != null) "full_with_prefilled" else "full_summary_tags"} tags=${merged.second.size}"
                            )
                            return@reportCloudTask Result.success(merged)
                        }
                    }
                    if (emptyAttempt == 2) {
                        return@reportCloudTask if (prefilled != null) {
                            favoriteNoTagsWithPrefilledFailure()
                        } else {
                            Result.failure(RuntimeException("生成内容为空"))
                        }
                    }
                }
                if (prefilled != null) favoriteNoTagsWithPrefilledFailure() else Result.failure(RuntimeException("生成内容为空"))
            }
        }
        // P2: 预清洗 URL / markdown 链接 / 常见尾注，降低模型续写原文片段的概率
        val input = capFavoriteStylePromptBody(descriptionOrContent)
        llm.reportPhase("生成中")
        val userPrompt = buildFavoriteOneLineUserPrompt(title, input, insightContext, hiddenTags)
        // key 用中文：实测端侧模型在中文语境下会把英文 key 一并中文化（吐出 {"摘要":…}），
        // 与其逼它翻译不如顺着它写，从源头减少格式跑偏。解析侧中英文 key 均接受，不影响历史输出。
        val systemPrompt = "你是结构化信息抽取助手。只能输出一个 JSON 对象，首字符必须是{，末字符必须是}。禁止 markdown、禁止解释、禁止额外文本。字段仅允许 摘要(字符串) 与 标签(字符串数组，最多10项)。${NO_THINK}"
        var parseFailed = false
        var lastRawWhenParseFailed = ""
        for (emptyAttempt in 0..2) {
            if (emptyAttempt > 0) {
                Log.i(TAG, "generateFavoriteOneLineSummaryAndTags: empty content, retry $emptyAttempt/2")
                llm.reportPhase("生成中（重试 $emptyAttempt/2）")
            }
            val rawResult = llm.generateWithTimeout(systemPrompt, userPrompt, maxNewTokens = FAVORITE_ONE_LINE_MAX_NEW_TOKENS, structuredJsonDecode = true)
            if (rawResult.isFailure) {
                return if (prefilled != null) {
                    favoriteNoTagsWithPrefilledFailure()
                } else {
                    Result.failure(rawResult.exceptionOrNull()!!)
                }
            }
            val raw = rawResult.getOrThrow()
            val firstParse = parseFavoriteOneLineResult(raw, hiddenTags)
            if (!firstParse.isSuccess) {
                parseFailed = true
                lastRawWhenParseFailed = raw
                break
            }
            val treated = treatFavoriteOneLineParseSuccess(prefilled, firstParse)
            if (treated.isSuccess) {
                Log.i(
                    TAG,
                    "generateFavoriteOneLineSummaryAndTags: success_mode=${if (prefilled != null) "full_fallback_with_prefilled" else "full_summary_tags"}"
                )
                return treated
            }
            // 空 tags（treatFavoriteOneLineParseSuccess 中的新增兜底）属于「JSON 看似完整但语义不完整」，
            // 同后端再重试大概率还是一样的输出；直接升级到 parseFailed 路径，让后续 unload+reload + CPU
            // 兜底接管，避免用户看到「静默存空」的第 3 次收藏任务。
            val treatedMsg = treated.exceptionOrNull()?.message.orEmpty()
            if (treatedMsg.contains("标签为空")) {
                parseFailed = true
                lastRawWhenParseFailed = raw
                break
            }
            if (emptyAttempt == 2) {
                return if (prefilled != null) {
                    favoriteNoTagsWithPrefilledFailure()
                } else {
                    Result.failure(RuntimeException("生成内容为空"))
                }
            }
        }

        if (!parseFailed) {
            return if (prefilled != null) {
                favoriteNoTagsWithPrefilledFailure()
            } else {
                Result.failure(RuntimeException("生成内容为空"))
            }
        }

        // 首次解析失败后的恢复链：短输出/非 JSON → 重试与 CPU 回退；仅构图损坏/JNI 垃圾才清 mmap。
        val backend = MnnNative.getLastLoadBackend()
        val pipeline = MnnNative.getActualPipeline().ifBlank { "main" }
        llm.warnAndCaptureToDisk(
            "generateFavoriteOneLineSummaryAndTags: parse failed on first attempt, backend=$backend, pipeline=$pipeline, " +
                "inputLen=${input.length}, rawLen=${lastRawWhenParseFailed.length}, " +
                "rawSnippet=${lastRawWhenParseFailed.take(300)}"
        )
        llm.autoClearMmapIfGarbage(lastRawWhenParseFailed, ModelSlot.SUMMARY)

        val emptyShell = FavoriteEmptyShellRecoveryPolicy.isEmptyShell(lastRawWhenParseFailed)

        var retryRawResult: Result<String>?
        var cheapRetryRaw: String? = null
        // 重试 1：同会话 reset 后再生成一次。成功解析不会走进本链。空壳也走这里（最多一次），不卸载。
        if (emptyShell) {
            Log.i(
                TAG,
                "generateFavoriteOneLineSummaryAndTags: empty-shell cheap retry once (no unload, no backend change) " +
                    "max=${FavoriteEmptyShellRecoveryPolicy.MAX_CHEAP_SAME_SESSION_RETRIES}",
            )
        }
        withContext(Dispatchers.IO) { MnnNative.waitForGenerationIdle() }
        MnnNative.resetLlmSession()
        llm.reportPhase("生成中（重新生成）")
        retryRawResult = llm.generateWithTimeout(systemPrompt, userPrompt, maxNewTokens = FAVORITE_ONE_LINE_MAX_NEW_TOKENS, structuredJsonDecode = true)
        if (retryRawResult.isSuccess) {
            val retryRaw = retryRawResult.getOrThrow()
            cheapRetryRaw = retryRaw
            val retryParse = parseFavoriteOneLineResult(retryRaw, hiddenTags)
            if (retryParse.isSuccess) {
                val t = treatFavoriteOneLineParseSuccess(prefilled, retryParse)
                if (t.isSuccess) return t
            }
            llm.warnAndCaptureToDisk(
                "generateFavoriteOneLineSummaryAndTags: parse still failed after same-backend retry, " +
                    "backend=$backend, pipeline=$pipeline, rawLen=${retryRaw.length}, rawSnippet=${retryRaw.take(300)}"
            )
            llm.autoClearMmapIfGarbage(retryRaw, ModelSlot.SUMMARY)
        }

        // 重装与否看最近一次失败原文：仍是空壳才跳过；同会话已吐出非空却仍解析失败则按强制档再 load。
        val skipExpensiveReload = FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(
            lastRawWhenParseFailed,
            cheapRetryRaw,
        )
        if (skipExpensiveReload) {
            Log.i(
                TAG,
                "generateFavoriteOneLineSummaryAndTags: skip expensive reload because latest raw is still empty-shell",
            )
        } else if (emptyShell && cheapRetryRaw != null) {
            Log.i(
                TAG,
                "generateFavoriteOneLineSummaryAndTags: cheap retry produced non-empty raw, continue forced-tier reload (no backend change)",
            )
        }

        // 重试 2：按用户强制档完整 reload — 仅「最近一次仍是空壳」跳过；其它解析失败仍走。
        if (!skipExpensiveReload) {
        if (rt.engineAccess.engine.isLoaded()) {
            // 非空壳解析失败：驻留下也必须 forceUnload，禁止仅 resetSession
            llm.safeUnloadForRetry(forceUnload = true)
        }
        try {
            if (llm.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.FAVORITE_TAGS,
                    forcedLevel = fl,
                    capability = AiCapability.FAVORITE_SUMMARY,
                )
            ) {
                llm.configureThinkingForTaskType(TaskType.FAVORITE_TAGS)
                llm.prepareNpuSessionBeforeStructuredGenerate()
                llm.reportPhase("生成中（重新生成）")
                retryRawResult = llm.generateWithTimeout(systemPrompt, userPrompt, maxNewTokens = FAVORITE_ONE_LINE_MAX_NEW_TOKENS, structuredJsonDecode = true)
                if (retryRawResult.isSuccess) {
                    val reloadRaw = retryRawResult.getOrThrow()
                    val reloadParse = parseFavoriteOneLineResult(reloadRaw, hiddenTags)
                    if (reloadParse.isSuccess) {
                        val t = treatFavoriteOneLineParseSuccess(prefilled, reloadParse)
                        if (t.isSuccess) return t
                    }
                    val reloadBackend = MnnNative.getLastLoadBackend()
                    val reloadPipeline = MnnNative.getActualPipeline().ifBlank { "main" }
                    llm.warnAndCaptureToDisk(
                        "generateFavoriteOneLineSummaryAndTags: parse failed after forced-tier reload retry, " +
                            "backend=$reloadBackend, pipeline=$reloadPipeline, rawLen=${reloadRaw.length}, " +
                            "rawSnippet=${reloadRaw.take(300)}"
                    )
                    llm.autoClearMmapIfGarbage(reloadRaw, ModelSlot.SUMMARY)
                }
            }
        } finally { }
        } // !skipExpensiveReload

        // 重试 3：AUTO/强制 CPU 允许 CPU 兜底；强制 Hexagon/OpenCL 仅当输出是 instruction-echo/空壳
        // （占位符回声，同档必失败）才允许最后一次 CPU，避免「看似遵守强制档、实际永远失败」。
        val unusableForcedOutput = isFavoriteInstructionEchoRaw(lastRawWhenParseFailed) ||
            (cheapRetryRaw != null && isFavoriteInstructionEchoRaw(cheapRetryRaw)) ||
            FavoriteEmptyShellRecoveryPolicy.isEmptyShell(lastRawWhenParseFailed)
        val allowCpuParseRetry = ForcedBackendStrictLoadPolicy.allowsCpuParseRetry(fl) || unusableForcedOutput
        if (allowCpuParseRetry) {
            if (unusableForcedOutput && !ForcedBackendStrictLoadPolicy.allowsCpuParseRetry(fl)) {
                Log.i(
                    TAG,
                    "generateFavoriteOneLineSummaryAndTags: allow CPU once for instruction-echo/empty-shell under forced tier=$fl",
                )
            }
            if (rt.engineAccess.engine.isLoaded()) {
                llm.safeUnloadForRetry(forceUnload = true)
            }
            try {
                if (llm.ensureEngineLoadedForCpuParseRetry(AiCapability.FAVORITE_SUMMARY, TaskType.FAVORITE_TAGS)) {
                    llm.configureThinkingForTaskType(TaskType.FAVORITE_TAGS)
                    llm.reportPhase("生成中（重新生成）")
                    retryRawResult = llm.generateWithTimeout(systemPrompt, userPrompt, maxNewTokens = FAVORITE_ONE_LINE_MAX_NEW_TOKENS, structuredJsonDecode = true)
                    if (retryRawResult.isSuccess) {
                        val cpuRaw = retryRawResult.getOrThrow()
                        val cpuParse = parseFavoriteOneLineResult(cpuRaw, hiddenTags)
                        if (cpuParse.isSuccess) {
                            val t = treatFavoriteOneLineParseSuccess(prefilled, cpuParse)
                            if (t.isSuccess) return t
                        }
                        val cpuBackend = MnnNative.getLastLoadBackend()
                        val cpuPipeline = MnnNative.getActualPipeline().ifBlank { "main" }
                        llm.warnAndCaptureToDisk(
                            "generateFavoriteOneLineSummaryAndTags: parse failed after CPU fallback retry, " +
                                "backend=$cpuBackend, pipeline=$cpuPipeline, rawLen=${cpuRaw.length}, " +
                                "rawSnippet=${cpuRaw.take(300)}",
                        )
                    }
                }
            } finally { }
        } else {
            Log.i(
                TAG,
                "generateFavoriteOneLineSummaryAndTags: skip CPU parse retry because forced tier=$fl is not AUTO/CPU and output is not instruction-echo/empty-shell",
            )
        }
        return if (prefilled != null) {
            favoriteNoTagsWithPrefilledFailure()
        } else {
            Result.failure(RuntimeException("端侧解析失败"))
        }
    }

    /** 批量收藏一句话+标签：batch decode 多序列并行；失败或 speculative 模式时回退 sequential。含 [FavoriteOneLineBatchInput.prefilledSummary] 时该行仅抽标签。 */
    suspend fun generateFavoriteOneLineSummaryAndTagsBatch(
        items: List<FavoriteOneLineBatchInput>,
        apiKey: String? = null
    ): Result<List<Pair<String, List<String>>>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteSummaryRunner.generateFavoriteOneLineSummaryAndTagsBatch") {
        if (items.isEmpty()) return Result.success(emptyList())
        if (llm.isCapabilityDisabled(AiCapability.FAVORITE_SUMMARY)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        if (items.size == 1) {
            val row = items[0]
            val r = generateFavoriteOneLineSummaryAndTags(
                row.title,
                row.content,
                apiKey,
                insightContext = row.insightContext,
                prefilledOneLineSummary = row.prefilledSummary
            )
            return r.map { listOf(it) }
        }
        val fl = llm.resolveForcedLevel(AiCapability.FAVORITE_SUMMARY)
        val hiddenTags = loadFavoriteHiddenTags()
        if (!llm.ensureEngineLoaded(
                ModelSlot.SUMMARY,
                includeDraft = false,
                taskType = TaskType.FAVORITE_TAGS,
                forcedLevel = fl,
                capability = AiCapability.FAVORITE_SUMMARY,
            )
        ) {
            return Result.failure(RuntimeException("端侧模型加载失败"))
        }
        llm.setDraftLengthForTaskType(TaskType.FAVORITE_TAGS)
        llm.configureThinkingForTaskType(TaskType.FAVORITE_TAGS)
        llm.reportPhase("生成中")
        val systemPromptFull =
            "你是结构化信息抽取助手。只能输出一个 JSON 对象，首字符必须是{，末字符必须是}。禁止 markdown、禁止解释、禁止额外文本。字段仅允许 summary(string) 与 tags(string array，最多10项)。${NO_THINK}"
        val systemPromptTagsOnly =
            "你是结构化信息抽取助手。只能输出一个 JSON 对象，首字符必须是{，末字符必须是}。禁止 markdown、禁止解释、禁止额外文本。字段仅允许 tags(string array，最多10项)。${NO_THINK}"
        val pairs = items.map { row ->
            val prefilled = row.prefilledSummary?.trim()?.takeIf { it.isNotBlank() }
            if (prefilled != null) {
                val input = capFavoriteStylePromptBody(row.content)
                val userPrompt = buildFavoriteTagsOnlyUserPrompt(row.title, input, prefilled, row.insightContext, hiddenTags)
                systemPromptTagsOnly to userPrompt
            } else {
                val input = capFavoriteStylePromptBody(row.content)
                val userPrompt = buildFavoriteOneLineUserPrompt(row.title, input, row.insightContext, hiddenTags)
                systemPromptFull to userPrompt
            }
        }
        val rawList = rt.engineAccess.engine.generateBatch(pairs)
        if (rawList == null) {
            val results = mutableListOf<Pair<String, List<String>>>()
            for (row in items) {
                val r = generateFavoriteOneLineSummaryAndTags(
                    row.title,
                    row.content,
                    apiKey,
                    insightContext = row.insightContext,
                    prefilledOneLineSummary = row.prefilledSummary
                )
                results.add(r.getOrElse { row.title to emptyList() })
            }
            return Result.success(results)
        }
        val results = rawList.mapIndexed { index, raw ->
            val row = items[index]
            val prefilled = row.prefilledSummary?.trim()?.takeIf { it.isNotBlank() }
            if (prefilled != null) {
                parseFavoriteTagsOnlyResult(raw, hiddenTags).map { tags -> prefilled to tags }
            } else {
                parseFavoriteOneLineResult(raw, hiddenTags)
            }
        }
        val list: List<Pair<String, List<String>>> = results.mapIndexed { index, r ->
            r.getOrElse {
                val row = items.getOrNull(index)
                if (row != null) {
                    generateFavoriteOneLineSummaryAndTags(
                        row.title,
                        row.content,
                        apiKey,
                        insightContext = row.insightContext,
                        prefilledOneLineSummary = row.prefilledSummary
                    ).getOrElse { row.title to emptyList() }
                } else {
                    "" to emptyList()
                }
            }
        }
        return Result.success(list)
    }

    /** 解析成功但 summary 与 tags 均为空时视为失败，使队列上报 taskFailed 且调用方写入失败状态，避免「显示已完成但无结果、进入文章又重复触发」。 */
    fun treatEmptyFavoriteResultAsFailure(parse: Result<Pair<String, List<String>>>): Result<Pair<String, List<String>>> {
        val pair = parse.getOrNull() ?: return parse
        return if (pair.first.isBlank() && pair.second.isEmpty()) {
            Result.failure(RuntimeException("生成内容为空"))
        } else parse
    }

    /** 已有速览文案但模型侧未产出有效 tags 时一律失败，避免 taskCompleted + 空 tags 的假成功。 */
    fun favoriteNoTagsWithPrefilledFailure(): Result<Pair<String, List<String>>> =
        Result.failure(RuntimeException("收藏标签未生成，请重试（不再以空标签冒充成功）"))

    /**
     * 已有 AI 速览复用文案 [prefilled] 时：最终入库的 summary **必须**为速览原文，不得被收藏 summary 字数目标回写覆盖；
     * tags 仍取自模型 JSON。无 [prefilled] 时保持模型输出的 [pair]。
     */
    fun favoritePairWithPrefilledInsightSummary(
        prefilled: String?,
        pair: Pair<String, List<String>>,
    ): Pair<String, List<String>> {
        if (prefilled == null) return pair
        return prefilled to pair.second
    }

    fun treatFavoriteOneLineParseSuccess(
        prefilled: String?,
        parse: Result<Pair<String, List<String>>>,
    ): Result<Pair<String, List<String>>> {
        if (!parse.isSuccess) return parse
        val merged = favoritePairWithPrefilledInsightSummary(prefilled, parse.getOrThrow())
        if (prefilled != null && merged.second.isEmpty()) {
            Log.w(
                TAG,
                "treatFavoriteOneLineParseSuccess: prefilled summary present but tags empty after parse — " +
                    "outer generateFavoriteOneLineSummaryAndTags loop may retry before giving up",
            )
            return favoriteNoTagsWithPrefilledFailure()
        }
        // 收藏任务的 system prompt 明确要求 {summary, tags} 两个字段。tags 为空基本上是以下几种：
        //   1) 截断 / 状态污染导致输出不完整（第 2+ 次 generate 常见）
        //   2) 模型乱出 JSON 壳、字段留空
        //   3) 极少数文章真的无可提标签
        // 前两种占大头且都属于应重试的情况；第 3 种即使空 tags 也不会影响用户核心阅读。
        // 策略：prefilled 为 null 时也要求 tags 非空 —— 失败后走 generateFavoriteOneLineSummaryAndTags
        // 的既有重试链（same-backend retry → standard reload → CPU fallback），显著降低「静默存空」。
        if (merged.second.isEmpty()) {
            Log.w(TAG, "treatFavoriteOneLineParseSuccess: tags empty (prefilled=null) -> treat as parse failure for retry chain")
            return Result.failure(RuntimeException("端侧解析失败：标签为空"))
        }
        return treatEmptyFavoriteResultAsFailure(Result.success(merged))
    }

    private fun cloudOneLineUserPrompt(
        title: String,
        descriptionOrContent: String,
        insightContext: String?,
        hiddenTags: Set<String>,
    ): String {
        val input = descriptionOrContent.replace("\n", " ")
        val insightBlock = insightContext?.takeIf { it.isNotBlank() }?.let { "$it\n\n" }.orEmpty()
        val hiddenHint = buildFavoriteHiddenTagsExclusionHint(hiddenTags)
        val hiddenBlock = if (hiddenHint.isNotBlank()) "$hiddenHint\n\n" else ""
        return """${insightBlock}${hiddenBlock}根据以下文章标题和内容，生成一条中文总结（目标${FAVORITE_ONE_LINE_SUMMARY_MIN_CHARS}–${FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS}字）以及最多 10 个简短标签（每个标签 2–8 字，禁止含 /）。
请严格只输出一个 JSON 对象，不要其他文字。格式：{"summary":"总结内容","tags":["标签1","标签2",...]}
标签数量不超过 10 个，summary 和 tags 均为中文。summary 禁止仅复述或微调标题，须体现正文或与参考信息一致的信息增量。标签按与文章内容相关性从大到小排序，最相关的排在最前。

标题：$title
内容摘要：$input"""
    }

    private fun cloudTagsOnlyUserPrompt(
        title: String,
        descriptionOrContent: String,
        fixedSummary: String,
        insightContext: String?,
        hiddenTags: Set<String>,
    ): String {
        val input = descriptionOrContent.replace("\n", " ")
        val fixed = fixedSummary.replace("\r\n", "\n").replace("\n", " ").trim()
        val insightBlock = insightContext?.takeIf { it.isNotBlank() }?.let { "$it\n\n" }.orEmpty()
        val hiddenHint = buildFavoriteHiddenTagsExclusionHint(hiddenTags)
        val hiddenBlock = if (hiddenHint.isNotBlank()) "$hiddenHint\n\n" else ""
        return """${insightBlock}${hiddenBlock}收藏一句话总结已固定为以下「速览结论」（目标≤${FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS}字，与 AI 速览 narrativeBody 一致），请勿改写或重新生成 summary，仅根据标题与正文摘要输出标签。

速览结论（固定）：$fixed

请输出最多 10 个简短标签（以中文短语为主；必要处可用英文专有名词，每个标签约 2–24 个字符），与文章主题相关，按相关性从高到低排序。
请严格只输出一个 JSON 对象，不要其他文字。格式：{"tags":["标签1","标签2",...]}

标题：$title
内容摘要：$input"""
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 3

        private const val CLOUD_ONE_LINE_SYSTEM =
            "你只输出一个合法的 JSON 对象，包含 summary 和 tags 两个字段。summary 为字符串，tags 为字符串数组，最多 10 个元素。不要 markdown 代码块，不要解释。"
        private const val CLOUD_TAGS_ONLY_SYSTEM =
            "你只输出一个合法的 JSON 对象，仅包含 tags 字段（字符串数组，最多 10 个元素）。不要 markdown 代码块，不要解释。"
    }
}
