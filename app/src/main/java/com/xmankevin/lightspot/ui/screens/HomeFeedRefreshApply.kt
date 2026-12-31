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
import com.xmankevin.lightspot.data.insight.anomaly.mergeInboxTriageAnomalyAlerts
import com.xmankevin.lightspot.data.insight.triage.mergeInboxTriageHeapRecords
import com.xmankevin.lightspot.data.insight.triage.orOrdinaryIfDisabled
import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundSchedulingContext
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
import com.xmankevin.lightspot.core.startup.ColdStartFeedGate
import com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
import com.xmankevin.lightspot.data.article.autocache.ArticleAutoCacheRuntimeScheduler
import com.xmankevin.lightspot.data.source.fetchAndMergeFeedRound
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

internal fun HomeViewModel.scheduleFeedDisplayCopyTranslationBackfill(inputs: DisplayCopyRefreshInputs) {
    val items = mergeFeedItemsByLink(inputs.items, inputs.heapItems)
    if (items.isEmpty()) return
    if (inputs.itemLinks == lastDisplayCopyBackfillLinks) return
    lastDisplayCopyBackfillLinks = inputs.itemLinks
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        val store = feedRepo.feedDisplayCopySidecarStore()
        val translations = runCatching {
            feedRepo.getTranslationsForLinks(inputs.itemLinks)
        }.getOrDefault(emptyMap()) + inputs.translations
        FeedDisplayCopySidecarSync.persistMissingTranslatedTitles(
            store,
            items,
            translations,
        )
        val maps = FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(
            store = store,
            items = items,
            translations = translations,
            perItemShowOriginal = inputs.perItemShowOriginal,
            searchQuery = inputs.searchQuery,
        )
        applyDisplayCopyMaps(maps)
        store.flushListTitleIndex()
    }
}

internal fun HomeViewModel.applyReadLinksToFeedState(links: Set<String>) {
    _state.update { it.copy(feed = it.feed.copy(readLinks = links)) }
    viewModelScope.launch(Dispatchers.IO) {
        readLinksDataStore.pruneOldReads(_state.value.feed.favoriteLinks)
    }
}

internal suspend fun HomeViewModel.awaitHeavyIoWindowAfterRefresh(timeoutMs: Long = 3500L): Boolean {
    return deps.process.uiPerformanceCoordinator.awaitInteractiveWindow(
        timeoutMs = timeoutMs,
        extraBlocked = { _state.value.feed.isRefreshing },
    )
}

internal fun HomeViewModel.deferPostRefreshHeavyIo(filtered: List<FeedItem>, incremental: Boolean) {
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        if (!awaitHeavyIoWindowAfterRefresh()) {
            Log.i(PREVEC_TAG, "refresh后延后重任务: skip (isRefreshing/uiPerformanceProtected)")
            return@launch
        }
        val favoriteLinks = deps.library.favoritesDataStore.getFavoriteLinks()
        val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        val precomputeItems = filtered.filter {
            it.link in favoriteLinks || parsePubDateForLabelWithFallback(it.pubDate) >= todayCutoff
        }.take(200)
        if (precomputeItems.isNotEmpty()) {
            val todayCount = precomputeItems.count {
                parsePubDateForLabelWithFallback(it.pubDate) >= todayCutoff
            }
            val favCount = precomputeItems.count { it.link in favoriteLinks }
            Log.i(
                PREVEC_TAG,
                "refresh后增量预向量化(延后): incremental=$incremental " +
                    "eligible=${precomputeItems.size} (today=$todayCount favorite=$favCount)",
            )
            schedulePreVectorizationForItems(precomputeItems)
        } else {
            Log.i(PREVEC_TAG, "refresh后跳过预向量化: 无当天+收藏候选")
        }
        if (ColdStartWorkPolicy.shouldAcceptFeedMutationAutoCache(
                processUptimeMs = ColdStartFeedGate.processUptimeMs(),
            )
        ) {
            ArticleAutoCacheRuntimeScheduler.triggerNow(
                deps.process.appContext,
                reason = "after_refresh_deferred",
                force = false,
            )
        }
    }
}

