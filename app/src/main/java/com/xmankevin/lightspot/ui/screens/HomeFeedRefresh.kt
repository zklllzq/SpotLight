package com.xmankevin.lightspot.ui.screens

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.debugpack.debugResumeSwitchReplacesRefresh
import com.xmankevin.lightspot.debugpack.debugTimedAutoRefreshReplacesNetwork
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
import com.xmankevin.lightspot.data.insight.triage.orOrdinaryIfDisabled
import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundSchedulingContext
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.orchestration.InboxTriageResumeGate
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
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

fun HomeViewModel.refreshImpl() {
    refreshJob?.cancel()
    refreshJob = null
    // 点击后立即显示刷新状态，避免「点完无反应」的体感延迟
    _state.update { it.copy(feed = it.feed.copy(isRefreshing = true, refreshFailed = false)) }
    refreshJob = viewModelScope.launch(exceptionHandler) {
        syncLastRefreshFromPersisted()
        val skipCooldown = consumeCleanupSkipCooldownIfNeeded()
        if (!skipCooldown && isWithinRefreshCooldown()) {
            _state.update {
                it.copy(feed = it.feed.copy(isRefreshing = false, refreshBlockedByCooldown = true))
            }
            refreshJob = null
            return@launch
        }
        try {
            refreshFeeds(incremental = true, forceImmediateVisibleUpdate = true)
        } finally {
            refreshJob = null
        }
    }
}

fun HomeViewModel.cancelRefreshImpl() {
    refreshJob?.cancel()
    refreshJob = null
    _state.update { it.copy(feed = it.feed.copy(isRefreshing = false, refreshJustCancelled = true)) }
}

/** 刷新胶囊处在等待分流或正在分流时，取消这次 AI 分流，胶囊改走「分流已取消」。 */
fun HomeViewModel.cancelPullRefreshTriageImpl() {
    cancelInboxTriageInferenceTasks()
    viewModelScope.launch(ioDispatcher) {
        runCatching { deps.process.inboxTriageDataStore.setRunPending(false) }
    }
    _pullTriageFollow.value = false
    _pullTriageFollowPending.value = false
    _inboxTriageUiState.update {
        it.copy(
            running = false,
            triageExecuting = false,
            anotherTaskAhead = false,
            capsuleFailure = false,
        )
    }
    _pullTriageCancelled.value = true
}

fun HomeViewModel.clearRefreshJustCancelled() {
    _state.update { it.copy(feed = it.feed.copy(refreshJustCancelled = false)) }
}

fun HomeViewModel.clearRefreshBlockedByCooldown() {
    _state.update { it.copy(feed = it.feed.copy(refreshBlockedByCooldown = false)) }
}

fun HomeViewModel.clearRefreshFailed() {
    _state.update { it.copy(feed = it.feed.copy(refreshFailed = false)) }
}

fun HomeViewModel.clearInboxTriageCapsuleFailure() {
    if (!_inboxTriageUiState.value.capsuleFailure) return
    _inboxTriageUiState.update { it.copy(capsuleFailure = false) }
}

fun HomeViewModel.clearRefreshCompletedWithoutItemChanges() {
    _state.update { it.copy(feed = it.feed.copy(refreshCompletedWithoutItemChanges = false)) }
}

