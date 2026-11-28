package com.xmankevin.lightspot.ui.screens

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationRunGuard
import com.xmankevin.lightspot.data.insight.triage.absorbUncategorizedIntoIncomingHeaps
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriageHeapCandidates
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriagePendingForLlm
import com.xmankevin.lightspot.data.insight.triage.inboxTriageAssignedLinks
import com.xmankevin.lightspot.data.insight.triage.inboxTriageCandidateKey
import com.xmankevin.lightspot.data.insight.anomaly.mergeInboxTriageAnomalyAlerts
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy
import com.xmankevin.lightspot.data.insight.triage.mergeInboxTriageHeapRecords
import com.xmankevin.lightspot.data.insight.triage.orOrdinaryIfDisabled
import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundSchedulingContext
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.orchestration.InboxTriageResumeGate
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.inference.InferenceTaskCoordinatorMetrics
import com.xmankevin.lightspot.data.llm.commitInboxTriageBatchForegroundStats
import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageTerminalBatchResumeReason
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ConfigExportImport
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshot
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.prefs.shouldRestoreToHomeUi
import com.xmankevin.lightspot.data.prefs.usableAsHeapSnapshot
import com.xmankevin.lightspot.data.remote.CloudModelResolver
import com.xmankevin.lightspot.data.remote.SummaryCloudModelDisplayLabels
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCache
import com.xmankevin.lightspot.data.source.feedLinkSetsEqual
import com.xmankevin.lightspot.data.source.isFeedUnchangedForRefresh
import com.xmankevin.lightspot.data.source.shouldDeferFeedCacheReplaceDuringRefresh
import com.xmankevin.lightspot.data.source.uiIsAheadOfFeedSnapshot
import com.xmankevin.lightspot.data.article.ReadLinksUiUpdateGate
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import com.xmankevin.lightspot.data.llm.translate.LanguageDetector
import com.xmankevin.lightspot.util.time.getDateLabel
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicBoolean

