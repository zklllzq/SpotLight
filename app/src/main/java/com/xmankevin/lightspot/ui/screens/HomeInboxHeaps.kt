package com.xmankevin.lightspot.ui.screens

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationRunGuard
import com.xmankevin.lightspot.data.insight.triage.absorbUncategorizedIntoIncomingHeaps
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriageHeapCandidates
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriagePendingForLlm
import com.xmankevin.lightspot.data.insight.triage.inboxTriageAssignedLinks
import com.xmankevin.lightspot.data.insight.triage.inboxTriageCandidateKey
import com.xmankevin.lightspot.data.insight.anomaly.mergeInboxTriageAnomalyAlerts
import com.xmankevin.lightspot.data.insight.anomaly.needsEvidenceSearch
import com.xmankevin.lightspot.data.insight.anomaly.withFreshSearchQuery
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
import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageBlockingAiInsightInQueue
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

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText
import com.xmankevin.lightspot.data.insight.follow.FollowAttentionRank
import com.xmankevin.lightspot.data.insight.triage.buildVisibleTopicHeaps
import com.xmankevin.lightspot.data.insight.triage.heapsInDisplayedOrder
import com.xmankevin.lightspot.data.insight.triage.realignNamedHeapsAfterMembershipChange
import com.xmankevin.lightspot.data.insight.anomaly.liveAnomalyAlerts
import com.xmankevin.lightspot.data.insight.triage.prependAnomalyHeaps
import com.xmankevin.lightspot.data.insight.triage.sliceVisibleTopicHeaps
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.inference.taskFailed
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.ui.screens.home.InboxTriageUiState

/**
 * 异步联网增强：主路径不 await，IO 线程并发跑。
 * 只覆盖仍在快照中、且还没有证据链的项（PENDING，或上次 FAILED/DISABLED 且链是空的）。
 * 已有时间轴的不重搜。联网关 → DISABLED；失败/超时 → FAILED。
 * 合并后写回首页快照，并按当前异常列表重算可见分组，避免增强结果只落在 alerts 上、分组仍是搜之前的空链。
 */
internal fun HomeViewModel.scheduleAnomalyEnrichment(alerts: List<AnomalyAlert>) {
    if (alerts.isEmpty()) return
    val pending = alerts.filter { it.needsEvidenceSearch() }
    if (pending.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val localItems = completeFeedItems.ifEmpty { _state.value.feed.items }
        val refreshed = pending.map { it.withFreshSearchQuery(localItems) }
        val enriched = runCatching { deps.insight.anomalyWebEnricher.enrich(refreshed, localItems) }
            .onFailure { Log.w(TAG, "anomaly_enrich_fail:${it.message}") }
            .getOrNull().orEmpty()
        if (enriched.isEmpty()) return@launch
        val bySig = enriched.associateBy { it.signature }
        var bucketsToPersist: Map<String, List<FeedItem>>? = null
        var alertsToPersist: List<AnomalyAlert> = emptyList()
        _inboxTriageUiState.update { cur ->
            val merged = cur.anomalyAlerts.map { existing ->
                val incoming = bySig[existing.signature] ?: return@map existing
                if (existing.needsEvidenceSearch()) incoming else existing
            }
            if (merged == cur.anomalyAlerts) {
                cur
            } else {
                bucketsToPersist = cur.buckets
                alertsToPersist = merged
                cur.copy(anomalyAlerts = merged)
            }
        }
        if (bucketsToPersist != null) {
            awaitVisibleHeapsFromCurrentFeed()
        }
        val buckets = bucketsToPersist ?: return@launch
        withContext(NonCancellable) {
            deps.process.inboxTriageDataStore.saveHomeDisplaySnapshot(
                buckets,
                alertsToPersist,
                heaps = _inboxTriageUiState.value.heapRecords,
                memberItems = heapMemberFeedItems(),
            )
        }
    }
}

