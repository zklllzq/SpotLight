package com.xmankevin.lightspot.ui.screens

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationRunGuard
import com.xmankevin.lightspot.data.insight.triage.absorbUncategorizedIntoIncomingHeaps
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriageHeapCandidates
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriagePendingForLlm
import com.xmankevin.lightspot.data.insight.triage.inboxTriageAssignedLinks
import com.xmankevin.lightspot.data.insight.triage.inboxTriageCandidateKey
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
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

internal fun HomeViewModel.installHomeInitTriageCollectors() {
    viewModelScope.launch(exceptionHandler) {
        combine(
            _state.map { it.feed },
            _inboxTriageUiState.map { Triple(it.heapRecords, it.anomalyAlerts, it.anomalyReadSignatures) to it.userRules },
        ) { feed, heapMeta ->
            val (triple, userRules) = heapMeta
            val (records, alerts, readSignatures) = triple
            val restoreFinished = _inboxTriageUiState.value.restoreFinished
            val computed = if (!restoreFinished && records.isEmpty()) {
                emptyList<HomeTopicVisibleHeap>() to emptyList()
            } else {
                computeVisibleHeaps(
                    items = feedItemsForWork(),
                    records = records,
                    feed = feed,
                    alerts = alerts,
                    readSignatures = readSignatures,
                    restoreFinished = restoreFinished,
                    userRules = userRules,
                )
            }
            VisibleHeapCompute(
                records = records,
                alerts = alerts,
                readSignatures = readSignatures,
                unfiltered = computed.first,
                visible = computed.second,
            )
        }.flowOn(Dispatchers.Default)
            .collect { computed ->
                val records = computed.records
                val unfiltered = computed.unfiltered
                val visible = computed.visible
                _inboxTriageUiState.update { cur ->
                    // 增强完成后 alerts 已换新列表。用搜之前那份算出来的分组不能再盖回去，否则证据链只落在 alerts 上，分组仍是空的。
                    if (cur.anomalyAlerts !== computed.alerts || cur.anomalyReadSignatures !== computed.readSignatures) {
                        cur
                    } else if (cur.heapRecords != records) {
                        val latestFeed = _state.value.feed
                        val (freshUnfiltered, freshVisible) = computeVisibleHeaps(
                            items = feedItemsForWork(),
                            records = cur.heapRecords,
                            feed = latestFeed,
                            alerts = cur.anomalyAlerts,
                            readSignatures = cur.anomalyReadSignatures,
                            restoreFinished = cur.restoreFinished,
                            userRules = cur.userRules,
                        )
                        if (cur.unfilteredHeaps == freshUnfiltered && cur.visibleHeaps == freshVisible) cur
                        else cur.copy(unfilteredHeaps = freshUnfiltered, visibleHeaps = freshVisible)
                    } else if (!cur.restoreFinished && cur.heapRecords.isEmpty()) {
                        if (cur.unfilteredHeaps.isEmpty() && cur.visibleHeaps.isEmpty()) cur
                        else cur.copy(unfilteredHeaps = emptyList(), visibleHeaps = emptyList())
                    } else if (cur.unfilteredHeaps == unfiltered && cur.visibleHeaps == visible) {
                        cur
                    } else {
                        cur.copy(unfilteredHeaps = unfiltered, visibleHeaps = visible)
                    }
                }
            }
    }
    viewModelScope.launch(exceptionHandler) {
        val snapDeferred = async(Dispatchers.IO) {
            deps.process.inboxTriageDataStore.loadHomeDisplaySnapshot()
        }
        try {
            val snap = snapDeferred.await()
            if (snap != null && snap.usableAsHeapSnapshot()) {
                _inboxTriageUiState.update { cur ->
                    if (cur.heapRecords.isNotEmpty()) cur
                    else cur.copy(heapRecords = snap.heapsOrEmpty)
                }
            }
            val rules = withContext(Dispatchers.IO) {
                runCatching { deps.process.inboxTriageDataStore.getUserRules() }.getOrDefault(
                    com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules.Empty,
                )
            }
            _inboxTriageUiState.update { cur ->
                val nextRules =
                    if (cur.userRules != com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules.Empty) {
                        val titled = com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
                            .withTitlesFrom(cur.userRules.merges, rules.merges)
                        val merges = if (titled === cur.userRules.merges) cur.userRules.merges else titled
                        val locks = cur.userRules.lockedHeapTitles.ifEmpty { rules.lockedHeapTitles }
                        if (merges === cur.userRules.merges && locks === cur.userRules.lockedHeapTitles) {
                            cur.userRules
                        } else {
                            cur.userRules.copy(merges = merges, lockedHeapTitles = locks)
                        }
                    } else {
                        rules
                    }
                if (nextRules == cur.userRules) cur else cur.copy(userRules = nextRules)
            }
            val items = feedItemsForWork()
            if (items.isNotEmpty() && snap != null && snap.shouldRestoreToHomeUi() &&
                _inboxTriageUiState.value.visibleHeaps.isEmpty()
            ) {
                applyInboxTriageHomeSnapshotToUi(
                    snap = snap,
                    items = items,
                    markRestoreFinished = true,
                )
                return@launch
            }
        } finally {
            _inboxTriageUiState.update { cur ->
                if (cur.restoreFinished) cur else cur.copy(restoreFinished = true)
            }
        }
    }
    viewModelScope.launch(exceptionHandler) {
        deps.process.inboxTriageDataStore.userCacheCleared.collect {
            cancelInboxTriageInferenceTasks()
            applyClearedInboxTriageToUi()
            persistDisplayedHomeSnapshot(feedItemsForWork())
        }
    }
    viewModelScope.launch(exceptionHandler) {
        deps.process.appResumedFlow.collect {
            reconcileInboxTriageFromSnapshot()
        }
    }
    // 候选与分流运行同一份资讯表（[feedItemsForWork]：完整表优先）。界面列表滑动中暂缓替换时，
    // 用界面表算会和运行侧对不上：触发方看见新候选、运行方算出空候选。
    viewModelScope.launch(exceptionHandler) {
        combine(
            combine(_state.map { it.feed.items }, completeFeedItemsFlow) { ui, complete ->
                complete.ifEmpty { ui }
            }.distinctUntilChanged { old, new -> old === new },
            _inboxTriageUiState.map { it.heapRecords },
            triageDoneLinksState,
        ) { items, records, done ->
            val pending = buildInboxTriagePendingForLlm(
                allCandidates = buildInboxTriageHeapCandidates(items),
                assignedLinks = inboxTriageAssignedLinks(records),
                doneLinks = done,
            )
            pending to inboxTriageCandidateKey(pending)
        }.distinctUntilChanged { old, new ->
            old.second == new.second
        }.flowOn(Dispatchers.Default)
            .collect { (pending, key) ->
                _inboxTriageUiState.update { cur ->
                    if (cur.inboxAiCandidates == pending && cur.triageCandidateKey == key) cur
                    else cur.copy(inboxAiCandidates = pending, triageCandidateKey = key)
                }
            }
    }
}

private data class VisibleHeapCompute(
    val records: List<InboxTriageHeapRecord>,
    val alerts: List<AnomalyAlert>,
    val readSignatures: Set<String>,
    val unfiltered: List<HomeTopicVisibleHeap>,
    val visible: List<HomeTopicVisibleHeap>,
)