internal fun HomeViewModel.notifyFeedCoverRefreshCompleted(newCoverUrls: Set<String> = emptySet()) {
    FeedCoverLoadCoordinator.notifyFeedRefreshCompleted(newCoverUrls = newCoverUrls)
}

internal fun HomeViewModel.collectNewOrChangedCoverUrls(
    previous: List<FeedItem>,
    incoming: List<FeedItem>,
): Set<String> {
    val previousByLink = previous.associateBy { it.link }
    val urls = mutableSetOf<String>()
    for (item in incoming) {
        val prev = previousByLink[item.link]
        val primaryCover = item.imageUrl?.trim()?.takeIf { it.isNotBlank() }
        if (prev == null) {
            primaryCover?.let { urls.add(it) }
            item.imageUrls.map { it.trim() }.filter { it.isNotBlank() }.forEach { urls.add(it) }
        } else {
            if (prev.imageUrl?.trim() != item.imageUrl?.trim()) {
                primaryCover?.let { urls.add(it) }
            }
            val prevUrls = prev.imageUrls.map { it.trim() }.filter { it.isNotBlank() }.toSet()
            item.imageUrls.map { it.trim() }.filter { it.isNotBlank() && it !in prevUrls }
                .forEach { urls.add(it) }
        }
    }
    return urls
}