internal fun HomeViewModel.installHomeInitTriageRun() {
    viewModelScope.launch(exceptionHandler) {
        inboxTriageUiState.first { it.restoreFinished }
        inboxTriageTriggerGeneration.collect { gen ->
            if (gen == 0L) return@collect
            try {
            val startElapsed = SystemClock.elapsedRealtime()
            val ignoreDoneThisRun = inboxTriageIgnoreDoneNextRun.getAndSet(false)
            val mergedReadLinks = withContext(Dispatchers.IO) {
                readLinksDataStore.getReadLinks()
            }.union(_state.value.feed.readLinks)
            val hadBucketsBeforeRun = _inboxTriageUiState.value.buckets != null
            val previousBucketsSnapshot = _inboxTriageUiState.value.buckets
            val processedThisRun = mutableSetOf<String>()
            val workItems = feedItemsForWork()
            val allCandidates = buildInboxTriageHeapCandidates(workItems)
            val candidates = buildInboxTriagePendingForLlm(
                allCandidates = allCandidates,
                assignedLinks = inboxTriageAssignedLinks(_inboxTriageUiState.value.heapRecords),
                doneLinks = triageDoneLinksState.value,
                ignoreAssigned = ignoreDoneThisRun,
            )
            if (candidates.isEmpty()) {
                Log.i(
                    TAG,
                    "inboxTriageStart: no pending candidates gen=$gen items=${workItems.size} " +
                        "of=${allCandidates.size} force=$ignoreDoneThisRun",
                )
                withContext(Dispatchers.IO) {
                    if (deps.process.inboxTriageDataStore.getRunPending()) {
                        deps.process.inboxTriageDataStore.setRunPending(false)
                    }
                }
                _inboxTriageUiState.update { it.copy(running = false, triageExecuting = false, anotherTaskAhead = false) }
                releasePullTriageFollowIfBound(gen)
                if (ignoreDoneThisRun) {
                    _state.update {
                        it.copy(toastMessage = "暂无资讯可供分流")
                    }
                }
                return@collect
            }
            val triageDisabled = llmTaskRouter.isCapabilityDisabled(AiCapability.HOME_INBOX_TRIAGE)
            if (triageDisabled) {
                Log.i(TAG, "inbox triage trigger skipped: capability disabled")
                _inboxTriageUiState.update { it.copy(running = false, triageExecuting = false, anotherTaskAhead = false) }
                releasePullTriageFollowIfBound(gen)
                return@collect
            }
            val triageKeySnapshot = inboxTriageCandidateKey(candidates)
            var shouldAdvanceAiInsightKey = true
            // 尽早进入 running，避免等画像 / 速览 pending 扫描才反馈
            _inboxTriageUiState.update {
                it.copy(
                    running = true,
                    triageExecuting = false,
                    anotherTaskAhead = false,
                    capsuleFailure = false,
                )
            }
            withContext(Dispatchers.IO) {
                deps.process.inboxTriageDataStore.setRunPending(true)
            }
            val shouldRunProfileBeforeTriage = withContext(Dispatchers.IO) {
                deps.insight.aiProfileDailyGateDataStore.shouldRunDailyProfileBeforeTriageToday()
            }
            val profileTask = if (shouldRunProfileBeforeTriage) {
                withContext(Dispatchers.IO) {
                    deps.insight.aiProfileScheduler.buildForegroundTaskStateForTriage()
                }
            } else {
                null
            }
            val profileTaskId = profileTask?.taskId
            val inboxTriageTaskId = enqueueHomeInboxTaskChain(profileTask) ?: run {
                shouldAdvanceAiInsightKey = false
                // 入队被拒是这批候选的确定结论（能力关闭 / 依赖链拒收），记下 key，避免自动分流对同一批反复补发。
                Log.w(TAG, "inboxTriageStart: enqueue rejected pending=${candidates.size} gen=$gen")
                claimInboxTriageCandidateKey(triageKeySnapshot)
                _inboxTriageUiState.update { it.copy(running = false, triageExecuting = false, anotherTaskAhead = false) }
                releasePullTriageFollowIfBound(gen)
                withContext(Dispatchers.IO) {
                    deps.process.inboxTriageDataStore.setRunPending(false)
                }
                return@collect
            }
            claimInboxTriageCandidateKey(triageKeySnapshot)
            Log.i(
                TAG,
                "inboxTriageStart: enqueued taskId=$inboxTriageTaskId " +
                    "pending=${candidates.size} of=${allCandidates.size} force=$ignoreDoneThisRun " +
                    "profile=${profileTask != null} ms=${SystemClock.elapsedRealtime() - startElapsed}",
            )
            val triageListTipSession = AtomicBoolean(true)
            if (profileTask != null) {
                _inboxTriageUiState.update { it.copy(anotherTaskAhead = true, triageExecuting = false) }
            } else {
                syncInboxTriageListTip(inboxTriageTaskId, triageListTipSession)
            }
            // 速览 pending 全量扫描与分流并行，不再阻塞进入 LLM
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { attachInsightSlotAfterTriageEnqueued(inboxTriageTaskId) }
                    .onFailure { Log.w(TAG, "attachInsightSlotAfterTriageEnqueued failed", it) }
            }
            withContext(Dispatchers.IO) {
                if (shouldRunProfileBeforeTriage) {
                    deps.insight.aiProfileScheduler.runSynchronouslyBeforeInboxTriage(
                        foregroundTaskId = profileTaskId,
                    )
                    deps.insight.aiProfileDailyGateDataStore.markDailyProfileBeforeTriageDone()
                }
            }
            if (profileTaskId != null) {
                dismissEnqueuedProfilePlaceholderAfterPreTriage(profileTaskId)
            }
            syncInboxTriageListTip(inboxTriageTaskId, triageListTipSession)
            val accNow = mutableListOf<FeedItem>()
            val accLater = mutableListOf<FeedItem>()
            val accSkip = mutableListOf<FeedItem>()
            val triageWallStartedAt = SystemClock.elapsedRealtime()
            val triageOnDevice = llmTaskRouter.willUseOnDeviceForCapability(AiCapability.HOME_INBOX_TRIAGE)
            var readLaterCountForHistory = 0
            var triageAiResult: Result<InboxTriageBucketsResult>? = null
            var triageHistoryCommitted = false
            var insightHandedOff = false
            var persistedInboxHeapsThisRun = false
            suspend fun tryCommitTriageBatchHistory(): Boolean {
                val processedCount = processedThisRun.size
                val isDuplicate = triageAiResult?.isFailure == true &&
                    triageAiResult?.exceptionOrNull() is InboxTriageDuplicateException
                return withContext(NonCancellable) {
                    runCatching {
                        commitInboxTriageBatchForegroundStats(
                            coordinator = inferenceTaskCoordinator,
                            taskId = inboxTriageTaskId,
                            triageSucceeded = triageAiResult?.isSuccess == true,
                            processedCount = processedCount,
                            isDuplicateRun = isDuplicate,
                            onDeviceRunOutcome = triageAiResult?.getOrNull()?.onDeviceRunOutcome,
                            error = triageAiResult?.exceptionOrNull(),
                            feedCount = candidates.size,
                            readLaterCount = readLaterCountForHistory,
                            triageOnDevice = triageOnDevice,
                            wallStartedAt = triageWallStartedAt,
                        )
                    }.getOrDefault(false)
                }
            }
            // 紧贴 try：列表提示跟着队列走，finally 里先关本轮再收掉，避免交接空档把提示打没后又被旧快照写回。
            val triageTipJob = viewModelScope.launch {
                inferenceTaskCoordinator.queueState.collect {
                    syncInboxTriageListTip(inboxTriageTaskId, triageListTipSession)
                }
            }
            try {
                if (ignoreDoneThisRun) {
                    val removedAiLaterCount = withContext(Dispatchers.IO) {
                        deps.library.readLaterDataStore.removeAiTriageLaterEntries().size
                    }
                    if (removedAiLaterCount > 0) {
                        Log.i(
                            TAG,
                            "inboxTriageStart: removedAiTriageLaterEntries=$removedAiLaterCount",
                        )
                    }
                }
                val readLaterOrganizeContext = withContext(Dispatchers.IO) {
                    buildReadLaterOrganizeRunContext(deps.library.readLaterDataStore)
                }
                readLaterCountForHistory = readLaterOrganizeContext.readLaterForUnified.size
                Log.i(
                    TAG,
                    "inboxTriageStart: enterLLM pending=${candidates.size} " +
                        "of=${allCandidates.size} force=$ignoreDoneThisRun " +
                        "readLater=${readLaterCountForHistory} " +
                        "ms=${SystemClock.elapsedRealtime() - startElapsed}",
                )
                val aiResult = aiRunners.inboxTriage.triageInboxBuckets(
                    candidates,
                    reportToInferenceTaskList = true,
                    foregroundTaskId = inboxTriageTaskId,
                    readLaterFeedItemsForUnifiedOrder = readLaterOrganizeContext.readLaterForUnified,
                    reuseExistingTopicCatalog = !ignoreDoneThisRun,
                    onOnDeviceProgress = onDeviceProgress@{ partial, processed ->
                        if (!llmTaskRouter.willUseOnDeviceForCapability(AiCapability.HOME_INBOX_TRIAGE)) return@onDeviceProgress
                        withContext(Dispatchers.Main.immediate) {
                            accNow.clear()
                            accLater.clear()
                            accSkip.clear()
                            accNow.addAll(partial.buckets[InboxTriageBucketsResult.BUCKET_NOW].orEmpty())
                            accLater.addAll(partial.buckets[InboxTriageBucketsResult.BUCKET_LATER].orEmpty())
                            accSkip.addAll(partial.buckets[InboxTriageBucketsResult.BUCKET_SKIP].orEmpty())
                            processedThisRun.clear()
                            processedThisRun.addAll(processed)
                            val subtotal = accNow.size + accLater.size + accSkip.size
                            if (subtotal > 0) {
                                val latestFeedItems = _state.value.feed.items
                                val mergedBuckets = mergeInboxTriageDisplayBuckets(
                                    previous = previousBucketsSnapshot,
                                    runNow = accNow,
                                    runLater = accLater,
                                    runSkip = accSkip,
                                    processedLinks = processedThisRun,
                                    feedItems = latestFeedItems,
                                )
                                _inboxTriageUiState.update {
                                    it.copy(
                                        buckets = mergedBuckets,
                                        usingFallback = false,
                                    )
                                }
                            }
                        }
                    },
                )
                triageAiResult = aiResult
                if (aiResult.exceptionOrNull() is CancellationException) {
                    shouldAdvanceAiInsightKey = false
                } else {
                if (aiResult.isFailure && aiResult.exceptionOrNull() is InboxTriageDuplicateException) {
                    shouldAdvanceAiInsightKey = false
                    return@collect
                }
                val triageResult = aiResult.getOrNull()
                var publishedHeapRecords: List<InboxTriageHeapRecord>? = null
                if (triageResult != null) {
                    publishedHeapRecords = publishIncomingTriageHeaps(
                        incoming = triageResult.heapRecords,
                        replaceAll = ignoreDoneThisRun,
                        candidateLinks = candidates.mapTo(HashSet()) { it.link },
                    )
                    accNow.clear()
                    accLater.clear()
                    accSkip.clear()
                    accNow.addAll(triageResult.buckets[InboxTriageBucketsResult.BUCKET_NOW].orEmpty())
                    accLater.addAll(triageResult.buckets[InboxTriageBucketsResult.BUCKET_LATER].orEmpty())
                    accSkip.addAll(triageResult.buckets[InboxTriageBucketsResult.BUCKET_SKIP].orEmpty())
                    val batchLinks = candidates.map { it.link }.toSet()
                    if (triageResult.onDeviceRunOutcome != null) {
                        processedThisRun.clear()
                        processedThisRun.addAll(
                            triageResult.buckets.values.flatten().map { it.link }.toSet(),
                        )
                    } else {
                        processedThisRun.clear()
                        processedThisRun.addAll(batchLinks)
                    }
                    withContext(Dispatchers.IO) {
                        deps.process.inboxTriageDataStore.markTriageDone(batchLinks)
                    }
                }
                val total = accNow.size + accLater.size + accSkip.size
                var mergedBucketsForPersistence: Map<String, List<FeedItem>>? = null
                if (total > 0) {
                    val latestFeedItems = _state.value.feed.items
                    val previousAlerts = _inboxTriageUiState.value.anomalyAlerts
                    val readSignatures = _inboxTriageUiState.value.anomalyReadSignatures
                    val (mergedBuckets, mergedAlerts) = withContext(computeDispatcher) {
                        val buckets = mergeInboxTriageDisplayBuckets(
                            previous = previousBucketsSnapshot,
                            runNow = accNow,
                            runLater = accLater,
                            runSkip = accSkip,
                            processedLinks = processedThisRun,
                            feedItems = latestFeedItems,
                        )
                        val alerts = mergeInboxTriageAnomalyAlerts(
                            previous = previousAlerts,
                            incoming = triageResult?.anomalyAlertsFromSameRun.orEmpty(),
                            feedItems = latestFeedItems,
                            readSignatures = readSignatures,
                            nowMs = System.currentTimeMillis(),
                        )
                        buckets to alerts
                    }
                    mergedBucketsForPersistence = mergedBuckets
                    _inboxTriageUiState.update {
                        it.copy(
                            buckets = mergedBuckets,
                            usingFallback = false,
                            anomalyAlerts = mergedAlerts,
                        )
                    }
                    scheduleAnomalyEnrichment(mergedAlerts)
                } else if (!hadBucketsBeforeRun) {
                    _inboxTriageUiState.update { it.copy(usingFallback = true) }
                }
                triageHistoryCommitted = performPostTriageHandoff(
                    mergedBuckets = if (total > 0) mergedBucketsForPersistence else null,
                    shouldAdvanceAiInsightKey = shouldAdvanceAiInsightKey,
                    aiResult = aiResult,
                    triageResult = triageResult,
                    triageKeySnapshot = triageKeySnapshot,
                    inboxTriageTaskId = inboxTriageTaskId,
                    ignoreDoneThisRun = ignoreDoneThisRun,
                    triageHistoryCommittedIn = triageHistoryCommitted,
                    commitTriageBatchHistory = { tryCommitTriageBatchHistory() },
                )
                insightHandedOff = shouldAdvanceAiInsightKey
                mergedBucketsForPersistence?.let { mergedBuckets ->
                    // 修复：saveHomeDisplaySnapshot 必须在 NonCancellable 里执行，
                    // 确保分流结果（含 fallback）一定落盘。否则 task-cancelled 时 save 不执行，
                    // 冷启动加载旧磁盘 skip，与分流时内存 skip 不一致 → "两次判断对不上" → 补一次批处理。
                    withContext(Dispatchers.IO + NonCancellable) {
                        val heapRecords = publishedHeapRecords ?: publishIncomingTriageHeaps(
                            incoming = triageResult?.heapRecords.orEmpty(),
                            replaceAll = ignoreDoneThisRun,
                            candidateLinks = candidates.mapTo(HashSet()) { it.link },
                        )
                        deps.process.inboxTriageDataStore.saveHomeDisplaySnapshot(
                            buckets = mergedBuckets,
                            anomalyAlerts = _inboxTriageUiState.value.anomalyAlerts,
                            heaps = heapRecords,
                            memberItems = heapMemberFeedItems(),
                        )
                        persistedInboxHeapsThisRun = true
                        deps.process.inboxTriageDataStore.setLastTriagedCandidateKey(
                            triageKeySnapshot,
                        )
                        persistDisplayedHomeSnapshot(feedItemsForWork())
                    }
                    withContext(Dispatchers.IO) {
                        deps.process.inboxTriageDataStore.upsertTriageLabels(mergedBuckets)
                        syncInboxTriageLaterToReadLaterStore(
                            deps.library.readLaterDataStore,
                            mergedBuckets[InboxTriageBucketsResult.BUCKET_LATER].orEmpty(),
                        )
                        applyReadLaterOrganizeAfterInboxTriage(
                            store = deps.library.readLaterDataStore,
                            triageResult = triageResult,
                            mergedBuckets = mergedBuckets,
                        )
                    }
                }
                }
            } finally {
                triageListTipSession.set(false)
                triageTipJob.cancel()
                val ended: Result<InboxTriageBucketsResult>? = triageAiResult
                val error = ended?.exceptionOrNull()
                val triageFailed = ended != null && ended.isFailure &&
                    error !is CancellationException &&
                    error !is InboxTriageDuplicateException
                _inboxTriageUiState.update {
                    it.copy(
                        running = false,
                        triageExecuting = false,
                        anotherTaskAhead = false,
                        capsuleFailure = triageFailed,
                    )
                }
                releasePullTriageFollowIfBound(gen)
                if (!triageHistoryCommitted) {
                    triageHistoryCommitted = tryCommitTriageBatchHistory()
                }
                if (!ignoreDoneThisRun) {
                    markInboxTriageAutoRunFinished()
                }
                try {
                    withContext(NonCancellable) {
                        withContext(Dispatchers.IO) {
                            if (persistedInboxHeapsThisRun) {
                                deps.process.inboxTriageDataStore.setLastTriagedCandidateKey(
                                    triageKeySnapshot,
                                )
                                persistDisplayedHomeSnapshot(feedItemsForWork())
                            }
                            deps.process.inboxTriageDataStore.setRunPending(false)
                        }
                    }
                } catch (_: Exception) {
                }
                if (!insightHandedOff && currentCoroutineContext().isActive) {
                    runCatching { performFallbackTriageHandoff() }.onFailure { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "fallback triage handoff failed taskId=$inboxTriageTaskId", error)
                    }
                }
            }
            } finally {
                releasePullTriageFollowIfBound(gen)
                triageRunFinishedGeneration.value = gen
            }
        }
    }
    viewModelScope.launch(exceptionHandler) {
        inboxTriage.driveAutoRun(
            combine(
                _inboxTriageUiState,
                _state.map { it.feed.isRefreshing }.distinctUntilChanged(),
                combine(_state.map { it.feed.items.isNotEmpty() }, completeFeedItemsFlow) { uiReady, complete ->
                    uiReady || complete.isNotEmpty()
                }.distinctUntilChanged(),
                inboxTriageRunPending,
            ) { ui, refreshing, feedReady, runPending ->
                HomeForegroundPipeline.TriageAutoRunInputs(
                    restoreFinished = ui.restoreFinished,
                    feedReady = feedReady,
                    isRefreshing = refreshing,
                    triageRunning = ui.running,
                    runPending = runPending,
                    capabilityEnabled = ui.capabilityEnabled,
                    candidateKey = ui.triageCandidateKey,
                    lastAutoBumpKey = ui.lastAutoBumpKey,
                    candidatesEmpty = ui.inboxAiCandidates.isEmpty(),
                )
            },
        )
    }
    viewModelScope.launch(exceptionHandler) {
        InboxTriageResumeGate.resumeRequests.collect { reason ->
            Log.i(TAG, "InboxTriageResumeGate: reason=$reason")
            if (llmTaskRouter.isCapabilityDisabled(AiCapability.HOME_INBOX_TRIAGE)) {
                Log.i(TAG, "InboxTriageResumeGate: skip reason=$reason capability disabled")
                return@collect
            }
            if (reason == InboxTriageResumeGate.REASON_USER_FORCE) {
                forceInboxTriageFromUser()
                return@collect
            }
            if (isInboxTriageTerminalBatchResumeReason(reason)) {
                Log.i(TAG, "InboxTriageResumeGate: skip reason=$reason terminal-batch")
                return@collect
            }
            val hasTriageCard = (inferenceTaskCoordinator.queueState.value.runningTasks +
                inferenceTaskCoordinator.queueState.value.queuedTasks)
                .any { it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE }
            if (hasTriageCard) {
                Log.i(TAG, "InboxTriageResumeGate: skip reason=$reason card-already-queued")
                return@collect
            }
            bumpInboxTriageTrigger(force = false, applyAutoCooldown = false)
        }
    }
    deps.insight.homeForegroundSchedulingContextBridge.register {
        val diskRead = readLinksDataStore.getReadLinks()
        val running = _inboxTriageUiState.value.running
        if (!running && lastTriageRunning) {
            triageIdleSinceElapsedMs = SystemClock.elapsedRealtime()
        }
        lastTriageRunning = running
        HomeForegroundSchedulingContext(
            feedItems = _state.value.feed.items,
            triageRunning = running,
            lastAutoBumpKey = _inboxTriageUiState.value.lastAutoBumpKey,
            triageDoneLinks = triageDoneLinksState.value,
            triageAssignedLinks = inboxTriageAssignedLinks(_inboxTriageUiState.value.heapRecords),
            readLinks = diskRead.union(_state.value.feed.readLinks),
            requestTriageBump = { key -> notifyInboxTriageAfterFeedRefresh(key) },
            triageBlockingInsightWorker = { isInboxTriageBlockingAiInsight() },
            triageIdleSinceElapsedMs = triageIdleSinceElapsedMs,
        )
    }
    viewModelScope.launch(exceptionHandler) {
        deps.feed.preVectorizationForegroundResume.collect {
            onPreVectorizationReturnedToForeground()
        }
    }
}