internal fun HomeViewModel.currentFollowedHeapTitles(
    custom: Set<String> = topicClassificationCustomTopics.value,
    mapped: Map<String, String> = topicClassificationTagToTopic.value,
): Set<String> {
    val out = HashSet<String>()
    custom.forEach { title -> title.trim().takeIf { it.isNotEmpty() }?.let(out::add) }
    mapped.values.forEach { title -> title.trim().takeIf { it.isNotEmpty() }?.let(out::add) }
    return out
}

internal fun mergeFeedItemsByLink(
    primary: List<FeedItem>,
    extra: List<FeedItem>,
): List<FeedItem> {
    if (extra.isEmpty()) return primary
    if (primary.isEmpty()) return extra
    val byLink = LinkedHashMap<String, FeedItem>(primary.size + extra.size)
    for (item in extra) {
        val link = item.link
        if (link.isBlank() || byLink.containsKey(link)) continue
        byLink[link] = item
    }
    for (item in primary) {
        val link = item.link
        if (link.isBlank()) continue
        byLink[link] = item
    }
    return ArrayList(byLink.values)
}

internal fun buildColdStartVisibleHeaps(
    items: List<FeedItem>,
    memberItems: List<FeedItem>,
    records: List<InboxTriageHeapRecord>,
    feed: FeedState,
    alerts: List<AnomalyAlert>,
    readSignatures: Set<String>,
    followedTitles: Set<String>,
    userRules: InboxTriageUserRules,
    reorder: Boolean,
    restoreFinished: Boolean,
    debugAlerts: List<AnomalyAlert> = emptyList(),
    search: SearchState = SearchState(),
): Triple<List<HomeTopicVisibleHeap>, List<HomeTopicVisibleHeap>, List<HomeTopicVisibleHeap>> {
    val itemsForHeaps = mergeFeedItemsByLink(items, memberItems)
    val preserveOrder = com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
        .shouldPreservePersistedHeapRecordOrder(reorder)
    val placedRecords = InboxTriageHeapUserPolicy.applyMemberPlacements(
        records,
        userRules.memberPlacements,
    )
    val topicHeaps = InboxTriageHeapUserPolicy.applyMergesToVisible(
        buildVisibleTopicHeaps(
            feedItems = itemsForHeaps,
            records = placedRecords,
            includeUncategorizedLeftover = (restoreFinished || records.isNotEmpty()) &&
                !com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldOmitUncategorizedLeftoverOnColdStartPeek(
                    withinStableWindow = com.xmankevin.lightspot.core.startup.ColdStartFeedGate.isWithinFeedListStableWindow(),
                    uiItemCount = items.size,
                    completeItemCount = itemsForHeaps.size,
                ),
            followedTitles = followedTitles,
            followedTopicCount = followedTitles.size,
            preserveRecordOrder = preserveOrder,
        ),
        userRules.merges,
    )
    val ignoredTopics = userRules.ignoredTopicSet()
    val debugHeaps = prependAnomalyHeaps(
        topicHeaps = emptyList(),
        alerts = InboxTriageHeapUserPolicy.filterIgnoredSurges(debugAlerts, ignoredTopics),
        feedItems = itemsForHeaps,
        readSignatures = readSignatures,
        nowMs = 0L,
        showWithoutTopicHeaps = true,
    )
    val liveAlerts = InboxTriageHeapUserPolicy.filterIgnoredSurges(alerts, ignoredTopics)
    val unfiltered = debugHeaps + prependAnomalyHeaps(
        topicHeaps = topicHeaps,
        alerts = liveAlerts,
        feedItems = itemsForHeaps,
        readSignatures = readSignatures,
    ).filterNot { heap -> debugHeaps.any { it.heapId == heap.heapId } }
    val inputs = HomeSectionInputs.from(searchState = search, feedState = feed)
    val sliced = if (hasActiveHomeFeedFilter(inputs)) {
        sliceVisibleTopicHeaps(
            unfiltered,
            keep = { feedItemPassesHomeListFilters(it, inputs) },
            followedTitles = followedTitles,
            followedTopicCount = followedTitles.size,
            preserveRecordOrder = preserveOrder,
        )
    } else {
        unfiltered
    }
    val visible = if (debugHeaps.isEmpty()) {
        sliced
    } else {
        debugHeaps + sliced.filterNot { heap -> debugHeaps.any { it.heapId == heap.heapId } }
    }
    return Triple(unfiltered, visible, debugHeaps)
}