fun HomeViewModel.autoRefreshOnLaunch() {
    if (hasAutoRefreshed) {
        Log.d("LightSpot/Yesterday", "autoRefreshOnLaunch: hasAutoRefreshed=true, skip")
        return
    }
    if (refreshJob?.isActive == true) {
        hasAutoRefreshed = true
        Log.i("LightSpot/Feed", "autoRefreshOnLaunch: skip, user refresh already running")
        return
    }
    hasAutoRefreshed = true
    refreshJob = viewModelScope.launch(exceptionHandler) {
        val myJob = coroutineContext[Job]
        var decided = false
        try {
            delay(com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.autoRefreshOnLaunchDelayMs())
            syncLastRefreshFromPersisted()
            decided = true
            if (consumeCleanupSkipCooldownIfNeeded()) {
                Log.i("LightSpot/Feed", "autoRefreshOnLaunch: skip network after feed-cache cleanup")
                if (!feedCacheUiAlreadyHydrated()) {
                    loadFromCacheOnly()
                }
                return@launch
            }
            val pastLaunchInterval = lastRefreshCompletedAt <= 0 || (System.currentTimeMillis() - lastRefreshCompletedAt) >= 30 * 60 * 1000
            if (!pastLaunchInterval) {
                val elapsedMin = if (lastRefreshCompletedAt <= 0L) {
                    -1L
                } else {
                    (System.currentTimeMillis() - lastRefreshCompletedAt) / 60_000L
                }
                Log.i(
                    "LightSpot/Feed",
                    "autoRefreshOnLaunch: last refresh < 30 min (elapsedMin=$elapsedMin), loadFromCacheOnly + check",
                )
                if (!feedCacheUiAlreadyHydrated()) {
                    loadFromCacheOnly()
                } else {
                    Log.i("LightSpot/Feed", "autoRefreshOnLaunch: skip loadFromCacheOnly (feed already hydrated)")
                }
                if (_state.value.feed.items.isEmpty()) {
                    Log.w("LightSpot/Feed", "autoRefreshOnLaunch: cache empty, forcing network refresh")
                    withTimeoutOrNull(45_000L) {
                        refreshFeeds(incremental = true)
                    }
                }
                if (!yesterdayCheckTriggered) {
                    yesterdayCheckTriggered = true
                    summaryHelper.summaryGenerationJob?.cancel()
                    summaryHelper.summaryGenerationJob = viewModelScope.launch(exceptionHandler) { summaryHelper.checkAndGenerateYesterdaySummary() }
                }
                return@launch
            }
            if (debugTimedAutoRefreshReplacesNetwork()) {
                Log.i("LightSpot/Feed", "autoRefreshOnLaunch: debug preview only")
                return@launch
            }
            try {
                Log.i(
                    "LightSpot/Feed",
                    "autoRefreshOnLaunch: start network refresh (list replace may defer until feed stable window ends)",
                )
                withTimeoutOrNull(45_000L) {
                    refreshFeeds(incremental = true)
                }
                // 无论 refresh 是否超时完成，仅在本进程内触发一次昨日简报检查
                if (!yesterdayCheckTriggered) {
                    yesterdayCheckTriggered = true
                    summaryHelper.summaryGenerationJob?.cancel()
                    summaryHelper.summaryGenerationJob = viewModelScope.launch(exceptionHandler) { summaryHelper.checkAndGenerateYesterdaySummary() }
                }
            } finally {
                _state.update { it.copy(feed = it.feed.copy(isRefreshing = false)) }
            }
        } finally {
            if (!decided) hasAutoRefreshed = false
            if (refreshJob === myJob) refreshJob = null
        }
    }
}

/** 应用从后台切回前台时调用：异步执行与 autoRefreshOnLaunch 相同的 30 分钟窗口检查，符合则增量刷新。防抖：距上次执行不足 60 秒则跳过。 */
internal var lastResumeRefreshAtMs: Long = 0L
fun HomeViewModel.autoRefreshOnResume() {
    if (refreshJob?.isActive == true) {
        Log.i("LightSpot/Feed", "autoRefreshOnResume: skip, refresh already running")
        return
    }
    viewModelScope.launch(exceptionHandler) {
        if (debugResumeSwitchReplacesRefresh()) {
            Log.i("LightSpot/Feed", "autoRefreshOnResume: debug preview only")
            return@launch
        }
        if (System.currentTimeMillis() - lastResumeRefreshAtMs < 60_000L) return@launch
        lastResumeRefreshAtMs = System.currentTimeMillis()
        syncLastRefreshFromPersisted()
        if (consumeCleanupSkipCooldownIfNeeded()) {
            Log.i("LightSpot/Feed", "autoRefreshOnResume: skip network after feed-cache cleanup")
            if (!feedCacheUiAlreadyHydrated()) {
                loadFromCacheOnly()
            }
            return@launch
        }
        val pastInterval = lastRefreshCompletedAt <= 0 || (System.currentTimeMillis() - lastRefreshCompletedAt) >= 30 * 60 * 1000
        if (!pastInterval) {
            if (!feedCacheUiAlreadyHydrated()) {
                loadFromCacheOnly()
            }
            if (_state.value.feed.items.isEmpty()) {
                Log.w("LightSpot/Feed", "autoRefreshOnResume: cache empty, forcing network refresh")
                runSharedNetworkRefresh("autoRefreshOnResume-empty") {
                    withTimeoutOrNull(45_000L) {
                        refreshFeeds(incremental = true)
                    }
                }
            }
            // 未走网络刷新时 feedState.items 引用可能不变，LaunchedEffect 不会重跑；仍尝试排队批量 AI 速览（例如正文已缓存、待升级全文速览）
            scheduleAiInsightForFeedItems(_state.value.feed.items)
            if (!yesterdayCheckTriggered) {
                yesterdayCheckTriggered = true
                summaryHelper.summaryGenerationJob?.cancel()
                summaryHelper.summaryGenerationJob = viewModelScope.launch(exceptionHandler) { summaryHelper.checkAndGenerateYesterdaySummary() }
            }
            return@launch
        }
        if (debugTimedAutoRefreshReplacesNetwork()) {
            Log.i("LightSpot/Feed", "autoRefreshOnResume: debug preview only, skip network")
            return@launch
        }
        runSharedNetworkRefresh("autoRefreshOnResume") {
            hasAutoRefreshed = true
            try {
                withTimeoutOrNull(45_000L) {
                    refreshFeeds(incremental = true)
                }
                if (!yesterdayCheckTriggered) {
                    yesterdayCheckTriggered = true
                    summaryHelper.summaryGenerationJob?.cancel()
                    summaryHelper.summaryGenerationJob = viewModelScope.launch(exceptionHandler) { summaryHelper.checkAndGenerateYesterdaySummary() }
                }
            } finally {
                _state.update { it.copy(feed = it.feed.copy(isRefreshing = false)) }
            }
        }
    }
}

