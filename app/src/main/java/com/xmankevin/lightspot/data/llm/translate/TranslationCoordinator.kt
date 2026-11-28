package com.xmankevin.lightspot.data.llm.translate

import android.util.Log
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalTitleInListDataStore
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter

class TranslationCoordinator(
    private val _session: ArticleSessionStateWriter,
    private val feedRepo: FeedRepository,
    private val llmTaskRouter: LlmTaskRouter,
    private val translation: TranslationRunner,
    private val onDeviceTaskQueue: OnDeviceTaskQueue,
    private val deepSeekDataStore: DeepSeekDataStore,
    private val checkBalanceAndSync: suspend () -> Boolean,
    private val uiPerformanceProtected: StateFlow<Boolean>,
    private val isArticleOpenForPreVectorization: () -> Boolean,
    private val inferenceTaskCoordinator: InferenceTaskCoordinator,
    private val showOriginalDataStore: ShowOriginalDataStore,
    private val showOriginalTitleInListDataStore: ShowOriginalTitleInListDataStore,
    private val onToast: (String) -> Unit,
    private val onTranslationSuccess: (() -> Unit)? = null,
    private val onTranslationFinishedForLink: ((String) -> Unit)? = null,
) {
    var translationJob: Job? = null
    private val sidecarLoader = TranslationSidecarBatchLoader(feedRepo, uiPerformanceProtected, isArticleOpenForPreVectorization)

    /**
     * 译文已改为按 link 分片读取（[loadItemTranslationsForItems] 走 [com.xmankevin.lightspot.data.source.FeedRepository.getTranslationsForLinks]），
     * 不再持有全量内存缓存；保留此方法供调用方语义兼容（无操作）。
     */
    fun invalidateTranslationMapCache() {
        // no-op：分片读不缓存全量
    }

    suspend fun translateArticle(
        link: String,
        title: String,
        bodyPlainText: String,
        bodyHtml: String? = null,
        retryFailedOnly: Boolean = false,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TranslationCoordinator.translateArticle") {
        // 不再要求全文缓存：反爬导致仅有 RSS 摘要时，仍可对摘要执行翻译
        if (bodyPlainText.isBlank()) {
            onToast("暂无可翻译的摘要或正文")
            return
        }
        // S4: 按本次 link 判断已有译文，避免误用当前屏 translation 导致第二篇及之后被跳过
        val cached = feedRepo.getTranslationCache(link)
        if (!retryFailedOnly && isCompleteDiskTranslation(cached)) {
            val hit = cached!!
            _session.update {
                it.copy(
                    article = it.article.copy(
                        itemTranslations = it.article.itemTranslations + (link to hit),
                    ),
                    translation = it.translation.copy(
                        translatedTitle = hit.translatedTitle,
                        translatedBody = hit.translatedBody,
                        showOriginal = false,
                        isTranslating = false,
                        translationFailed = false,
                        translationPartial = false,
                    ),
                )
            }
            onToast("已显示译文")
            return
        }
        if (!retryFailedOnly && shouldReuseDiskTranslation(cached, bodyPlainText) && cached?.partialSuccess == true) {
            val hit = cached
            _session.update {
                it.copy(
                    article = it.article.copy(
                        itemTranslations = it.article.itemTranslations + (link to hit),
                    ),
                    translation = it.translation.copy(
                        translatedTitle = hit.translatedTitle,
                        translatedBody = hit.translatedBody,
                        showOriginal = false,
                        isTranslating = false,
                        translationFailed = false,
                        translationPartial = true,
                    ),
                )
            }
            onToast("已显示部分译文")
            return
        }
        if (retryFailedOnly) {
            cached?.let { OnDeviceTranslateDraftStore.putFromCache(link, it) }
            if (OnDeviceTranslateDraftStore.matchingByLink(link) == null) {
                onToast("没有可重试的失败段落")
                return
            }
        }
        if (cached != null &&
            TranslationBodyHealth.looksTruncatedAgainstSource(cached.translatedBody, bodyPlainText)
        ) {
            // 仅诊断：不再因字长比自动重跑（会误伤合法英→中缓存）
            val srcLen = bodyPlainText.trim().length
            val visLen = cached.translatedBody
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .length
            android.util.Log.i(
                "LightSpot/Translate",
                "disk translation short vs source (reuse anyway) link=$link srcLen=$srcLen visLen=$visLen",
            )
        }
        val combined = "$title $bodyPlainText"
        if (LanguageDetector.isSameAsSystemLanguage(combined)) {
            onToast("当前内容语言与系统语言一致")
            return
        }
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.TRANSLATION)) {
            onToast(AiCapability.TRANSLATION.disabledActionToast())
            return
        }
        val apiKey = deepSeekDataStore.getEffectiveApiKey()
        val useOnDevice = llmTaskRouter.willUseOnDeviceForTranslation()
        if (!useOnDevice) {
            if (apiKey.isBlank()) {
                onToast("API Key 未配置")
                return
            }
            if (!checkBalanceAndSync()) return
        }
        // Fix 38 D1: 入队前队列去重，避免同一文章重复翻译任务
        if (useOnDevice) {
            val q = inferenceTaskCoordinator.queueState.value
            val alreadyQueued = (q.runningTasks + q.queuedTasks).any {
                it.articleLink == link && it.taskType == "翻译"
            }
            if (alreadyQueued) {
                onToast("该文章翻译任务正在进行中")
                return
            }
        }
        _session.update {
            it.copy(translation = it.translation.copy(isTranslating = true, translationFailed = false, translationPartial = cached?.partialSuccess == true))
        }
        onToast(if (retryFailedOnly) "正在重试失败段落" else "正在翻译，请稍后")
        val previousLive = OnDeviceTranslateLiveCommit.listener
        OnDeviceTranslateLiveCommit.listener = listener@{ snap ->
            if (snap.link != link) return@listener
            if (!shouldApplyTranslationResultToOpenArticleUi(
                    selectedLink = _session.value.article.selectedArticle?.link,
                    isArticleClosing = _session.value.article.isArticleClosing,
                    translatedLink = link,
                )
            ) {
                return@listener
            }
            _session.update {
                it.copy(
                    translation = it.translation.copy(
                        translatedTitle = snap.title,
                        translatedBody = snap.body,
                        isTranslating = snap.isTranslating,
                        translationFailed = false,
                        translationPartial = snap.partialSuccess || snap.isTranslating,
                        showOriginal = false,
                    ),
                )
            }
        }
        val systemLang = java.util.Locale.getDefault().language
        val key = apiKey.ifBlank { null }
        val parseResult = bodyHtml?.takeIf { it.isNotBlank() }?.let { HtmlLinkParser.extractLinksAndReplaceWithPlaceholders(it) }
        val (bodyToTranslate, links) = if (parseResult != null && parseResult.links.isNotEmpty()) {
            parseResult.textWithPlaceholders to parseResult.links
        } else {
            bodyPlainText to emptyList()
        }
        val useHtmlTranslation = bodyHtml?.takeIf { it.isNotBlank() } != null
        /**
         * 与 [OnDeviceTaskQueue] 的完成态对齐：路由层可能返回 [Result.isSuccess]，但本处校验（正文长度/重复率、
         * HTML 处理后为空等）仍会拒绝写入并设置 translationFailed。
         * 若仍把 [Result.success] 交回队列，协调器会 taskCompleted，出现「任务卡片成功、正文显示翻译失败」。
         */
        suspend fun finalizeTranslation(translateResult: Result<OnDeviceTranslateOutcome>) {
            val destForAnchors = translateResult.getOrNull()?.let { outcome ->
                TranslationPostProcessor.sanitizePlain(outcome.body)
            }.orEmpty()
            // 端侧另译链上短语易串台/行数崩溃，且本轮几何回填已能套对出处句与数字专名；只在云侧摘录。
            val translatedAnchors = if (links.isNotEmpty() && translateResult.isSuccess && !useOnDevice) {
                try {
                    translation.translateLinkTexts(
                        links.map { it.first },
                        systemLang,
                        destBody = destForAnchors,
                    ).getOrThrow()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w("LightSpot/Translate", "translate link phrases skipped: ${t.message}")
                    null
                }
            } else {
                if (links.isNotEmpty() && useOnDevice) {
                    Log.i("LightSpot/Translate", "on-device link phrases skipped; href via dest-grounded geometry")
                }
                null
            }
            fun shouldApplyTranslationToOpenArticleUi(): Boolean =
                shouldApplyTranslationResultToOpenArticleUi(
                    selectedLink = _session.value.article.selectedArticle?.link,
                    isArticleClosing = _session.value.article.isArticleClosing,
                    translatedLink = link,
                )
            translateResult
                .onSuccess { outcome ->
                    val tTitleRaw = outcome.title
                    val tBodyRaw = outcome.body
                    val partial = outcome.partialSuccess || outcome.failedUnitCount > 0
                    if (!coroutineContext.isActive) return@onSuccess
                    val titleSourceCtx = "$title\n$bodyPlainText"
                    val tTitle = TranslationPostProcessor.polishAgainstSource(
                        titleSourceCtx,
                        TranslationPostProcessor.sanitizeTitle(tTitleRaw).ifBlank { tTitleRaw.trim() },
                    ).ifBlank {
                        TranslationPostProcessor.sanitizeTitle(tTitleRaw).ifBlank { tTitleRaw.trim() }
                    }
                    if (tTitle.isBlank() && tBodyRaw.isBlank()) {
                        TranslationFinalizeDiagnostics.logRejected(link, TranslationFinalizeRejectReason.BOTH_TITLE_AND_BODY_BLANK)
                        if (coroutineContext.isActive) {
                            _session.update {
                                it.copy(
                    translation = it.translation.copy(isTranslating = false, translationFailed = true),
                )
            }
            onToast("翻译未生成内容，请重试")
                        }
                        return@onSuccess
                    }
                    if (tBodyRaw.isBlank()) {
                        TranslationFinalizeDiagnostics.logRejected(link, TranslationFinalizeRejectReason.BODY_BLANK)
                        if (coroutineContext.isActive) {
                            _session.update {
                                it.copy(
                    translation = it.translation.copy(isTranslating = false, translationFailed = true),
                )
            }
            onToast("正文译文为空，请重试")
                        }
                        return@onSuccess
                    }
                    // 端侧段级稿已逐段过 [OnDeviceTranslateUnitGate]：整篇不再二次加工
                    // （整篇 polish + Jsoup 重解析曾把假标签后的段落整批吞掉）。云侧维持原链路。
                    // 注意：是否段级 HTML 稿以 [OnDeviceTranslateOutcome.isHtml] 为准——
                    // 全文成功时草稿在 finalize 前已清，靠草稿判断会漏回旧链路（曾丢结尾标题块）。
                    val segmentDraft = OnDeviceTranslateDraftStore.matchingByLink(link)
                    val onDeviceSegmented = useOnDevice && outcome.committedUnitCount > 0
                    val sanitizedBody = if (onDeviceSegmented) {
                        tBodyRaw
                    } else {
                        TranslationPostProcessor.polishAgainstSource(
                            bodyPlainText,
                            tBodyRaw,
                        )
                    }
                    val healthMetric = TranslationBodyHealth.evaluateUnhealthyMetric(
                        sanitizedBody,
                        relaxLineRepeatForLinkPlaceholderArticle = links.isNotEmpty(),
                    )
                    val skipArticleHealth = outcome.committedUnitCount > 0 || partial
                    if (healthMetric != null && !skipArticleHealth) {
                        val reason = healthMetric.toFinalizeRejectReason()
                        TranslationFinalizeDiagnostics.logRejected(
                            link,
                            reason,
                            "metric=$healthMetric len=${sanitizedBody.length}",
                        )
                        _session.update { it.copy(translation = it.translation.copy(isTranslating = false, translationFailed = true)) }
                        onToast("翻译质量不达标，已阻止写入缓存，请重试")
                        return@onSuccess
                    }
                    val alignSource = bodyHtml?.takeIf { it.isNotBlank() }
                    val alignedHtml = when {
                        // 段级稿 HTML：仅包展示壳，禁止再重解析/重切段
                        onDeviceSegmented && outcome.isHtml ->
                            wrapAssembledTranslatedHtml(sanitizedBody)
                        // 先按原文块切段，再回填链接：比例切段会把半截 <a> 打成纯文本。
                        useHtmlTranslation && links.isEmpty() -> translatedBodyToHtml(
                            TranslatedHtmlRepair.repairTranslatedHtml(sanitizedBody.trim()),
                            sourceBlocksHtmlForAlignment = alignSource,
                        )
                        else -> translatedBodyToHtml(sanitizedBody, sourceBlocksHtmlForAlignment = alignSource)
                    }
                    val tBody = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(
                        alignedHtml,
                        alignSource,
                        translatedAnchors,
                    )
                    if (tBody.isBlank()) {
                        TranslationFinalizeDiagnostics.logRejected(
                            link,
                            TranslationFinalizeRejectReason.FINAL_HTML_BODY_BLANK,
                            "useHtml=$useHtmlTranslation links=${links.size}",
                        )
                        if (coroutineContext.isActive) {
                            _session.update {
                                it.copy(
                    translation = it.translation.copy(isTranslating = false, translationFailed = true),
                )
            }
            onToast("正文译文处理后为空，请重试")
                        }
                        return@onSuccess
                    }
                    val genTime = System.currentTimeMillis()
                    val draft = segmentDraft
                    feedRepo.saveTranslationCache(
                        link = link,
                        translatedTitle = tTitle,
                        translatedBody = tBody,
                        generatedAt = genTime,
                        partialSuccess = partial,
                        sourceFingerprint = draft?.sourceFingerprint,
                        isHtml = draft?.isHtml == true,
                        joinWith = draft?.joinWith,
                        sourceUnits = if (partial) draft?.sourceUnits else null,
                        destUnits = if (partial) draft?.destUnits else null,
                        glossary = if (partial) draft?.glossary else null,
                    )
                    if (!partial) {
                        OnDeviceTranslateDraftStore.clear(link)
                    }
                    feedRepo.invalidateTranslatedNormalizedTextCacheForLink(link)
                    withContext(Dispatchers.IO) {
                        showOriginalDataStore.setShowOriginal(link, false)
                        showOriginalTitleInListDataStore.setShowOriginalTitleInList(link, false)
                    }
                    _session.update {
                        val entry = TranslationCacheEntry(
                            translatedTitle = tTitle,
                            translatedBody = tBody,
                            generatedAt = genTime,
                            partialSuccess = partial,
                            sourceFingerprint = draft?.sourceFingerprint,
                            isHtml = draft?.isHtml == true,
                            joinWith = draft?.joinWith,
                            sourceUnits = if (partial) draft?.sourceUnits else null,
                            destUnits = if (partial) draft?.destUnits else null,
                            glossary = if (partial) draft?.glossary else null,
                        )
                        val mergedArticle = it.article.copy(
                            itemTranslations = it.article.itemTranslations + (link to entry),
                            itemTitleShowOriginal = it.article.itemTitleShowOriginal + (link to false),
                            itemBodyShowOriginal = it.article.itemBodyShowOriginal + (link to false),
                        )
                        if (!shouldApplyTranslationToOpenArticleUi()) {
                            return@update it.copy(article = mergedArticle)
                        }
                        it.copy(
                            article = mergedArticle,
                            translation = it.translation.copy(
                                translatedTitle = tTitle,
                                translatedBody = tBody,
                                showOriginal = false,
                                isTranslating = false,
                                translationPartial = partial,
                                translationFailed = false,
                            ),
                        )
                    }
                    if (coroutineContext.isActive && shouldApplyTranslationToOpenArticleUi()) {
                        onToast(if (partial) "部分段落已译出" else "已完成翻译")
                    }
                    onTranslationSuccess?.invoke()
                }
                .onFailure { e ->
                    TranslationFinalizeDiagnostics.logRejected(
                        link,
                        TranslationFinalizeRejectReason.LLM_CHAIN_FAILURE,
                        e.message ?: e::class.java.simpleName,
                    )
                    if (coroutineContext.isActive && shouldApplyTranslationToOpenArticleUi()) {
                        _session.update {
                            it.copy(translation = it.translation.copy(isTranslating = false, translationFailed = true))
                        }
                        onToast(DeepSeekCallGuard.failureToUserMessage(e) ?: (e.message ?: "翻译失败"))
                    }
                }
            onTranslationFinishedForLink?.invoke(link)
        }
        fun resultForOnDeviceQueueAfterFinalize(r: Result<OnDeviceTranslateOutcome>): Result<OnDeviceTranslateOutcome> {
            if (r.isSuccess && _session.value.translation.translationFailed) {
                return Result.failure(
                    RuntimeException("翻译未通过应用侧校验或未能生成可用正文"),
                )
            }
            // 任务卡的成功态只认 outcome 本身：重试全愈后 outcome.partialSuccess=false 即「运行成功」。
            // 禁止从 UI 状态（translationPartial）回填——文章未打开时该状态是重试开始时的陈旧 true，
            // 曾导致全愈重试的任务卡仍显示「部分运行成功」。
            return r
        }
        suspend fun runAndFinalize(block: suspend () -> Result<OnDeviceTranslateOutcome>): Result<OnDeviceTranslateOutcome> {
            return try {
                val r = block()
                finalizeTranslation(r)
                resultForOnDeviceQueueAfterFinalize(r)
            } finally {
                if (OnDeviceTranslateLiveCommit.listener != previousLive) {
                    OnDeviceTranslateLiveCommit.listener = previousLive
                }
            }
        }
        when {
            links.isNotEmpty() -> if (useOnDevice) {
                onDeviceTaskQueue.run(ModelSlot.SUMMARY, "翻译", articleTitle = title, articleLink = link) {
                    runAndFinalize {
                        translation.translateToSystemLanguageWithPlaceholders(
                            title, bodyToTranslate, systemLang, key, articleLink = link, retryFailedOnly = retryFailedOnly,
                        )
                    }
                }
            } else {
                runAndFinalize {
                    translation.translateToSystemLanguageWithPlaceholders(
                        title, bodyToTranslate, systemLang, key, articleLink = link, retryFailedOnly = retryFailedOnly,
                    )
                }
            }
            useHtmlTranslation -> if (useOnDevice) {
                onDeviceTaskQueue.run(ModelSlot.SUMMARY, "翻译", articleTitle = title, articleLink = link) {
                    runAndFinalize {
                        translation.translateToSystemLanguageWithHtml(
                            title, bodyHtml, systemLang, key, articleLink = link, retryFailedOnly = retryFailedOnly,
                        )
                    }
                }
            } else {
                runAndFinalize {
                    translation.translateToSystemLanguageWithHtml(
                        title, bodyHtml, systemLang, key, articleLink = link, retryFailedOnly = retryFailedOnly,
                    )
                }
            }
            else -> if (useOnDevice) {
                onDeviceTaskQueue.run(ModelSlot.SUMMARY, "翻译", articleTitle = title, articleLink = link) {
                    runAndFinalize {
                        translation.translateToSystemLanguage(
                            title, bodyToTranslate, systemLang, key, articleLink = link, retryFailedOnly = retryFailedOnly,
                        )
                    }
                }
            } else {
                runAndFinalize {
                    translation.translateToSystemLanguage(
                        title, bodyToTranslate, systemLang, key, articleLink = link, retryFailedOnly = retryFailedOnly,
                    )
                }
            }
        }
    }

    fun cancelTranslate() {
        translationJob?.cancel()
        translationJob = null
        _session.update {
            val hasBody = it.translation.translatedTitle.isNotBlank() && it.translation.translatedBody.isNotBlank()
            it.copy(translation = it.translation.copy(isTranslating = false, translationFailed = false, translationPartial = hasBody || it.translation.translationPartial))
        }
    }

    fun setShowOriginal(show: Boolean) {
        _session.update { it.copy(translation = it.translation.copy(showOriginal = show)) }
    }

    suspend fun loadItemTranslationsForItems(links: List<String>): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TranslationCoordinator.loadItemTranslationsForItems") {
        if (links.isEmpty()) return
        val trans = sidecarLoader.loadForLinks(links)
        _session.update {
            val remaining = it.article.itemTranslations.filterKeys { key -> key !in links }
            it.copy(article = it.article.copy(itemTranslations = remaining + trans))
        }
    }
}
