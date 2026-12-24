package com.xmankevin.lightspot.data.llm.inboxtriage
import com.xmankevin.lightspot.data.llm.cloud.CloudCredentialMissingException
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyStatsEngine
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyStatsSummary
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.InboxTriageNotInterestedAffinity
import com.xmankevin.lightspot.data.insight.triage.OnDeviceTriageRunOutcome
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriageAllPreSkipResult
import com.xmankevin.lightspot.data.insight.store.buildInboxTriagePromptSnippetForModel
import com.xmankevin.lightspot.data.insight.triage.mergePreSkipIntoSkipBucket
import com.xmankevin.lightspot.data.insight.triage.partitionInboxTriageByNotInterested
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import com.xmankevin.lightspot.native.MnnNative
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.inference.AiTaskLatencyTracker
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.prepareNpuSessionBeforeStructuredGenerate
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveEffectiveDeepSeekKey
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
class InboxTriageRunner(
    private val llm: LlmTaskRouter,
) {
    private val rt get() = AiRunnerGraph.require()

    private suspend fun invokeInboxTriageCloudText(
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        abortRemainingHttp: AtomicBoolean? = null,
    ): String {
        if (abortRemainingHttp?.get() == true) {
            inboxTriageParseDiag("cloud triage HTTP skipped: previous timeout")
            return ""
        }
        val result = llm.invokeCloudLlmForCapability(
            AiCapability.HOME_INBOX_TRIAGE,
            systemPrompt,
            userPrompt,
            maxTokens,
        )
        val err = result.exceptionOrNull()
        if (err != null && DeepSeekCallGuard.isTimeoutFailure(err)) {
            abortRemainingHttp?.set(true)
            inboxTriageParseDiag("cloud triage HTTP timeout via OkHttp")
        }
        return result.inboxTriageCloudTextOrEmpty()
    }

    private suspend fun <T> runInboxTriageOnDeviceQueued(
        articleTitle: String,
        reportToInferenceTaskList: Boolean,
        foregroundTaskId: String? = null,
        block: suspend () -> Result<T>,
    ): Result<T> {
        return try {
            rt.onDeviceTaskQueue.run(
                slot = ModelSlot.SUMMARY,
                taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
                isBackgroundBatch = !reportToInferenceTaskList,
                articleTitle = articleTitle,
                articleLink = null,
                taskIdOverride = foregroundTaskId.takeIf { reportToInferenceTaskList },
            ) { block() }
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

    private suspend fun materializeInboxTriageHeapsCancellable(
        items: List<FeedItem>,
        bucketByIndex: Map<Int, String>,
        assignments: Map<Int, InboxTriageAssignment>,
        seedCatalog: List<InboxTriageTopicEntry>,
        followedCatalog: List<InboxTriageTopicEntry> = emptyList(),
    ): List<com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord> =
        withContext(Dispatchers.Default) {
            val job = coroutineContext[kotlinx.coroutines.Job]
            materializeInboxTriageHeapsFromAssignments(
                items = items,
                bucketByIndex = bucketByIndex,
                assignments = assignments,
                seedCatalog = seedCatalog,
                shouldAbort = { job?.isCancelled == true },
                followedCatalog = followedCatalog,
            )
        }

    suspend fun triageInboxBuckets(
        items: List<FeedItem>,
        /** 是否向推理任务列表登记本任务；首页分流为单次调用，恒为 true 即可。 */
        reportToInferenceTaskList: Boolean = true,
        /** 已提前登记到推理任务队列的 AI 分流任务 ID；用于复用同一张任务卡。 */
        foregroundTaskId: String? = null,
        /**
         * 存储中待整理稍后阅读（至少 2 条时参与同任务第二遍排序）；与本轮 LATER 桶在推理内合并，
         * 避免首页再对相同资讯单独跑 [organizeReadLaterQueue]。
         */
        readLaterFeedItemsForUnifiedOrder: List<FeedItem> = emptyList(),
        /**
         * 仅端侧分批分流：每批合并后回调，供首页渐进刷新；云路径忽略。
         */
        onOnDeviceProgress: (suspend (InboxTriageBucketsResult, Set<String>) -> Unit)? = null,
        /**
         * 增量分流复用已有专题 id；重新分流必须 false，否则会把旧的上百个碎组再喂回去。
         */
        reuseExistingTopicCatalog: Boolean = true,
    ): Result<InboxTriageBucketsResult> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageRunner.triageInboxBuckets") {
        val emptyResult = InboxTriageBucketsResult(
            mapOf(
                InboxTriageBucketsResult.BUCKET_NOW to emptyList(),
                InboxTriageBucketsResult.BUCKET_LATER to emptyList(),
                InboxTriageBucketsResult.BUCKET_SKIP to emptyList(),
            ),
        )
        if (items.isEmpty()) return Result.success(emptyResult)
        if (llm.isCapabilityDisabled(AiCapability.HOME_INBOX_TRIAGE)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val notInterestedLinks = try {
            rt.notInterestedDataStore.getNotInterestedLinks()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "inbox_triage_not_interested_read_failed", e)
            emptySet()
        }
        val partition = partitionInboxTriageByNotInterested(items, notInterestedLinks)
        if (partition.toClassifyItems.isEmpty()) {
            return Result.success(buildInboxTriageAllPreSkipResult(partition.preSkipItems))
        }
        val compact = partition.toClassifyItems
        val preSkipItems = partition.preSkipItems
        if (llm.willUseOnDeviceForCapability(AiCapability.HOME_INBOX_TRIAGE)) {
            val readLaterForPrompt = readLaterFeedItemsForUnifiedOrder
            val articleTitle = buildInboxTriageArticleTitle(
                feedCount = compact.size,
                pendingReadLaterCount = readLaterForPrompt.size,
                onDevice = true,
            )
            return runInboxTriageOnDeviceQueued(
                articleTitle = articleTitle,
                reportToInferenceTaskList = reportToInferenceTaskList,
                foregroundTaskId = foregroundTaskId,
            ) {
                triageInboxBucketsOnDevice(
                    compact = compact,
                    preSkipItems = preSkipItems,
                    notInterestedLinks = notInterestedLinks,
                    readLaterFeedItemsForUnifiedOrder = readLaterFeedItemsForUnifiedOrder,
                    onOnDeviceProgress = onOnDeviceProgress,
                    reuseExistingTopicCatalog = reuseExistingTopicCatalog,
                )
            }
        }
        return triageInboxBucketsCloud(
            compact = compact,
            preSkipItems = preSkipItems,
            notInterestedLinks = notInterestedLinks,
            reportToInferenceTaskList = reportToInferenceTaskList,
            foregroundTaskId = foregroundTaskId,
            readLaterFeedItemsForUnifiedOrder = readLaterFeedItemsForUnifiedOrder,
            reuseExistingTopicCatalog = reuseExistingTopicCatalog,
        )
    }

    suspend fun triageInboxBucketsCloud(
        compact: List<FeedItem>,
        preSkipItems: List<FeedItem>,
        notInterestedLinks: Set<String>,
        reportToInferenceTaskList: Boolean,
        foregroundTaskId: String?,
        readLaterFeedItemsForUnifiedOrder: List<FeedItem>,
        reuseExistingTopicCatalog: Boolean,
    ): Result<InboxTriageBucketsResult> {
        val affinity = AiUserProfileConsumer.resolveInboxTriageNiAffinityByLink(
            notInterestedLinks,
            compact.map { it.link }.toSet(),
        )
        suspend fun executeCloudTriage(): Result<InboxTriageBucketsResult> {
            if (llm.resolveEffectiveDeepSeekKey().isBlank()) {
                return Result.failure(
                    CloudCredentialMissingException.deepSeek(),
                )
            }
            return triageInboxBucketsCloudExecute(
                compact = compact,
                preSkipItems = preSkipItems,
                notInterestedLinks = notInterestedLinks,
                affinityByLink = affinity,
                reuseExistingTopicCatalog = reuseExistingTopicCatalog,
            )
        }
        if (!reportToInferenceTaskList) return executeCloudTriage()
        val articleTitle = buildInboxTriageArticleTitle(
            feedCount = compact.size,
            pendingReadLaterCount = readLaterFeedItemsForUnifiedOrder.size,
            onDevice = false,
        )
        return llm.reportCloudTask(
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            articleTitle = articleTitle,
            articleLink = null,
            taskIdOverride = foregroundTaskId,
            cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.HOME_INBOX_TRIAGE),
        ) {
            executeCloudTriage()
        }
    }

    /**
     * 云端首页分流：NOW/LATER/SKIP 按 [CLOUD_INBOX_TRIAGE_BATCH_SIZE] 分批，最多 [CLOUD_INBOX_TRIAGE_PARALLELISM] 路并行 HTTP。
     * 专题：先编目，再同一次三列「索引|类别|堆名」；目录/已关注允许 1 篇成组，开集新堆至少 2 篇。
     * 异常组由统计规则圈出，不进分类 prompt；分流后由 [nameInboxTriageAnomalyAlerts] 单独起主题。稍后读不在云端二次推理。
     */
    suspend fun triageInboxBucketsCloudExecute(
        compact: List<FeedItem>,
        preSkipItems: List<FeedItem>,
        notInterestedLinks: Set<String>,
        affinityByLink: Map<String, Float>,
        reuseExistingTopicCatalog: Boolean,
    ): Result<InboxTriageBucketsResult> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageRunner.triageInboxBucketsCloudExecute") {
        val followCtx = try {
            resolveTriageFollowForPrompt()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "inbox_triage_follow_context_failed", e)
            null
        }
        val followBlock = followCtx?.toPromptBlock().orEmpty()
        val anomalyEngine = AnomalyStatsEngine()
        val anomalyStatsSummary: AnomalyStatsSummary = runCatching {
            anomalyEngine.computeSummary(compact)
        }.getOrElse {
            AnomalyStatsSummary(emptyList(), emptyList(), 0, hasAnyMutation = false)
        }
        val taskId = llm.getCurrentTaskId()
        val followedCatalog = loadInboxTriageFollowedCatalog(rt, reuseExistingTopicCatalog)
        val seedCatalog = loadInboxTriageHeapSeedCatalog(rt, reuseExistingTopicCatalog)
        val abortHttp = AtomicBoolean(false)
        taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "专题目录") }
        val topicCatalog = inferInboxTriageTopicCatalogCloud(
            compact,
            seedCatalog,
            followedCatalog,
            abortHttp,
        )
        Log.w(
            "LightSpot/TriageParseDiag",
            "cloud topic catalog: items=${compact.size} catalog=${topicCatalog.size} " +
                "sample=${topicCatalog.take(8).joinToString { it.title }}",
        )
        val systemPrompt = INBOX_TRIAGE_CLASSIFIER_SYSTEM_PROMPT
        val batches = compact.withIndex().chunked(CLOUD_INBOX_TRIAGE_BATCH_SIZE)
        val totalBatches = batches.size
        val byIndex = mutableMapOf<Int, String>()

        data class CloudBatchOutcome(
            val bIdx: Int,
            val filled: Map<Int, String>,
            val usedHeuristic: Boolean,
            val cloudEmpty: Boolean,
            val assignments: Map<Int, InboxTriageAssignment> = emptyMap(),
        )

        Log.w(
            "LightSpot/TriageParseDiag",
            "cloud triage batched: items=${compact.size} batches=$totalBatches " +
                "batchSize=$CLOUD_INBOX_TRIAGE_BATCH_SIZE parallel=$CLOUD_INBOX_TRIAGE_PARALLELISM",
        )

        val gate = Semaphore(CLOUD_INBOX_TRIAGE_PARALLELISM)
        val completedBatches = AtomicInteger(0)
        val outcomes = coroutineScope {
            batches.mapIndexed { bIdx, batchIndexed ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        coroutineContext.ensureActive()
                        val globalIndices = batchIndexed.map { it.index }
                        val batchItems = batchIndexed.map { it.value }
                        val cloudMaxTokens = (batchItems.size * 48 + 800).coerceIn(512, 32_768)
                        val content = buildCloudInboxTriageBatchUserPrompt(
                            batchItems = batchItems,
                            followBlock = followBlock,
                            affinityByLink = affinityByLink,
                            buildSnippet = ::buildInboxTriagePromptSnippetForModel,
                            topicCatalog = topicCatalog,
                        )
                        var raw = invokeInboxTriageCloudText(
                            systemPrompt,
                            content,
                            cloudMaxTokens,
                            abortHttp,
                        )
                        var localAssignments = parseCloudInboxTriageAssignmentsByIndex(raw, batchItems.size)
                        var localByIndex = localAssignments.mapValues { it.value.bucket }
                        if (
                            !abortHttp.get() &&
                            shouldRetryCloudInboxTriageForFormat(raw, localByIndex, batchItems.size)
                        ) {
                            Log.w(
                                "LightSpot/TriageParseDiag",
                                "cloud triage batch ${bIdx + 1}/$totalBatches retry format " +
                                    "byIndex=${localByIndex.size}",
                            )
                            val repair = buildCloudInboxTriageFormatRepairUserPrompt(
                                compact = batchItems,
                                previousRawHead = raw.lineSequence().take(8).joinToString("\n"),
                                buildSnippet = ::buildInboxTriagePromptSnippetForModel,
                                suggestedCatalog = topicCatalog,
                            )
                            val repaired = invokeInboxTriageCloudText(
                                systemPrompt,
                                repair,
                                cloudMaxTokens,
                                abortHttp,
                            )
                            if (repaired.isNotBlank()) {
                                val repairedAssignments =
                                    parseCloudInboxTriageAssignmentsByIndex(repaired, batchItems.size)
                                val repairedByIndex = repairedAssignments.mapValues { it.value.bucket }
                                if (repairedByIndex.size >= localByIndex.size) {
                                    raw = repaired
                                    localAssignments = repairedAssignments
                                    localByIndex = repairedByIndex
                                }
                            }
                        }

                        logCloudTriageBatchParse(
                            label = "cloud triage batch ${bIdx + 1}/$totalBatches",
                            body = raw,
                            parsed = localByIndex,
                            batchSize = batchItems.size,
                            inputCounts = "compact=${compact.size} preSkip=${preSkipItems.size} notInterested=${notInterestedLinks.size}",
                        )

                        val globalMapped = remapLocalTriageByIndexToGlobal(localByIndex, globalIndices)
                        val globalAssignments = remapLocalAssignmentsToGlobal(localAssignments, globalIndices)
                        val filled = linkedMapOf<Int, String>()
                        val usedHeuristic: Boolean
                        if (globalMapped.isEmpty()) {
                            usedHeuristic = true
                            val h = heuristicBucketByGlobalIndexForBatch(
                                compact = compact,
                                globalIndices = globalIndices,
                                followSlice = followCtx?.slice,
                                notInterestedLinks = notInterestedLinks,
                                affinityByLink = affinityByLink,
                            )
                            filled.putAll(h)
                            Log.w(
                                "LightSpot/TriageParseDiag",
                                "cloud triage batch ${bIdx + 1}/$totalBatches → batch_heuristic " +
                                    "filled=${h.size}",
                            )
                        } else {
                            usedHeuristic = false
                            filled.putAll(globalMapped)
                            for (g in globalIndices) {
                                if (g !in filled) filled[g] = "LATER"
                            }
                        }
                        val done = completedBatches.incrementAndGet()
                        taskId?.let {
                            rt.engineAccess.progressReporter?.updatePhase(it, "分流中 $done/$totalBatches")
                        }
                        CloudBatchOutcome(
                            bIdx = bIdx,
                            filled = filled,
                            usedHeuristic = usedHeuristic,
                            cloudEmpty = raw.isBlank(),
                            assignments = if (usedHeuristic) emptyMap() else globalAssignments,
                        )
                    }
                }
            }.awaitAll()
        }
        // 单批失败用启发式补齐；每一批云端都没回内容时，整次失败，不拿启发式冒充分流结果。
        if (outcomes.all { it.cloudEmpty }) {
            return Result.failure(IllegalStateException("云端没有返回分流结果"))
        }

        val assignmentsByIndex = linkedMapOf<Int, InboxTriageAssignment>()
        for (outcome in outcomes.sortedBy { it.bIdx }) {
            for ((g, bucket) in outcome.filled) {
                if (g !in byIndex) byIndex[g] = bucket
            }
            for ((g, assignment) in outcome.assignments) {
                if (g !in assignmentsByIndex) assignmentsByIndex[g] = assignment
            }
        }
        val heuristicBatchCount = outcomes.count { it.usedHeuristic }
        Log.w(
            "LightSpot/TriageParseDiag",
            "cloud triage parallel merge: batches=$totalBatches heuristicBatches=$heuristicBatchCount " +
                "byIndex=${byIndex.size}/${compact.size}",
        )

        val now = mutableListOf<FeedItem>()
        val later = mutableListOf<FeedItem>()
        val skip = mutableListOf<FeedItem>()
        for (idx in compact.indices) {
            var bucket = byIndex[idx] ?: "LATER"
            val item = compact[idx]
            if (item.link in notInterestedLinks) {
                bucket = "SKIP"
            } else {
                val aff = affinityByLink[item.link]
                val followScore = followCtx?.scoreFeedItem(item) ?: 0
                bucket = InboxTriageNotInterestedAffinity.applySoftNudgeBucket(bucket, aff, followScore)
            }
            when (bucket) {
                "NOW" -> now.add(item)
                "SKIP" -> skip.add(item)
                else -> later.add(item)
            }
        }
        mergePreSkipIntoSkipBucket(skip, preSkipItems)
        Log.w(
            "LightSpot/TriageParseDiag",
            "cloud triage batched done: now=${now.size} later=${later.size} skip=${skip.size} " +
                "byIndex=${byIndex.size}/${compact.size}",
        )
        coroutineContext.ensureActive()
        val anomalyAlertsFromSameRun = nameInboxTriageAnomalyAlerts(
            compact,
            anomalyStatsSummary,
            onNamingStart = { taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "异常主题") } },
        ) { system, user, maxTokens ->
            invokeInboxTriageCloudText(system, user, maxTokens, abortHttp)
        }
        val heapHits = assignmentsByIndex.values.count {
            !it.heapId.isNullOrBlank() || !it.heapTitle.isNullOrBlank()
        }
        taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "整理专题") }
        val heapRecords = materializeInboxTriageHeapsCancellable(
            items = compact,
            bucketByIndex = byIndex,
            assignments = assignmentsByIndex,
            seedCatalog = topicCatalog,
            followedCatalog = followedCatalog,
        )
        val inNamed = heapRecords.sumOf { it.members.size }
        Log.w(
            "LightSpot/TriageParseDiag",
            "cloud heaps: catalog=${topicCatalog.size} assigned=${assignmentsByIndex.size} " +
                "heapHits=$heapHits heuristicBatches=$heuristicBatchCount " +
                "namedHeaps=${heapRecords.size} inNamed=$inNamed leftover=${compact.size - inNamed}",
        )
        return Result.success(
            InboxTriageBucketsResult(
                mapOf(
                    InboxTriageBucketsResult.BUCKET_NOW to now,
                    InboxTriageBucketsResult.BUCKET_LATER to later,
                    InboxTriageBucketsResult.BUCKET_SKIP to skip,
                ),
                readLaterOrderFromSameRun = null,
                anomalyAlertsFromSameRun = anomalyAlertsFromSameRun,
                heapRecords = heapRecords,
            ),
        )
    }

    suspend fun triageInboxBucketsOnDevice(
        compact: List<FeedItem>,
        preSkipItems: List<FeedItem>,
        notInterestedLinks: Set<String>,
        readLaterFeedItemsForUnifiedOrder: List<FeedItem>,
        onOnDeviceProgress: (suspend (InboxTriageBucketsResult, Set<String>) -> Unit)?,
        reuseExistingTopicCatalog: Boolean,
    ): Result<InboxTriageBucketsResult> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageRunner.triageInboxBucketsOnDevice") {
        val readLaterForPrompt = readLaterFeedItemsForUnifiedOrder
        val affinityByLink = AiUserProfileConsumer.resolveInboxTriageNiAffinityByLink(
            notInterestedLinks,
            compact.map { it.link }.toSet(),
        )
        val anomalyStatsSummary: AnomalyStatsSummary = runCatching {
            AnomalyStatsEngine().computeSummary(compact)
        }.getOrElse {
            AnomalyStatsSummary(emptyList(), emptyList(), 0, hasAnyMutation = false)
        }
        val followCtx = try {
            resolveTriageFollowForPrompt()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "inbox_triage_follow_context_failed", e)
            null
        }
        val followBlock = followCtx?.toPromptBlock().orEmpty()

        val batches = compact.withIndex().chunked(ONDEVICE_INBOX_TRIAGE_BATCH_SIZE)
        val totalBatches = batches.size
        val byIndex = mutableMapOf<Int, String>()
        val assignmentsByIndex = linkedMapOf<Int, InboxTriageAssignment>()
        val hardFailedBatchIndices = mutableListOf<Int>()
        val processedLinksAllBatches = mutableSetOf<String>()
        var committedBatchCount = 0
        val taskId = llm.getCurrentTaskId()
        val triageWallStartedAt = SystemClock.elapsedRealtime()
        val articleTitleForHistory = buildInboxTriageArticleTitle(
            feedCount = compact.size,
            pendingReadLaterCount = readLaterForPrompt.size,
            onDevice = true,
        )

        suspend fun emitProgress(outcome: OnDeviceTriageRunOutcome?) {
            val partial = buildInboxTriageBucketsFromByIndexOnDevice(
                byIndex = byIndex,
                compact = compact,
                preSkipItems = preSkipItems,
                notInterestedLinks = notInterestedLinks,
                affinityByLink = affinityByLink,
                followCtx = followCtx,
                readLaterOrderFromSameRun = null,
                onDeviceRunOutcome = outcome,
                anomalyAlertsFromSameRun = emptyList(),
                assignmentsByIndex = assignmentsByIndex,
            )
            onOnDeviceProgress?.invoke(partial, processedLinksAllBatches.toSet())
        }

        try {
        if (!llm.ensureEngineLoadedForInboxTriage(TaskType.TOPIC_CLASSIFY)) {
            return Result.failure(RuntimeException("主模型已部署但加载失败，请从设置中重新部署或重试"))
        }
        llm.setDraftLengthForTaskType(TaskType.TOPIC_CLASSIFY)
        llm.configureThinkingForTaskType(TaskType.TOPIC_CLASSIFY)
        val followedCatalog = loadInboxTriageFollowedCatalog(rt, reuseExistingTopicCatalog)
        val seedCatalog = loadInboxTriageHeapSeedCatalog(rt, reuseExistingTopicCatalog)
        taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "专题目录") }
        val topicCatalog = inferInboxTriageTopicCatalogOnDevice(compact, seedCatalog, followedCatalog)
        val liveSuggested = topicCatalog.toMutableList()
        Log.w(
            "LightSpot/TriageParseDiag",
            "on-device topic catalog: items=${compact.size} catalog=${topicCatalog.size} " +
                "sample=${topicCatalog.take(8).joinToString { it.title }}",
        )
        val systemPrompt = "$INBOX_TRIAGE_CLASSIFIER_SYSTEM_PROMPT$NO_THINK"
        llm.prepareNpuSessionBeforeStructuredGenerate()

        for ((bIdx, batchIndexed) in batches.withIndex()) {
            coroutineContext.ensureActive()
            val globalIndices = batchIndexed.map { it.index }
            taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "分流中 ${bIdx + 1}/$totalBatches") }

            var anyGenSuccess = false
            var validParse = false

            /** first：JNI 返回 success；second：已解析且非 garbage 的三档。 */
            suspend fun runInboxTriageSubBatch(
                subGlobalIndices: List<Int>,
                attempt: Int,
                subLabel: String,
            ): Pair<Boolean, List<InboxTriageAssignment>?> {
                val batchItems = subGlobalIndices.map { compact[it] }
                val userPrompt = AiTaskLatencyTracker.measureStage("triageInboxBucketsOnDevice", "prompt_build") {
                    buildOnDeviceInboxTriageBatchUserPrompt(
                        batchItems = batchItems,
                        followBlock = followBlock,
                        affinityByLink = affinityByLink,
                        buildSnippet = ::buildInboxTriagePromptSnippetForModel,
                        topicCatalog = liveSuggested,
                    )
                }
                val subSize = subGlobalIndices.size
                val maxNew = (subSize * 40 + 256).coerceIn(256, 4096)
                val timeoutMs = (120_000L + subSize * 35_000L).coerceIn(120_000L, 900_000L)
                val gen = AiTaskLatencyTracker.measureStageSuspend("triageInboxBucketsOnDevice", "generate") {
                    llm.generateWithTimeout(
                        systemPrompt,
                        userPrompt,
                        prefixCacheKey = null,
                        maxNewTokens = maxNew,
                        timeoutMs = timeoutMs,
                        structuredJsonDecode = false,
                    )
                }
                inboxTriageOnDeviceLog(
                    batchIndex = bIdx,
                    totalBatches = totalBatches,
                    itemsTotal = compact.size,
                    promptLen = userPrompt.length,
                    outcome = if (gen.isSuccess) "gen_ok" else "gen_fail",
                    batchHeuristic = false,
                    attempt = attempt,
                )
                if (gen.isFailure) return false to null
                val raw = gen.getOrNull().orEmpty()
                val jniGarbage = MnnNative.wasLastGenerationGarbage()
                if (jniGarbage) {
                    inboxTriageOnDeviceParseDebugLog(
                        batchOneBased = bIdx + 1,
                        totalBatches = totalBatches,
                        expectedLines = subSize,
                        parsePathTried = "jni_garbage_skip sub=$subLabel",
                        rawLen = raw.length,
                        lineModeBucketCount = countParsedBucketsInLineMode(raw),
                        jniGarbage = true,
                        rawHead = raw,
                    )
                    return true to null
                }
                val parsed = AiTaskLatencyTracker.measureStage("triageInboxBucketsOnDevice", "parse") {
                    parseOnDeviceInboxTriageAssignments(raw, subSize)
                }
                if (parsed == null) {
                    val pathHint = inboxTriageOnDeviceParsePathHint(raw, subSize)
                    inboxTriageOnDeviceParseDebugLog(
                        batchOneBased = bIdx + 1,
                        totalBatches = totalBatches,
                        expectedLines = subSize,
                        parsePathTried = "$pathHint sub=$subLabel",
                        rawLen = raw.length,
                        lineModeBucketCount = countParsedBucketsInLineMode(raw),
                        jniGarbage = false,
                        rawHead = raw,
                    )
                }
                return true to parsed
            }

            for (attempt in 1..2) {
                coroutineContext.ensureActive()
                if (attempt == 2) {
                    llm.prepareNpuSessionBeforeStructuredGenerate()
                }
                taskId?.let { pid ->
                    val phase = if (attempt == 1) {
                        "分流中 ${bIdx + 1}/$totalBatches"
                    } else {
                        "分流中 ${bIdx + 1}/$totalBatches · 重试"
                    }
                    rt.engineAccess.progressReporter?.updatePhase(pid, phase)
                }
                val useSplit = attempt == 2 && globalIndices.size >= 4
                var mergedLines: List<InboxTriageAssignment>? = null
                var attemptAnyGen = false
                if (useSplit) {
                    val mid = globalIndices.size / 2
                    val p1 = globalIndices.take(mid)
                    val p2 = globalIndices.drop(mid)
                    val r1 = runInboxTriageSubBatch(p1, attempt, "split_a")
                    attemptAnyGen = attemptAnyGen || r1.first
                    mergedLines = if (r1.second != null) {
                        val r2 = runInboxTriageSubBatch(p2, attempt, "split_b")
                        attemptAnyGen = attemptAnyGen || r2.first
                        if (r2.second != null) r1.second!! + r2.second!! else null
                    } else {
                        null
                    }
                } else {
                    val r = runInboxTriageSubBatch(globalIndices, attempt, "full")
                    attemptAnyGen = r.first
                    mergedLines = r.second
                }
                anyGenSuccess = anyGenSuccess || attemptAnyGen
                if (mergedLines != null) {
                    inboxTriageOnDeviceLog(
                        batchIndex = bIdx,
                        totalBatches = totalBatches,
                        itemsTotal = compact.size,
                        promptLen = 0,
                        outcome = "parse_ok",
                        batchHeuristic = false,
                        attempt = attempt,
                    )
                    for (i in globalIndices.indices) {
                        val g = globalIndices[i]
                        val assignment = mergedLines[i]
                        if (g !in byIndex) {
                            byIndex[g] = assignment.bucket
                            assignmentsByIndex[g] = assignment
                        } else {
                            Log.w(TAG, "ondevice_triage_dup_index_keep_first:$g")
                        }
                    }
                    validParse = true
                    val nextSuggested = collectInboxTriageCatalogFromAssignments(
                        mergedLines,
                        liveSuggested.toList(),
                        globalIndices.map { compact[it] },
                    )
                    liveSuggested.clear()
                    liveSuggested.addAll(nextSuggested)
                    break
                }
            }

            when {
                validParse -> Unit
                anyGenSuccess -> {
                    val h = heuristicBucketByGlobalIndexForBatch(
                        compact = compact,
                        globalIndices = globalIndices,
                        followSlice = followCtx?.slice,
                        notInterestedLinks = notInterestedLinks,
                        affinityByLink = affinityByLink,
                    )
                    for ((g, bucket) in h) {
                        if (g !in byIndex) byIndex[g] = bucket
                    }
                    inboxTriageOnDeviceLog(
                        batchIndex = bIdx,
                        totalBatches = totalBatches,
                        itemsTotal = compact.size,
                        promptLen = 0,
                        outcome = "batch_heuristic",
                        batchHeuristic = true,
                        attempt = 2,
                    )
                }
                else -> {
                    hardFailedBatchIndices.add(bIdx)
                    inboxTriageOnDeviceLog(
                        batchIndex = bIdx,
                        totalBatches = totalBatches,
                        itemsTotal = compact.size,
                        promptLen = 0,
                        outcome = "hard_fail",
                        batchHeuristic = false,
                        attempt = 2,
                    )
                    continue
                }
            }

            val batchLinkSet = globalIndices.map { compact[it].link }.toSet()
            withContext(Dispatchers.IO) {
                rt.inboxTriageDataStore.markTriageDone(batchLinkSet)
            }
            processedLinksAllBatches.addAll(batchLinkSet)
            emitProgress(null)
            committedBatchCount++
        }

        if (byIndex.isEmpty()) {
            Log.i(
                "inbox_triage_ondevice",
                "outcome=all_failed items_total=${compact.size} committed_batches=0 committed_link_count=0",
            )
            return Result.failure(RuntimeException("端侧分流失败，请重试"))
        }

        val hadHardFailures = hardFailedBatchIndices.isNotEmpty()
        val runOutcome: OnDeviceTriageRunOutcome = if (hadHardFailures) {
            OnDeviceTriageRunOutcome.Partial(
                failedBatchIndices = hardFailedBatchIndices,
                totalBatches = totalBatches,
            )
        } else {
            OnDeviceTriageRunOutcome.Complete
        }

        var readLaterOrderFromSameRun: List<FeedItem>? = null
        val partialForLater = buildInboxTriageBucketsFromByIndexOnDevice(
            byIndex = byIndex,
            compact = compact,
            preSkipItems = preSkipItems,
            notInterestedLinks = notInterestedLinks,
            affinityByLink = affinityByLink,
            followCtx = followCtx,
            readLaterOrderFromSameRun = null,
            onDeviceRunOutcome = null,
            anomalyAlertsFromSameRun = emptyList(),
            assignmentsByIndex = assignmentsByIndex,
        )
        val laterFromRun = partialForLater.buckets[InboxTriageBucketsResult.BUCKET_LATER].orEmpty()
        val combinedReadLater = mergeReadLaterFeedItemsForTriageOrderPass(readLaterForPrompt, laterFromRun)
        if (combinedReadLater.size >= 2) {
            taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "稍后读排序") }
            val readLaterExtras = AiUserProfileConsumer.resolveReadLaterSortPromptExtras(combinedReadLater)
            readLaterOrderFromSameRun = runOnDeviceReadLaterOrderPass(
                readLaterForPrompt = combinedReadLater,
                followBlock = readLaterExtras.followBlock,
                notInterestedLinks = readLaterExtras.notInterestedLinks,
                affinityByLink = readLaterExtras.affinityByLink,
                systemPrompt = "$ONDEVICE_READLATER_ORDER_SYSTEM_PROMPT$NO_THINK",
                taskId = taskId,
            )
            Log.i(
                "inbox_triage_ondevice",
                "readlater_second_pass success=${readLaterOrderFromSameRun != null} " +
                    "pending=${readLaterForPrompt.size} later_run=${laterFromRun.size} combined=${combinedReadLater.size}",
            )
        } else if (combinedReadLater.size == 1) {
            readLaterOrderFromSameRun = combinedReadLater
        }

        val anomalyAlerts = nameInboxTriageAnomalyAlerts(
            compact,
            anomalyStatsSummary,
            onNamingStart = { taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "异常主题") } },
        ) { system, user, maxTokens ->
            generateAnomalyTopicsOnDevice(llm, system, user, maxTokens)
        }
        val finalResult = buildInboxTriageBucketsFromByIndexOnDevice(
            byIndex = byIndex,
            compact = compact,
            preSkipItems = preSkipItems,
            notInterestedLinks = notInterestedLinks,
            affinityByLink = affinityByLink,
            followCtx = followCtx,
            readLaterOrderFromSameRun = readLaterOrderFromSameRun,
            onDeviceRunOutcome = runOutcome,
            anomalyAlertsFromSameRun = anomalyAlerts,
            assignmentsByIndex = assignmentsByIndex,
        )
        Log.i(
            "inbox_triage_ondevice",
            "outcome=${if (hadHardFailures) "partial" else "complete"} items_total=${compact.size} " +
                "committed_batches=$committedBatchCount failed_batches=${hardFailedBatchIndices.size} " +
                "committed_link_count=${processedLinksAllBatches.size}",
        )
        taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "整理专题") }
        val heapRecords = materializeInboxTriageHeapsCancellable(
            items = compact,
            bucketByIndex = compact.indices.associateWith { idx -> byIndex[idx] ?: "LATER" },
            assignments = assignmentsByIndex,
            seedCatalog = topicCatalog,
            followedCatalog = followedCatalog,
        )
        val inNamed = heapRecords.sumOf { it.members.size }
        Log.w(
            "LightSpot/TriageParseDiag",
            "on-device heaps: catalog=${topicCatalog.size} assigned=${assignmentsByIndex.size} " +
                "namedHeaps=${heapRecords.size} inNamed=$inNamed leftover=${compact.size - inNamed}",
        )
        return Result.success(finalResult.copy(heapRecords = heapRecords))
        } catch (e: CancellationException) {
            Log.i(
                "inbox_triage_ondevice",
                "outcome=cancelled items_total=${compact.size} committed_batches=$committedBatchCount " +
                    "failed_batches=${hardFailedBatchIndices.size} " +
                    "committed_link_count=${processedLinksAllBatches.size}",
            )
            throw e
        }
    }

    /**
     * 端侧稍后阅读重排：单批直接推理；超过 [READ_LATER_TRIAGE_BATCH_SIZE] 时分批排序后按批序拼接。
     */
    suspend fun runOnDeviceReadLaterOrderPass(
        readLaterForPrompt: List<FeedItem>,
        followBlock: String,
        notInterestedLinks: Set<String>,
        affinityByLink: Map<String, Float>,
        systemPrompt: String,
        taskId: String?,
    ): List<FeedItem>? = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageRunner.runOnDeviceReadLaterOrderPass") {
        if (readLaterForPrompt.size < 2) return null
        val batches = readLaterForPrompt.chunked(READ_LATER_TRIAGE_BATCH_SIZE)
        val totalBatches = batches.size
        val merged = mutableListOf<FeedItem>()
        for ((bIdx, batch) in batches.withIndex()) {
            coroutineContext.ensureActive()
            taskId?.let { rt.engineAccess.progressReporter?.updatePhase(it, "稍后读排序 ${bIdx + 1}/$totalBatches") }
            val rlPrompt = buildOnDeviceReadLaterSecondPassPrompt(
                readLaterForPrompt = batch,
                followBlock = followBlock,
                notInterestedLinks = notInterestedLinks,
                affinityByLink = affinityByLink,
            )
            val rlMax = (batch.size * 8 + 160).coerceIn(128, 4096)
            val rlTimeout = (90_000L + batch.size * 20_000L).coerceIn(90_000L, 600_000L)
            var batchOrder: List<FeedItem>? = null
            for (attempt in 1..2) {
                coroutineContext.ensureActive()
                val genRl = llm.generateWithTimeout(
                    systemPrompt,
                    rlPrompt,
                    prefixCacheKey = null,
                    maxNewTokens = rlMax,
                    timeoutMs = rlTimeout,
                    structuredJsonDecode = false,
                )
                if (genRl.isFailure) continue
                val rlRaw = genRl.getOrNull().orEmpty()
                batchOrder = parseReadLaterUnifiedOrderFromRaw(rlRaw, batch)
                if (batchOrder != null) break
            }
            merged.addAll(batchOrder ?: batch)
        }
        return merged.takeIf { it.size == readLaterForPrompt.size }
    }

    internal suspend fun inferInboxTriageTopicCatalogCloud(
        items: List<FeedItem>,
        seed: List<InboxTriageTopicEntry>,
        followed: List<InboxTriageTopicEntry> = emptyList(),
        abortHttp: AtomicBoolean? = null,
    ): List<InboxTriageTopicEntry> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageRunner.inferInboxTriageTopicCatalogCloud") {
        val chunks = items.chunked(CLOUD_TOPIC_CATALOG_CHUNK_SIZE)
        val gate = Semaphore(CLOUD_INBOX_TRIAGE_PARALLELISM)
        val parts = coroutineScope {
            chunks.map { chunk ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val raw = invokeInboxTriageCloudText(
                            "你是资讯专题编目员。最终输出只能是多行「堆id|堆名」。堆名是不超过${InboxTriageHeapTitleMaxChars}个汉字的事件短语，禁止只写一个人名或一个词。禁止只列两三个大口袋。堆id 必须是字母开头的短词，禁止纯数字。禁止解释。",
                            buildInboxTriageTopicCatalogUserPrompt(chunk, seed, followed),
                            2048,
                            abortHttp,
                        )
                        parseInboxTriageTopicCatalog(raw)
                    }
                }
            }.awaitAll()
        }
        val merged = finalizeInboxTriageTopicCatalog(seed, parts, items.size, items)
        Log.w(
            "LightSpot/TriageParseDiag",
            "cloud topic catalog merge: chunks=${parts.size} unioned=${merged.size}",
        )
        return merged
    }

    internal suspend fun inferInboxTriageTopicCatalogOnDevice(
        items: List<FeedItem>,
        seed: List<InboxTriageTopicEntry>,
        followed: List<InboxTriageTopicEntry> = emptyList(),
    ): List<InboxTriageTopicEntry> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageRunner.inferInboxTriageTopicCatalogOnDevice") {
        val chunks = items.chunked(ONDEVICE_TOPIC_CATALOG_CHUNK_SIZE)
        val parts = ArrayList<List<InboxTriageTopicEntry>>(chunks.size)
        for ((idx, chunk) in chunks.withIndex()) {
            coroutineContext.ensureActive()
            val raw = llm.generateWithTimeout(
                "你是资讯专题编目员。最终输出只能是多行「堆id|堆名」。堆名是不超过${InboxTriageHeapTitleMaxChars}个汉字的事件短语，禁止只写一个人名或一个词。禁止只列两三个大口袋。禁止解释、禁止思考过程。$NO_THINK",
                buildInboxTriageTopicCatalogUserPrompt(chunk, seed, followed),
                prefixCacheKey = null,
                maxNewTokens = 1024,
                timeoutMs = 180_000L,
                structuredJsonDecode = false,
            ).inboxTriageCloudTextOrEmpty()
            parts.add(parseInboxTriageTopicCatalog(raw))
            Log.w(
                "LightSpot/TriageParseDiag",
                "on-device topic catalog chunk ${idx + 1}/${chunks.size} entries=${parts.last().size}",
            )
        }
        val merged = finalizeInboxTriageTopicCatalog(seed, parts, items.size, items)
        Log.w(
            "LightSpot/TriageParseDiag",
            "on-device topic catalog merge: chunks=${parts.size} unioned=${merged.size}",
        )
        return merged
    }

    /**
     * 稍后阅读页**手动**「整理」触发的列表重排（与 [triageInboxBuckets] 共用「AI 分流」任务类型与去重）。
     * 首页自动分流云端不再同次输出 READLATER_ORDER；端侧仍可能带同次排序。无模型顺序时由首页规则整理。
     */
    suspend fun organizeReadLaterQueue(
        items: List<FeedItem>,
        reportToInferenceTaskList: Boolean = true,
    ): Result<List<FeedItem>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageRunner.organizeReadLaterQueue") {
        if (items.isEmpty()) return Result.success(emptyList())
        if (llm.isCapabilityDisabled(AiCapability.HOME_INBOX_TRIAGE)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val compact = items
        if (llm.willUseOnDeviceForCapability(AiCapability.HOME_INBOX_TRIAGE)) {
            return runInboxTriageOnDeviceQueued(
                articleTitle = "共 ${compact.size} 条（稍后阅读重排·端侧分批）",
                reportToInferenceTaskList = reportToInferenceTaskList,
            ) {
                organizeReadLaterQueueOnDevice(compact)
            }
        }
        val readLaterExtras = AiUserProfileConsumer.resolveReadLaterSortPromptExtras(compact)
        val followBlock = readLaterExtras.followBlock
        val notInterestedLinksForReadLater = readLaterExtras.notInterestedLinks
        val readLaterAffinity = readLaterExtras.affinityByLink
        val prompt = buildReadLaterOrganizeQueuePrompt(
            compact = compact,
            followBlock = followBlock,
            notInterestedLinksForReadLater = notInterestedLinksForReadLater,
            readLaterAffinity = readLaterAffinity,
        )
        val readLaterTriageTimeoutMs = (300_000L + compact.size * 90_000L).coerceIn(300_000L, 30 * 60_000L)
        val promptResult = llm.runCapabilityPrompt(
            capability = AiCapability.HOME_INBOX_TRIAGE,
            taskLabel = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            taskType = TaskType.TOPIC_CLASSIFY,
            userPrompt = prompt,
            reportToInferenceTaskList = reportToInferenceTaskList,
            articleTitle = "共 ${compact.size} 条（稍后阅读重排）",
            generateTimeoutMs = readLaterTriageTimeoutMs,
        )
        if (promptResult.isFailure) {
            val err = promptResult.exceptionOrNull()
            if (err is InboxTriageDuplicateException) {
                return Result.failure(err)
            }
        }
        val raw = promptResult.inboxTriageCloudTextOrEmpty()
        return Result.success(parseReadLaterOrganizeQueueOrder(raw, compact))
    }

    suspend fun organizeReadLaterQueueOnDevice(compact: List<FeedItem>): Result<List<FeedItem>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageRunner.organizeReadLaterQueueOnDevice") {
        if (compact.isEmpty()) return Result.success(emptyList())
        val readLaterExtras = AiUserProfileConsumer.resolveReadLaterSortPromptExtras(compact)
        val notInterestedLinks = readLaterExtras.notInterestedLinks
        val affinityByLink = readLaterExtras.affinityByLink
        if (!llm.ensureEngineLoadedForInboxTriage(TaskType.TOPIC_CLASSIFY)) {
            return Result.failure(RuntimeException("主模型已部署但加载失败，请从设置中重新部署或重试"))
        }
        llm.setDraftLengthForTaskType(TaskType.TOPIC_CLASSIFY)
        llm.configureThinkingForTaskType(TaskType.TOPIC_CLASSIFY)
        llm.prepareNpuSessionBeforeStructuredGenerate()
        val taskId = llm.getCurrentTaskId()
        val ordered = runOnDeviceReadLaterOrderPass(
            readLaterForPrompt = compact,
            followBlock = readLaterExtras.followBlock,
            notInterestedLinks = notInterestedLinks,
            affinityByLink = affinityByLink,
            systemPrompt = "$ONDEVICE_READLATER_ORDER_SYSTEM_PROMPT$NO_THINK",
            taskId = taskId,
        )
        return Result.success(ordered ?: compact)
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 4
    }
}
