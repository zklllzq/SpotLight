package com.xmankevin.lightspot.ui.screens

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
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
import com.xmankevin.lightspot.data.source.overlayVisibleFeedFields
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

internal fun HomeViewModel.initialFeedCacheRevisionHint(): Long {
    val meta = deps.feed.feedCacheWarmupMeta.value
    if (initialWarmedFeedItems.isEmpty()) return meta.revision
    return meta.revision.takeIf { it > 0L }
        ?: buildAutoCacheItemsSignature(initialWarmedFeedItems).hashCode().toLong()
}

internal fun HomeViewModel.initialFeedCacheSignatureHint(): String {
    val meta = deps.feed.feedCacheWarmupMeta.value
    if (initialWarmedFeedItems.isEmpty()) return meta.signature
    return meta.signature.takeIf { it != "0" }
        ?: buildAutoCacheItemsSignature(initialWarmedFeedItems)
}

internal fun HomeViewModel.syncFeedCacheTracking(items: List<FeedItem>) {
    lastLoadedFeedCacheSignature = buildAutoCacheItemsSignature(items)
    lastLoadedFeedCacheRevision = deps.feed.feedCacheWarmupMeta.value.revision.takeIf { it > 0L }
        ?: lastLoadedFeedCacheSignature.hashCode().toLong()
}

/**
 * 刷新/灌入后对账：UI 条数+签名 vs 磁盘 vs warmed 快照。
 * 不一致打 W，便于 release 一眼定位「已 saveItems 但列表未刷新」。
 * 冷启动 stable window 内推迟，避免与首屏抢 IO 造成卡顿。
 */
internal fun HomeViewModel.scheduleFeedUiDiskReconcile(reason: String) {
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        val stableRemaining =
            com.xmankevin.lightspot.core.startup.ColdStartFeedGate.remainingFeedListStableMs()
        if (stableRemaining > 0L) {
            delay(stableRemaining + 500L)
        }
        val uiItems = _state.value.feed.items
        val diskItems = feedRepo.getCachedOnly()
        val warmedItems = runCatching { deps.feed.getFeedCacheForUi() }.getOrDefault(emptyList())
        val uiCount = uiItems.size
        val diskCount = diskItems.size
        val warmedCount = warmedItems.size
        val uiSig = buildAutoCacheItemsSignature(uiItems)
        val diskSig = buildAutoCacheItemsSignature(diskItems)
        val warmedSig = buildAutoCacheItemsSignature(warmedItems)
        val uiDiskOk = uiSig == diskSig
        val uiWarmedOk = warmedCount == 0 || uiSig == warmedSig
        val track = lastLoadedFeedCacheSignature
        val trackOk = track == uiSig
        val line =
            "uiVsDisk: reason=$reason ui=$uiCount disk=$diskCount warmed=$warmedCount " +
                "uiDisk=${if (uiDiskOk) "OK" else "MISMATCH"} " +
                "uiWarmed=${if (uiWarmedOk) "OK" else "MISMATCH"} " +
                "track=${if (trackOk) "OK" else "MISMATCH"}"
        if (uiDiskOk && uiWarmedOk && trackOk) {
            Log.i("LightSpot/Feed", line)
        } else {
            Log.w(
                "LightSpot/Feed",
                "$line uiSig=${uiSig.take(64)} diskSig=${diskSig.take(64)} " +
                    "warmedSig=${warmedSig.take(64)} trackSig=${track.take(64)}",
            )
        }
    }
}

/** 首屏已由预热快照灌入且签名一致时，跳过后续 loadFromCacheOnly，避免冷启动 ~4s 二次全量替换。 */
internal fun HomeViewModel.feedCacheUiAlreadyHydrated(): Boolean {
    val items = _state.value.feed.items
    if (items.isEmpty()) return false
    if (!ColdStartWorkPolicy.feedUiCoversWarmedCache(
            items.size,
            deps.feed.feedCacheWarmupMeta.value.signature,
        )
    ) {
        return false
    }
    if (lastLoadedFeedCacheSignature == "0") {
        syncFeedCacheTracking(items)
    }
    return buildAutoCacheItemsSignature(items) == lastLoadedFeedCacheSignature
}

/** 冷启动已有预热 feed 时延后批量读译文，避免 800+ 分片 I/O 与 displayCopy 连跳。 */
internal fun HomeViewModel.scheduleDeferredTranslationLoad(links: List<String>) {
    if (links.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        if (initialWarmedFeedItems.isNotEmpty()) {
            delay(4_000L)
        }
        translationHelper.loadItemTranslationsForItems(links)
    }
}