/**
 * 把当前协程登记为 [refreshJob] 再跑网络刷新。
 * 冷启动 resume / launch 共用这一把，禁止并行两趟 [refreshFeeds]。
 * @return false 表示已有刷新在跑
 */
internal suspend fun HomeViewModel.runSharedNetworkRefresh(reason: String, block: suspend () -> Unit): Boolean {
    val myJob = kotlin.coroutines.coroutineContext[Job]
    if (refreshJob?.isActive == true && refreshJob !== myJob) {
        Log.i("LightSpot/Feed", "shared refresh skip: reason=$reason already running")
        return false
    }
    refreshJob = myJob
    Log.i("LightSpot/Feed", "shared refresh claimed: reason=$reason")
    try {
        block()
    } finally {
        if (refreshJob === myJob) refreshJob = null
    }
    return true
}

internal fun HomeViewModel.shouldDeferFeedListReplace(): Boolean =
    deps.process.uiPerformanceProtected.value ||
        com.xmankevin.lightspot.core.startup.ColdStartFeedGate.isWithinFeedListStableWindow()

internal fun HomeViewModel.noteHomeFeedListBusy(busy: Boolean) {
    val wasBusy = homeFeedListScrollInProgress
    homeFeedListScrollInProgress = busy
    com.xmankevin.lightspot.core.startup.ColdStartFeedGate.homeFeedInteractionBusy = busy
    if (wasBusy && !busy) {
        viewModelScope.launch(exceptionHandler) {
            publishCompleteHomeFeedUiIfIdle()
            flushDeferredFeedUiUpdates()
        }
    }
}

internal fun HomeViewModel.shouldHoldFullFeedUiReplace(): Boolean =
    com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldHoldFullFeedUiReplace(
        pointerOrScrollBusy = homeFeedListScrollInProgress,
    )

internal fun HomeViewModel.deferFeedListReplaceReason(): String = when {
    deps.process.uiPerformanceProtected.value -> "uiPerformanceProtected"
    com.xmankevin.lightspot.core.startup.ColdStartFeedGate.isWithinFeedListStableWindow() ->
        "feedStableWindow"
    homeFeedListScrollInProgress -> "home-list-busy"
    shouldHoldFullFeedUiReplace() -> "home-list-idle-guard"
    else -> "unknown"
}

internal suspend fun HomeViewModel.flushDeferredFeedUiUpdates(ignoreScroll: Boolean = false) {
    pendingReadLinksForUi?.let { links ->
        pendingReadLinksForUi = null
        applyReadLinksToFeedState(links)
    }
    if (shouldDeferFeedListReplace()) return
    if (!ignoreScroll &&
        shouldHoldFullFeedUiReplace() &&
        (pendingFeedCacheWarmupMeta != null || pendingFeedRefreshItems != null)
    ) {
        schedulePendingFeedRefreshFlush("home-scroll")
        return
    }
    val warmupMeta = pendingFeedCacheWarmupMeta
    if (warmupMeta != null) {
        pendingFeedCacheWarmupMeta = null
        loadFromCacheOnly(
            revisionHint = warmupMeta.revision,
            signatureHint = warmupMeta.signature,
        )
    }
    pendingFeedRefreshItems?.let { items ->
        pendingFeedRefreshItems = null
        applyDeferredFeedRefreshToUi(
            previousItems = _state.value.feed.items,
            items = items,
            reason = "pending-flush",
        )
    }
}

