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
import com.xmankevin.lightspot.data.insight.triage.mergeInboxTriageHeapRecords
import com.xmankevin.lightspot.data.insight.triage.orderHeapRecordsToMatchHeaps
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.ui.screens.home.InboxTriageUiState
import com.xmankevin.lightspot.data.insight.triage.orOrdinaryIfDisabled
import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundSchedulingContext
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.orchestration.InboxTriageResumeGate
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.commitInboxTriageBatchForegroundStats
import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageTerminalBatchResumeReason
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ConfigExportImport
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
import kotlinx.coroutines.delay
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

import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.follow.FollowAttentionRank
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.orchestration.InterruptedTaskIdentity
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import java.util.UUID

fun HomeViewModel.shouldScheduleAiInsightForFeed(
    isRefreshing: Boolean,
    triageRunning: Boolean,
    hasPendingTriageCandidates: Boolean,
    candidateKey: String,
    lastAutoBumpKey: String?,
): Boolean = HomeForegroundPipeline.shouldScheduleInsightNow(
    isRefreshing = isRefreshing,
    triageRunning = triageRunning,
    hasPendingTriageCandidates = hasPendingTriageCandidates,
    candidateKey = candidateKey,
    lastAutoBumpKey = lastAutoBumpKey,
)

/**
 * 入队首页依赖链：画像（可选）+ 分流。
 * **不**在此扫描 AI 速览 pending（[listPendingInsightGenerationItems] 会对全文阈值做 IO，阻塞「开始分流」）。
 * 速览卡由 [attachInsightSlotAfterTriageEnqueued] 与分流并行挂上，或由 triage handoff 补齐。
 */
internal suspend fun HomeViewModel.enqueueHomeInboxTaskChain(profileTask: InferenceTaskState?): String? {
    if (llmTaskRouter.isCapabilityDisabled(AiCapability.HOME_INBOX_TRIAGE)) return null
    val triageTaskId = UUID.randomUUID().toString()
    val triageLabels = llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(AiCapability.HOME_INBOX_TRIAGE)
    val waitingForProfile = profileTask != null
    val triageState = InferenceTaskState(
        taskId = triageTaskId,
        taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
        status = InferenceTaskState.TaskStatus.Queued,
        phase = if (waitingForProfile) INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE else "排队中",
        backend = triageLabels.first,
        dependencyPhase = if (waitingForProfile) INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE else null,
        dependencyPredecessorTaskId = profileTask?.taskId,
    )
    val enqueued = inferenceTaskCoordinator.enqueueHomeInboxDependencyChain(
        profileTask = profileTask,
        triageTask = triageState,
        insightTask = null,
    )
    if (!enqueued) return null
    profileTask?.let { task ->
        val pipeline = task.modelPipeline ?: return@let
        inferenceTaskCoordinator.updateModelPipeline(task.taskId, pipeline, task.pipelineDescription)
    }
    inferenceTaskCoordinator.updateModelPipeline(triageTaskId, triageLabels.second, triageLabels.third)
    return triageTaskId
}

/**
 * 异步挂 AI 速览卡：完整 pending 扫描挪出「开始分流」关键路径。
 * [triageTaskId] 非 null 时挂在分流后等待；null 表示分流禁用，独立入队。
 * 若指定的分流任务已结束则不再挂卡（handoff 会自行 schedule）。
 */