private suspend fun HomeViewModel.publishIncomingTriageHeaps(
    incoming: List<InboxTriageHeapRecord>,
    replaceAll: Boolean,
    candidateLinks: Set<String>,
): List<InboxTriageHeapRecord> = withContext(computeDispatcher) {
    val previousHeaps = _inboxTriageUiState.value.heapRecords
    val mergedHeaps = mergeInboxTriageHeapRecords(
        previous = previousHeaps,
        incoming = incoming,
        replaceAll = replaceAll,
    )
    val assignedAfterMerge = inboxTriageAssignedLinks(mergedHeaps)
    val leftoverItems = _state.value.feed.items.filter { item ->
        item.link.isNotBlank() && item.link in candidateLinks && item.link !in assignedAfterMerge
    }
    val absorbed = absorbUncategorizedIntoIncomingHeaps(
        mergedNamed = mergedHeaps,
        incomingNamed = incoming,
        leftoverItems = leftoverItems,
    )
    val rules = _inboxTriageUiState.value.userRules
    val restored = InboxTriageHeapUserPolicy.restoreUserLockedHeapTitles(
        previous = previousHeaps,
        merged = absorbed,
        locks = rules.lockedHeapTitles,
    )
    val heapRecords = InboxTriageHeapUserPolicy.applyMemberPlacements(
        restored,
        rules.memberPlacements,
    )
    val (unfiltered, visible) = computeVisibleHeaps(
        items = _state.value.feed.items,
        records = heapRecords,
        feed = _state.value.feed,
        allowReorder = true,
    )
    _inboxTriageUiState.update {
        it.copy(
            heapRecords = heapRecords,
            unfilteredHeaps = unfiltered,
            visibleHeaps = visible,
        )
    }
    heapRecords
}

private fun HomeViewModel.syncInboxTriageListTip(
    triageTaskId: String,
    tipSession: AtomicBoolean,
) {
    if (!tipSession.get()) return
    val snap = inferenceTaskCoordinator.queueState.value
    val executing = snap.runningTasks.any { it.taskId == triageTaskId }
    val snapshotAhead = !executing && InferenceTaskCoordinatorMetrics.sameExecutionLaneAheadOf(
        state = snap,
        taskId = triageTaskId,
        fallbackBackend = "端侧",
    )
    val cardPresent = (snap.runningTasks + snap.queuedTasks).any { it.taskId == triageTaskId }
    _inboxTriageUiState.update { current ->
        if (!tipSession.get()) return@update current
        val ahead = InboxTriageRefreshTipPolicy.stabilizeWaitingBehindOtherTasks(
            wasWaiting = current.anotherTaskAhead && !current.triageExecuting,
            triageExecuting = executing,
            snapshotAhead = snapshotAhead,
            triageCardPresent = cardPresent,
        )
        if (current.anotherTaskAhead == ahead && current.triageExecuting == executing) {
            current
        } else {
            current.copy(anotherTaskAhead = ahead, triageExecuting = executing)
        }
    }
}