/**
 * 延后 refresh 结果写入 UI 后，补跑 refreshFeeds 正常路径被 skip 的副作用：
 * 封面协调、快照预热、预向量化与 AI 分流 bump（HomeScreen LaunchedEffect 的兜底）。
 */
internal fun HomeViewModel.applyDeferredFeedRefreshToUi(
    previousItems: List<FeedItem>,
    items: List<FeedItem>,
    reason: String,
    forceVisible: Boolean = false,
) {
    if (items.isEmpty()) return
    rememberCompleteFeedItems(items)
    if (isFeedUnchangedForRefresh(previousItems, items)) {
        syncFeedCacheTracking(items)
        Log.i(
            "LightSpot/Feed",
            "deferred feed refresh skip (unchanged): reason=$reason linkCount=${items.size}",
        )
        schedulePullTriageFollowAfterRefresh(items)
        return
    }
    val currentItems = _state.value.feed.items
    if (uiIsAheadOfFeedSnapshot(currentItems, items)) {
        Log.w(
            "LightSpot/Feed",
            "deferred feed refresh skip (UI ahead): reason=$reason " +
                "ui=${currentItems.size} incoming=${items.size}",
        )
        return
    }
    val ui = if (forceVisible) items else uiItemsForCompleteArrival(currentItems, items)
    if (!feedLinkSetsEqual(currentItems, ui)) {
        _state.update {
            it.copy(feed = it.feed.copy(items = ui, isLoading = false, error = null))
        }
        Log.i(
            "LightSpot/Feed",
            "deferred feed refresh applied to UI: reason=$reason " +
                "previous=${previousItems.size} ui=${ui.size} complete=${items.size}",
        )
    } else {
        Log.i(
            "LightSpot/Feed",
            "deferred feed refresh already on ui: reason=$reason " +
                "ui=${currentItems.size} complete=${items.size}",
        )
    }
    viewModelScope.launch(Dispatchers.Default + exceptionHandler) {
        awaitVisibleHeapsFromCurrentFeed(allowReorder = true)
        persistDisplayedHomeSnapshot(ui)
    }
    syncFeedCacheTracking(items)
    scheduleFeedUiDiskReconcile("deferred-$reason")
    notifyFeedCoverRefreshCompleted(collectNewOrChangedCoverUrls(previousItems, items))
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        scheduleDeferredTranslationLoad(items.map { it.link })
        val repo = deps.process.articleDetailSnapshotRepository
        items.take(20).forEach { item -> repo.warmRead(item.link) }
        val backfillLinks = feedRepo.findFeedLinksNeedingSnapshotBackfill(items.map { it.link })
        if (backfillLinks.isNotEmpty()) {
            deps.process.articleDetailSnapshotRepository.scheduleRebuildBatch(backfillLinks)
        }
    }
    deferPostRefreshHeavyIo(items, incremental = false)
    schedulePullTriageFollowAfterRefresh(items)
}

/**
 * 刷新结果落地后判断胶囊要不要接着显示分流。
 * 开关关着、当前不是 AI 列表、或没有待分流资讯时，不进入这一阶段。
 */