internal suspend fun HomeViewModel.attachInsightSlotAfterTriageEnqueued(triageTaskId: String?) {
    if (llmTaskRouter.isCapabilityDisabled(AiCapability.ARTICLE_QUICK_READ)) return
    val feedItems = _state.value.feed.items
    val pendingInsightItems = deps.insight.articleInsightRepository.listPendingInsightGenerationItems(feedItems)
    if (pendingInsightItems.isEmpty()) {
        Log.i(
            TAG,
            "attachInsightSlotAfterTriageEnqueued: skip insight slot (no pending) feed=${feedItems.size}",
        )
        return
    }
    val q = inferenceTaskCoordinator.queueState.value
    if (triageTaskId != null) {
        val triageAlive = (q.runningTasks + q.queuedTasks).any { it.taskId == triageTaskId }
        if (!triageAlive) {
            Log.i(TAG, "attachInsightSlotAfterTriageEnqueued: triage gone, defer to handoff")
            return
        }
    }
    val alreadyInsight = (q.runningTasks + q.queuedTasks).any {
        it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT
    }
    if (alreadyInsight) return
    // 取消只停上一批：新一轮分流挂出的速览卡是新的一批，不清停止的话调度器会一直不认这张卡。
    deps.insight.aiInsightBatchScheduler.clearUserStopFlag()
    val batchRecordId = deps.insight.aiInsightBatchScheduler.peekOrAllocateBatchRecordId()
    val insightLabels =
        llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(AiCapability.ARTICLE_QUICK_READ)
    val waitForTriage = triageTaskId != null
    val ok = inferenceTaskCoordinator.taskEnqueued(
        taskId = batchRecordId,
        taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
        backend = insightLabels.first,
        queuePosition = 1,
        dependencyPhase = if (waitForTriage) AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE else null,
        insertAfterTaskId = triageTaskId,
        dependencyPredecessorTaskId = triageTaskId,
    )
    if (ok) {
        inferenceTaskCoordinator.updateModelPipeline(
            batchRecordId,
            insightLabels.second,
            insightLabels.third,
        )
    }
    Log.i(
        TAG,
        "attachInsightSlotAfterTriageEnqueued: enqueued=$ok insight=$batchRecordId " +
            "after=${triageTaskId ?: "none"} pending=${pendingInsightItems.size}",
    )
}

fun HomeViewModel.setHomeFeedListModeImpl(mode: HomeFeedListMode) {
    val enabled = isInboxTriageCapabilityEnabledNow()
    if (mode == HomeFeedListMode.AI && !enabled) {
        _state.update { it.copy(toastMessage = AiCapability.HOME_INBOX_TRIAGE.disabledActionToast()) }
        return
    }
    val next = mode.orOrdinaryIfDisabled(enabled)
    if (_inboxTriageUiState.value.listMode == next) return
    _inboxTriageUiState.update { it.copy(listMode = next) }
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        deps.process.inboxTriageDataStore.setHomeListMode(next)
        awaitVisibleHeapsFromCurrentFeed(allowReorder = false)
        persistDisplayedHomeSnapshot(feedItemsForWork())
        if (next == com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode.AI &&
            deps.process.inboxTriageDataStore.consumeFullRerunPending()
        ) {
            deps.process.inboxTriageDataStore.clearAutoRunSuppression()
            inboxTriageIgnoreDoneNextRun.set(true)
            bumpInboxTriageTrigger(force = true, applyAutoCooldown = false)
        }
    }
}

/** 清理资讯分流缓存后：首页回到普通列表，卸掉仍在内存里的分组，不在这里入队分流。 */
internal fun HomeViewModel.applyClearedInboxTriageToUi() {
    _inboxTriageUiState.update {
        it.copy(
            listMode = com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode.ORDINARY,
            heapRecords = emptyList(),
            unfilteredHeaps = emptyList(),
            visibleHeaps = emptyList(),
            buckets = emptyMap(),
            anomalyAlerts = emptyList(),
            anomalyReadSignatures = emptySet(),
            userRules = com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules.Empty,
            running = false,
            triageExecuting = false,
            anotherTaskAhead = false,
            debugInjectedAlerts = emptyList(),
        )
    }
}

/** 用户点掉一条异常提醒。 */
fun HomeViewModel.markAnomalyReadImpl(signature: String) {
    if (signature.isBlank()) return
    val evidenceLinks = (
        _inboxTriageUiState.value.anomalyAlerts + _inboxTriageUiState.value.debugInjectedAlerts
        ).firstOrNull { it.signature == signature }
        ?.evidenceLinks
        .orEmpty()
    var remaining = _inboxTriageUiState.value.anomalyAlerts
    var bucketsToPersist = _inboxTriageUiState.value.buckets.orEmpty()
    var heapsToPersist = _inboxTriageUiState.value.heapRecords
    _inboxTriageUiState.update { cur ->
        val alreadyGone = signature in cur.anomalyReadSignatures &&
            cur.anomalyAlerts.none { it.signature == signature }
        if (alreadyGone) return@update cur
        val read = cur.anomalyReadSignatures + signature
        remaining = cur.anomalyAlerts.filter { it.signature != signature }
        bucketsToPersist = cur.buckets.orEmpty()
        heapsToPersist = cur.heapRecords
        val (unfiltered, visible) = computeVisibleHeaps(
            items = feedItemsForWork(),
            records = cur.heapRecords,
            feed = _state.value.feed,
            alerts = remaining,
            readSignatures = read,
        )
        cur.copy(
            anomalyAlerts = remaining,
            anomalyReadSignatures = read,
            unfilteredHeaps = unfiltered,
            visibleHeaps = visible,
        )
    }
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        runCatching { deps.insight.anomalyDismissStore.markRead(signature) }
            .onFailure { Log.w(TAG, "anomaly_read_persist_fail:${it.message}") }
        runCatching {
            deps.process.inboxTriageDataStore.saveHomeDisplaySnapshot(
                buckets = bucketsToPersist,
                anomalyAlerts = remaining,
                heaps = heapsToPersist,
                memberItems = heapMemberFeedItems(),
            )
            persistDisplayedHomeSnapshot(feedItemsForWork())
        }.onFailure { Log.w(TAG, "anomaly_read_snapshot_fail:${it.message}") }
        val feedLinks = _state.value.feed.items.map { it.link }.toSet()
        evidenceLinks.filter { it in feedLinks }.forEach { link ->
            runCatching { readLinksDataStore.addRead(link) }
        }
    }
}