internal fun HomeViewModel.computeVisibleHeaps(
    items: List<FeedItem>,
    records: List<InboxTriageHeapRecord>,
    feed: FeedState,
    alerts: List<AnomalyAlert> = _inboxTriageUiState.value.anomalyAlerts,
    readSignatures: Set<String> = _inboxTriageUiState.value.anomalyReadSignatures,
    restoreFinished: Boolean = _inboxTriageUiState.value.restoreFinished,
    followedTitles: Set<String> = currentFollowedHeapTitles(),
    allowReorder: Boolean = false,
    replaceMembersKeepOrder: Boolean = false,
    userRules: InboxTriageUserRules = _inboxTriageUiState.value.userRules,
): Pair<List<HomeTopicVisibleHeap>, List<HomeTopicVisibleHeap>> {
    com.xmankevin.lightspot.core.startup.ColdStartFeedGate.persistFollowedTitles = followedTitles
    val reorder = com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
        .shouldReorderHomeHeaps(allowReorder)
    val (unfiltered, visible, debugHeaps) = buildColdStartVisibleHeaps(
        items = items,
        memberItems = liveColdStartHeapMembers(),
        records = records,
        feed = feed,
        alerts = alerts,
        readSignatures = readSignatures,
        followedTitles = followedTitles,
        userRules = userRules,
        reorder = reorder,
        restoreFinished = restoreFinished,
        debugAlerts = _inboxTriageUiState.value.debugInjectedAlerts,
        search = searchHelper.state.value,
    )
    val cur = _inboxTriageUiState.value
    val filterActive = hasActiveHomeFeedFilter(
        HomeSectionInputs.from(searchState = searchHelper.state.value, feedState = feed),
    )
    val frozen = freezeVisibleHeapsIfNeeded(
        previousUnfiltered = cur.unfilteredHeaps,
        previousVisible = cur.visibleHeaps,
        nextUnfiltered = unfiltered,
        nextVisible = visible,
        allowReorder = reorder,
        readSignatures = readSignatures,
        ignoredTopics = userRules.ignoredTopicSet(),
        memberMove = replaceMembersKeepOrder,
    )
    // 换组先按原位换成员，再只挪排序键变了的组。筛选不参与这次排序。
    val unfilteredAligned = if (replaceMembersKeepOrder) {
        realignNamedHeapsAfterMembershipChange(
            before = cur.unfilteredHeaps,
            seated = frozen.first,
            followedTitles = followedTitles,
            followedTopicCount = followedTitles.size,
        )
    } else {
        frozen.first
    }
    // 筛选只替换屏幕上的可见组。未筛选的全部分组保持原序，供快照使用。
    val visibleOut = if (filterActive) {
        if (replaceMembersKeepOrder) heapsInDisplayedOrder(visible, unfilteredAligned) else visible
    } else {
        unfilteredAligned
    }
    if (debugHeaps.isEmpty()) return unfilteredAligned to visibleOut
    fun pinDebug(list: List<HomeTopicVisibleHeap>): List<HomeTopicVisibleHeap> =
        debugHeaps + list.filterNot { heap -> debugHeaps.any { it.heapId == heap.heapId } }
    return pinDebug(unfilteredAligned) to pinDebug(visibleOut)
}