internal fun HomeViewModel.schedulePullTriageFollowAfterRefresh(items: List<FeedItem>) {
    // 同一次刷新会从「先记下」和「再上屏」各进来一次。判定还没写完时不要把跟随旗标打回未定。
    if (_pullTriageFollowPending.value) return
    _pullTriageFollowPending.value = true
    _pullTriageFollow.value = false
    viewModelScope.launch(Dispatchers.Default + exceptionHandler) {
        val arm = pullTriageFollowArm.incrementAndGet()
        var generationAfter = inboxTriageTriggerGeneration.value
        val follow = runCatching {
            if (!isInboxTriageCapabilityEnabledNow()) return@runCatching false
            if (_inboxTriageUiState.value.listMode != HomeFeedListMode.AI) return@runCatching false
            val pending = buildInboxTriagePendingForLlm(
                allCandidates = buildInboxTriageHeapCandidates(items),
                assignedLinks = inboxTriageAssignedLinks(_inboxTriageUiState.value.heapRecords),
                doneLinks = triageDoneLinksState.value,
            )
            val alreadyShowing = _inboxTriageUiState.value.running ||
                _inboxTriageUiState.value.triageExecuting ||
                _inboxTriageUiState.value.anotherTaskAhead
            val started = pending.isNotEmpty() &&
                notifyInboxTriageAfterFeedRefresh(inboxTriageCandidateKey(pending))
            generationAfter = inboxTriageTriggerGeneration.value
            alreadyShowing || started
        }.getOrDefault(false)
        _pullTriageFollowPending.value = false
        if (!pullTriageFollowArmStillCurrent(arm, pullTriageFollowArm.get())) return@launch
        val alreadyDone = pullTriageFollowGenerationFinished(
            triageRunFinishedGeneration.value,
            generationAfter,
        ) || (
            generationAfter == 0L &&
                !_inboxTriageUiState.value.running &&
                !_inboxTriageUiState.value.triageExecuting &&
                !_inboxTriageUiState.value.anotherTaskAhead
            )
        if (!pullTriageFollowArmStillCurrent(arm, pullTriageFollowArm.get())) return@launch
        if (!follow || alreadyDone || _pullTriageCancelled.value) {
            _pullTriageFollow.value = false
            return@launch
        }
        pullTriageFollowBoundArm.set(arm)
        pullTriageFollowBoundGeneration.set(generationAfter)
        if (!pullTriageFollowArmStillCurrent(arm, pullTriageFollowArm.get()) || _pullTriageCancelled.value) {
            return@launch
        }
        _pullTriageFollow.value = true
        if (generationAfter != 0L) {
            triageRunFinishedGeneration.first { finished ->
                pullTriageFollowGenerationFinished(finished, generationAfter)
            }
        } else {
            _inboxTriageUiState.first { state ->
                !state.running && !state.triageExecuting && !state.anotherTaskAhead
            }
        }
        releasePullTriageFollowIfBound(generationAfter)
    }
}

/**
 * 这一轮分流已经结束，且跟随旗标还绑在这一轮上，就立刻清掉。
 * 必须和「running 变为 false」发生在同一次挂起之前，避免前台收尾动画被随后的旗标变化掐掉。
 */
internal fun HomeViewModel.releasePullTriageFollowIfBound(finishedGeneration: Long) {
    if (
        shouldReleasePullTriageFollow(
            finishedGeneration = finishedGeneration,
            boundGeneration = pullTriageFollowBoundGeneration.get(),
            boundArm = pullTriageFollowBoundArm.get(),
            currentArm = pullTriageFollowArm.get(),
            followStillArmed = _pullTriageFollow.value,
        )
    ) {
        _pullTriageFollow.value = false
    }
}

/** 只有仍是这一轮刷新武装的跟随，才许在分流结束后把旗标清掉。取消或更新的一轮不能被旧等待盖掉。 */
internal fun pullTriageFollowArmStillCurrent(arm: Long, currentArm: Long): Boolean = arm == currentArm

internal fun shouldClearPullTriageFollow(arm: Long, currentArm: Long, followStillArmed: Boolean): Boolean =
    followStillArmed && pullTriageFollowArmStillCurrent(arm, currentArm)

/**
 * 触发代号是 StateFlow，连续触发时中间代号会被合并跳过：绑的是第 5 轮，实际跑完的可能是第 6 轮。
 * 所以按「结束代号不小于绑定代号」判，不能要求相等，否则同步清理落空，只能等异步那条晚一拍再清。
 */
internal fun shouldReleasePullTriageFollow(
    finishedGeneration: Long,
    boundGeneration: Long,
    boundArm: Long,
    currentArm: Long,
    followStillArmed: Boolean,
): Boolean = (
    finishedGeneration == boundGeneration ||
        pullTriageFollowGenerationFinished(finishedGeneration, boundGeneration)
    ) &&
    shouldClearPullTriageFollow(boundArm, currentArm, followStillArmed)

/** 要等的那轮分流已经把结束代号写到不小于触发代号。界面当时在不在前台都算数。 */
internal fun pullTriageFollowGenerationFinished(finishedGeneration: Long, generationAfter: Long): Boolean =
    generationAfter != 0L && finishedGeneration >= generationAfter

