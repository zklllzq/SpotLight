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

import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
internal suspend fun AiInsightBatchScheduler.runScheduleForFeedItems(
    items: List<FeedItem>,
    trigger: AiInsightScheduleTrigger,
    reason: String,
) {
    if (userStopRequested) {
        Log.i(AiInsightBatchScheduler.TAG, "schedule skipped: user stopped batch items=${items.size}")
        return
    }
    val llmTaskRouter = runtime.llmTaskRouter
    if (llmTaskRouter.isCapabilityDisabled(AiCapability.ARTICLE_QUICK_READ)) {
        Log.i(AiInsightBatchScheduler.TAG, "schedule skipped: ARTICLE_QUICK_READ disabled items=${items.size}")
        return
    }
    val ctx = contextBridge.current() ?: return
    val triageCapabilityDisabled = llmTaskRouter.isCapabilityDisabled(AiCapability.HOME_INBOX_TRIAGE)
    val triageCandidateKey = if (triageCapabilityDisabled) {
        ""
    } else {
        inboxTriageCandidateKey(
            buildInboxTriagePendingForLlm(
                allCandidates = buildInboxTriageHeapCandidates(ctx.feedItems),
                assignedLinks = ctx.triageAssignedLinks,
                doneLinks = ctx.triageDoneLinks,
            ),
        )
    }
    var triageBlockingWorker = isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value)
    if (trigger.bypassesTriageQueueGate) {
        triageBlockingWorker = false
        clearStaleInsightDependencyWaits()
    } else if (!triageBlockingWorker) {
        clearStaleInsightDependencyWaits()
    }
    runtime.articleInsightDataStore.consumeRescheduleBatchPendingIfTrue()
    val skipLinks = resolveSkipLinksForItems(items)
    var shouldStartWorker = false
    var queueEmptyAfterMerge = true
    val workerActive = isWorkerActive()
    val scheduleDecision = HomeForegroundPipeline.evaluateInsightSchedule(
        triageCandidateKey = triageCandidateKey,
        lastAutoBumpKey = ctx.lastAutoBumpKey,
        triageRunning = ctx.triageRunning,
        triageCapabilityDisabled = triageCapabilityDisabled,
        triageBlockingWorker = triageBlockingWorker,
        insightWorkerActive = workerActive,
        queueEmptyAfterMerge = false,
        shouldStartWorker = false,
        trigger = trigger,
        triageIdleSinceElapsedMs = ctx.triageIdleSinceElapsedMs,
        nowElapsedMs = SystemClock.elapsedRealtime(),
    )
    if (scheduleDecision.shouldRequestTriageBump) {
        ctx.requestTriageBump(triageCandidateKey)
    }
    if (scheduleDecision.shouldBumpBatchGeneration) {
        // worker 已在跑同一 batch 时禁止 bump 代际，否则当前 worker 会被误判 stale →「部分运行成功」。
        if (isWorkerActive()) {
            Log.i(
                AiInsightBatchScheduler.TAG,
                "schedule: skip batch generation bump worker already active batchId=$batchRecordId trigger=$trigger",
            )
        } else {
            batchRecordId?.let { coordinator.bumpBatchGeneration(it) }
        }
    }
    if (scheduleDecision.shouldPreemptInsightForIncomingTriage) {
        preemptRunningInsightForIncomingTriage()
    }
    if (scheduleDecision.shouldSkipQueueMerge) {
        Log.i(
            AiInsightBatchScheduler.TAG,
            "schedule: skip merge until triage completes workerActive=$workerActive",
        )
        if (!triageBlockingWorker && hasQueuedCardWithoutActiveWorker()) {
            startBatchWorkerIfNeeded("skip-merge-kick", trigger)
        }
        return
    }
    mutex.withLock {
        if (batchJob?.isActive == true) {
            if (trigger == AiInsightScheduleTrigger.TriageHandoff) {
                // TriageHandoff 是分流后驱动速览的唯一正式 handoff，绝不能被 worker-active 简单丢弃。
                // 存「待恢复 handoff items」，worker terminalCompleted 后用这些原 items 重新 handoff，
                // 避免分流后待速览条目被漏处理、留到下次冷启动补批。
                pendingTriageHandoffItems = items
                Log.i(
                    AiInsightBatchScheduler.TAG,
                    "schedule: defer TriageHandoff recovery items=${items.size} " +
                        "batchId=$batchRecordId pending=${pendingQueue.size} reason=$reason",
                )
            } else {
                Log.d(
                    AiInsightBatchScheduler.TAG,
                    "schedule: skip queue merge worker owns batch batchId=$batchRecordId pending=${pendingQueue.size}",
                )
            }
            return@runScheduleForFeedItems
        }
    }
    // 系统性修复：非 TriageHandoff trigger 在 triage blocking 时 skip listPending + merge。
    // 此时 startWorker=false（等 triage），merge 了也不启动，只会因 triageSkipLinks 未同步
    // 产生「脏 pending」（含 triage-skip item），污染 triage 完成后 handoff fast path 的 reuse。
    // triage 完成后 handoff 会重新 listPending（非 fast path）+ merge，这才是正确时机。
    if (!trigger.bypassesTriageQueueGate && triageBlockingWorker) {
        Log.i(
            AiInsightBatchScheduler.TAG,
            "schedule: skip merge while triage blocking trigger=$trigger reason=$reason " +
                "items=${items.size} (defer to TriageHandoff)",
        )
        return
    }
    val fav = runtime.favoritesDataStore.getFavoriteLinks()
    articleInsightRepository.pruneOldEntries(fav, maxAgeDays = 7)
    val pendingAlreadyMerged = mutex.withLock { pendingQueue.isNotEmpty() } && !isWorkerActive()
    val fastPath = trigger == AiInsightScheduleTrigger.TriageHandoff && pendingAlreadyMerged
    val newPending = if (fastPath) {
        Log.i(AiInsightBatchScheduler.TAG, "schedule: handoff fast path skip listPending+merge (pending already merged)")
        emptyList()
    } else if (trigger == AiInsightScheduleTrigger.ArticleBodyCached) {
        val reconsiderLinks = articleInsightRepository.consumeAwaitingBodyBackfill(items.map { it.link })
        val reconsiderItems = items.filter { it.link in reconsiderLinks }
        Log.i(
            AiInsightBatchScheduler.TAG,
            "schedule: ArticleBodyCached reconsider=${reconsiderItems.size}/${items.size} " +
                "awaitingBackfill=${reconsiderLinks.size} reason=$reason",
        )
        if (reconsiderItems.isEmpty()) emptyList()
        else articleInsightRepository.listPendingInsightGenerationItems(
            reconsiderItems,
            triageSkipLinksOverride = skipLinks,
        )
    } else {
        articleInsightRepository.listPendingInsightGenerationItems(
            items,
            triageSkipLinksOverride = skipLinks,
        )
    }
    mutex.withLock {
        if (batchJob?.isActive == true) {
            if (trigger == AiInsightScheduleTrigger.TriageHandoff) {
                pendingTriageHandoffItems = items
                Log.i(
                    AiInsightBatchScheduler.TAG,
                    "schedule: defer TriageHandoff recovery (prep race) items=${items.size} " +
                        "batchId=$batchRecordId reason=$reason",
                )
            } else {
                Log.d(AiInsightBatchScheduler.TAG, "schedule: skip merge worker started during prep batchId=$batchRecordId")
            }
            return@runScheduleForFeedItems
        }
        if (fastPath) {
            pendingTriageHandoffItems = null
            queueEmptyAfterMerge = pendingQueue.isEmpty()
            if (!queueEmptyAfterMerge) {
                shouldStartWorker = batchJob?.isActive != true
            }
            Log.i(
                AiInsightBatchScheduler.TAG,
                "schedule: fast path reuse pending=${pendingQueue.size} skip=${skipLinks.size} " +
                    "trigger=$trigger batchId=$batchRecordId",
            )
            return@withLock
        }
        val existingSnapshot = pendingQueue.toList()
        val mergeResult = mergeInsightPendingQueue(
            existingPending = existingSnapshot,
            newPending = newPending,
            skipLinks = skipLinks,
            processedLinks = processedLinks,
            preserveWhenEligibleEmpty = hasInsightCardInCoordinator(),
            withinTimeWindow = { item ->
                articleInsightRepository.isWithin24HoursForInsight(
                    item,
                    System.currentTimeMillis(),
                )
            },
        )
        if (mergeResult.preservedExisting) {
            Log.w(
                AiInsightBatchScheduler.TAG,
                "schedule: preserve pending=${existingSnapshot.size} skip=${skipLinks.size} " +
                    "newPending=${newPending.size} trigger=$trigger batchId=$batchRecordId",
            )
        }
        pendingTriageHandoffItems = null
        pendingQueue.clear()
        pendingQueue.addAll(mergeResult.merged)
        queueEmptyAfterMerge = mergeResult.queueEmpty
        if (queueEmptyAfterMerge) return@withLock
        shouldStartWorker = batchJob?.isActive != true
    }
    val finalSchedule = HomeForegroundPipeline.evaluateInsightSchedule(
        triageCandidateKey = triageCandidateKey,
        lastAutoBumpKey = ctx.lastAutoBumpKey,
        triageRunning = ctx.triageRunning,
        triageCapabilityDisabled = triageCapabilityDisabled,
        triageBlockingWorker = triageBlockingWorker,
        insightWorkerActive = workerActive,
        queueEmptyAfterMerge = queueEmptyAfterMerge,
        shouldStartWorker = shouldStartWorker,
        trigger = trigger,
        triageIdleSinceElapsedMs = ctx.triageIdleSinceElapsedMs,
        nowElapsedMs = SystemClock.elapsedRealtime(),
    )
    Log.i(
        AiInsightBatchScheduler.TAG,
        "schedule: trigger=$trigger reason=$reason items=${items.size} " +
            "newPending=${newPending.size} skip=${skipLinks.size} " +
            "waitForTriage=${finalSchedule.shouldWaitForTriage} " +
            "startWorker=${finalSchedule.shouldStartWorker} merged=${pendingQueue.size}",
    )
    if (queueEmptyAfterMerge) {
        if (!finalSchedule.shouldWaitForTriage) {
            if (!hasInsightCardInCoordinator()) {
                cancelPlaceholderIfNoWork()
                ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeAiInsight)
            } else if (newPending.isEmpty()) {
                // handoff 空窗：TriageHandoff 已入队但还没执行完，ctx.feedItems 不稳定的 FeedUpdate
                // 抢先跑到这里 newPending=0。此时排队中卡片不应 dismiss，等 TriageHandoff 带来 merged=15 平滑过渡到运行中。
                if (triageHandoffInFlight && trigger != AiInsightScheduleTrigger.TriageHandoff) {
                    Log.i(
                        AiInsightBatchScheduler.TAG,
                        "schedule: skip dismiss while triageHandoffInFlight trigger=$trigger reason=$reason",
                    )
                    return
                }
                dismissInsightBatchNoRemainingWork("$reason/$trigger")
            } else {
                Log.e(
                    AiInsightBatchScheduler.TAG,
                    "schedule: queueEmpty anomaly newPending=${newPending.size} trigger=$trigger",
                )
            }
        }
        return
    }
    ensureBatchRecordIdAlignedWithCoordinator()
    ForegroundWorkRunPendingStore.markPending(ForegroundWorkSlot.HomeAiInsight)
    if (finalSchedule.shouldWaitForTriage) {
        if (!hasInsightCardInCoordinator() && !queueEmptyAfterMerge) {
            val deferredRecordId = peekOrAllocateBatchRecordId()
            val remaining = mutex.withLock { pendingQueue.size }
            registerBatchForegroundTask(
                batchRecordId = deferredRecordId,
                totalCount = remaining.coerceAtLeast(1),
                mustWaitForTriage = true,
            )
            Log.i(
                AiInsightBatchScheduler.TAG,
                "schedule: defer worker + queued card pending=$remaining batchId=$deferredRecordId trigger=$trigger",
            )
        } else {
            Log.i(AiInsightBatchScheduler.TAG, "schedule: defer worker until inbox triage completes trigger=$trigger")
        }
        return
    }
    val workerShouldRun = !isWorkerActive() &&
        !queueEmptyAfterMerge &&
        !finalSchedule.shouldWaitForTriage
    if (workerShouldRun ||
        (hasQueuedCardWithoutActiveWorker() && !isWorkerActive() && !finalSchedule.shouldWaitForTriage)
    ) {
        startBatchWorkerIfNeeded(
            reason = "$reason/$trigger",
            trigger = trigger,
        )
    } else if (!queueEmptyAfterMerge && !isWorkerActive()) {
        // 未取得运行组前禁止写「生成中 x/y」。进度只在 worker taskStarted 之后由 publishBatchProgress 写。
        Log.d(AiInsightBatchScheduler.TAG, "schedule: skip generating phase while queued batchId=$batchRecordId")
    } else if (!queueEmptyAfterMerge && isWorkerActive()) {
        Log.d(AiInsightBatchScheduler.TAG, "schedule: skip phase update worker owns progress batchId=$batchRecordId")
    }
}