internal fun HomeViewModel.applyPrunedLinksToFeedState(removedLinks: Set<String>) {
    val current = _state.value.feed.items.ifEmpty { initialWarmedFeedItems }
    if (current.isEmpty()) return
    val filtered = current.filter { it.link !in removedLinks }
    if (filtered.size == current.size) {
        _state.update { s ->
            val f = s.feed
            if (f.isLoading || f.error != null) {
                s.copy(feed = f.copy(isLoading = false, error = null))
            } else {
                s
            }
        }
        return
    }
    _state.update { it.copy(feed = it.feed.copy(items = filtered, isLoading = false, error = null)) }
    if (completeFeedItems.isNotEmpty()) {
        completeFeedItems = completeFeedItems.filter { it.link !in removedLinks }
    }
    syncFeedCacheTracking(filtered)
    syncVisibleHeapsFromCurrentFeed()
}

/** 启动时先展示缓存，再增量更新。 */
internal suspend fun HomeViewModel.loadFromCacheOnly(
    revisionHint: Long? = null,
    signatureHint: String? = null,
) {
    if (deps.process.uiPerformanceProtected.value) return
    val cached = deps.feed.getFeedCacheForUi()
    if (cached.isEmpty()) {
        if (_state.value.feed.items.isNotEmpty()) {
            Log.i("LightSpot/Feed", "loadFromCacheOnly: apply empty (disk/warmup cleared)")
            _state.update {
                it.copy(feed = it.feed.copy(items = emptyList(), isLoading = false, error = null))
            }
            lastLoadedFeedCacheRevision = 0L
            lastLoadedFeedCacheSignature = "0"
            syncVisibleHeapsFromCurrentFeed()
        }
        return
    }
    val signature = signatureHint ?: buildAutoCacheItemsSignature(cached)
    val revision = revisionHint ?: deps.feed.feedCacheWarmupMeta.value.revision.takeIf { it > 0L }
        ?: signature.hashCode().toLong()
    if (revision == lastLoadedFeedCacheRevision && signature == lastLoadedFeedCacheSignature) {
        // 跟踪签名已新但 UI 仍旧（历史 bootstrap 毒化）：仅当出现新 link 时整表灌入
        val currentItems = _state.value.feed.items
        if (uiIsAheadOfFeedSnapshot(currentItems, cached)) {
            Log.w(
                "LightSpot/Feed",
                "loadFromCacheOnly: skip stale snapshot (UI ahead) " +
                    "ui=${currentItems.size} cached=${cached.size}",
            )
            return
        }
        if (currentItems.isNotEmpty() &&
            !isFeedUnchangedForRefresh(currentItems, cached) &&
            !feedLinkSetsEqual(currentItems, cached)
        ) {
            commitCachedFeedToUi(cached, currentItems, revision, signature, "force-stale")
            scheduleFeedUiDiskReconcile("loadFromCacheOnly-force-stale")
            viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
                scheduleDeferredTranslationLoad(cached.map { it.link })
            }
            return
        }
        _state.update { s ->
            val f = s.feed
            if (f.isLoading || f.error != null) {
                s.copy(feed = f.copy(isLoading = false, error = null))
            } else {
                s
            }
        }
        return
    }
    val currentItems = _state.value.feed.items
    if (currentItems.isEmpty()) {
        commitCachedFeedToUi(cached, currentItems, revision, signature, "empty-ui")
        viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
            scheduleDeferredTranslationLoad(cached.map { it.link })
        }
        return
    }
    if (shouldDeferFeedCacheReplaceDuringRefresh(
            _state.value.feed.isRefreshing,
            currentItems,
            deps.process.uiPerformanceProtected.value,
        )
    ) {
        // defer 期间禁止把 lastLoaded 提前标成新签名，否则 flush 会以为已加载而跳过
        _state.update { s ->
            val f = s.feed
            if (f.isLoading || f.error != null) {
                s.copy(feed = f.copy(isLoading = false, error = null))
            } else {
                s
            }
        }
        return
    }
    if (isFeedUnchangedForRefresh(currentItems, cached)) {
        rememberCompleteFeedItems(cached)
        lastLoadedFeedCacheRevision = revision
        lastLoadedFeedCacheSignature = signature
        _state.update { s ->
            val f = s.feed
            if (f.isLoading || f.error != null) {
                s.copy(feed = f.copy(isLoading = false, error = null))
            } else {
                s
            }
        }
        return
    }
    // 同 link 不整表换序，避免分流卡闪。源名称等可见字段变了，按当前顺序盖上去。
    if (feedLinkSetsEqual(currentItems, cached)) {
        val patched = overlayVisibleFeedFields(currentItems, cached)
        rememberCompleteFeedItems(
            if (completeFeedItems.isEmpty()) cached else overlayVisibleFeedFields(completeFeedItems, cached),
        )
        lastLoadedFeedCacheRevision = revision
        lastLoadedFeedCacheSignature = signature
        if (patched != currentItems) {
            Log.i(
                "LightSpot/Feed",
                "loadFromCacheOnly: patch visible fields ui=${currentItems.size}",
            )
            _state.update { s ->
                s.copy(feed = s.feed.copy(items = patched, isLoading = false, error = null))
            }
            syncVisibleHeapsFromCurrentFeed()
        } else {
            _state.update { s ->
                val f = s.feed
                if (f.isLoading || f.error != null) {
                    s.copy(feed = f.copy(isLoading = false, error = null))
                } else {
                    s
                }
            }
        }
        return
    }
    if (uiIsAheadOfFeedSnapshot(currentItems, cached)) {
        Log.w(
            "LightSpot/Feed",
            "loadFromCacheOnly: skip replace (UI ahead of snapshot) " +
                "ui=${currentItems.size} cached=${cached.size} rev=$revision",
        )
        return
    }
    commitCachedFeedToUi(cached, currentItems, revision, signature, "apply")
    scheduleFeedUiDiskReconcile("loadFromCacheOnly-apply")
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        scheduleDeferredTranslationLoad(cached.map { it.link })
    }
}

