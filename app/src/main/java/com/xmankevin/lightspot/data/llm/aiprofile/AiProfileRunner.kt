package com.xmankevin.lightspot.data.llm.aiprofile
import android.util.Log
import com.xmankevin.lightspot.data.insight.profile.AiProfileNiFeatures
import com.xmankevin.lightspot.data.insight.profile.AiProfileNotInterestedFeatures
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot
import com.xmankevin.lightspot.data.insight.follow.FollowAttentionRank
import com.xmankevin.lightspot.data.insight.follow.FollowLayerWriteMode
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationUserContext
import com.xmankevin.lightspot.data.insight.follow.buildFollowLayerDiffHint
import com.xmankevin.lightspot.data.insight.profile.READING_FACT_PROMPT_WINDOW_MS
import com.xmankevin.lightspot.data.insight.profile.buildReadingFactsBlock
import com.xmankevin.lightspot.data.insight.profile.AiProfileReaderSummaryPrompt
import com.xmankevin.lightspot.data.insight.profile.resolveNotInterestedThemesForProfileWrite
import com.xmankevin.lightspot.data.insight.profile.filterRetainedReadingFacts
import com.xmankevin.lightspot.data.insight.profile.isClassificationIncrementalProfileRefresh
import com.xmankevin.lightspot.data.insight.profile.isReadingFactsOnlyIncrementalProfileRefresh
import com.xmankevin.lightspot.data.insight.follow.resolveFollowLayerWriteMode
import com.xmankevin.lightspot.data.insight.profile.resolveNiCountsForProfileRefresh
import com.xmankevin.lightspot.data.insight.profile.resolveNiFeaturesForProfileRefresh
import com.xmankevin.lightspot.data.insight.profile.writeKeepingLiveFacts
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.remote.DeepSeekModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.InferenceBatchTelemetry
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.PREFIX_CACHE_KEY_ARTICLE
import com.xmankevin.lightspot.data.llm.favoritesummary.isProfileEmptyShellOrRefusalRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.profileRawHasUsableReaderSummary
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedRssSourceCleanup
import com.xmankevin.lightspot.data.llm.withInferenceContext
import com.xmankevin.lightspot.data.llm.engine.generateOnDeviceWithEmptyShellRecovery
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
private const val TAG = "LightSpot/AiProfileRunner"
private const val READER_SUMMARY_MAX = 400
private const val NI_SAMPLE_TITLES_MAX = 8

private data class FollowLayerFields(
    val topTopics: List<String>,
    val topTags: List<String>,
    val topicCount: Int,
    val tagCount: Int,
)