fun HomeViewModel.followHeapTopicImpl(title: String) {
    val name = title.trim()
    if (name.isEmpty() || name == com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_TITLE) return
    val rules = _inboxTriageUiState.value.userRules
    val next = if (name in rules.followedTitleSet()) {
        InboxTriageHeapUserPolicy.withoutFollowedHeap(rules, name)
    } else {
        InboxTriageHeapUserPolicy.withFollowedHeap(rules, name)
    }
    persistUserRulesAndRefresh(next)
}

internal fun HomeViewModel.persistUserRulesAndRefresh(
    next: com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules,
) {
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        runCatching { deps.process.inboxTriageDataStore.setUserRules(next) }
        _inboxTriageUiState.update { cur ->
            val (unfiltered, visible) = computeVisibleHeaps(
                items = feedItemsForWork(),
                records = cur.heapRecords,
                feed = _state.value.feed,
                alerts = cur.anomalyAlerts,
                readSignatures = cur.anomalyReadSignatures,
                userRules = next,
                allowReorder = true,
            )
            cur.copy(
                userRules = next,
                unfilteredHeaps = unfiltered,
                visibleHeaps = visible,
            )
        }
        persistDisplayedHomeSnapshot(feedItemsForWork())
    }
}

fun HomeViewModel.mergeHeapImpl(sourceHeapId: String, targetHeapId: String) {
    val cur = _inboxTriageUiState.value
    val source = cur.visibleHeaps.firstOrNull { it.heapId == sourceHeapId } ?: return
    val target = cur.visibleHeaps.firstOrNull { it.heapId == targetHeapId } ?: return
    val next = InboxTriageHeapUserPolicy.withMerge(
        rules = cur.userRules,
        sourceId = source.heapId,
        targetId = target.heapId,
        sourceIsAnomaly = source.isAnomaly,
        targetIsAnomaly = target.isAnomaly,
        sourceIsUncategorized = source.isUncategorized,
        targetIsUncategorized = target.isUncategorized,
        sourceTitle = source.title,
        targetTitle = target.title,
    ) ?: return
    persistUserRulesAndRefresh(next)
}

fun HomeViewModel.cancelHeapMergeImpl(sourceHeapId: String) {
    val next = InboxTriageHeapUserPolicy.withoutMerge(_inboxTriageUiState.value.userRules, sourceHeapId)
    persistUserRulesAndRefresh(next)
}

fun HomeViewModel.ignoreSurgeHeapImpl(heapId: String) {
    val heap = _inboxTriageUiState.value.visibleHeaps.firstOrNull { it.heapId == heapId } ?: return
    val topic = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText.extractedSurgeTopic(heap.title)
        ?: return
    val next = InboxTriageHeapUserPolicy.withIgnoredSurge(_inboxTriageUiState.value.userRules, topic)
    persistUserRulesAndRefresh(next)
}

fun HomeViewModel.cancelIgnoredSurgeImpl(topic: String) {
    val next = InboxTriageHeapUserPolicy.withoutIgnoredSurge(_inboxTriageUiState.value.userRules, topic)
    persistUserRulesAndRefresh(next)
}