internal fun HomeViewModel.freezeVisibleHeapsIfNeeded(
    previousUnfiltered: List<HomeTopicVisibleHeap>,
    previousVisible: List<HomeTopicVisibleHeap>,
    nextUnfiltered: List<HomeTopicVisibleHeap>,
    nextVisible: List<HomeTopicVisibleHeap>,
    allowReorder: Boolean = false,
    readSignatures: Set<String> = _inboxTriageUiState.value.anomalyReadSignatures,
    ignoredTopics: Set<String> = emptySet(),
    memberMove: Boolean = false,
): Pair<List<HomeTopicVisibleHeap>, List<HomeTopicVisibleHeap>> {
    if (previousVisible.isEmpty() && previousUnfiltered.isEmpty()) {
        return nextUnfiltered to nextVisible
    }
    if (com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldReorderHomeHeaps(allowReorder)) {
        return nextUnfiltered to nextVisible
    }
    return mergeHeapsInPlace(previousUnfiltered, nextUnfiltered, readSignatures, ignoredTopics, memberMove) to
        mergeHeapsInPlace(previousVisible, nextVisible, readSignatures, ignoredTopics, memberMove)
}

/**
 * 已上屏组就地换成下一帧内容，不改组序。已读异常组必须拿掉。
 * 平时禁止追加新的具名组，下一帧缺的组留原样。
 * 新出现的异常组要补到已有异常组后面、具名组前面，否则全部资讯里看不到刚分流出来的异常组。
 * [memberMove]（更换分组）：搬空的组拿掉，新出现的组（如未分类）先接在末尾。
 * 排序键变了的组由 realignNamedHeapsAfterMembershipChange 再插入，这里不整表重排。
 */
internal fun mergeHeapsInPlace(
    previous: List<HomeTopicVisibleHeap>,
    next: List<HomeTopicVisibleHeap>,
    readSignatures: Set<String> = emptySet(),
    ignoredTopics: Set<String> = emptySet(),
    memberMove: Boolean = false,
): List<HomeTopicVisibleHeap> {
    if (previous.isEmpty()) return next
    val nextById = next.associateBy { it.heapId }
    val merged = previous.mapNotNull { prev ->
        val updated = nextById[prev.heapId]
        val ignored = ignoredTopics.isNotEmpty() &&
            AnomalyAlertText.extractedSurgeTopic(prev.title)?.let { it in ignoredTopics } == true
        if (
            com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldDropSeatedAnomalyHeap(
                isAnomaly = prev.isAnomaly,
                presentInNext = updated != null,
                anomalySignature = prev.anomalySignature,
                readSignatures = readSignatures,
                ignored = ignored,
            )
        ) {
            null
        } else if (memberMove) {
            updated
        } else {
            updated ?: prev
        }
    }
    if (!memberMove) {
        val keptIds = merged.mapTo(HashSet()) { it.heapId }
        val freshAnomalies = next.filter { it.isAnomaly && it.heapId !in keptIds }
        if (freshAnomalies.isEmpty()) return merged
        val insertAt = merged.indexOfFirst { !it.isAnomaly }.let { if (it < 0) merged.size else it }
        return ArrayList<HomeTopicVisibleHeap>(merged.size + freshAnomalies.size).apply {
            addAll(merged.subList(0, insertAt))
            addAll(freshAnomalies)
            addAll(merged.subList(insertAt, merged.size))
        }
    }
    val keptIds = merged.mapTo(HashSet()) { it.heapId }
    return merged + next.filter { it.heapId !in keptIds }
}

/**
 * 单篇挪进新命名的组：插在挪出前那一组的下一个。
 * 原组被搬空时，新组占原组原来的位置。下一次按分流规则重排之前不再套新度排序。
 */