/** 用户主动切回「全部」筛选时，强制应用 defer 中的 refresh 结果（绕过 stable window，用户操作优先）。 */
internal fun HomeViewModel.applyPendingFeedRefreshForUserSwitch() {
    val items = pendingFeedRefreshItems ?: return
    pendingFeedRefreshItems = null
    applyDeferredFeedRefreshToUi(
        previousItems = _state.value.feed.items,
        items = items,
        reason = "user-filter-all",
    )
}

internal fun HomeViewModel.schedulePendingFeedRefreshFlush(reason: String) {
    if (pendingFeedRefreshFlushJob?.isActive == true) return
    pendingFeedRefreshFlushJob = viewModelScope.launch(exceptionHandler) {
        var attempts = 0
        while (
            (shouldDeferFeedListReplace() || shouldHoldFullFeedUiReplace()) &&
            attempts < 80
        ) {
            attempts++
            val stableRemaining =
                com.xmankevin.lightspot.core.startup.ColdStartFeedGate.remainingFeedListStableMs()
            if (stableRemaining > 0L) {
                delay(stableRemaining)
            }
            if (deps.process.uiPerformanceProtected.value) {
                withTimeoutOrNull(8_000L) {
                    deps.process.uiPerformanceProtected.first { !it }
                }
            }
            if (shouldDeferFeedListReplace() || shouldHoldFullFeedUiReplace()) {
                delay(250L)
            }
        }
        if (!shouldDeferFeedListReplace() && !shouldHoldFullFeedUiReplace()) {
            Log.i(
                "LightSpot/Feed",
                "pending feed refresh flush: reason=$reason attempts=$attempts",
            )
            flushDeferredFeedUiUpdates()
            if (pendingFeedCacheWarmupMeta != null || pendingFeedRefreshItems != null) {
                pendingFeedRefreshFlushJob = null
                schedulePendingFeedRefreshFlush("hold-recheck")
            }
        } else if (shouldHoldFullFeedUiReplace() && pendingFeedRefreshItems != null) {
            Log.w(
                "LightSpot/Feed",
                "pending feed refresh flush force-apply after hold: reason=$reason attempts=$attempts",
            )
            val items = pendingFeedRefreshItems
            pendingFeedRefreshItems = null
            if (items != null) {
                applyDeferredFeedRefreshToUi(
                    previousItems = _state.value.feed.items,
                    items = items,
                    reason = "$reason-hold-force",
                    forceVisible = true,
                )
            }
        } else if (shouldHoldFullFeedUiReplace()) {
            Log.i(
                "LightSpot/Feed",
                "pending feed refresh flush wait interaction idle: reason=$reason attempts=$attempts",
            )
            pendingFeedRefreshFlushJob = null
            delay(400L)
            schedulePendingFeedRefreshFlush("hold-idle")
        } else if (pendingFeedRefreshItems != null) {
            // 仍 defer：强制落盘到 UI，避免「刷新完成 toast 已出、列表永久旧」
            Log.w(
                "LightSpot/Feed",
                "pending feed refresh flush force-apply: reason=$reason " +
                    "current=${deferFeedListReplaceReason()} attempts=$attempts",
            )
            val items = pendingFeedRefreshItems
            pendingFeedRefreshItems = null
            if (items != null) {
                applyDeferredFeedRefreshToUi(
                    previousItems = _state.value.feed.items,
                    items = items,
                    reason = "$reason-force",
                )
            }
        } else if (pendingFeedCacheWarmupMeta != null && !shouldDeferFeedListReplace()) {
            Log.i(
                "LightSpot/Feed",
                "pending feed cache flush still holding: reason=$reason attempts=$attempts",
            )
            pendingFeedRefreshFlushJob = null
            delay(400L)
            schedulePendingFeedRefreshFlush("hold-cache")
        }
    }
}

internal fun HomeViewModel.applyDisplayCopyMaps(maps: FeedDisplayCopySidecarSync.DisplayMaps) {
    val current = _state.value.displayCopy
    val next = mergeDisplayCopyState(current, maps)
    if (current == next) return
    _state.update { it.copy(displayCopy = next) }
}

/** 首屏 sidecar 只读上屏后再补译文标题；冷启动禁止挡在第一帧前面写盘。 */