fun HomeViewModel.moveArticleToHeapImpl(
    link: String,
    fromHeapId: String,
    targetHeapId: String,
    bucket: String,
) {
    val cur = _inboxTriageUiState.value
    val target = cur.unfilteredHeaps.firstOrNull { it.heapId == targetHeapId }
        ?: cur.visibleHeaps.firstOrNull { it.heapId == targetHeapId }
        ?: return
    val next = InboxTriageHeapUserPolicy.moveMember(
        records = cur.heapRecords,
        link = link,
        sourceHeapId = fromHeapId,
        targetHeapId = target.heapId,
        targetTitle = target.title,
        targetIsAnomaly = target.isAnomaly,
        bucket = bucket,
    )
    if (next == cur.heapRecords) return
    val placedRules = InboxTriageHeapUserPolicy.withMemberPlacement(cur.userRules, link, target.title)
    val (unfiltered, visible) = computeVisibleHeaps(
        items = feedItemsForWork(),
        records = next,
        feed = _state.value.feed,
        alerts = cur.anomalyAlerts,
        readSignatures = cur.anomalyReadSignatures,
            userRules = placedRules,
        replaceMembersKeepOrder = true,
    )
    // 分流库组序与上屏组序对齐后再写冷启动快照，两处读到的顺序一致。
    val orderedRecords = orderHeapRecordsToMatchHeaps(next, unfiltered)
    val visibleOrderChanged = visible.map { it.heapId } != cur.visibleHeaps.map { it.heapId }
    _inboxTriageUiState.update {
        it.copy(
            heapRecords = orderedRecords,
            unfilteredHeaps = unfiltered,
            visibleHeaps = visible,
            userRules = placedRules,
            memberMoveHeapOrderEpoch = if (visibleOrderChanged) {
                it.memberMoveHeapOrderEpoch + 1
            } else {
                it.memberMoveHeapOrderEpoch
            },
        )
    }
    persistUserHeapEdit(cur, orderedRecords, placedRules)
}

/** 用户改组（挪单条、更名、挪到新组）后同一套落盘：规则、首页分流快照、冷启动首屏。 */
private fun HomeViewModel.persistUserHeapEdit(
    before: InboxTriageUiState,
    heaps: List<InboxTriageHeapRecord>,
    rules: InboxTriageUserRules,
) {
    viewModelScope.launch {
        withContext(NonCancellable + Dispatchers.IO) {
            deps.process.inboxTriageDataStore.setUserRules(rules)
            deps.process.inboxTriageDataStore.saveHomeDisplaySnapshot(
                buckets = before.buckets ?: emptyMap(),
                anomalyAlerts = before.anomalyAlerts,
                heaps = heaps,
                memberItems = heapMemberFeedItems(),
            )
            persistDisplayedHomeSnapshot(feedItemsForWork())
        }
    }
}

private fun InboxTriageUiState.heapTitleOr(heapId: String?, fallback: String): String =
    heapRecords.firstOrNull { it.heapId == heapId }?.title?.trim().orEmpty().ifBlank { fallback.trim() }

fun HomeViewModel.renameHeapImpl(
    heapId: String,
    rawTitle: String,
    mergeIfTaken: Boolean = false,
): Boolean {
    val cur = _inboxTriageUiState.value
    val policy = InboxTriageHeapUserPolicy
    val existingId = policy.existingHeapIdForTitle(cur.heapRecords, rawTitle)
    val existingTitle = cur.heapTitleOr(existingId, rawTitle)
    val alreadyNamed = mergeIfTaken && existingId == heapId.trim()
    if (mergeIfTaken && existingId != null && existingId != heapId.trim()) {
        val source = cur.unfilteredHeaps.firstOrNull { it.heapId == heapId }
            ?: cur.visibleHeaps.firstOrNull { it.heapId == heapId }
        val target = cur.unfilteredHeaps.firstOrNull { it.heapId == existingId }
            ?: cur.visibleHeaps.firstOrNull { it.heapId == existingId }
        val merged = if (source != null && target != null) {
            policy.withMerge(
                rules = cur.userRules,
                sourceId = source.heapId,
                targetId = target.heapId,
                sourceIsAnomaly = source.isAnomaly,
                targetIsAnomaly = target.isAnomaly,
                sourceIsUncategorized = source.isUncategorized,
                targetIsUncategorized = target.isUncategorized,
                sourceTitle = source.title,
                targetTitle = target.title,
            )
        } else {
            null
        }
        if (merged == null) {
            _state.update { it.copy(toastMessage = "不能并进这个分组") }
            return false
        }
        val unlocked = merged.copy(
            lockedHeapTitles = merged.lockedHeapTitles.filterNot { it.heapId.trim() == heapId.trim() },
        )
        persistUserRulesAndRefresh(unlocked)
        _state.update { it.copy(toastMessage = "已并入「$existingTitle」") }
        return true
    }
    val renamed = policy.renameNamedHeap(
        records = cur.heapRecords,
        rules = cur.userRules,
        heapId = heapId,
        newTitle = rawTitle,
    )
    if (renamed == null) {
        val message = policy.userHeapTitleError(
            rawTitle,
            cur.heapRecords,
            ignoreHeapId = heapId,
        ) ?: "不能使用这个名称"
        _state.update { it.copy(toastMessage = message) }
        return false
    }
    val (nextRecords, nextRules) = renamed
    if (alreadyNamed) _state.update { it.copy(toastMessage = "已在「$existingTitle」") }
    if (nextRecords == cur.heapRecords && nextRules == cur.userRules) return true
    val (unfiltered, visible) = computeVisibleHeaps(
        items = feedItemsForWork(),
        records = nextRecords,
        feed = _state.value.feed,
        alerts = cur.anomalyAlerts,
        readSignatures = cur.anomalyReadSignatures,
        userRules = nextRules,
        allowReorder = false,
    )
    _inboxTriageUiState.update {
        it.copy(
            heapRecords = nextRecords,
            userRules = nextRules,
            unfilteredHeaps = unfiltered,
            visibleHeaps = visible,
        )
    }
    persistUserHeapEdit(cur, nextRecords, nextRules)
    return true
}

