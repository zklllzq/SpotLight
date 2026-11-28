package com.xmankevin.lightspot.data.llm.translate
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnNative
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.PREFIX_CACHE_KEY_ARTICLE
import com.xmankevin.lightspot.data.llm.TRANSLATE_OUTPUT_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.llm.TRANSLATE_OUTPUT_MIN_NEW_TOKENS
import com.xmankevin.lightspot.data.llm.TRANSLATE_OUTPUT_TOKEN_DENOMINATOR
import com.xmankevin.lightspot.data.llm.TRANSLATE_OUTPUT_TOKEN_NUMERATOR
import com.xmankevin.lightspot.data.llm.TRANSLATE_TITLE_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.llm.inference.AiTaskLatencyTracker
import com.xmankevin.lightspot.data.llm.isPromptSuspectTruncation
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
import com.xmankevin.lightspot.data.llm.splitPromptTextIntoChunks
import com.xmankevin.lightspot.data.llm.engine.autoClearMmapIfGarbage
import com.xmankevin.lightspot.data.llm.engine.estimateTokenCount
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
class TranslationRunner(
    private val llm: LlmTaskRouter,
) {
    private val rt get() = AiRunnerGraph.require()
    fun maxNewTokensForTranslationPiece(text: String): Int {
        val inTok = llm.estimateTokenCount(text).coerceAtLeast(1)
        val raw = (inTok.toLong() * TRANSLATE_OUTPUT_TOKEN_NUMERATOR) / TRANSLATE_OUTPUT_TOKEN_DENOMINATOR
        return raw.toInt().coerceIn(TRANSLATE_OUTPUT_MIN_NEW_TOKENS, TRANSLATE_OUTPUT_MAX_NEW_TOKENS)
    }

    /** 标题译文远短于正文：勿复用正文片段的 min=64，否则短标题会顶满上限、mixed 采样下易灌水长串乱码。 */
    fun maxNewTokensForTitleTranslation(title: String): Int {
        val est = llm.estimateTokenCount(title).coerceAtLeast(1)
        return (est * 2 + 12).coerceIn(24, TRANSLATE_TITLE_MAX_NEW_TOKENS)
    }

    /**
     * 仅做归一化清洗，**不再注入硬编码兜底句**（如「后续一周关注…避免单日噪音误判」）。
     * 缺失的「未来展望/总结」段由上层（[SummaryCoordinator]）基于实际内容做一次短重生成补全，避免套话。
     */
    fun pairAfterSanitizePlainBodyHealthOrNull(
        accepted: Pair<String, String>,
        taskLabel: String,
        emptyAttempt: Int,
        relaxLineRepeatForLinkPlaceholderArticle: Boolean = false,
    ): Pair<String, String>? {
        val sanitized = TranslationPostProcessor.sanitizePlain(accepted.second)
        val metric = TranslationBodyHealth.evaluateUnhealthyMetric(
            sanitized,
            relaxLineRepeatForLinkPlaceholderArticle = relaxLineRepeatForLinkPlaceholderArticle,
        )
        if (metric != null) {
            TranslationFinalizeDiagnostics.logRouterEarlyHealthReject(taskLabel, emptyAttempt, metric, sanitized.length)
            return null
        }
        return accepted.first to sanitized
    }

    /**
     * HTML 译文：在 [TranslationPostProcessor.sanitizePlain] 上探测健康度（与 Helper 一致）；通过则仍返回带 HTML 的 accepted。
     */
    fun htmlPairAfterSanitizePlainBodyHealthOrNull(
        accepted: Pair<String, String>,
        taskLabel: String,
        emptyAttempt: Int,
        relaxLineRepeatForLinkPlaceholderArticle: Boolean = false,
    ): Pair<String, String>? {
        val sanitizedProbe = TranslationPostProcessor.sanitizePlain(accepted.second)
        val metric = TranslationBodyHealth.evaluateUnhealthyMetric(
            sanitizedProbe,
            relaxLineRepeatForLinkPlaceholderArticle = relaxLineRepeatForLinkPlaceholderArticle,
        )
        if (metric != null) {
            TranslationFinalizeDiagnostics.logRouterEarlyHealthReject(taskLabel, emptyAttempt, metric, sanitizedProbe.length)
            return null
        }
        return accepted
    }

    suspend fun acceptTranslatedPairOrNull(
        sourceTitle: String,
        sourceBody: String,
        translatedTitle: String,
        translatedBody: String,
        isHtmlBody: Boolean,
        taskLabel: String,
    ): Pair<String, String>? {
        val acceptedTitle = TranslationOutputGuard.isAcceptableTranslatedTitle(translatedTitle, sourceTitle)
        val acceptedBody = if (isHtmlBody) {
            TranslationOutputGuard.sanitizeAndValidateHtmlTranslation(translatedBody, sourceBody)
        } else {
            TranslationOutputGuard.sanitizeAndValidatePlainTranslation(translatedBody, sourceBody)
        }
        if (acceptedTitle && acceptedBody != null) {
            return translatedTitle.trim() to acceptedBody
        }
        val combined = "$translatedTitle\n$translatedBody"
        if (OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput(combined)) {
            llm.autoClearMmapIfGarbage(combined, ModelSlot.SUMMARY)
        }
        Log.w(
            TAG,
            "$taskLabel: translation guard rejected titleOk=$acceptedTitle bodyOk=${acceptedBody != null} html=$isHtmlBody titleLen=${translatedTitle.length} bodyLen=${translatedBody.length}"
        )
        return null
    }

    /**
     * 分段翻译：将正文拆为多个 chunk，逐段翻译后拼接。
     * 标题单独翻译（1 次调用），正文分段翻译后按顺序拼接。
     *
     * 翻译路径 **不使用 prefix cache**（传 null）：避免 load 后 warmup 与标题/正文多轮复用同一 key 时 KV 状态串扰；略增 prefill，换稳定性。
     */
    suspend fun translateChunked(
        title: String,
        body: String,
        targetLangName: String,
        systemPrompt: String,
        @Suppress("UNUSED_PARAMETER") prefixCacheKey: String? = null,
        joinTranslatedChunksWith: String = "\n\n",
        /** 正文/分段前的用户指令前缀；null 表示普通「翻译成某语言：」 */
        bodyUserPromptIntro: String? = null,
        /** 真 HTML 译文才按 HTML 截断阈值；占位符纯文本不得因此被当成 HTML。 */
        treatAsHtml: Boolean = false,
        articleLink: String? = null,
        retryFailedOnly: Boolean = false,
    ): Result<OnDeviceTranslateOutcome> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TranslationRunner.translateChunked") {
        llm.reportPhase("生成中")
        val noPrefix: String? = null
        // 显式要求保留换行/段落：之前 user prompt intro 只说「翻译成 X」，模型常把 \n\n 段间空行合并成
        // 一行，译文排版全挤成一坨。加「保留原文换行和段落结构」作为硬约束；HTML 分支由专用 intro 覆盖
        // 所以不受影响。
        // 禁止再往 prompt 塞「Q1=季度 / 不要改机构」类细则：小模型会整句抄进正文，比偶发「第N季」更糟。
        // 财季用词由 [TranslationPostProcessor.repairFiscalQuarterTerms] 落库校正。
        val plainIntro =
            "翻译成${targetLangName}，保留原文换行和段落结构，不要合并段落，不要输出 HTML 标签："
        val introForBody = (bodyUserPromptIntro ?: plainIntro).trimEnd()
        val incomingPacked = OnDeviceTranslatePackPolicy.generateUnits(
            body = body,
            treatAsHtml = treatAsHtml,
            splitOversized = { text, cap -> splitPromptTextIntoChunks(text, cap) },
        )
        val fingerprint = OnDeviceTranslateRetryPolicy.sourceFingerprint(
            title = title,
            body = body,
            isHtml = treatAsHtml,
            joinWith = joinTranslatedChunksWith,
        )
        val prior = articleLink?.let { link ->
            OnDeviceTranslateDraftStore.matchingForRetry(link, fingerprint, incomingPacked)
        }
        if (retryFailedOnly && prior == null) {
            return Result.failure(RuntimeException("没有可重试的失败段落"))
        }
        val packedUnits = prior?.sourceUnits ?: incomingPacked
        val isHtmlChunk = prior?.isHtml ?: treatAsHtml
        val joinTranslatedWith = prior?.joinWith ?: joinTranslatedChunksWith
        val glossary = prior?.glossary.orEmpty().toMutableList()
        if (prior != null && prior.sourceFingerprint != fingerprint) {
            Log.i(
                TAG,
                "translateChunked: reuse draft despite body fingerprint change " +
                    "failedGuard=${prior.failedArticleGuard} draftUnits=${prior.sourceUnits.size} " +
                    "incomingUnits=${incomingPacked.size}",
            )
        }

        // 翻译标题
        val translatedTitle: String
        if (prior != null && prior.translatedTitle.isNotBlank()) {
            translatedTitle = prior.translatedTitle
        } else {
            val titlePrompt = "$plainIntro\n$title"
            val titleCap = maxNewTokensForTitleTranslation(title)
            val titleResult = llm.generateWithTimeout(
                systemPrompt,
                titlePrompt,
                noPrefix,
                titleCap,
                translationGreedyDecode = true,
            )
            if (titleResult.isFailure) return Result.failure(titleResult.exceptionOrNull()!!)
            translatedTitle = TranslationPostProcessor.sanitizeTitle(titleResult.getOrThrow().trim())
            paceOnDeviceTranslateChunk()
        }

        // 单/多 chunk 共用：过门即落下，不过门同会话再 generate 一次，仍不过标失败。
        // 重试判定与提交判定共用 [OnDeviceTranslateUnitGate]，禁止两门分裂（曾出现 log 说 done、落库为空）。
        suspend fun translateBodyChunkWithGuard(
            chunkText: String,
            progressLabel: String,
        ): Result<String> {
            // 空白段结构保留：不送模型、不占失败格
            if (OnDeviceTranslateUnitGate.isBlankSource(chunkText)) {
                return Result.success(chunkText)
            }
            val glossaryBlock = TranslationSessionGlossary.promptBlock(glossary)
            val chunkPrompt = buildString {
                if (glossaryBlock.isNotBlank()) {
                    append(glossaryBlock).append('\n')
                }
                append(introForBody).append('\n').append(chunkText)
            }
            val pieceCap = maxNewTokensForTranslationPiece(chunkText)
            val first = llm.generateWithTimeout(
                systemPrompt,
                chunkPrompt,
                noPrefix,
                maxNewTokens = pieceCap,
                translationGreedyDecode = true,
            )
            if (first.isFailure) return first
            val firstOut = first.getOrThrow().trim()
            val firstPolished = TranslationPostProcessor.polishAgainstSource(chunkText, firstOut)
            val firstVerdict = OnDeviceTranslateUnitGate.evaluate(chunkText, firstPolished, isHtmlChunk)
            if (firstVerdict.committed) {
                Log.i(TAG, "translateChunked: $progressLabel done (maxNew=$pieceCap, outLen=${firstVerdict.text.length})")
                return Result.success(firstVerdict.text)
            }
            val genLen = InferenceTaskCoordinator.parseMnnContextMetrics(MnnNative.getLastContextJson()).genSeqLen ?: 0
            val hitCap = pieceCap > 0 && genLen >= pieceCap
            val truncationLike = hitCap && isPromptSuspectTruncation(chunkText, firstOut, isHtmlChunk)
            // 顶满且疑似截断才翻倍 cap；质量/结构/照抄/覆盖不足按原 cap 重试
            val retryCap = if (truncationLike) {
                (pieceCap * 2).coerceAtMost(TRANSLATE_OUTPUT_MAX_NEW_TOKENS).coerceAtLeast(pieceCap)
            } else {
                pieceCap
            }
            if (truncationLike) {
                Log.w(
                    TAG,
                    "translateChunked: $progressLabel suspected truncation hitCap=$hitCap " +
                        "genLen=$genLen cap=$pieceCap retryCap=$retryCap, retry without reload",
                )
                llm.reportPhase("译文截断，重试中")
            } else {
                Log.w(
                    TAG,
                    "translateChunked: $progressLabel content quality retry without reload " +
                        "reason=${firstVerdict.reason}/${firstVerdict.detail} " +
                        "outLen=${firstPolished.length} genLen=$genLen cap=$pieceCap",
                )
                llm.reportPhase("译文质量重试中")
            }
            val second = llm.generateWithTimeout(
                systemPrompt,
                chunkPrompt,
                noPrefix,
                maxNewTokens = retryCap,
                translationGreedyDecode = true,
            )
            if (second.isFailure) {
                Log.w(
                    TAG,
                    "translateChunked: $progressLabel retry generate failed, mark failed " +
                        "(firstReason=${firstVerdict.reason} outLen=${firstPolished.length})",
                )
                return Result.success("")
            }
            val secondOut = second.getOrThrow().trim()
            val secondPolished = TranslationPostProcessor.polishAgainstSource(chunkText, secondOut)
            val secondVerdict = OnDeviceTranslateUnitGate.evaluate(chunkText, secondPolished, isHtmlChunk)
            if (!secondVerdict.committed) {
                Log.w(
                    TAG,
                    "translateChunked: $progressLabel retry both unusable, mark failed " +
                        "firstLen=${firstOut.length} secondLen=${secondOut.length} " +
                        "firstReason=${firstVerdict.reason}/${firstVerdict.detail} " +
                        "secondReason=${secondVerdict.reason}/${secondVerdict.detail}",
                )
                return Result.success("")
            }
            Log.i(
                TAG,
                "translateChunked: $progressLabel retry done (firstLen=${firstOut.length}, secondLen=${secondOut.length}, picked=${secondVerdict.text.length})"
            )
            return Result.success(secondVerdict.text)
        }

        // 一段一译：packedUnits 已是块级段（超长段才再切）。坏段标失败后继续，不挡后文。
        val translatedUnits = if (prior != null && prior.sourceUnits == packedUnits && prior.destUnits.size == packedUnits.size) {
            prior.destUnits.toMutableList()
        } else {
            MutableList(packedUnits.size) { "" }
        }
        // 空白段（<p></p>、纯空白块）结构保留：直接落下原文，不占失败格、不送模型
        packedUnits.indices.forEach { i ->
            if (OnDeviceTranslateUnitGate.isBlankSource(packedUnits[i]) && translatedUnits[i].isBlank()) {
                translatedUnits[i] = packedUnits[i]
            }
        }
        val regen = if (prior != null && prior.sourceUnits == packedUnits && prior.destUnits.size == packedUnits.size) {
            OnDeviceTranslateRetryPolicy.regenerateIndicesForDraft(prior, isHtmlChunk)
        } else {
            packedUnits.indices.toList()
        }.filter { !OnDeviceTranslateUnitGate.isBlankSource(packedUnits[it]) }
        Log.i(
            TAG,
            "translateChunked: body split into ${packedUnits.size} generate units " +
                "regen=${regen.size} reused=${packedUnits.size - regen.size}",
        )

        suspend fun commitGeneratedUnit(index: Int, rawDest: String) {
            val source = packedUnits[index]
            val dest = TranslationSessionGlossary.repairSpeakerName(
                source,
                TranslationSessionGlossary.applyToDest(rawDest, glossary),
                glossary,
            )
            val verdict = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtmlChunk)
            if (verdict.committed) {
                translatedUnits[index] = verdict.text
                val grown = TranslationSessionGlossary.harvest(source, verdict.text, glossary)
                if (grown.size != glossary.size) {
                    glossary.clear()
                    glossary.addAll(grown)
                    for (j in translatedUnits.indices) {
                        val src = packedUnits[j]
                        val d = translatedUnits[j]
                        if (TranslationParagraphCommit.isCommitted(src, d, isHtmlChunk)) {
                            translatedUnits[j] = TranslationSessionGlossary.repairSpeakerName(
                                src,
                                TranslationSessionGlossary.applyToDest(d, glossary),
                                glossary,
                            )
                        }
                    }
                }
            } else {
                translatedUnits[index] = ""
            }
            persistTranslateProgress(
                feedRepository = rt.feedRepository,
                articleLink = articleLink,
                fingerprint = fingerprint,
                isHtml = isHtmlChunk,
                joinWith = joinTranslatedWith,
                translatedTitle = translatedTitle,
                sourceUnits = packedUnits,
                destUnits = translatedUnits.toList(),
                glossary = glossary.toList(),
                failedArticleGuard = TranslationParagraphCommit.isPartialSuccess(
                    packedUnits, translatedUnits, isHtmlChunk,
                ),
                stillTranslating = true,
            )
        }

        for (unitIdx in regen) {
            val source = packedUnits[unitIdx]
            val r = translateBodyChunkWithGuard(
                source,
                progressLabel = "chunk ${unitIdx + 1}/${packedUnits.size}",
            )
            if (r.isFailure) {
                val err = r.exceptionOrNull()
                if (err is CancellationException) return Result.failure(err)
                Log.w(TAG, "translateChunked: unit $unitIdx generate failed, mark and continue: ${err?.message}")
                translatedUnits[unitIdx] = ""
            } else {
                commitGeneratedUnit(unitIdx, r.getOrThrow())
            }
            paceOnDeviceTranslateChunk()
        }
        persistTranslateProgress(
            feedRepository = rt.feedRepository,
            articleLink = articleLink,
            fingerprint = fingerprint,
            isHtml = isHtmlChunk,
            joinWith = joinTranslatedWith,
            translatedTitle = translatedTitle,
            sourceUnits = packedUnits,
            destUnits = translatedUnits.toList(),
            glossary = glossary.toList(),
            failedArticleGuard = TranslationParagraphCommit.isPartialSuccess(
                packedUnits, translatedUnits, isHtmlChunk,
            ),
            stillTranslating = false,
        )
        val outcome = TranslationParagraphCommit.toOutcome(
            title = translatedTitle,
            sourceUnits = packedUnits,
            destUnits = translatedUnits,
            isHtml = isHtmlChunk,
            joinWith = joinTranslatedWith,
        )
        return if (outcome != null) {
            Result.success(outcome)
        } else {
            Result.failure(RuntimeException("翻译内容异常"))
        }
    }

    suspend fun finishOnDeviceTranslatedPair(
        generate: suspend () -> Result<OnDeviceTranslateOutcome>,
        @Suppress("UNUSED_PARAMETER") sourceTitle: String,
        @Suppress("UNUSED_PARAMETER") sourceBodyForGuard: String,
        @Suppress("UNUSED_PARAMETER") isHtmlBody: Boolean,
        taskLabel: String,
        articleLink: String?,
        @Suppress("UNUSED_PARAMETER") sourceFingerprint: String,
        @Suppress("UNUSED_PARAMETER") relaxLineRepeatForLinkPlaceholderArticle: Boolean = false,
    ): Result<OnDeviceTranslateOutcome> {
        val first = generate()
        if (first.isFailure) return first
        val outcome = first.getOrThrow()
        val draft = articleLink?.let { OnDeviceTranslateDraftStore.matchingByLink(it) }
        if (OnDeviceTranslateRetryPolicy.shouldRefuseArticleSuccess(draft) && outcome.committedUnitCount == 0) {
            Log.w(TAG, "$taskLabel: no committed units, refuse success")
            return Result.failure(RuntimeException("翻译内容异常"))
        }
        if (outcome.committedUnitCount == 0) {
            return Result.failure(RuntimeException("翻译内容异常"))
        }
        if (outcome.partialSuccess) {
            Log.i(
                TAG,
                "$taskLabel: partial success committed=${outcome.committedUnitCount} " +
                    "failed=${outcome.failedUnitCount}",
            )
            return Result.success(outcome)
        }
        articleLink?.let { OnDeviceTranslateDraftStore.clear(it) }
        return Result.success(outcome)
    }

    suspend fun paceOnDeviceTranslateChunk() {
        yield()
        val extra = TranslateChunkPacing.extraDelayMs(
            rt.resourcePressureState.value.thermalThrottled,
        )
        if (extra > 0L) delay(extra)
    }

    /**
     * 分段摘要通用方法（Map-Reduce）：
     * - 若内容不超限，单次调用
     * - 否则 Map 阶段逐 chunk 生成局部摘要，Reduce 阶段合并
     * - Fix 9: 当 embeddingHelper 可用时，先对 chunks 做 embedding 去重，减少重复计算
     * - 3.2: Embedding 前置：optimizeChunksForGeneration 在 Map 之前执行，embedding 全量完成后再进入 LLM，与 LLM 错峰使用 GPU
     * - sessionId 供未来 KV 复用（llama_kv_cache_seq_*）多轮共享前缀
     * @param reduceMaxNewTokens Reduce 阶段及单 chunk 路径的最大生成 token 数，与任务需求匹配，避免端侧合并摘要耗时过长
     */
    suspend fun translateToSystemLanguage(
        title: String,
        bodyPlainText: String,
        targetLanguageTag: String,
        apiKey: String? = null,
        articleLink: String? = null,
        retryFailedOnly: Boolean = false,
    ): Result<OnDeviceTranslateOutcome> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TranslationRunner.translateToSystemLanguage") {
        if (llm.isCapabilityDisabled(AiCapability.TRANSLATION)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val choice = rt.engineAccess.dataStore.modelChoiceTranslation.first()
        val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
        if (useOnDevice) {
            val path = rt.engineAccess.manager.getDeployedModelPath(ModelSlot.SUMMARY)
            if (path == null) {
                return Result.failure(RuntimeException("请先在设置中部署主模型"))
            }
            val fl = llm.resolveForcedLevel(AiCapability.TRANSLATION)
            val useLowMemFallback = rt.consumeTranslationLowMemoryFallback()
            if (!llm.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.TRANSLATION,
                    forceCpuForRetry = if (useLowMemFallback) true else null,
                    forcedLevel = fl,
                    capability = AiCapability.TRANSLATION,
                )
            ) {
                return Result.failure(RuntimeException("主模型已部署但加载失败，请从设置中重新部署或重试"))
            }
            llm.setDraftLengthForTaskType(TaskType.TRANSLATION)
            llm.configureThinkingForTaskType(TaskType.TRANSLATION)
        }
        if (!useOnDevice) {
            return llm.reportCloudTask(
                "翻译",
                articleTitle = title,
                articleLink = articleLink,
                cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.TRANSLATION),
            ) {
                cloudTranslatePair(
                    systemPrompt = "你是翻译助手，只输出翻译结果：第一行是标题翻译，空一行后是正文翻译，不要添加任何说明。",
                    userPrompt = plainTranslateUserPrompt(title, bodyPlainText, targetLanguageTag),
                    logLabel = "translateToSystemLanguage",
                ).map { (t, b) -> OnDeviceTranslateOutcome(t, b, partialSuccess = false) }
            }
        }
        val (targetLangName, systemPrompt, body) = AiTaskLatencyTracker.measureStage(
            "translateToSystemLanguage",
            "prompt_build"
        ) {
            val lang = when (targetLanguageTag.lowercase()) {
                "zh" -> "简体中文"
                "en" -> "英文"
                else -> "简体中文"
            }
            val prompt = "翻译助手。保留原文的换行与段落结构（空行即段落分隔），不要合并段落。保留所有 HTML/占位符原样，仅翻译标签内文本。只输出翻译结果。${NO_THINK}"
            // 段级流水线按段生成、各有输出上限：整篇不再截断（曾把 14000 后的尾部段落整批丢掉）
            Triple(lang, prompt, bodyPlainText)
        }
        val articlePrefixKey = PREFIX_CACHE_KEY_ARTICLE
        for (emptyAttempt in OnDeviceTranslateRetryPolicy.articleWideAttemptRange()) {
            if (emptyAttempt > 0) {
                Log.i(TAG, "translateToSystemLanguage(端侧): empty content, retry $emptyAttempt/2")
                llm.reportPhase("生成中（重试 $emptyAttempt/2）")
            }
            return finishOnDeviceTranslatedPair(
                generate = {
                    AiTaskLatencyTracker.measureStageSuspend("translateToSystemLanguage", "generate") {
                        translateChunked(
                            title,
                            body,
                            targetLangName,
                            systemPrompt,
                            articlePrefixKey,
                            articleLink = articleLink,
                            retryFailedOnly = retryFailedOnly,
                        )
                    }
                },
                sourceTitle = title,
                sourceBodyForGuard = body,
                isHtmlBody = false,
                taskLabel = "translateToSystemLanguage",
                articleLink = articleLink,
                sourceFingerprint = OnDeviceTranslateRetryPolicy.sourceFingerprint(
                    title, body, isHtml = false, joinWith = "\n\n",
                ),
            )
        }
        return Result.failure(RuntimeException("翻译内容异常"))
    }

    suspend fun translateToSystemLanguageWithHtml(
        title: String,
        bodyHtml: String,
        targetLanguageTag: String,
        apiKey: String? = null,
        articleLink: String? = null,
        retryFailedOnly: Boolean = false,
    ): Result<OnDeviceTranslateOutcome> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TranslationRunner.translateToSystemLanguageWithHtml") {
        if (llm.isCapabilityDisabled(AiCapability.TRANSLATION)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val choice = rt.engineAccess.dataStore.modelChoiceTranslation.first()
        val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
        if (useOnDevice) {
            val path = rt.engineAccess.manager.getDeployedModelPath(ModelSlot.SUMMARY)
            if (path == null) {
                return Result.failure(RuntimeException("请先在设置中部署主模型"))
            }
            val fl = llm.resolveForcedLevel(AiCapability.TRANSLATION)
            val useLowMemFallback = rt.consumeTranslationLowMemoryFallback()
            if (!llm.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.TRANSLATION,
                    forceCpuForRetry = if (useLowMemFallback) true else null,
                    forcedLevel = fl,
                    capability = AiCapability.TRANSLATION,
                )
            ) {
                return Result.failure(RuntimeException("主模型已部署但加载失败，请从设置中重新部署或重试"))
            }
            llm.setDraftLengthForTaskType(TaskType.TRANSLATION)
            llm.configureThinkingForTaskType(TaskType.TRANSLATION)
        }
        if (!useOnDevice) {
            return llm.reportCloudTask(
                "翻译",
                articleTitle = title,
                articleLink = articleLink,
                cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.TRANSLATION),
            ) {
                cloudTranslatePair(
                    systemPrompt = "你是翻译助手。只输出翻译结果：第一行是标题翻译，空一行后是正文 HTML。正文中所有 HTML 标签必须原样保留，仅翻译标签内文字。顶层段落/块级数量须与输入一致，勿将多段合并为单段。禁止在 <p> 开标签后输出裸的 p 或 pp（含空格），段首直接接译文。",
                    userPrompt = htmlTranslateUserPrompt(title, bodyHtml, targetLanguageTag),
                    logLabel = "translateToSystemLanguageWithHtml",
                ).map { (t, b) -> OnDeviceTranslateOutcome(t, b, partialSuccess = false) }
            }
        }
        val targetLangName = when (targetLanguageTag.lowercase()) {
            "zh" -> "简体中文"
            "en" -> "英文"
            else -> "简体中文"
        }
        val systemPrompt =
            "翻译助手。保留所有 HTML/占位符原样，仅翻译标签内文本；顶层段落/块的数量与层级须与输入一致，勿合并多段为一。<p> 段首开标签后禁止泄漏裸的小写 p/pp。只输出翻译结果。${NO_THINK}"
        // 段级流水线按段生成：整篇不截断，尾部段落与头部同等翻译
        val body = bodyHtml
        val articlePrefixKey = PREFIX_CACHE_KEY_ARTICLE
        val htmlBodyIntro =
            "将以下 HTML 翻译成$targetLangName。仅翻译标签内可见文字；标签与属性（含 href）原样保留。顶层块级结构与原文一致（多段<p>或多块应对应相等数量），勿整篇挤成单段；禁止在 <p> 后附加裸 p/pp；输出仅为译文 HTML："
        for (emptyAttempt in OnDeviceTranslateRetryPolicy.articleWideAttemptRange()) {
            if (emptyAttempt > 0) {
                Log.i(TAG, "translateToSystemLanguageWithHtml(端侧): empty content, retry $emptyAttempt/2")
                llm.reportPhase("生成中（重试 $emptyAttempt/2）")
            }
            return finishOnDeviceTranslatedPair(
                generate = {
                    translateChunked(
                        title,
                        body,
                        targetLangName,
                        systemPrompt,
                        articlePrefixKey,
                        joinTranslatedChunksWith = "",
                        bodyUserPromptIntro = htmlBodyIntro,
                        treatAsHtml = true,
                        articleLink = articleLink,
                        retryFailedOnly = retryFailedOnly,
                    )
                },
                sourceTitle = title,
                sourceBodyForGuard = bodyHtml,
                isHtmlBody = true,
                taskLabel = "translateToSystemLanguageWithHtml",
                articleLink = articleLink,
                sourceFingerprint = OnDeviceTranslateRetryPolicy.sourceFingerprint(
                    title, body, isHtml = true, joinWith = "",
                ),
            )
        }
        return Result.failure(RuntimeException("翻译内容异常"))
    }

    suspend fun translateToSystemLanguageWithPlaceholders(
        title: String,
        bodyWithPlaceholders: String,
        targetLanguageTag: String,
        apiKey: String? = null,
        articleLink: String? = null,
        retryFailedOnly: Boolean = false,
    ): Result<OnDeviceTranslateOutcome> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TranslationRunner.translateToSystemLanguageWithPlaceholders") {
        if (llm.isCapabilityDisabled(AiCapability.TRANSLATION)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val choice = rt.engineAccess.dataStore.modelChoiceTranslation.first()
        val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
        if (useOnDevice) {
            val path = rt.engineAccess.manager.getDeployedModelPath(ModelSlot.SUMMARY)
            if (path == null) {
                return Result.failure(RuntimeException("请先在设置中部署主模型"))
            }
            val fl = llm.resolveForcedLevel(AiCapability.TRANSLATION)
            val useLowMemFallback = rt.consumeTranslationLowMemoryFallback()
            if (!llm.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.TRANSLATION,
                    forceCpuForRetry = if (useLowMemFallback) true else null,
                    forcedLevel = fl,
                    capability = AiCapability.TRANSLATION,
                )
            ) {
                return Result.failure(RuntimeException("主模型已部署但加载失败，请从设置中重新部署或重试"))
            }
            llm.setDraftLengthForTaskType(TaskType.TRANSLATION)
            llm.configureThinkingForTaskType(TaskType.TRANSLATION)
        }
        if (!useOnDevice) {
            return llm.reportCloudTask(
                "翻译",
                articleTitle = title,
                articleLink = articleLink,
                cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.TRANSLATION),
            ) {
                cloudTranslatePair(
                    systemPrompt = "你是翻译助手。只输出翻译结果：第一行是标题翻译，空一行后是正文翻译。翻译全部可见文字。不要输出 HTML 或方括号占位符。",
                    userPrompt = placeholderTranslateUserPrompt(title, bodyWithPlaceholders, targetLanguageTag),
                    logLabel = "translateToSystemLanguageWithPlaceholders",
                    relaxLineRepeatForLinkPlaceholderArticle = true,
                ).map { (t, b) -> OnDeviceTranslateOutcome(t, b, partialSuccess = false) }
            }
        }
        val targetLangName = when (targetLanguageTag.lowercase()) {
            "zh" -> "简体中文"
            "en" -> "英文"
            else -> "简体中文"
        }
        val systemPrompt =
            "翻译助手。翻译全部可见文字（含原文里作为超链接显示的词语）。保留空行分段。禁止输出任何 HTML 标签，禁止输出方括号占位符。只输出译文。${NO_THINK}"
        // 段级流水线按段生成：整篇不截断
        val body = bodyWithPlaceholders
        val articlePrefixKey = PREFIX_CACHE_KEY_ARTICLE
        val placeholderIntro =
            "翻译成${targetLangName}。翻译全部可见文字（含链上用语）。保留空行分段。不要输出 HTML 标签或方括号占位符，不要解释："
        for (emptyAttempt in OnDeviceTranslateRetryPolicy.articleWideAttemptRange()) {
            if (emptyAttempt > 0) {
                Log.i(TAG, "translateToSystemLanguageWithPlaceholders(端侧): empty content, retry $emptyAttempt/2")
                llm.reportPhase("生成中（重试 $emptyAttempt/2）")
            }
            return finishOnDeviceTranslatedPair(
                generate = {
                    translateChunked(
                        title = title,
                        body = body,
                        targetLangName = targetLangName,
                        systemPrompt = systemPrompt,
                        prefixCacheKey = articlePrefixKey,
                        bodyUserPromptIntro = placeholderIntro,
                        treatAsHtml = false,
                        articleLink = articleLink,
                        retryFailedOnly = retryFailedOnly,
                    )
                },
                sourceTitle = title,
                sourceBodyForGuard = bodyWithPlaceholders,
                isHtmlBody = false,
                taskLabel = "translateToSystemLanguageWithPlaceholders",
                articleLink = articleLink,
                sourceFingerprint = OnDeviceTranslateRetryPolicy.sourceFingerprint(
                    title, body, isHtml = false, joinWith = "\n\n",
                ),
                relaxLineRepeatForLinkPlaceholderArticle = true,
            )
        }
        return Result.failure(RuntimeException("翻译内容异常"))
    }

    suspend fun translateLinkTexts(
        anchorTexts: List<String>,
        targetLanguageTag: String,
        destBody: String? = null,
    ): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TranslationRunner.translateLinkTexts") {
        if (anchorTexts.isEmpty()) return Result.success(emptyList())
        val targetLangName = targetLanguageDisplayName(targetLanguageTag)
        val userPrompt = TranslatedLinkPhrases.extractiveUserPrompt(
            anchorTexts,
            destBody.orEmpty(),
            targetLangName,
        )
        val raw = llm.invokeCloudLlmForCapability(
            capability = AiCapability.TRANSLATION,
            systemPrompt = "你只输出摘录或译文，每行一条，与输入行一一对应。禁止编造正文里没有的词。",
            userPrompt = userPrompt,
            maxTokens = 1024,
            output = CloudLlmOutput.TEXT,
            temperature = 0.2f,
        )
        if (raw.isFailure) return raw.map { emptyList() }
        val translated = TranslatedLinkPhrases.parseLines(raw.getOrThrow(), anchorTexts.size)
            ?: return Result.failure(RuntimeException("Translation line count mismatch"))
        return Result.success(translated)
    }

    private suspend fun cloudTranslatePair(
        systemPrompt: String,
        userPrompt: String,
        logLabel: String,
        relaxLineRepeatForLinkPlaceholderArticle: Boolean = false,
    ): Result<Pair<String, String>> {
        for (attempt in 0..2) {
            if (attempt > 0) {
                Log.i(TAG, "$logLabel(cloud): retry attempt=$attempt/2 (empty or body health)")
            }
            val raw = llm.invokeCloudLlmForCapability(
                capability = AiCapability.TRANSLATION,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                maxTokens = 4096,
                output = CloudLlmOutput.TEXT,
                temperature = 0.3f,
            )
            if (raw.isFailure) return raw.map { "" to "" }
            val lines = raw.getOrThrow().lines()
            if (lines.isEmpty()) return Result.failure(RuntimeException("Empty translation"))
            val translatedTitle = lines.first().trim()
            val translatedBody = if (lines.size > 1) lines.drop(1).joinToString("\n") { it } else ""
            cloudTranslationPairIfBodyHealthy(
                translatedTitle,
                translatedBody,
                logLabel,
                attempt,
                relaxLineRepeatForLinkPlaceholderArticle,
            )?.let { return it }
            if (attempt == 2) return Result.failure(RuntimeException("翻译内容异常"))
        }
        return Result.failure(RuntimeException("翻译内容异常"))
    }

    private fun cloudTranslationPairIfBodyHealthy(
        translatedTitle: String,
        translatedBodyRaw: String,
        cloudLabel: String,
        attempt: Int,
        relaxLineRepeatForLinkPlaceholderArticle: Boolean = false,
    ): Result<Pair<String, String>>? {
        val sanitized = TranslationPostProcessor.sanitizePlain(translatedBodyRaw)
        val metric = TranslationBodyHealth.evaluateUnhealthyMetric(
            sanitized,
            relaxLineRepeatForLinkPlaceholderArticle = relaxLineRepeatForLinkPlaceholderArticle,
        )
        if (metric == null) {
            return Result.success(translatedTitle to sanitized)
        }
        TranslationFinalizeDiagnostics.logRouterEarlyHealthReject(cloudLabel, attempt, metric, sanitized.length)
        return null
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}
