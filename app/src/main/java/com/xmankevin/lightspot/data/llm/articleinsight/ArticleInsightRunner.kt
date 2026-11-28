package com.xmankevin.lightspot.data.llm.articleinsight
import android.util.Log
import com.xmankevin.lightspot.data.json.asArrayOrNull
import com.xmankevin.lightspot.data.json.asIntOrNull
import com.xmankevin.lightspot.data.json.asPrimitiveOrNull
import com.xmankevin.lightspot.data.json.asStringOrNull
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.article.ARTICLE_INSIGHT_JSON_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.insight.article.ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS
import com.xmankevin.lightspot.data.insight.article.ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.store.InsightInputKind
import com.xmankevin.lightspot.data.insight.article.isInsightArtifactLine
import com.xmankevin.lightspot.data.insight.article.isLowQualityInsightKeyPointLine
import com.xmankevin.lightspot.data.insight.store.refineQuickConclusionIfTooSimilarToTitle
import com.xmankevin.lightspot.data.insight.article.sanitizeInsightNarrativeForDisplay
import com.xmankevin.lightspot.data.insight.article.shouldDisplayArticleInsightRelevanceReason
import com.xmankevin.lightspot.data.insight.article.shouldSuppressChangeSummaryCrossBrand
import com.xmankevin.lightspot.data.insight.article.shouldSuppressChangeSummaryLine
import com.xmankevin.lightspot.data.insight.article.shouldSuppressInsightSentence
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.CLOUD_ARTICLE_INSIGHT_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.ON_DEVICE_ARTICLE_INSIGHT_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import kotlinx.coroutines.CancellationException

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.InferenceBatchTelemetry
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.PREFIX_CACHE_KEY_ARTICLE
import com.xmankevin.lightspot.data.llm.favoritesummary.isInsightEmptyShellOrRefusalRaw
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
import com.xmankevin.lightspot.data.llm.engine.autoClearMmapIfGarbage
import com.xmankevin.lightspot.data.llm.engine.generateOnDeviceWithEmptyShellRecovery
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
import com.xmankevin.lightspot.data.llm.extractJsonObjectFromRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.capFavoriteStylePromptBody
import com.xmankevin.lightspot.data.llm.normalizeLines
import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
class ArticleInsightRunner(
    private val llm: LlmTaskRouter,
) {
    private val rt get() = AiRunnerGraph.require()
    suspend fun generateArticleInsight(
        title: String,
        content: String,
        link: String? = null,
        followContextLine: String? = null,
        insightInputKind: String = InsightInputKind.RSS,
        /** 为 false 时不向协调器按篇入队（首页批量 AI 速览：整批一条前台任务 + 一条历史）。 */
        reportToInferenceTaskList: Boolean = true,
        /**
         * 为 false 时不向模型索要「与读者关注」句（JSON 中 relevanceReason 须为 ""），避免无核验主体/话题时硬扯相关性、浪费 token。
         */
        requestRelevanceReason: Boolean = true,
        /**
         * 为 false 时不向模型索要「相对列表/收藏」增量句（JSON 中 changeSummary 须为 ""），避免无同类可比时乱对比。
         */
        requestChangeSummary: Boolean = true,
    ): Result<Map<String, Any>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleInsightRunner.generateArticleInsight") {
        if (llm.isCapabilityDisabled(AiCapability.ARTICLE_QUICK_READ)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val useCloud = !llm.willUseOnDeviceForCapability(AiCapability.ARTICLE_QUICK_READ)
        val trimmed = if (useCloud) content else capFavoriteStylePromptBody(content)
        val followWrapped = followContextLine?.takeIf { it.isNotBlank() }?.let { "\n$it\n" }.orEmpty()
        val followBlock = followWrapped
        val inputKindBlock = when (insightInputKind) {
            InsightInputKind.FULL_BODY -> """
【输入说明】正文为已抓取网页全文。quickConclusion 须基于正文：因果、关键数字、对立立场或争议点之一；禁止只复述标题。
""".trimIndent()
            else -> """
【输入说明】当前仅标题与 RSS/摘要。quickConclusion 须写出相对标题多出的具体信息（主体、数字、时间、范围、结果其一）。
""".trimIndent()
        }
        val narrativeBodySpec = """
- narrativeBody：必填，**整段**中文导读，**必须在生成时**就控制在 **≤${ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS} 字**（含标点）以内；**必须**在字数控内一次性写完整、语义完整、有头有尾；写清结论与关键信息（因果、数字、主体、时间线等）。**客户端不会对正文做任何截断或补省略号**——若你写超长，属于无效输出；**禁止**用省略号「…」或半句收尾；**禁止**markdown。**不要**评判来源是否可信、是否事实/观点；**不要**写阅读时间/适读建议；**不要**把「与读者关系」「相对他文的增量」写进本段（见 relevanceReason、changeSummary）。
""".trimIndent()
        val cloudPreamble = if (useCloud) {
            """
【云端性能】仅输出必要字段；句子能短则短；禁止废话与重复；JSON 总长度尽量短。
【字数】narrativeBody 必须在 ${ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS} 字内由模型自行压缩完成；应用**不会**对 narrativeBody 做截断或补「…」。
【引号】JSON 字符串内**禁止**未转义的英文双引号 "；须引用时只用「」或『』。否则整段无法解析、速览会失败。

""".trimIndent()
        } else {
            """
【字数】narrativeBody 必须在 ${ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS} 字内由模型自行压缩完成；应用**不会**对 narrativeBody 做截断或补「…」。
【端侧】只输出合法 JSON；**禁止**用连续「!」「。」或单字刷屏凑长度；字符串须为通顺中文句。
【引号】JSON 各字段的字符串内**禁止**未转义英文双引号 "；引语用「」或『』。未转义 " 会导致解析失败，用户看到「速览不可用」。

""".trimIndent()
        }
        // 云/端均为 [ARTICLE_INSIGHT_JSON_MAX_NEW_TOKENS]：narrativeBody 目标≤200 字须留足 JSON 输出预算
        val maxNewTokens = if (useCloud) CLOUD_ARTICLE_INSIGHT_MAX_NEW_TOKENS else ON_DEVICE_ARTICLE_INSIGHT_MAX_NEW_TOKENS
        val relevanceFieldSpec = if (requestRelevanceReason) {
            if (useCloud) {
                """
|- relevanceReason：≤40 字；**仅当**标题/摘要与【读者个性化上下文】中某一关注主题名或标签在**同一议题或同一主体（公司/产品/政策名）**上可核验重合时撰写，须出现该主题名或标签**原词**；须可写清「与哪条近期阅读」时须含该已读标题中的实体词；否则必须 ""。
""".trimMargin()
            } else {
                """
|- relevanceReason：≤40 字；**仅当**标题/摘要与【读者关注上下文】中某一优先主题名或标签在**同一议题或同一主体**上可核验重合时撰写，须出现该**原词**；否则必须 ""。
""".trimMargin()
            }
        } else {
            """
|- relevanceReason：必须精确为 ""（本条未通过读者侧「可核验」门槛，**禁止**输出任何字）。
""".trimMargin()
        }
        val changeFieldSpec = if (requestChangeSummary) {
            """
|- changeSummary：≤40 字；**仅当**「同类信息」中某条与本文**同一主语/同一公司/同一可指认话题**时可写相对增量，须点出该条标题中的**实体词**；若不确定是否同一主体/同一话题，必须 ""。
""".trimMargin()
        } else {
            """
|- changeSummary：必须精确为 ""（本条无可靠同类样本可比，**禁止**输出任何字）。
""".trimMargin()
        }
        val articleInsightUserPrompt = """
${cloudPreamble}请根据文章生成「AI速览」，只输出一个 JSON 对象，不要 markdown。
字段：
$narrativeBodySpec
- quickConclusion：≤${ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS} 字，首页一行摘要，勿与标题同义。
- keyPoints：0–3 条短句，**一个** JSON 数组、每项一条字符串。正确示例：["要点一","要点二"]；**禁止**写成 ["a"],["b"] 或多个并列数组，否则整段非合法 JSON。
$relevanceFieldSpec
$changeFieldSpec
- estimatedReadMinutes：1–15 整数。

$inputKindBlock
$followBlock
标题：$title
正文：$trimmed
""".trimIndent()

        if (!useCloud) {
            val systemPromptInsight = "你是资讯阅读助手。请根据输入直接输出结果，禁止输出思考过程。${NO_THINK}"
            val batchTaskId = if (!reportToInferenceTaskList) InferenceBatchTelemetry.currentTaskId() else null
            return try {
                rt.onDeviceTaskQueue.run(
                    slot = ModelSlot.SUMMARY,
                    taskType = "AI 速览",
                    isBackgroundBatch = false,
                    articleTitle = title,
                    articleLink = link,
                    taskIdOverride = batchTaskId,
                    externalCoordinatorLifecycle = batchTaskId != null,
                ) {
                    val fl = llm.resolveForcedLevel(AiCapability.ARTICLE_QUICK_READ)
                    val loaded = llm.ensureEngineLoaded(
                        ModelSlot.SUMMARY,
                        taskType = TaskType.ARTICLE_SUMMARY,
                        forcedLevel = fl,
                        capability = AiCapability.ARTICLE_QUICK_READ,
                    ) || llm.ensureEngineLoaded(
                        ModelSlot.SUMMARY,
                        includeDraft = false,
                        taskType = TaskType.ARTICLE_SUMMARY,
                        forcedLevel = fl,
                    )
                    if (!loaded) {
                        return@run Result.failure(RuntimeException("主模型已部署但加载失败，请从设置中重新部署或重试"))
                    }
                    llm.setDraftLengthForTaskType(TaskType.ARTICLE_SUMMARY)
                    llm.configureThinkingForTaskType(TaskType.ARTICLE_SUMMARY)
                    llm.generateOnDeviceWithEmptyShellRecovery(
                        logLabel = "generateArticleInsight",
                        capability = AiCapability.ARTICLE_QUICK_READ,
                        taskType = TaskType.ARTICLE_SUMMARY,
                        systemPrompt = systemPromptInsight,
                        userPrompt = articleInsightUserPrompt,
                        maxNewTokens = maxNewTokens,
                        prefixCacheKey = PREFIX_CACHE_KEY_ARTICLE,
                        isEmptyShell = ::isInsightEmptyShellOrRefusalRaw,
                    ) { raw ->
                        if (isInsightEmptyShellOrRefusalRaw(raw)) {
                            Result.failure(RuntimeException("端侧解析失败"))
                        } else {
                            articleInsightPayloadFromLlmRaw(
                                raw = raw,
                                title = title,
                                trimmed = trimmed,
                                requestRelevanceReason = requestRelevanceReason,
                                requestChangeSummary = requestChangeSummary,
                                useCloud = false,
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InboxTriageDuplicateException) {
                Result.failure(e)
            } catch (e: RuntimeException) {
                if (e.message == "推理任务入队被拒绝") {
                    Result.failure(e)
                } else {
                    throw e
                }
            }
        }

        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.ARTICLE_QUICK_READ,
            taskLabel = "AI 速览",
            articleTitle = title,
            articleLink = link,
            taskType = TaskType.ARTICLE_SUMMARY,
            maxNewTokens = maxNewTokens,
            reportToInferenceTaskList = reportToInferenceTaskList,
            userPrompt = articleInsightUserPrompt,
        ).getOrElse { return Result.failure(it) }

        return articleInsightPayloadFromLlmRaw(
            raw = raw,
            title = title,
            trimmed = trimmed,
            requestRelevanceReason = requestRelevanceReason,
            requestChangeSummary = requestChangeSummary,
            useCloud = true,
        )
    }

    /**
     * 将单条 AI 速览原始输出解析为 payload；失败时返回 [Result.failure]（与 [OnDeviceTaskQueue] 同一协程内调用时，
     * 协调器仅在整段解析失败时记为失败）。
     */
    suspend fun articleInsightPayloadFromLlmRaw(
        raw: String,
        title: String,
        trimmed: String,
        requestRelevanceReason: Boolean,
        requestChangeSummary: Boolean,
        useCloud: Boolean,
    ): Result<Map<String, Any>> {
        val jsonObj = extractJsonObjectFromRaw(raw)?.let { json ->
            parseJsonObjectOrNull(json)
        }
        // 必须能解析为 JSON 对象；**不得**在解析失败时把整段 raw 当 quickConclusion（会当成首页/列表一句话，用户看到元数据大括号串）。
        if (jsonObj == null) {
            if (!useCloud && OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput(raw)) {
                llm.autoClearMmapIfGarbage(raw, ModelSlot.SUMMARY)
            }
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "articleInsightPayloadFromLlmRaw: JSON parse failed, len=${raw.length} head=${raw.take(200)}")
            }
            val msg = if (useCloud) {
                "AI 速览输出异常（重复标点或无法解析 JSON），请重试"
            } else {
                "端侧 AI 速览输出异常（重复标点或无法解析 JSON），请重试或改用云端"
            }
            return Result.failure(RuntimeException(msg))
        }

        val quickLines = normalizeLines(raw, max = 12)
        val quickConclusionRaw = jsonObj["quickConclusion"].asStringOrNull()?.trim()?.takeIf { it.isNotBlank() }
            ?: quickLines.firstOrNull { !isInsightArtifactLine(it) }
            ?: title.take(ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS)
        val quickConclusionRawSafe = quickConclusionRaw.takeIf { s ->
            s.length < 4 || s.count { it == '!' } * 4 < s.length
        }.orEmpty()
        val keyPointsFromJson = jsonObj["keyPoints"]
            .asArrayOrNull()
            ?.mapNotNull { e -> e.asPrimitiveOrNull()?.content?.trim()?.takeIf { it.isNotBlank() } }
            ?.filterNot { isInsightArtifactLine(it) }
            ?.filterNot { isLowQualityInsightKeyPointLine(it) }
            ?.take(3)
            ?.ifEmpty { null }
        val keyPointsFallback = quickLines.drop(1)
            .filterNot { isInsightArtifactLine(it) }
            .filterNot { isLowQualityInsightKeyPointLine(it) }
        val keyPoints = keyPointsFromJson
            ?: keyPointsFallback.ifEmpty { listOf(quickConclusionRawSafe) }.filterNot { isInsightArtifactLine(it) }
                .filterNot { isLowQualityInsightKeyPointLine(it) }
                .take(3)
        val quickConclusion = refineQuickConclusionIfTooSimilarToTitle(
            quickConclusionRawSafe,
            title,
            keyPoints,
            trimmed,
        ).let { q ->
            val t = q.trim()
            if (t.isNotBlank() && isInsightArtifactLine(t)) title.trim().take(ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS) else t
        }
        val relevance = jsonObj["relevanceReason"].asStringOrNull()?.trim().orEmpty()
        val change = jsonObj["changeSummary"].asStringOrNull()?.trim().orEmpty()
        val estimatedReadMinutes = jsonObj["estimatedReadMinutes"].asIntOrNull()
            ?.coerceIn(1, 15)
            ?: (trimmed.length.coerceAtLeast(120) / 320).coerceIn(1, 15)
        val relLine = normalizeLines(relevance, 1).firstOrNull() ?: ""
        val chLine = normalizeLines(change, 1).firstOrNull() ?: ""
        val changeOut = when {
            !requestChangeSummary -> ""
            chLine.isBlank() -> ""
            shouldSuppressChangeSummaryLine(chLine) -> ""
            shouldSuppressChangeSummaryCrossBrand(title, trimmed, chLine) -> ""
            else -> chLine
        }
        val relevanceOut = when {
            !requestRelevanceReason -> ""
            else -> {
                val tagToTopic = rt.topicClassificationDataStore.getTagToTopic()
                val customTopics = rt.topicClassificationDataStore.getCustomTopics()
                val bundle = AiUserProfileConsumer.resolveForConsumption()
                val (anchorTagToTopic, anchorCustomTopics) = bundle.relevanceAnchors(
                    tagToTopic = tagToTopic,
                    customTopics = customTopics,
                )
                relLine.takeIf {
                    shouldDisplayArticleInsightRelevanceReason(it, anchorTagToTopic, anchorCustomTopics)
                }.orEmpty()
            }
        }
        val narrativeBodyRaw = jsonObj["narrativeBody"].asStringOrNull()?.trim().orEmpty()
        val narrativeBodyOut = narrativeBodyRaw
            .takeIf { it.isNotBlank() && !shouldSuppressInsightSentence(it) }
            ?.let(::sanitizeInsightNarrativeForDisplay)
            ?.takeIf { it.isNotBlank() && !shouldSuppressInsightSentence(it) }
            .orEmpty()
        val payload = linkedMapOf<String, Any>(
            "narrativeBody" to narrativeBodyOut,
            "quickConclusion" to quickConclusion,
            "keyPoints" to keyPoints,
            "estimatedReadMinutes" to estimatedReadMinutes,
            "relevanceReason" to relevanceOut,
            "changeSummary" to changeOut,
        )
        return Result.success(payload)
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}
