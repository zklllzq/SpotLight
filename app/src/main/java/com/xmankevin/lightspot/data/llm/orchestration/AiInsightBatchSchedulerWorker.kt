package com.xmankevin.lightspot.data.llm.orchestration
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriageHeapCandidates
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriagePendingForLlm
import com.xmankevin.lightspot.data.insight.triage.filterTriageSkipLinksForFeed
import com.xmankevin.lightspot.data.insight.triage.inboxTriageCandidateKey
import com.xmankevin.lightspot.data.insight.triage.resolveInboxTriageSkipLinksForFeed
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.isBatchGenerationStale
internal suspend fun AiInsightBatchScheduler.runBatchWorker(workQueue: ArrayDeque<FeedItem>) {
    val recordId = resolveBatchRecordIdForWorker()
    if (workQueue.isEmpty()) {
        Log.w(AiInsightBatchScheduler.TAG, "runBatchWorker: abort empty workQueue batchId=$recordId")
        return
    }
    val progress = ForegroundBatchWorkSession.ProgressAccumulator()
    activeBatchProgress = progress
    val workerGeneration = coordinator.currentBatchGeneration(recordId)
    val retryByLink = mutableMapOf<String, Int>()
    var terminalCompleted = false
    var pendingLostMidBatch = false
    var staleGenerationExit = false
    try {
        val (initialExecuted, initialTotal) = initActiveBatchUiForWorker(workQueue.size)
        val mustWaitForTriage = isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value)
        registerBatchForegroundTask(
            batchRecordId = recordId,
            totalCount = initialTotal,
            mustWaitForTriage = mustWaitForTriage,
        )
        coordinator.prepareForegroundTaskForLease(recordId)
        batchSession.runWithBatchLease(
            taskId = recordId,
            initialPhase = aiInsightBatchProgressPhase(initialExecuted, initialTotal),
            progress = progress,
        ) { acc ->
            idleWorkerKicks = 0
            val currentGen = coordinator.currentBatchGeneration(recordId)
            Log.i(
                AiInsightBatchScheduler.TAG,
                "runBatchWorker: work entered batchId=$recordId " +
                    "isActive=${coroutineContext.isActive} " +
                    "cancelRequested=${batchSession.cancelRequested} " +
                    "workerGen=$workerGeneration currentGen=$currentGen " +
                    "stale=${isBatchGenerationStale(workerGeneration, currentGen)} " +
                    "workQueueSize=${workQueue.size}",
            )
            readLinksDataStore.pruneOldReads(runtime.favoritesDataStore.getFavoriteLinks())
            publishBatchProgress(recordId, initialExecuted, initialTotal)
            var staleGeneration = false
            while (coroutineContext.isActive && !batchSession.cancelRequested) {
                if (isBatchGenerationStale(
                        workerGeneration,
                        coordinator.currentBatchGeneration(recordId),
                    )
                ) {
                    staleGeneration = true
                    staleGenerationExit = true
                    Log.w(
                        AiInsightBatchScheduler.TAG,
                        "runBatchWorker: break stale batchId=$recordId " +
                            "workerGen=$workerGeneration currentGen=${coordinator.currentBatchGeneration(recordId)}",
                    )
                    break
                }
                val item = if (workQueue.isEmpty()) null else workQueue.removeFirst()
                if (item == null) {
                    val processed = mutex.withLock { processedLinks.size }
                    val frozenTotal = activeBatchUi?.frozenTotal ?: 0
                    Log.w(
                        AiInsightBatchScheduler.TAG,
                        "runBatchWorker: dequeue idle batchId=$recordId " +
                            "workRemaining=0 processed=$processed frozen=$frozenTotal",
                    )
                    if (processed < frozenTotal) {
                        pendingLostMidBatch = true
                    }
                    break
                }
                awaitTriageBeforeItem()
                val skipNow = if (triageSkipLinksSynced) {
                    triageSkipLinks.value
                } else {
                    resolveSkipLinksForItems(listOf(item))
                }
                if (item.link in skipNow) {
                    mutex.withLock { processedLinks.add(item.link) }
                    continue
                }
                if (isBatchGenerationStale(
                        workerGeneration,
                        coordinator.currentBatchGeneration(recordId),
                    )
                ) {
                    staleGeneration = true
                    staleGenerationExit = true
                    Log.w(
                        AiInsightBatchScheduler.TAG,
                        "runBatchWorker: break stale after triage wait batchId=$recordId " +
                            "workerGen=$workerGeneration currentGen=${coordinator.currentBatchGeneration(recordId)}",
                    )
                    break
                }
                val (startE, startT) = snapshotBatchUiProgress(
                    inFlight = true,
                    workRemaining = workQueue.size,
                )
                publishBatchProgress(recordId, startE, startT)
                val t0 = SystemClock.elapsedRealtime()
                try {
                    val insight = articleInsightRepository.ensureFromFeedItem(
                        item,
                        suppressInferenceTaskList = true,
                        pruneExpiredReadLinks = false,
                    )
                    val itemMs = SystemClock.elapsedRealtime() - t0
                    if (insight.meta.stalenessHint == ArticleInsightRepository.INSIGHT_STALENESS_GENERATION_FAILED) {
                        handleItemRetry(item, workQueue, retryByLink, acc)
                    } else {
                        retryByLink.remove(item.link)
                        mutex.withLock { processedLinks.add(item.link) }
                        acc.recordItemSuccess(item.link, itemMs)
                    }
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    Log.e(AiInsightBatchScheduler.TAG, "batch item failed link=${item.link}", t)
                    handleItemRetry(item, workQueue, retryByLink, acc)
                }
                val (doneE, doneT) = snapshotBatchUiProgress(
                    inFlight = false,
                    workRemaining = workQueue.size,
                )
                publishBatchProgress(recordId, doneE, doneT)
            }
            val finalOutcome = when {
                batchSession.cancelRequested || staleGeneration || pendingLostMidBatch ->
                    ForegroundWorkOutcome.CancelledWithProgress
                else -> ForegroundWorkOutcome.Completed
            }
            Log.i(
                AiInsightBatchScheduler.TAG,
                "runBatchWorker: work exit batchId=$recordId outcome=$finalOutcome " +
                    "cancelRequested=${batchSession.cancelRequested} staleGeneration=$staleGeneration " +
                    "pendingLostMidBatch=$pendingLostMidBatch " +
                    "processed=${acc.toStats().processedItemCount} workQueueSize=${workQueue.size}",
            )
            finalOutcome
        }
    } finally {
        withContext(NonCancellable) {
            val frozenTotal = activeBatchUi?.frozenTotal ?: 0
            val processedCount = mutex.withLock { processedLinks.size }
            val pendingEmpty = mutex.withLock { pendingQueue.isEmpty() }
            val strictCompleted = processedCount == frozenTotal && pendingEmpty
            terminalCompleted = batchSession.hasCompletedTerminal(recordId) &&
                !staleGenerationExit && strictCompleted
            if (!strictCompleted) {
                Log.w(
                    AiInsightBatchScheduler.TAG,
                    "runBatchWorker: strict incomplete batchId=$recordId " +
                        "processed=$processedCount frozen=$frozenTotal pendingEmpty=$pendingEmpty " +
                        "stale=$staleGenerationExit",
                )
            }
            coordinator.clearBatchProgressMonotonic(recordId)
            activeBatchUi = null
            if (terminalCompleted) {
                batchRecordId = null
                activeBatchProgress = null
                ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeAiInsight)
                mutex.withLock {
                    pendingQueue.clear()
                    processedLinks.clear()
                }
                // TriageHandoff 恢复：若 handoff 在 worker active 时被 skip 并存了 items，
                // worker 终态完成后用原 items 重新 handoff（非 coalesce，保持 handoff 语义）。
                // 避免分流后待速览条目被漏处理、留到下次冷启动补批。
                val deferredHandoffItems = pendingTriageHandoffItems
                if (deferredHandoffItems != null) {
                    pendingTriageHandoffItems = null
                    Log.i(
                        AiInsightBatchScheduler.TAG,
                        "runBatchWorker: terminal restore deferred TriageHandoff items=${deferredHandoffItems.size} " +
                            "batchId=$recordId",
                    )
                    contextBridge.current()?.let { ctx ->
                        scopeProvider().launch(Dispatchers.IO + exceptionHandler) {
                            runScheduleSerialized(
                                deferredHandoffItems,
                                AiInsightScheduleTrigger.TriageHandoff,
                                "triage-handoff-recovery-after-worker",
                            )
                        }
                    }
                }
            } else {
                activeBatchProgress = null
                val toRestore = workQueue.toList()
                if (toRestore.isNotEmpty()) {
                    mutex.withLock {
                        pendingQueue.addAll(0, toRestore)
                    }
                    workQueue.clear()
                    Log.i(
                        AiInsightBatchScheduler.TAG,
                        "runBatchWorker: restore unprocessed=${toRestore.size} to pending " +
                            "batchId=$recordId staleExit=$staleGenerationExit",
                    )
                }
                Log.i(
                    AiInsightBatchScheduler.TAG,
                    "runBatchWorker: non-terminal exit batchId=$recordId pending=${mutex.withLock { pendingQueue.size }} " +
                        "staleExit=$staleGenerationExit",
                )
                if (staleGenerationExit) {
                    batchRecordId = null
                    val triageBlocking = isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value)
                    val pendingSize = mutex.withLock { pendingQueue.size }
                    if (triageBlocking && pendingSize > 0) {
                        if (hasInsightCardInCoordinator()) {
                            preemptRunningInsightForIncomingTriage()
                            Log.i(
                                AiInsightBatchScheduler.TAG,
                                "runBatchWorker: stale exit + demote existing card pending=$pendingSize " +
                                    "(awaiting triage handoff)",
                            )
                        } else {
                            batchRecordId = null
                            val deferredId = peekOrAllocateBatchRecordId()
                            val (executed, total) = snapshotBatchUiProgress(
                                inFlight = false,
                                workRemaining = pendingSize,
                            )
                            registerBatchForegroundTask(
                                batchRecordId = deferredId,
                                totalCount = total,
                                mustWaitForTriage = true,
                            )
                            publishBatchProgress(deferredId, executed, total)
                            Log.i(
                                AiInsightBatchScheduler.TAG,
                                "runBatchWorker: stale exit + queued card pending=$pendingSize batchId=$deferredId " +
                                    "(awaiting triage handoff to start worker)",
                            )
                        }
                    } else if (!triageBlocking && pendingSize > 0) {
                        contextBridge.current()?.feedItems?.let { feed ->
                            scopeProvider().launch(Dispatchers.IO + exceptionHandler) {
                                resumeSchedule(AiInsightScheduleTrigger.WorkerRecovery, "stale-exit-triage-done")
                            }
                        }
                    }
                } else if (pendingLostMidBatch) {
                    contextBridge.current()?.feedItems?.let { feed ->
                        scopeProvider().launch(Dispatchers.IO + exceptionHandler) {
                            resumeSchedule(AiInsightScheduleTrigger.WorkerRecovery, "pending-lost-mid-batch")
                        }
                    }
                }
            }
        }
    }
}
