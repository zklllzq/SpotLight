package com.xmankevin.lightspot.data.llm.topicclassify
import android.util.Log
import com.xmankevin.lightspot.data.insight.follow.FollowAttentionRank
import com.xmankevin.lightspot.data.insight.topic.TOPIC_CLASSIFICATION_BATCH_SIZE
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationRunGuard
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationUserContext
import com.xmankevin.lightspot.data.insight.topic.buildTopicClassificationPromptExtras
import com.xmankevin.lightspot.data.insight.topic.buildTopicClassificationTopicListHint
import com.xmankevin.lightspot.data.insight.topic.filterTagsForClassification
import com.xmankevin.lightspot.data.insight.topic.resolveClassifiedTopic
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_FAILED
import com.xmankevin.lightspot.native.MnnNative
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.favoritesummary.evaluateTopicClassificationQuality
import com.xmankevin.lightspot.data.llm.favoritesummary.normalizeTopicClassificationLines
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
class TopicClassificationRunner(
    private val llm: LlmTaskRouter,
) {
    private val rt get() = AiRunnerGraph.require()
    suspend fun runTopicClassification(
        tags: List<String>,
        apiKey: String? = null,
        customTopicsRef: List<String>? = null
    ): Result<Unit> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicClassificationRunner.runTopicClassification") {
        val topicDs = rt.topicClassificationDataStore
        val userCtx = TopicClassificationUserContext.load(topicDs)
        val effectiveTags = filterTagsForClassification(tags, userCtx)
        if (effectiveTags.isEmpty()) {
            topicDs.setClassificationStatus(TOPIC_STATUS_COMPLETED)
            TopicClassificationRunGuard.completeRun()
            persistTopicTagUniverseSignatureForIncrementalDedup()
            try {
                FollowAttentionRank.refreshTopicSnapshot()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "runTopicClassification: refreshTopicSnapshot failed", e)
            }
            enqueueAiProfileAfterClassification()
            return Result.success(Unit)
        }
        if (llm.isCapabilityDisabled(AiCapability.AI_TOPIC_CLASSIFY)) {
            topicDs.setClassificationStatus(TOPIC_STATUS_COMPLETED)
            TopicClassificationRunGuard.completeRun()
            return Result.failure(AiCapabilityDisabledException())
        }
        val promptExtras = buildTopicClassificationPromptExtras(userCtx, customTopicsRef)
        val choice = rt.engineAccess.dataStore.modelChoiceTopicClassify.first()
        val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
        if (!useOnDevice) {
            return try {
                val cloudResult = llm.reportCloudTask(
                    InferenceTaskCoordinator.TASK_TYPE_TOPIC_CLASSIFY,
                    cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.AI_TOPIC_CLASSIFY),
                ) {
                    classifyTagsToTopicsCloud(effectiveTags, customTopicsRef, promptExtras, userCtx)
                }
                cloudResult.fold(
                    onSuccess = { mapping ->
                        topicDs.mergeTagToTopic(mapping)
                        topicDs.setClassificationStatus(TOPIC_STATUS_COMPLETED)
                        TopicClassificationRunGuard.completeRun()
                        persistTopicTagUniverseSignatureForIncrementalDedup()
                        try {
                            FollowAttentionRank.refreshTopicSnapshot()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            Log.w(TAG, "runTopicClassification: refreshTopicSnapshot failed", e)
                        }
                        enqueueAiProfileAfterClassification()
                        Result.success(Unit)
                    },
                    onFailure = { e ->
                        if (e is CancellationException) {
                            TopicClassificationRunGuard.cancelRun(topicDs)
                        } else {
                            TopicClassificationRunGuard.completeRun()
                            topicDs.setClassificationStatus(TOPIC_STATUS_FAILED)
                        }
                        Result.failure(e)
                    }
                )
            } catch (e: CancellationException) {
                TopicClassificationRunGuard.cancelRun(topicDs)
                throw e
            } catch (e: Throwable) {
                TopicClassificationRunGuard.completeRun()
                topicDs.setClassificationStatus(TOPIC_STATUS_FAILED)
                Result.failure(e)
            }
        }
        val fl = llm.resolveForcedLevel(AiCapability.AI_TOPIC_CLASSIFY)
        val loaded = llm.ensureEngineLoaded(
            ModelSlot.SUMMARY,
            taskType = TaskType.TOPIC_CLASSIFY,
            forcedLevel = fl,
            capability = AiCapability.AI_TOPIC_CLASSIFY,
        )
        if (!loaded) {
            TopicClassificationRunGuard.completeRun()
            topicDs.setClassificationStatus(TOPIC_STATUS_FAILED)
            return Result.failure(RuntimeException("端侧模型加载失败，请确认已部署并重试"))
        }
        llm.setDraftLengthForTaskType(TaskType.TOPIC_CLASSIFY)
        llm.configureThinkingForTaskType(TaskType.TOPIC_CLASSIFY)
        llm.reportPhase("分类中")
        val topicsRef = customTopicsRef?.filter { it.isNotBlank() }?.distinct()
        val batchSize = TOPIC_CLASSIFICATION_BATCH_SIZE
        val batches = effectiveTags.chunked(batchSize)
        val customAll = (userCtx.customTopics + (topicsRef ?: emptyList())).distinct()
        val topicListHint = buildTopicClassificationTopicListHint(customAll)
        return try {
            for ((batchIdx, batch) in batches.withIndex()) {
                llm.reportPhase("分类中 (${batchIdx + 1}/${batches.size})")
                val tagLines = batch.joinToString("\n")
                val systemPrompt =
                    "你是标签分类器。输入N个标签，输出N行主题词，一一对应。" +
                    topicListHint +
                    "禁止输出编号、解释。${NO_THINK}" +
                    (if (promptExtras.isNotBlank()) "\n$promptExtras" else "")
                val userPrompt =
                    "将以下${batch.size}个标签分别归类，每行输出一个主题词：\n$tagLines"
                val rawFirst = llm.generateWithTimeout(
                    systemPrompt,
                    userPrompt,
                    maxNewTokens = batch.size * 16,
                    freeformSummaryGreedyDecode = true,
                ).getOrElse { e ->
                    if (e is CancellationException) {
                        TopicClassificationRunGuard.cancelRun(topicDs)
                    } else {
                        TopicClassificationRunGuard.completeRun()
                        topicDs.setClassificationStatus(TOPIC_STATUS_FAILED)
                    }
                    return Result.failure(e)
                }
                val raw = if (OnDeviceOutputAnomalyPolicy.isCharRepeatOutput(rawFirst)) {
                    Log.w(TAG, "runTopicClassification: 输出疑似重复字符乱码，重试一次")
                    llm.generateWithTimeout(
                        systemPrompt,
                        userPrompt,
                        maxNewTokens = (batch.size * 12).coerceAtLeast(32),
                        freeformSummaryGreedyDecode = true,
                    )
                        .getOrElse { rawFirst }
                } else {
                    rawFirst
                }
                var topics = normalizeTopicClassificationLines(raw, batch)
                val firstQuality = evaluateTopicClassificationQuality(batch.size, topics)
                if (!firstQuality.accepted) {
                    Log.w(
                        TAG,
                        "runTopicClassification: output quality rejected reason=${firstQuality.reason} " +
                            "lines=${topics.size}/${batch.size}, retry once with strict line prompt",
                    )
                    withContext(Dispatchers.IO) { MnnNative.waitForGenerationIdle(5_000L) }
                    MnnNative.resetLlmSession()
                    val retrySystemPrompt =
                        "你是标签分类器。必须输出恰好${batch.size}行，每行只写一个主题词，与输入标签顺序一一对应。" +
                            topicListHint +
                            "禁止提前结束，禁止输出编号、解释或空行。${NO_THINK}" +
                            (if (promptExtras.isNotBlank()) "\n$promptExtras" else "")
                    val retryUserPrompt =
                        "输入标签共${batch.size}个。请输出恰好${batch.size}行主题词：\n$tagLines"
                    val retryRaw = llm.generateWithTimeout(
                        retrySystemPrompt,
                        retryUserPrompt,
                        maxNewTokens = (batch.size * 24).coerceAtLeast(64),
                        freeformSummaryGreedyDecode = true,
                    ).getOrNull()
                    val retryTopics = retryRaw
                        ?.let { normalizeTopicClassificationLines(it, batch) }
                        .orEmpty()
                    val retryQuality = evaluateTopicClassificationQuality(batch.size, retryTopics)
                    if (retryQuality.accepted) {
                        Log.i(
                            TAG,
                            "runTopicClassification: strict line retry accepted lines=${retryTopics.size}/${batch.size}",
                        )
                        topics = retryTopics
                    } else {
                        Log.w(
                            TAG,
                            "runTopicClassification: strict line retry rejected reason=${retryQuality.reason} " +
                                "lines=${retryTopics.size}/${batch.size}; keep first output with fallback resolution",
                        )
                    }
                }
                val batchUpdates = mutableMapOf<String, String>()
                batch.forEachIndexed { index, tag ->
                    val resolved = topics.getOrElse(index) { "" }.take(32)
                    batchUpdates[tag] = resolveClassifiedTopic(resolved, tag, userCtx)
                }
                topicDs.mergeTagToTopic(batchUpdates)
            }
            topicDs.setClassificationStatus(TOPIC_STATUS_COMPLETED)
            TopicClassificationRunGuard.completeRun()
            persistTopicTagUniverseSignatureForIncrementalDedup()
            try {
                FollowAttentionRank.refreshTopicSnapshot()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "runTopicClassification: refreshTopicSnapshot failed", e)
            }
            enqueueAiProfileAfterClassification()
            Result.success(Unit)
        } catch (e: CancellationException) {
            TopicClassificationRunGuard.cancelRun(topicDs)
            throw e
        } catch (e: Throwable) {
            TopicClassificationRunGuard.completeRun()
            topicDs.setClassificationStatus(TOPIC_STATUS_FAILED)
            Result.failure(e)
        }
    }

    suspend fun enqueueAiProfileAfterClassification() {
        if (!rt.isAiProfileSchedulerInitialized()) return
        rt.aiProfileScheduler.enqueueAfterTopicClassification()
    }

    suspend fun persistTopicTagUniverseSignatureForIncrementalDedup() {
        withContext(Dispatchers.IO) {
            val favLinks = rt.favoritesDataStore.getFavoriteLinks()
            val hiddenTags = rt.topicClassificationDataStore.getHiddenTags()
            val entries = rt.favoriteAutoSummaryDataStore.getAll()
            val allTags = entries
                .filterKeys { it in favLinks }
                .values
                .asSequence()
                .flatMap { e -> e.tags.asSequence() }
                .map { it.trim() }
                .filter { it.isNotBlank() && it !in hiddenTags }
                .toSet()
            val signature = allTags.sorted().joinToString("\u0001")
            rt.topicClassificationDataStore.setLastIncrementalSignature(signature)
        }
    }

    /** JNI garbage（单字符高占比重复）时整段不可用，触发一次降 token 重试。 */

    private suspend fun classifyTagsToTopicsCloud(
        tags: List<String>,
        customTopicsRef: List<String>?,
        promptExtras: String?,
        userCtx: TopicClassificationUserContext?,
    ): Result<Map<String, String>> {
        if (tags.isEmpty()) return Result.success(emptyMap())
        val batchSize = TOPIC_CLASSIFICATION_BATCH_SIZE
        val batches = tags.chunked(batchSize)
        val result = mutableMapOf<String, String>()
        val allowedTopics = LlmTaskRouter.ALLOWED_TOPICS
        val customAll = (
            (userCtx?.customTopics ?: emptySet()) +
                (customTopicsRef ?: emptyList())
            ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val topicListHint = buildTopicClassificationTopicListHint(customAll, allowedTopics)
        for (batch in batches) {
            val tagLines = batch.joinToString("\n")
            val extrasBlock = promptExtras?.trim()?.takeIf { it.isNotBlank() }?.let { "$it\n\n" }.orEmpty()
            val userPrompt = """${extrasBlock}将以下每个标签归类到一个主题词。
$topicListHint
每行输入一个标签，每行输出对应的主题词，行数与输入一致，不要编号、不要解释。

$tagLines"""
            val systemContent = buildString {
                append("你只输出主题词，每行一个，与输入标签一一对应。$topicListHint 不要解释。")
                if (!promptExtras.isNullOrBlank()) {
                    append("\n须尊重用户已确定的标签—主题映射示例，勿覆盖。")
                }
            }
            val maxTokens = (batch.size * 8).coerceIn(256, 2048)
            suspend fun requestBatch(): String {
                val raw = llm.invokeCloudLlmForCapability(
                    capability = AiCapability.AI_TOPIC_CLASSIFY,
                    systemPrompt = systemContent,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens,
                    output = CloudLlmOutput.TEXT,
                    temperature = 0.3f,
                )
                return raw.getOrElse { throw it }
            }
            var raw = requestBatch()
            var topics = normalizeTopicClassificationLines(raw, batch)
            var quality = evaluateTopicClassificationQuality(batch.size, topics)
            if (!quality.accepted) {
                raw = requestBatch()
                topics = normalizeTopicClassificationLines(raw, batch)
            }
            batch.forEachIndexed { index, tag ->
                val resolved = topics.getOrElse(index) { "" }.take(32)
                val topic = if (userCtx != null) {
                    resolveClassifiedTopic(resolved, tag, userCtx)
                } else {
                    when {
                        resolved.isBlank() -> "其他"
                        resolved in customAll.toSet() -> resolved
                        resolved in allowedTopics -> resolved
                        resolved.count { it.isLetterOrDigit() } == 0 -> "其他"
                        resolved.length >= 4 && resolved.toSet().size <= 2 -> "其他"
                        resolved.contains(Regex("[！!？?]{3,}")) -> "其他"
                        else -> "其他"
                    }
                }
                result[tag] = topic
            }
        }
        return Result.success(result)
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}