fun HomeViewModel.moveArticleToNewNamedHeapImpl(
    link: String,
    fromHeapId: String,
    bucket: String,
    rawTitle: String,
): Boolean {
    val cur = _inboxTriageUiState.value
    val title = rawTitle.trim()
    val policy = InboxTriageHeapUserPolicy
    val existingId = policy.existingHeapIdForTitle(cur.heapRecords, title)
    if (existingId != null) {
        val existingTitle = cur.heapTitleOr(existingId, title)
        if (existingId == fromHeapId.trim()) {
            _state.update { it.copy(toastMessage = "已在「$existingTitle」") }
            return true
        }
        moveArticleToHeapImpl(link, fromHeapId, existingId, bucket)
        _state.update { it.copy(toastMessage = "已并入「$existingTitle」") }
        return true
    }
    val error = policy.userHeapTitleError(title, cur.heapRecords)
    if (error != null) {
        _state.update { it.copy(toastMessage = error) }
        return false
    }
    val newId = policy.allocateNamedHeapId(title, cur.heapRecords.map { it.heapId }.toSet())
    if (newId == null) {
        _state.update { it.copy(toastMessage = "不能使用这个名称") }
        return false
    }
    val next = policy.moveMember(
        records = cur.heapRecords,
        link = link,
        sourceHeapId = fromHeapId,
        targetHeapId = newId,
        targetTitle = title,
        targetIsAnomaly = false,
        bucket = bucket,
    )
    if (next == cur.heapRecords) return false
    val placedRules = policy.withLockedHeapTitle(
        policy.withMemberPlacement(cur.userRules, link, title),
        newId,
        title,
    )
    val (unfiltered, visible) = computeVisibleHeaps(
        items = feedItemsForWork(),
        records = next,
        feed = _state.value.feed,
        alerts = cur.anomalyAlerts,
        readSignatures = cur.anomalyReadSignatures,
        userRules = placedRules,
        replaceMembersKeepOrder = true,
    )
    val pinnedUnfiltered = pinHeapImmediatelyAfter(cur.unfilteredHeaps, unfiltered, newId, fromHeapId)
    val pinnedVisible = pinHeapImmediatelyAfter(cur.visibleHeaps, visible, newId, fromHeapId)
    val orderedRecords = orderHeapRecordsToMatchHeaps(next, pinnedUnfiltered)
    val visibleOrderChanged = pinnedVisible.map { it.heapId } != cur.visibleHeaps.map { it.heapId }
    _inboxTriageUiState.update {
        it.copy(
            heapRecords = orderedRecords,
            unfilteredHeaps = pinnedUnfiltered,
            visibleHeaps = pinnedVisible,
            userRules = placedRules,
            memberMoveHeapOrderEpoch = if (visibleOrderChanged) {
                it.memberMoveHeapOrderEpoch + 1
            } else {
                it.memberMoveHeapOrderEpoch
            },
        )
    }
    persistUserHeapEdit(cur, orderedRecords, placedRules)
    return true
}