internal suspend fun HomeViewModel.refreshFeeds(incremental: Boolean, forceImmediateVisibleUpdate: Boolean = false) {
    val hadItems = _state.value.feed.items.isNotEmpty()
    val previousItems = _state.value.feed.items
    val alreadyRefreshing = _state.value.feed.isRefreshing
    if (!alreadyRefreshing) {
        _state.update {
            it.copy(feed = it.feed.copy(
                isRefreshing = true,
                isLoading = !hadItems,
                error = null,
                refreshFailed = false,
                refreshPartialSuccess = false,
                refreshCompletedWithoutItemChanges = false,
            ))
        }
    } else {
        _state.update {
            val f = it.feed
            if (!f.isLoading && f.error == null && !f.refreshCompletedWithoutItemChanges) it
            else it.copy(feed = f.copy(
                isLoading = if (hadItems) false else f.isLoading,
                error = null,
                refreshCompletedWithoutItemChanges = false,
            ))
        }
    }
    var itemsUpdated = false
    try {
        val round = feedRepo.fetchAndMergeFeedRound()
        if (round.allSourcesFailed) {
            val cached = withContext(ioDispatcher) { feedRepo.getCachedOnly() }
            Log.w(
                "LightSpot/Feed",
                "refreshFeeds all sources failed: ok=${round.succeededSourceCount} fail=${round.failedSourceCount}",
            )
            if (_state.value.feed.items.isEmpty()) notifyFeedCoverRefreshCompleted()
            _state.update {
                it.copy(feed = it.feed.copy(
                    items = if (it.feed.items.isEmpty()) cached else it.feed.items,
                    isLoading = false,
                    error = if (cached.isEmpty() && it.feed.items.isEmpty()) "加载失败" else null,
                    refreshFailed = true,
                    refreshPartialSuccess = false,
                    refreshCompletedWithoutItemChanges = false,
                ))
            }
            return
        }
        val items = round.items
        val filtered = items.ifEmpty {
            withContext(Dispatchers.IO) { feedRepo.getCachedOnly() }
        }
        lastRefreshCompletedAt = System.currentTimeMillis()
        feedRepo.setLastRefreshCompletedAt(lastRefreshCompletedAt)
        feedRepo.setPendingManualRefreshAfterCleanup(false)
        _state.update {
            it.copy(feed = it.feed.copy(refreshPartialSuccess = round.partialSourcesFailed))
        }

        if (hadItems && isFeedUnchangedForRefresh(previousItems, filtered)) {
            syncFeedCacheTracking(filtered)
            Log.i(
                "LightSpot/Feed",
                "refreshFeeds unchanged: linkCount=${filtered.size}",
            )
            _state.update {
                it.copy(feed = it.feed.copy(
                    isLoading = false,
                    error = null,
                    refreshCompletedWithoutItemChanges = true,
                ))
            }
            scheduleFeedUiDiskReconcile("refreshFeeds-unchanged")
            // 列表没变也会接着分流。要在刷新旗标落下之前登记，胶囊才不会先收掉。
            schedulePullTriageFollowAfterRefresh(filtered)
            return
        }

        Log.i(
            "LightSpot/Feed",
            "refreshFeeds changed: previousLinks=${previousItems.size} incomingLinks=${filtered.size}",
        )
        itemsUpdated = true
        rememberCompleteFeedItems(filtered)
        if (hadItems && !forceImmediateVisibleUpdate &&
            (shouldDeferFeedListReplace() || shouldHoldFullFeedUiReplace()) &&
            !isFeedUnchangedForRefresh(previousItems, filtered)
        ) {
            pendingFeedRefreshItems = filtered
            // 禁止在 UI 应用前标记 lastLoaded：否则 warmup/loadFromCacheOnly 会以为已灌入而跳过
            Log.i(
                "LightSpot/Feed",
                "refreshFeeds: defer list replace (${deferFeedListReplaceReason()})",
            )
            _state.update { it.copy(feed = it.feed.copy(isLoading = false, error = null)) }
            schedulePendingFeedRefreshFlush("refreshFeeds-deferred")
            // defer 期间 UI 仍旧、磁盘已新 → 预期 MISMATCH，便于确认「已获取未上屏」
            scheduleFeedUiDiskReconcile("refreshFeeds-deferred-pending")
            // 列表还在滑，结果先记着。分流登记不能等上屏，否则胶囊已按刷新成功收掉。
            schedulePullTriageFollowAfterRefresh(filtered)
            return
        }
        val uiItems = uiItemsForCompleteArrival(previousItems, filtered)
        // 拆分状态更新：先更新 items（触发列表异步分组），再停止 spinner，
        // 避免一次性更新导致 O(n log n) 排序 + 动画停止同帧执行。
        _state.update {
            it.copy(feed = it.feed.copy(
                items = uiItems,
                error = null,
                refreshCompletedWithoutItemChanges = false,
            ))
        }
        awaitVisibleHeapsFromCurrentFeed(allowReorder = true)
        persistDisplayedHomeSnapshot(uiItems)
        syncFeedCacheTracking(filtered)
        scheduleFeedUiDiskReconcile("refreshFeeds-applied")
        yield() // 让出主线程，允许 items 变化先被 Compose 处理
        notifyFeedCoverRefreshCompleted()
        _state.update { it.copy(feed = it.feed.copy(isLoading = false)) }
        viewModelScope.launch(Dispatchers.IO) {
            val repo = deps.process.articleDetailSnapshotRepository
            filtered.take(20).forEach { item -> repo.warmRead(item.link) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val backfillLinks = feedRepo.findFeedLinksNeedingSnapshotBackfill(filtered.map { it.link })
            if (backfillLinks.isNotEmpty()) {
                deps.process.articleDetailSnapshotRepository.scheduleRebuildBatch(backfillLinks)
            }
        }
        // 翻译加载放到独立协程，不阻塞刷新完成与列表首帧
        viewModelScope.launch(Dispatchers.IO) {
            translationHelper.loadItemTranslationsForItems(filtered.map { it.link })
        }
        deferPostRefreshHeavyIo(filtered, incremental)
        // 增量候选必须用刷新后的完整资讯，不能用仍停在 24 条前缀的界面列表。
        // 未分流链接不能先写进 heapRecords，否则候选被当成已分组，任务不会入队。
        schedulePullTriageFollowAfterRefresh(filtered)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        val cached = withContext(Dispatchers.IO) { feedRepo.getCachedOnly() }
        if (itemsUpdated || _state.value.feed.items.isEmpty()) {
            notifyFeedCoverRefreshCompleted()
        }
        _state.update {
            it.copy(feed = it.feed.copy(
                items = if (it.feed.items.isEmpty()) cached else it.feed.items,
                isLoading = false,
                error = if (cached.isEmpty()) (e.message ?: "加载失败") else null,
                refreshFailed = true,
                refreshPartialSuccess = false,
                refreshCompletedWithoutItemChanges = false,
            ))
        }
    } finally {
        _state.update { s ->
            val f = s.feed
            if (f.isRefreshing) {
                s.copy(feed = f.copy(isRefreshing = false))
            } else {
                s
            }
        }
    }
}