internal fun pinHeapImmediatelyAfter(
    before: List<HomeTopicVisibleHeap>,
    seated: List<HomeTopicVisibleHeap>,
    heapId: String,
    afterHeapId: String,
): List<HomeTopicVisibleHeap> {
    if (heapId.isBlank() || heapId == afterHeapId) return seated
    val moving = seated.firstOrNull { it.heapId == heapId } ?: return seated
    val rest = seated.filter { it.heapId != heapId }
    val afterIndex = rest.indexOfFirst { it.heapId == afterHeapId }
    val insertAt = if (afterIndex >= 0) {
        afterIndex + 1
    } else {
        val oldIndex = before.indexOfFirst { it.heapId == afterHeapId }
        if (oldIndex < 0) rest.size else oldIndex.coerceIn(0, rest.size)
    }
    val out = ArrayList<HomeTopicVisibleHeap>(rest.size + 1)
    out.addAll(rest)
    out.add(insertAt, moving)
    return out
}

internal fun HomeViewModel.feedItemsForWork(): List<FeedItem> =
    completeFeedItems.takeIf { it.isNotEmpty() } ?: _state.value.feed.items

/**
 * 冷启动侧车里的分组成员。完整资讯表到手后只认仍在表里的篇目：
 * 退订清理、超龄清理、不感兴趣移出的条目不得再借侧车回到分组。
 */
internal fun HomeViewModel.liveColdStartHeapMembers(): List<FeedItem> {
    val members = deps.coldStart.coldStartHeapMemberItems
    val complete = completeFeedItems
    if (members.isEmpty() || complete.isEmpty()) return members
    val live = HashSet<String>(complete.size * 2)
    for (item in complete) live.add(item.link)
    return members.filter { it.link in live }
}

/** 分组成员能查到的全部资讯：整表 + 冷启动侧车（组内篇目可能不在日期前缀里）。分组落库按它取发布时间。 */
internal fun HomeViewModel.heapMemberFeedItems(): List<FeedItem> =
    mergeFeedItemsByLink(feedItemsForWork(), liveColdStartHeapMembers())

internal fun HomeViewModel.rememberCompleteFeedItems(complete: List<FeedItem>) {
    if (complete.isNotEmpty()) completeFeedItems = complete
}

internal fun HomeViewModel.uiItemsForCompleteArrival(
    published: List<FeedItem>,
    complete: List<FeedItem>,
): List<FeedItem> {
    if (complete.isEmpty()) return published
    if (shouldHoldFullFeedUiReplace() && published.isNotEmpty()) return published
    return complete
}

internal fun HomeViewModel.commitCachedFeedToUi(
    cached: List<FeedItem>,
    current: List<FeedItem>,
    revision: Long,
    signature: String,
    reason: String,
) {
    rememberCompleteFeedItems(cached)
    lastLoadedFeedCacheRevision = revision
    lastLoadedFeedCacheSignature = signature
    val ui = uiItemsForCompleteArrival(current, cached)
    if (!feedLinkSetsEqual(current, ui)) {
        Log.i(
            "LightSpot/Feed",
            "loadFromCacheOnly: apply ui=${current.size} -> ${ui.size} " +
                "complete=${cached.size} reason=$reason",
        )
        _state.update {
            it.copy(feed = it.feed.copy(items = ui, isLoading = false, error = null))
        }
    } else {
        Log.i(
            "LightSpot/Feed",
            "loadFromCacheOnly: hold complete off-ui reason=$reason " +
                "ui=${current.size} complete=${cached.size}",
        )
        _state.update { s ->
            val f = s.feed
            if (f.isLoading || f.error != null) {
                s.copy(feed = f.copy(isLoading = false, error = null))
            } else {
                s
            }
        }
    }
    syncFeedCacheTracking(cached)
    syncVisibleHeapsFromCurrentFeed()
}