/**
 * 收藏 / 文章播客把可跳过升为现在读：分流库已先落盘，这里改屏上分组并重写冷启动快照，
 * 否则下次冷启动先坐上旧快照里的可跳过，要等刷新分流才变。
 */
internal suspend fun HomeViewModel.applySkipPromotedToNow(link: String) {
    if (!applySkipPromotedToNowOnScreen(link)) return
    persistDisplayedHomeSnapshot(feedItemsForWork())
}

/** 把未经过来源/日期/状态筛选的分组写入冷启动快照。筛选只改当前屏幕。 */
internal suspend fun HomeViewModel.persistDisplayedHomeSnapshot(items: List<FeedItem>) {
    val triage = _inboxTriageUiState.value
    val rules = triage.userRules
    val onScreen = triage.unfilteredHeaps.filter { !it.isAnomaly && it.articles.isNotEmpty() }
    val alreadyAssigned = com.xmankevin.lightspot.data.insight.triage.inboxTriageAssignedLinks(
        triage.heapRecords,
    )
    val displayRecords = if (onScreen.isNotEmpty()) {
        onScreen.mapNotNull { heap ->
            val members = heap.articles.mapNotNull { article ->
                val link = article.item.link
                if (link.isBlank() || article.bucket.isBlank()) null
                else if (alreadyAssigned.isNotEmpty() && link !in alreadyAssigned) null
                else com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember(link, article.bucket)
            }
            if (members.isEmpty()) null
            else com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord(
                heapId = heap.heapId,
                title = heap.title,
                members = members,
            )
        }
    } else {
        com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
            .applyMergesToRecords(triage.heapRecords, rules.merges)
    }
    val displayAlerts = com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
        .filterIgnoredSurges(triage.anomalyAlerts, rules.ignoredTopicSet())
    val seen = HashSet<String>()
    val memberItems = ArrayList<com.xmankevin.lightspot.data.model.FeedItem>()
    for (heap in triage.unfilteredHeaps) {
        for (article in heap.articles) {
            val link = article.item.link
            if (link.isNotBlank() && seen.add(link)) memberItems.add(article.item)
        }
    }
    val layout = com.xmankevin.lightspot.core.startup.ColdStartInboxLayout(
        listMode = triage.listMode,
        heapRecords = displayRecords,
        anomalyAlerts = displayAlerts,
        lastAutoBumpKey = triage.lastAutoBumpKey,
        memberItems = memberItems.ifEmpty { liveColdStartHeapMembers() },
        seated = displayRecords.isNotEmpty(),
        userRules = rules,
    )
    withContext(kotlinx.coroutines.Dispatchers.IO) {
        deps.process.inboxTriageDataStore.setHomeListMode(layout.listMode)
        deps.process.persistDisplayedHomeSnapshot(items, layout)
    }
}

/** 用户手动「重新分流」：先取消队列中/执行中的首页分流任务（保证仅一条卡），再不受 debounce 限制 bump。 */
fun HomeViewModel.forceInboxTriageFromUser(): Boolean {
    if (!isInboxTriageCapabilityEnabledNow()) {
        _state.update { it.copy(toastMessage = AiCapability.HOME_INBOX_TRIAGE.disabledActionToast()) }
        return false
    }
    cancelInboxTriageInferenceTasks()
    viewModelScope.launch(Dispatchers.IO) {
        runCatching { deps.process.inboxTriageDataStore.setRunPending(false) }
    }
    inboxTriageIgnoreDoneNextRun.set(true)
    // 立即进入 loading，避免等 enqueue/pending 扫描才显示「分流中…」
    _inboxTriageUiState.update { it.copy(running = true) }
    val bumped = bumpInboxTriageTrigger(force = true, applyAutoCooldown = false)
    if (!bumped) {
        _inboxTriageUiState.update { it.copy(running = false) }
    }
    return bumped
}

/** 取消推理列表中「AI 分流」任务（云端 Job + 端侧队列 + coordinator UI），便于手动重跑仅保留一条卡。 */
internal fun HomeViewModel.cancelInboxTriageInferenceTasks() {
    val q = inferenceTaskCoordinator.queueState.value
    val targets = (q.runningTasks + q.queuedTasks).filter {
        it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE
    }
    for (t in targets) {
        if (t.backend.contains("云端")) {
            llmTaskRouter.cancelCloudTask(t.taskId)
        } else {
            onDeviceTaskQueue.cancelTask(t.taskId)
        }
        inferenceTaskCoordinator.taskCancelled(t.taskId)
    }
}