/**
 * 后台预向量化批被前台打断后：优先从磁盘缓存恢复列表，避免空列表/主线程阻塞。
 */
internal suspend fun HomeViewModel.onPreVectorizationReturnedToForeground() {
    loadFromCacheOnly()
    yield()
    if (_state.value.feed.items.isEmpty()) {
        val cached = deps.feed.getFeedCacheForUi()
        if (cached.isNotEmpty()) {
            rememberCompleteFeedItems(cached)
            val ui = uiItemsForCompleteArrival(_state.value.feed.items, cached)
            _state.update {
                it.copy(feed = it.feed.copy(items = ui, isLoading = false, error = null))
            }
            syncVisibleHeapsFromCurrentFeed()
        }
    }
}

/** 导入个人配置后由导入流程调用：从缓存重载首页列表，确保收藏等数据立即可见。
 *  导入流程已写入 vectorized_links / enhanced_links，增量预向量化会自动跳过已有数据的条目。 */
suspend fun HomeViewModel.reloadFeedCacheAfterImport() {
    loadFromCacheOnly()
    reloadInboxTriageAfterImport()
    val itemsForPrecompute = state.value.feed.items
    if (itemsForPrecompute.isEmpty()) return
    val favoriteLinks = withContext(Dispatchers.IO) { deps.library.favoritesDataStore.getFavoriteLinks() }
    val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
    val eligible = itemsForPrecompute.filter { it.link in favoriteLinks || parsePubDateForLabelWithFallback(it.pubDate) >= todayCutoff }
    if (eligible.isNotEmpty()) {
        val todayCount = eligible.count { parsePubDateForLabelWithFallback(it.pubDate) >= todayCutoff }
        val favCount = eligible.count { it.link in favoriteLinks }
        Log.i(PREVEC_TAG, "配置导入后预向量化: eligible=${eligible.size} (today=$todayCount favorite=$favCount)")
        schedulePreVectorizationForItems(eligible)
    } else {
        Log.i(PREVEC_TAG, "配置导入后跳过预向量化: 无当天+收藏候选")
    }
}

internal fun HomeViewModel.isWithinRefreshCooldown(): Boolean =
    lastRefreshCompletedAt > 0 && (System.currentTimeMillis() - lastRefreshCompletedAt) < 60_000

internal suspend fun HomeViewModel.consumeCleanupSkipCooldownIfNeeded(): Boolean {
    val pending = withContext(Dispatchers.IO) { feedRepo.getPendingManualRefreshAfterCleanup() }
    return pending
}

/** 从持久化中同步「上次刷新完成时间」，使冷启动后 60 秒冷却仍生效 */
internal suspend fun HomeViewModel.syncLastRefreshFromPersisted() {
    val persisted = feedRepo.getLastRefreshCompletedAt()
    if (persisted > lastRefreshCompletedAt) lastRefreshCompletedAt = persisted
}