internal fun HomeViewModel.publishCompleteHomeFeedUiIfIdle() {
    if (shouldHoldFullFeedUiReplace()) return
    val complete = completeFeedItems
    if (complete.isNotEmpty()) {
        val cur = _state.value.feed.items
        if (!feedLinkSetsEqual(cur, complete) && !uiIsAheadOfFeedSnapshot(cur, complete)) {
            Log.i(
                "LightSpot/Feed",
                "publish complete feed ui: ${cur.size} -> ${complete.size}",
            )
            _state.update {
                it.copy(feed = it.feed.copy(items = complete, isLoading = false, error = null))
            }
        }
    }
    syncVisibleHeapsFromCurrentFeed()
}

internal fun HomeViewModel.feedHasActiveListFilter(): Boolean {
    val f = _state.value.feed
    if (f.selectedSources.isNotEmpty()) return true
    if (f.selectedDateLabels.isNotEmpty() || f.selectedDateLabel != null) return true
    if (f.filterMode != FilterMode.ALL) return true
    return f.selectedFilterModes.any { it != FilterMode.ALL }
}

/** 资讯 items 写入后立刻重算可见堆，避免 AI 列表等 combine 或被 heapRecords 竞态跳过。 */
internal fun HomeViewModel.syncVisibleHeapsFromCurrentFeed(allowReorder: Boolean = false) {
    viewModelScope.launch(Dispatchers.Default + exceptionHandler) {
        awaitVisibleHeapsFromCurrentFeed(allowReorder)
    }
}

/**
 * 等可见分组写进状态后再返回。快照必须在这之后写，否则会把旧分组落盘。
 *
 * 后台算的过程中分组 / 异常 / 已读 / 恢复状态被别处改过（如可跳过升现在读），按新输入重算，不拿旧输入的结果覆盖；
 * 算完时已有更晚的一次重算起跑，结果让给那一次。
 */
internal suspend fun HomeViewModel.awaitVisibleHeapsFromCurrentFeed(allowReorder: Boolean = false) {
    val seq = visibleHeapsComputeSeq.incrementAndGet()
    repeat(VISIBLE_HEAPS_MAX_RECOMPUTE) {
        val feed = _state.value.feed
        val cur = _inboxTriageUiState.value
        if (!cur.restoreFinished && cur.heapRecords.isEmpty() && cur.debugInjectedAlerts.isEmpty()) {
            if (cur.unfilteredHeaps.isEmpty() && cur.visibleHeaps.isEmpty()) return
            _inboxTriageUiState.update {
                if (it.unfilteredHeaps.isEmpty() && it.visibleHeaps.isEmpty()) it
                else it.copy(unfilteredHeaps = emptyList(), visibleHeaps = emptyList())
            }
            return
        }
        val (unfiltered, visible) = withContext(Dispatchers.Default) {
            computeVisibleHeaps(
                items = feedItemsForWork(),
                records = cur.heapRecords,
                feed = feed,
                alerts = cur.anomalyAlerts,
                readSignatures = cur.anomalyReadSignatures,
                restoreFinished = cur.restoreFinished,
                allowReorder = allowReorder,
            )
        }
        if (visibleHeapsComputeSeq.get() != seq) return
        var inputsMoved = false
        _inboxTriageUiState.update { state ->
            inputsMoved = !state.hasSameVisibleHeapInputsAs(cur)
            when {
                inputsMoved -> state
                state.unfilteredHeaps == unfiltered && state.visibleHeaps == visible -> state
                else -> state.copy(unfilteredHeaps = unfiltered, visibleHeaps = visible)
            }
        }
        if (!inputsMoved) return
    }
}

private const val VISIBLE_HEAPS_MAX_RECOMPUTE = 3

private fun InboxTriageUiState.hasSameVisibleHeapInputsAs(other: InboxTriageUiState): Boolean =
    heapRecords === other.heapRecords &&
        anomalyAlerts === other.anomalyAlerts &&
        anomalyReadSignatures === other.anomalyReadSignatures &&
        restoreFinished == other.restoreFinished &&
        debugInjectedAlerts === other.debugInjectedAlerts