class AiProfileRunner(
    private val llmTaskRouter: LlmTaskRouter,
) {
    private val rt get() = AiProfileGraph.require()
    data class RunResult(
        val success: Boolean,
        val profile: AiUserProfile?,
        val profileBefore: AiUserProfile? = null,
        val failureReason: String? = null,
        val usedCloud: Boolean = false,
        val durationMs: Long = 0L,
        val stageCollectMs: Long = 0L,
        val stageNiMs: Long = 0L,
        val stageLlmMs: Long = 0L,
        /** 云端路径实际使用的模型展示名（全量 Pro / 增量 Flash）；端侧为 null。 */
        val cloudPipelineDescription: String? = null,
        /** LLM 成功但展示层快照与 previous 无可见差异：不 bump 无意义字段；历史仍由 Scheduler 写入。 */
        val noVisibleChange: Boolean = false,
    )

    suspend fun run(
        trigger: AiProfileRefreshTrigger,
        foregroundTaskId: String? = null,
    ): RunResult = withContext(Dispatchers.IO) {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.AI_USER_PROFILE)) {
            return@withContext RunResult(success = false, profile = null, failureReason = "能力已关闭")
        }
        val t0 = System.currentTimeMillis()
        // v14810 优化1：升级后首次画像流程先做一次 RSS 源名历史清理（幂等）
        NotInterestedRssSourceCleanup.runOnceIfNeeded(rt.appContext)
        val previous = rt.aiUserProfileDataStore.getProfile()
        try {
            updatePhase(foregroundTaskId, "收集特征⋯")
            val tCollect = System.currentTimeMillis()
            val userCtx = TopicClassificationUserContext.load(rt.topicClassificationDataStore)
            val snapshot = rt.topicClassificationDataStore.getFollowAttentionMatchSnapshot()
            val snapshotAt = snapshot?.updatedAtMillis ?: 0L
            val followWriteMode = resolveFollowLayerWriteMode(trigger, previous, snapshotAt)
            val followLayer = resolveFollowLayerFields(followWriteMode, previous, trigger)
            val stageCollectMs = (System.currentTimeMillis() - tCollect).coerceAtLeast(0L)

            val niLinks = rt.notInterestedDataStore.getNotInterestedLinks()
            val liveNiLinkCount = niLinks.size
            val liveNiVectorCount = countNiVectors(niLinks)
            val (niLinkCount, niVectorCount) = resolveNiCountsForProfileRefresh(
                previous = previous,
                trigger = trigger,
                liveLinkCount = liveNiLinkCount,
                liveVectorCount = liveNiVectorCount,
            )

            val classificationIncremental = isClassificationIncrementalProfileRefresh(trigger) && previous != null
            val readingFactsOnly = isReadingFactsOnlyIncrementalProfileRefresh(trigger) && previous != null
            val freezeNiFromPrevious =
                (classificationIncremental || readingFactsOnly) && liveNiLinkCount > 0

            updatePhase(
                foregroundTaskId,
                if (freezeNiFromPrevious) "保留排斥侧⋯" else "分析不感兴趣⋯",
            )
            val tNi = System.currentTimeMillis()
            val niFeatures = if (freezeNiFromPrevious) {
                resolveNiFeaturesForProfileRefresh(
                    previous = previous,
                    fresh = AiProfileNiFeatures(emptyList(), emptyList()),
                    trigger = trigger,
                    liveLinkCount = liveNiLinkCount,
                )
            } else {
                val freshNiFeatures = AiProfileNotInterestedFeatures.compute()
                resolveNiFeaturesForProfileRefresh(
                    previous = previous,
                    fresh = freshNiFeatures,
                    trigger = trigger,
                    liveLinkCount = liveNiLinkCount,
                )
            }
            val stageNiMs = (System.currentTimeMillis() - tNi).coerceAtLeast(0L)

            updatePhase(foregroundTaskId, "生成画像总结⋯")
            val tLlm = System.currentTimeMillis()
            val followBlock = buildAiProfileFollowBlock(
                followLayer.topTopics,
                followLayer.topTags,
                followLayer.topicCount,
                followLayer.tagCount,
                userCtx,
            )
            val niBlock = buildAiProfileNiBlock(niFeatures, niLinkCount, niVectorCount)
            val favoriteLinks = rt.favoritesDataStore.getFavoriteLinks()
            val factsAsOf = System.currentTimeMillis()
            // 落库按洞察口径留 1 年；写进读者总结的仍只取近 7 天和收藏，不让旧阅读挤掉近况。
            val retainedReadingFacts = filterRetainedReadingFacts(
                previous?.readingFacts.orEmpty(),
                favoriteLinks,
                factsAsOf,
            )
            val promptFacts = filterRetainedReadingFacts(
                retainedReadingFacts,
                favoriteLinks,
                factsAsOf,
                retentionMs = READING_FACT_PROMPT_WINDOW_MS,
            )
            val readingFactsBlock = buildReadingFactsBlock(promptFacts, rt.insightMatchStores.liveTriageLabels())
            val diffHintForPrompt = when {
                followWriteMode == FollowLayerWriteMode.SkipFollowLayer &&
                    (
                        trigger == AiProfileRefreshTrigger.IncrementalAfterClassification ||
                            trigger == AiProfileRefreshTrigger.IncrementalFavoriteRemoval
                        ) ->
                    previous?.followLayerDiffHint?.trim().orEmpty()
                else -> ""
            }
            val summaryResult = generateReaderSummary(
                followBlock = followBlock,
                niBlock = niBlock,
                readingFactsBlock = readingFactsBlock,
                previousSummary = previous?.readerSummary,
                fallbackThemes = niFeatures.themes,
                trigger = trigger,
                followLayerDiffHint = diffHintForPrompt,
                foregroundTaskId = foregroundTaskId,
                liveNiLinkCount = liveNiLinkCount,
            )
            val stageLlmMs = (System.currentTimeMillis() - tLlm).coerceAtLeast(0L)

            val usedCloud = !llmTaskRouter.willUseOnDeviceForCapability(AiCapability.AI_USER_PROFILE)
            val cloudPipelineDescription = if (usedCloud) {
                DeepSeekModel.displayNameForAiProfileCloudRefresh(trigger)
            } else {
                null
            }
            val summarySuccess = summaryResult.isSuccess
            if (!summarySuccess) {
                Log.w(TAG, "LLM summary failed trigger=$trigger", summaryResult.exceptionOrNull())
                return@withContext RunResult(
                    success = false,
                    profile = previous,
                    profileBefore = previous,
                    failureReason = summaryResult.exceptionOrNull()?.message?.take(120),
                    usedCloud = usedCloud,
                    durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                    stageCollectMs = stageCollectMs,
                    stageNiMs = stageNiMs,
                    stageLlmMs = stageLlmMs,
                    cloudPipelineDescription = cloudPipelineDescription,
                )
            }

            val llmOutput = summaryResult.getOrThrow()
            val readerSummary = llmOutput.readerSummary
            if (readerSummary.length > READER_SUMMARY_MAX) {
                Log.w(TAG, "readerSummary length=${readerSummary.length} exceeds $READER_SUMMARY_MAX, keep full text")
            }
            if (niFeatures.sampleTitles.size > NI_SAMPLE_TITLES_MAX) {
                Log.w(TAG, "sampleTitles size=${niFeatures.sampleTitles.size} exceeds $NI_SAMPLE_TITLES_MAX, data-side capped")
            }
            val resolvedNiThemes = resolveNotInterestedThemesForProfileWrite(
                trigger = trigger,
                previous = previous,
                llmThemes = llmOutput.notInterestedThemes,
                fallbackThemes = niFeatures.themes,
                liveNiLinkCount = liveNiLinkCount,
            )
            val now = System.currentTimeMillis()
            val syncedAt = when (followWriteMode) {
                FollowLayerWriteMode.RewriteFollowLayer -> snapshotAt.takeIf { it > 0L } ?: now
                FollowLayerWriteMode.SkipFollowLayer -> previous?.followLayerSyncedAtMillis ?: 0L
            }
            val profile = AiUserProfile(
                readerSummary = readerSummary,
                topFollowTopics = followLayer.topTopics,
                topFollowTags = followLayer.topTags,
                notInterestedThemes = resolvedNiThemes,
                notInterestedSampleTitles = niFeatures.sampleTitles.take(NI_SAMPLE_TITLES_MAX),
                followTopicCount = followLayer.topicCount,
                followTagMappingCount = followLayer.tagCount,
                notInterestedLinkCount = niLinkCount,
                notInterestedVectorCount = niVectorCount,
                generatedAtMillis = now,
                followLayerSyncedAtMillis = syncedAt,
                followLayerDiffHint = "",
                readingFacts = retainedReadingFacts,
                readingFactsUpdatedAtMillis = previous?.readingFactsUpdatedAtMillis ?: 0L,
            )
            val beforeSnap = AiUserProfileHistorySnapshot.from(previous)
            val afterSnap = AiUserProfileHistorySnapshot.from(profile)
            if (previous != null && !AiUserProfileHistorySnapshot.hasVisibleDiff(beforeSnap, afterSnap)) {
                val syncedOnly = previous.copy(
                    generatedAtMillis = now.coerceAtLeast(previous.readingFactsUpdatedAtMillis),
                    readingFacts = profile.readingFacts,
                    followLayerSyncedAtMillis = syncedAt,
                    followLayerDiffHint = "",
                )
                refreshReadingInsightLayer(
                    rt.aiUserProfileDataStore.writeKeepingLiveFacts(syncedOnly, favoriteLinks, factsAsOf),
                )
                Log.i(TAG, "profile run produced no visible change trigger=$trigger, sync metadata only")
                return@withContext RunResult(
                    success = true,
                    profile = syncedOnly,
                    profileBefore = previous,
                    noVisibleChange = true,
                    usedCloud = usedCloud,
                    durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                    stageCollectMs = stageCollectMs,
                    stageNiMs = stageNiMs,
                    stageLlmMs = stageLlmMs,
                    cloudPipelineDescription = cloudPipelineDescription,
                )
            }
            val written = rt.aiUserProfileDataStore.writeKeepingLiveFacts(profile, favoriteLinks, factsAsOf)
            FollowAttentionRank.refreshTopicSnapshot()
            refreshReadingInsightLayer(written)

            RunResult(
                success = true,
                profile = profile,
                profileBefore = previous,
                usedCloud = usedCloud,
                durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                stageCollectMs = stageCollectMs,
                stageNiMs = stageNiMs,
                stageLlmMs = stageLlmMs,
                cloudPipelineDescription = cloudPipelineDescription,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "run failed trigger=$trigger", e)
            RunResult(
                success = false,
                profile = previous,
                profileBefore = previous,
                failureReason = e.message?.take(120) ?: "未知错误",
                durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
            )
        }
    }

    /** 画像已经写好；洞察这一层失败只记日志，不把画像任务判成失败。 */
    private suspend fun refreshReadingInsightLayer(profile: AiUserProfile) {
        try {
            generateReadingInsightLayer(
                store = rt.aiUserProfileDataStore,
                profile = profile,
                stores = rt.insightMatchStores,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "reading insight layer failed, profile kept", e)
        }
    }

    private suspend fun resolveFollowLayerFields(
        writeMode: FollowLayerWriteMode,
        previous: AiUserProfile?,
        trigger: AiProfileRefreshTrigger,
    ): FollowLayerFields {
        if (writeMode == FollowLayerWriteMode.SkipFollowLayer && previous != null) {
            return FollowLayerFields(
                topTopics = previous.topFollowTopics,
                topTags = previous.topFollowTags,
                topicCount = previous.followTopicCount,
                tagCount = previous.followTagMappingCount,
            )
        }
        val rankInputs = FollowAttentionRank.computeRankInputs()
        val (topTopics, topTags) = FollowAttentionRank.computeForProfile()
        if (previous != null && writeMode == FollowLayerWriteMode.RewriteFollowLayer) {
            val hint = buildFollowLayerDiffHint(
                previous,
                topTopics,
                topTags,
                rankInputs.topicFollowCount,
                rankInputs.tagFollowCount,
            )
            if (hint.isNotBlank() &&
                (
                    trigger == AiProfileRefreshTrigger.IncrementalAfterClassification ||
                        trigger == AiProfileRefreshTrigger.IncrementalFavoriteRemoval
                    )
            ) {
                val syncedAt = rt.topicClassificationDataStore
                    .getFollowAttentionMatchSnapshot()
                    ?.updatedAtMillis ?: System.currentTimeMillis()
                rt.aiUserProfileDataStore.updateProfile { current ->
                    (current ?: previous).copy(
                        topFollowTopics = topTopics,
                        topFollowTags = topTags,
                        followTopicCount = rankInputs.topicFollowCount,
                        followTagMappingCount = rankInputs.tagFollowCount,
                        followLayerDiffHint = hint,
                        followLayerSyncedAtMillis = syncedAt,
                    )
                }
            }
        }
        return FollowLayerFields(
            topTopics = topTopics,
            topTags = topTags,
            topicCount = rankInputs.topicFollowCount,
            tagCount = rankInputs.tagFollowCount,
        )
    }

    private suspend fun generateReaderSummary(
        followBlock: String,
        niBlock: String,
        readingFactsBlock: String,
        previousSummary: String?,
        fallbackThemes: List<String>,
        trigger: AiProfileRefreshTrigger,
        followLayerDiffHint: String,
        foregroundTaskId: String?,
        liveNiLinkCount: Int,
    ): Result<AiProfileLlmOutput> {
        val incrementalHint = buildAiProfileIncrementalHint(trigger, followLayerDiffHint, liveNiLinkCount)
        val hasNotInterestedRecords = liveNiLinkCount > 0
        val useOnDevice = llmTaskRouter.willUseOnDeviceForCapability(AiCapability.AI_USER_PROFILE)
        val rawResult = if (useOnDevice) {
            generateOnDeviceSummary(
                followBlock,
                niBlock,
                readingFactsBlock,
                previousSummary,
                incrementalHint,
                foregroundTaskId,
                hasNotInterestedRecords,
            )
        } else {
            generateCloudSummary(
                followBlock,
                niBlock,
                readingFactsBlock,
                previousSummary,
                incrementalHint,
                trigger,
                foregroundTaskId,
                hasNotInterestedRecords,
            )
        }
        return rawResult.map { raw ->
            parseAiProfileLlmOutput(raw, fallbackThemes)
        }
    }

    private suspend fun generateOnDeviceSummary(
        followBlock: String,
        niBlock: String,
        readingFactsBlock: String,
        previousSummary: String?,
        incrementalHint: String?,
        foregroundTaskId: String?,
        hasNotInterestedRecords: Boolean,
    ): Result<String> {
        val isIncremental = incrementalHint != null
        val userPrompt = buildString {
            appendLine("根据下列结构化特征生成 JSON：readerSummary + notInterestedThemes。")
            appendLine()
            if (!previousSummary.isNullOrBlank()) {
                appendLine("【上一轮总结（修订基准，勿丢弃仍有效的表述）】")
                appendLine(previousSummary)
                appendLine()
            }
            incrementalHint?.let {
                appendLine("【增量说明】$it")
                appendLine()
            }
            appendLine("【关注侧特征】")
            appendLine(followBlock)
            appendLine()
            appendLine("【不感兴趣侧特征】")
            appendLine(niBlock)
            appendLine()
            if (readingFactsBlock.isNotBlank()) {
                appendLine(readingFactsBlock)
                appendLine()
            }
            AiProfileReaderSummaryPrompt.appendOutputRequirements(
                builder = this,
                hasReadingFacts = readingFactsBlock.isNotBlank(),
                isIncremental = isIncremental,
                hasNotInterestedRecords = hasNotInterestedRecords,
            )
        }
        return generateReaderSummary(userPrompt, foregroundTaskId)
    }

    internal suspend fun generateReaderSummary(
        userPrompt: String,
        foregroundTaskId: String? = null,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("AiProfileRunner.generateReaderSummary") {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.AI_USER_PROFILE)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val taskId = foregroundTaskId?.takeIf { it.isNotBlank() }
        fun trimRaw(raw: String): String =
            raw.trim().also { trimmed ->
                if (trimmed.length > 400) {
                    Log.w(TAG, "generateAiUserProfileReaderSummary length=${trimmed.length} exceeds 400, keep full text")
                }
            }
        if (llmTaskRouter.willUseOnDeviceForCapability(AiCapability.AI_USER_PROFILE)) {
            suspend fun executeOnDevice(): Result<String> = with(llmTaskRouter) {
                val systemPrompt = "你是资讯阅读助手。请根据输入直接输出结果，禁止输出思考过程。$NO_THINK"
                val fl = llmTaskRouter.resolveForcedLevel(AiCapability.AI_USER_PROFILE)
                val loaded = llmTaskRouter.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.ARTICLE_SUMMARY,
                    forcedLevel = fl,
                    capability = AiCapability.AI_USER_PROFILE,
                ) || llmTaskRouter.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = TaskType.ARTICLE_SUMMARY,
                    forcedLevel = fl,
                )
                if (!loaded) {
                    return@with Result.failure(RuntimeException("主模型已部署但加载失败，请从设置中重新部署或重试"))
                }
                llmTaskRouter.setDraftLengthForTaskType(TaskType.ARTICLE_SUMMARY)
                llmTaskRouter.configureThinkingForTaskType(TaskType.ARTICLE_SUMMARY)
                llmTaskRouter.generateOnDeviceWithEmptyShellRecovery(
                    logLabel = "generateAiUserProfileReaderSummary",
                    capability = AiCapability.AI_USER_PROFILE,
                    taskType = TaskType.ARTICLE_SUMMARY,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxNewTokens = 512,
                    prefixCacheKey = PREFIX_CACHE_KEY_ARTICLE,
                    timeoutMs = 300_000L,
                    isEmptyShell = ::isProfileEmptyShellOrRefusalRaw,
                ) { raw ->
                    if (profileRawHasUsableReaderSummary(raw)) Result.success(raw)
                    else Result.failure(RuntimeException("端侧解析失败"))
                }.map(::trimRaw)
            }
            suspend fun enqueue(): Result<String> {
                val reportToInferenceTaskList = taskId == null
                return try {
                    if (reportToInferenceTaskList) {
                        rt.onDeviceTaskQueue.run(
                            slot = ModelSlot.SUMMARY,
                            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
                            isBackgroundBatch = false,
                            articleTitle = null,
                            articleLink = null,
                        ) { executeOnDevice() }
                    } else {
                        val batchTaskId = InferenceBatchTelemetry.currentTaskId()
                        if (batchTaskId != null) {
                            rt.onDeviceTaskQueue.run(
                                slot = ModelSlot.SUMMARY,
                                taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
                                isBackgroundBatch = false,
                                articleTitle = null,
                                articleLink = null,
                                taskIdOverride = batchTaskId,
                                externalCoordinatorLifecycle = true,
                            ) { executeOnDevice() }
                        } else {
                            rt.onDeviceTaskQueue.run(
                                slot = ModelSlot.SUMMARY,
                                taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
                                isBackgroundBatch = true,
                                articleTitle = null,
                                articleLink = null,
                            ) { executeOnDevice() }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: InboxTriageDuplicateException) {
                    Result.failure(e)
                } catch (e: RuntimeException) {
                    if (e.message == "推理任务入队被拒绝") Result.failure(e) else throw e
                }
            }
            return if (taskId != null) {
                InferenceBatchTelemetry.withBatchTask(taskId) { enqueue() }
            } else {
                enqueue()
            }
        }
        suspend fun invokeCloud(): Result<String> = llmTaskRouter.runCapabilityPrompt(
            capability = AiCapability.AI_USER_PROFILE,
            taskLabel = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            userPrompt = userPrompt,
            taskType = TaskType.ARTICLE_SUMMARY,
            maxNewTokens = 512,
            reportToInferenceTaskList = taskId == null,
        ).map(::trimRaw)
        return if (taskId != null) {
            InferenceBatchTelemetry.withBatchTask(taskId) { invokeCloud() }
        } else {
            invokeCloud()
        }
    }

    private suspend fun generateCloudSummary(
        followBlock: String,
        niBlock: String,
        readingFactsBlock: String,
        previousSummary: String?,
        incrementalHint: String?,
        trigger: AiProfileRefreshTrigger,
        foregroundTaskId: String?,
        hasNotInterestedRecords: Boolean,
    ): Result<String> {
        val cloudModelId = DeepSeekModel.modelIdForAiProfileCloudRefresh(trigger)
        val cloudModelDisplay = DeepSeekModel.displayNameForAiProfileCloudRefresh(trigger)
        if (foregroundTaskId != null) {
            val labels = llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(
                AiCapability.AI_USER_PROFILE,
            )
            rt.inferenceTaskCoordinator.updateModelPipeline(
                foregroundTaskId,
                labels.second,
                cloudModelDisplay,
            )
        }
        val invoke = suspend {
            val isIncremental = !incrementalHint.isNullOrBlank()
            val userPrompt = buildString {
                if (!previousSummary.isNullOrBlank()) {
                    appendLine("【上一轮总结（修订基准，勿丢弃仍有效的表述）】")
                    appendLine(previousSummary)
                    appendLine()
                }
                incrementalHint?.let {
                    appendLine("【增量说明】$it")
                    appendLine()
                }
                appendLine("【关注侧特征】")
                appendLine(followBlock)
                appendLine()
                appendLine("【不感兴趣侧特征】")
                appendLine(niBlock)
                appendLine()
                if (readingFactsBlock.isNotBlank()) {
                    appendLine(readingFactsBlock)
                    appendLine()
                }
                AiProfileReaderSummaryPrompt.appendOutputRequirements(
                    builder = this,
                    hasReadingFacts = readingFactsBlock.isNotBlank(),
                    isIncremental = isIncremental,
                    hasNotInterestedRecords = hasNotInterestedRecords,
                )
            }
            llmTaskRouter.invokeCloudLlmForCapability(
                capability = AiCapability.AI_USER_PROFILE,
                systemPrompt = AiProfileReaderSummaryPrompt.SYSTEM,
                userPrompt = userPrompt,
                maxTokens = 512,
                output = CloudLlmOutput.JSON,
                temperature = 0.35f,
                modelOverride = cloudModelId,
            )
        }
        return if (foregroundTaskId != null) {
            InferenceBatchTelemetry.withBatchTask(foregroundTaskId) {
                withInferenceContext(foregroundTaskId) { invoke() }
            }
        } else {
            invoke()
        }
    }

    private suspend fun countNiVectors(links: Set<String>): Int {
        val ni = rt.notInterestedVectorStore
        if (!ni.isAvailable() || links.isEmpty()) return 0
        return ni.getVectorsByIds(links).count { it.value.isNotEmpty() }
    }

    private fun updatePhase(foregroundTaskId: String?, phase: String) {
        if (foregroundTaskId.isNullOrBlank()) return
        rt.inferenceTaskCoordinator.updatePhase(foregroundTaskId, phase)
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 2
    }
}