/**
 * 将磁盘首页分流快照应用到 UI：恢复三桶 + 异常提醒，并对仍为 PENDING 的项重调度增强。
 * [fromConfigImport]：磁盘分组整份替换内存分组并允许重排组序（导入可能带来新组）。
 */
internal suspend fun HomeViewModel.applyInboxTriageHomeSnapshotToUi(
    snap: InboxTriageHomeSnapshot,
    items: List<FeedItem>,
    markRestoreFinished: Boolean = false,
    fromConfigImport: Boolean = false,
) {
    val itemsForHeaps = mergeFeedItemsByLink(items, liveColdStartHeapMembers())
    val resolved = resolveInboxTriageBucketsFromFeed(snap.buckets, itemsForHeaps)
    val readSignatures = runCatching { deps.insight.anomalyDismissStore.readSignatures() }.getOrDefault(emptySet())
    val alerts = liveAnomalyAlerts(
        alerts = snap.anomalyAlertsOrEmpty,
        feedItems = itemsForHeaps,
        readSignatures = readSignatures,
        nowMs = System.currentTimeMillis(),
    )
    val records = if (snap.usableAsHeapSnapshot()) {
        val incoming = snap.heapsOrEmpty
        val current = _inboxTriageUiState.value.heapRecords
        if (current.isNotEmpty() && !fromConfigImport) current else incoming
    } else {
        emptyList()
    }
    val (unfiltered, visible) = withContext(Dispatchers.Default) {
        computeVisibleHeaps(
            itemsForHeaps,
            records,
            _state.value.feed,
            alerts = alerts,
            readSignatures = readSignatures,
            allowReorder = fromConfigImport,
        )
    }
    val persistedKey = deps.process.inboxTriageDataStore.getLastTriagedCandidateKey()
    _inboxTriageUiState.update {
        it.copy(
            buckets = resolved,
            usingFallback = false,
            anomalyAlerts = alerts,
            restoreFinished = if (markRestoreFinished) true else it.restoreFinished,
            heapRecords = records,
            unfilteredHeaps = unfiltered,
            visibleHeaps = visible,
            anomalyReadSignatures = readSignatures,
            lastAutoBumpKey = if (!it.running && !persistedKey.isNullOrEmpty()) {
                persistedKey
            } else {
                it.lastAutoBumpKey
            },
        )
    }
    syncSkipLinksFromBuckets(resolved)
    scheduleAnomalyEnrichment(alerts)
}

/**
 * 速览 handoff 顺序铁律：syncSkipLinksFromBuckets → lastAutoBumpKey/markInboxTriageAutoRunFinished
 * → tryCommitTriageBatchHistory → taskCompleted/taskFailed → handoffAfterInboxTriage。
 * 任何重排序都会导致速览 kick 用旧 skip、分流卡重新入队阻塞速览、或异步 resume 抢跑。
 */
internal suspend fun HomeViewModel.performPostTriageHandoff(
    mergedBuckets: Map<String, List<FeedItem>>?,
    shouldAdvanceAiInsightKey: Boolean,
    aiResult: Result<InboxTriageBucketsResult>,
    triageResult: InboxTriageBucketsResult?,
    triageKeySnapshot: String?,
    inboxTriageTaskId: String,
    ignoreDoneThisRun: Boolean,
    triageHistoryCommittedIn: Boolean,
    commitTriageBatchHistory: suspend () -> Boolean,
): Boolean {
    if (mergedBuckets != null) {
        syncSkipLinksFromBuckets(mergedBuckets)
    }
    if (shouldAdvanceAiInsightKey) {
        _inboxTriageUiState.update {
            it.copy(running = false, lastAutoBumpKey = triageKeySnapshot)
        }
        if (!ignoreDoneThisRun) {
            markInboxTriageAutoRunFinished()
        }
    }
    var triageHistoryCommitted = triageHistoryCommittedIn
    if (!triageHistoryCommitted) {
        triageHistoryCommitted = commitTriageBatchHistory()
    }
    withContext(NonCancellable) {
        when {
            aiResult.exceptionOrNull() is CancellationException -> Unit
            aiResult.isSuccess -> {
                val partial = triageResult?.onDeviceRunOutcome is
                    com.xmankevin.lightspot.data.insight.triage.OnDeviceTriageRunOutcome.Partial
                inferenceTaskCoordinator.taskCompleted(
                    inboxTriageTaskId,
                    partialSuccess = partial,
                )
            }
            aiResult.exceptionOrNull() is InboxTriageDuplicateException -> Unit
            aiResult.isFailure -> inferenceTaskCoordinator.taskFailed(inboxTriageTaskId)
        }
    }
    if (shouldAdvanceAiInsightKey) {
        deps.insight.aiInsightBatchScheduler.handoffAfterInboxTriage(
            feedItemsForWork(),
        )
    }
    return triageHistoryCommitted
}

/**
 * 分流以取消 / 重复运行 / 异常结束、没走到 [performPostTriageHandoff] 时的兜底 handoff。
 * 仍守上面的顺序铁律：历史已在 finally 提交 → 分流卡已出队 → skip 同步 → handoff。
 * 队列里还有任何分流卡（本轮未出队，或重复运行时的另一轮）就不交接，由那张卡结束时的正式 handoff 接手；
 * 不推进 lastAutoBumpKey（这几条路径本就不算完成一轮分流）。
 */
internal suspend fun HomeViewModel.performFallbackTriageHandoff() {
    if (isInboxTriageBlockingAiInsightInQueue(inferenceTaskCoordinator.queueState.value)) return
    syncSkipLinksFromBuckets(_inboxTriageUiState.value.buckets)
    deps.insight.aiInsightBatchScheduler.handoffAfterInboxTriage(feedItemsForWork())
}

internal fun HomeViewModel.syncSkipLinksFromBuckets(buckets: Map<String, List<FeedItem>>?) {
    val skip = buckets?.get(InboxTriageBucketsResult.BUCKET_SKIP).orEmpty().map { it.link }.toSet()
    updateAiInsightTriageSkipLinks(skip)
}

/**
 * 个人配置导入后：分组 / 三桶 / 异常提醒 / 合并与忽略规则 / 列表模式一律以磁盘为准重新上屏，
 * 再写首屏快照。不重载的话，内存里导入前的分组和模式会在下一次落库时把导入结果盖掉。
 */
internal suspend fun HomeViewModel.reloadInboxTriageAfterImport() {
    val store = deps.process.inboxTriageDataStore
    val (snap, rules, mode) = withContext(Dispatchers.IO) {
        Triple(
            store.loadHomeDisplaySnapshot(),
            runCatching { store.getUserRules() }.getOrDefault(InboxTriageUserRules.Empty),
            store.getHomeListMode(),
        )
    }
    _inboxTriageUiState.update {
        it.copy(
            userRules = rules,
            listMode = mode.orOrdinaryIfDisabled(it.capabilityEnabled),
        )
    }
    val items = feedItemsForWork()
    if (items.isEmpty()) return
    if (snap != null) {
        applyInboxTriageHomeSnapshotToUi(snap, items, fromConfigImport = true)
    } else {
        awaitVisibleHeapsFromCurrentFeed(allowReorder = true)
    }
    persistDisplayedHomeSnapshot(items)
}

/**
 * 亮屏/回到前台时从磁盘快照重算分流展示，治愈 feed 与本地 remember 短暂不一致。
 */
internal suspend fun HomeViewModel.reconcileInboxTriageFromSnapshot() {
    val items = feedItemsForWork()
    if (items.isEmpty()) return
    val snap = withContext(Dispatchers.IO) {
        deps.process.inboxTriageDataStore.loadHomeDisplaySnapshot()
    } ?: return
    if (!snap.shouldRestoreToHomeUi()) return
    applyInboxTriageHomeSnapshotToUi(snap, items, markRestoreFinished = false)
}

