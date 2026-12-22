@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package com.xmankevin.lightspot.ui.screens

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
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
import com.xmankevin.lightspot.data.source.feedLinkSetsEqual
import com.xmankevin.lightspot.data.source.isFeedUnchangedForRefresh
import com.xmankevin.lightspot.data.source.shouldDeferFeedCacheReplaceDuringRefresh
import com.xmankevin.lightspot.data.source.uiIsAheadOfFeedSnapshot
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.ReadLinksUiUpdateGate
import com.xmankevin.lightspot.data.article.loadItemBodyShowOriginalMap
import com.xmankevin.lightspot.data.article.loadItemTitleShowOriginalMap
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
import kotlinx.coroutines.flow.Flow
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

/** 选择标签面板按主题分组：分类已完成且「AI 分类」未关闭。关掉开关后旧分类数据仍在，不能只看完成态。 */
internal fun homeTopicTagPanelUsesTopics(classificationStatus: String, topicClassifyChoice: String): Boolean =
    classificationStatus == TOPIC_STATUS_COMPLETED && topicClassifyChoice != ModelChoice.DISABLED

internal fun topicTagPanelUsesTopicsFlow(deps: HomeViewModelDependencies): Flow<Boolean> = combine(
    deps.insight.topicClassificationDataStore.classificationStatus,
    deps.llm.onDeviceLlmDataStore.modelChoiceForCapability(AiCapability.AI_TOPIC_CLASSIFY),
    ::homeTopicTagPanelUsesTopics,
).distinctUntilChanged()

internal fun HomeViewModel.installHomeInitFeed() {
    viewModelScope.launch(exceptionHandler) {
        llmTaskRouter.modelChoiceSnapshotReady.first { it }
        val awaiting = yesterdayCheckAwaitingSnapshot ?: return@launch
        yesterdayCheckAwaitingSnapshot = null
        scheduleYesterdaySummaryCheckIfNeeded("$awaiting-after-choice-snapshot")
    }
    viewModelScope.launch(exceptionHandler) {
        combine(
            deps.llm.onDeviceLlmDataStore.cloudModelForCapability(AiCapability.MULTI_SUMMARY),
            deps.llm.onDeviceLlmDataStore.cloudModelForCapability(AiCapability.FAVORITE_SUMMARY),
        ) { multiOverride, favoriteOverride ->
            SummaryCloudModelDisplayLabels(
                multiSummary = CloudModelResolver.displayNameForCapability(
                    AiCapability.MULTI_SUMMARY,
                    multiOverride,
                ),
                favoriteSummary = CloudModelResolver.displayNameForCapability(
                    AiCapability.FAVORITE_SUMMARY,
                    favoriteOverride,
                ),
            )
        }.collect { _summaryCloudModelLabels.value = it }
    }
    if (initialWarmedFeedItems.isNotEmpty() &&
        (deps.coldStart.coldStartHeapRecords.isNotEmpty() ||
            deps.coldStart.coldStartAnomalyAlerts.isNotEmpty())
    ) {
        val warm = HomeColdStartHeapWarmup.joinIfStarted(
            readSignatures = deps.coldStart.coldStartAnomalyReadSignatures,
            itemCount = initialWarmedFeedItems.size,
            recordCount = deps.coldStart.coldStartHeapRecords.size,
        )
        val (unfiltered, visible) = if (warm != null) {
            warm.unfiltered to warm.visible
        } else {
            computeVisibleHeaps(
                items = initialWarmedFeedItems,
                records = deps.coldStart.coldStartHeapRecords,
                feed = _state.value.feed,
                alerts = deps.coldStart.coldStartAnomalyAlerts,
                readSignatures = deps.coldStart.coldStartAnomalyReadSignatures,
                restoreFinished = true,
            )
        }
        _inboxTriageUiState.update {
            it.copy(
                unfilteredHeaps = unfiltered,
                visibleHeaps = visible,
                restoreFinished = true,
            )
        }
        viewModelScope.launch(exceptionHandler) {
            val remain = com.xmankevin.lightspot.core.startup.ColdStartFeedGate.remainingFeedListStableMs()
            if (remain > 0L) delay(remain)
            val items = feedItemsForWork()
            val snap = withContext(Dispatchers.IO) {
                deps.process.inboxTriageDataStore.loadHomeDisplaySnapshot()
            }
            if (items.isNotEmpty() && snap != null && snap.shouldRestoreToHomeUi() &&
                _inboxTriageUiState.value.visibleHeaps.isEmpty()
            ) {
                applyInboxTriageHomeSnapshotToUi(snap, items, markRestoreFinished = true)
            } else {
                syncVisibleHeapsFromCurrentFeed()
            }
        }
    }
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        coroutineScope {
            launch { summaryHelper.loadSummaryCache() }
            launch { summaryHelper.loadWeeklySummaryCache() }
            launch { summaryHelper.loadFavoriteSummaryCache() }
        }
    }
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        if (initialWarmedFeedItems.isEmpty() && !feedCacheUiAlreadyHydrated()) {
            withContext(Dispatchers.Main) {
                if (!feedCacheUiAlreadyHydrated()) {
                    loadFromCacheOnly()
                }
            }
        }
    }
    viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
        val readLaterRemoved = deps.library.readLaterDataStore.pruneOlderThan(
            maxAgeDays = 7,
            entryAgeMs = ReadLaterDataStore::entryRetentionAgeMs,
        )
        if (readLaterRemoved.isNotEmpty()) {
            val favLinks = deps.library.favoritesDataStore.getFavoriteLinks()
            val cachePurgeLinks = readLaterRemoved - favLinks
            if (cachePurgeLinks.isNotEmpty()) {
                feedRepo.purgeReadLaterArticleCaches(cachePurgeLinks)
            }
        }
        val removedLinks = feedRepo.pruneOldCache() + readLaterRemoved +
            feedRepo.purgeNotInterestedPlaceholderFeedItemsFromCache()
        if (removedLinks.isNotEmpty()) {
            deps.llm.inferenceTaskHistoryDataStore.removeRecordsWithArticleLinks(removedLinks)
            runCatching { deps.llm.semanticSearchHelper.removeIds(removedLinks) }
            runCatching { deps.feed.vectorizedLinksDataStore.removeVectorized(removedLinks) }
        }
        withContext(Dispatchers.Main) {
            when {
                removedLinks.isNotEmpty() && initialWarmedFeedItems.isNotEmpty() -> {
                    applyPrunedLinksToFeedState(removedLinks)
                    // 与 publish 后的 warmup meta 对齐，避免 stable window 结束后整表替换闪一下
                    val meta = deps.feed.feedCacheWarmupMeta.value
                    if (meta.revision > 0L && meta.signature != "0") {
                        lastLoadedFeedCacheRevision = meta.revision
                        lastLoadedFeedCacheSignature = meta.signature
                    }
                }
                initialWarmedFeedItems.isEmpty() -> {
                    // 首屏已由并行 loadFromCacheOnly 灌入；这里只在仍空时补一次
                    if (!feedCacheUiAlreadyHydrated()) {
                        loadFromCacheOnly()
                    }
                }
            }
        }
        if (initialWarmedFeedItems.isEmpty()) {
            articleHelper.loadItemTitleShowOriginalMap()
            articleHelper.loadItemBodyShowOriginalMap()
        } else {
            viewModelScope.launch(Dispatchers.IO + exceptionHandler) {
                delay(4_000L)
                articleHelper.loadItemTitleShowOriginalMap()
                articleHelper.loadItemBodyShowOriginalMap()
            }
        }
        deps.llm.inferenceTaskHistoryDataStore.pruneToMaxRecords()
        // 主题/标签面板缓存不在启动路径预热：冷启动首帧优先，进主题页或开面板时按需加载。
    }
    viewModelScope.launch(exceptionHandler) {
        deps.feed.feedCacheWarmupMeta
            .drop(1)
            .collect { meta ->
                val uiCoversWarmed = ColdStartWorkPolicy.feedUiCoversWarmedCache(
                    _state.value.feed.items.size,
                    meta.signature,
                )
                if (uiCoversWarmed &&
                    meta.revision == lastLoadedFeedCacheRevision &&
                    meta.signature == lastLoadedFeedCacheSignature
                ) {
                    return@collect
                }
                if (ColdStartWorkPolicy.shouldDeferDiskFeedHydration(
                        uiPerformanceProtected = deps.process.uiPerformanceProtected.value,
                        pointerOrScrollBusy = homeFeedListScrollInProgress,
                    )
                ) {
                    pendingFeedCacheWarmupMeta = meta
                    Log.i(
                        "LightSpot/Feed",
                        "feedCacheWarmupMeta: defer disk hydrate " +
                            "(protected=${deps.process.uiPerformanceProtected.value} " +
                            "busy=$homeFeedListScrollInProgress) " +
                            "rev=${meta.revision} sig=${meta.signature.take(48)}",
                    )
                    return@collect
                }
                pendingFeedCacheWarmupMeta = null
                loadFromCacheOnly(
                    revisionHint = meta.revision,
                    signatureHint = meta.signature,
                )
            }
    }
    viewModelScope.launch(exceptionHandler) {
        feedRepo.cachedItemsFlow()
            .debounce(2500L)
            .map { items -> buildAutoCacheItemsSignature(items) to items }
            .distinctUntilChanged { old, new -> old.first == new.first }
            .collect { (_, _) ->
                if (!ColdStartWorkPolicy.shouldAcceptFeedMutationAutoCache(
                        processUptimeMs = ColdStartFeedGate.processUptimeMs(),
                    )
                ) {
                    return@collect
                }
                ArticleAutoCacheRuntimeScheduler.triggerNow(
                    deps.process.appContext,
                    reason = "feed_cache_flow",
                    force = false,
                )
            }
    }
    viewModelScope.launch(exceptionHandler) {
        var debounceJob: Job? = null
        favoritesDataStore.favoriteLinks.collect { links ->
            debounceJob?.cancel()
            debounceJob = viewModelScope.launch(exceptionHandler) {
                delay(150)
                val allEntries = withContext(Dispatchers.IO) { favoriteAutoSummaryDataStore.getAll() }
                val hidden = withContext(Dispatchers.IO) { deps.insight.topicClassificationDataStore.hiddenTags.first() }
                val tags = withContext(Dispatchers.Default) {
                    links.flatMap { link -> allEntries[link]?.tags.orEmpty() }
                        .filter { it.isNotBlank() && it !in hidden }
                        .distinct()
                        .sorted()
                }
                _state.update {
                    it.copy(feed = it.feed.copy(favoriteLinks = links, aggregatedFavoriteTags = tags))
                }
                // 导入配置后，favoriteLinks 可能一次性新增很多，而首页 items 仍是旧内存快照；
                // 若当前列表缺少收藏项，则主动从缓存重载一次，避免“导入成功但只看到少量收藏”。
                val needReloadItems = withContext(Dispatchers.Default) {
                    if (links.isEmpty()) false else {
                        val currentLinks = feedItemsForWork().asSequence().map { it.link }.toSet()
                        links.any { it !in currentLinks }
                    }
                }
                if (needReloadItems) {
                    val cached = withContext(Dispatchers.IO) { feedRepo.getCachedOnly() }
                    if (cached.isNotEmpty()) {
                        rememberCompleteFeedItems(cached)
                        val ui = uiItemsForCompleteArrival(_state.value.feed.items, cached)
                        _state.update {
                            it.copy(
                                feed = it.feed.copy(items = ui, isLoading = false, error = null),
                            )
                        }
                        syncVisibleHeapsFromCurrentFeed()
                        scheduleDeferredTranslationLoad(cached.map { it.link })
                    }
                }
                readLinksDataStore.pruneOldReads(links)
            }
            }
    }
    viewModelScope.launch(exceptionHandler) {
        readLinksDataStore.readLinks.collect { links ->
            if (ReadLinksUiUpdateGate.shouldDeferReadLinksUpdate(deps.process.uiPerformanceProtected.value)) {
                pendingReadLinksForUi = links
            } else {
                pendingReadLinksForUi = null
                applyReadLinksToFeedState(links)
            }
        }
    }
    viewModelScope.launch(exceptionHandler) {
        deps.process.uiPerformanceProtected.collect { protected ->
            if (protected) return@collect
            flushDeferredFeedUiUpdates()
        }
    }
    viewModelScope.launch(exceptionHandler) {
        val stableRemainingMs =
            com.xmankevin.lightspot.core.startup.ColdStartFeedGate.remainingFeedListStableMs()
        if (stableRemainingMs > 0L) {
            delay(stableRemainingMs)
            flushDeferredFeedUiUpdates()
        }
    }
    viewModelScope.launch(exceptionHandler) {
        deps.feed.notInterestedDataStore.notInterestedLinksFlow.collect { links ->
            _state.update { it.copy(feed = it.feed.copy(notInterestedLinks = links)) }
        }
    }
    viewModelScope.launch(Dispatchers.Default + exceptionHandler) {
        val coldStart = deps.coldStart
        val bootedFromSnapshot = coldStart.coldStartFeedItems.isNotEmpty() ||
            coldStart.coldStartHeapMemberItems.isNotEmpty()
        combine(
            _state,
            searchHelper.state,
            articleSessionFlow,
            _inboxTriageUiState,
            completeFeedItemsFlow,
        ) { s, search, session, inbox, complete ->
            val items = feedItemsForDisplayCopyRefresh(
                isSearchMode = search.isSearchMode,
                searchQuery = search.searchQuery,
                searchResults = search.searchResults,
                aiSearchResults = search.aiSearchResults,
                feedItems = s.feed.items,
            )
            val heapItems = heapItemsForDisplayCopy(
                visibleHeaps = inbox.visibleHeaps,
                coldStartMembers = liveColdStartHeapMembers(),
                feedItems = complete.ifEmpty { items },
            )
            DisplayCopyRefreshInputs(
                completeReady = complete.isNotEmpty() || !bootedFromSnapshot,
                itemLinks = buildDisplayCopyItemLinks(items, heapItems),
                items = items,
                heapItems = heapItems,
                searchQuery = if (search.isSearchMode) search.searchQuery else "",
                translations = session.article.itemTranslations,
                perItemShowOriginal = session.article.itemTitleShowOriginal,
            )
        }.distinctUntilChanged { a, b ->
            displayCopyRefreshInputsEquivalent(a, b)
        }.collect { inputs ->
            if (inputs.items.isEmpty() && inputs.heapItems.isEmpty()) {
                if (_state.value.displayCopy.formattedTitles.isNotEmpty() ||
                    _state.value.displayCopy.formattedDescSnippets.isNotEmpty()
                ) {
                    _state.update { it.copy(displayCopy = DisplayCopyState()) }
                }
                return@collect
            }
            val store = feedRepo.feedDisplayCopySidecarStore()
            val first = inputs.items.take(20)
            val extras = extrasOutsideFirstScreen(first, inputs.heapItems)
            val firstRound = !firstDisplayCopyReadOnlyDone
            firstDisplayCopyReadOnlyDone = true
            val readOnly = firstRound || !inputs.completeReady
            val firstMaps = if (readOnly) {
                FeedDisplayCopySidecarSync.readFirstScreenMaps(store, first)
            } else {
                FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(
                    store = store,
                    items = first,
                    translations = inputs.translations,
                    perItemShowOriginal = inputs.perItemShowOriginal,
                    searchQuery = inputs.searchQuery,
                )
            }
            applyDisplayCopyMaps(firstMaps)
            if (extras.isNotEmpty()) {
                applyDisplayCopyMaps(
                    if (firstRound) {
                        FeedDisplayCopySidecarSync.readDisplayMaps(
                            store = store,
                            items = extras,
                            fillFromDisk = false,
                        )
                    } else if (readOnly) {
                        FeedDisplayCopySidecarSync.readDisplayMaps(store = store, items = extras)
                    } else {
                        FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(
                            store = store,
                            items = extras,
                            translations = inputs.translations,
                            perItemShowOriginal = inputs.perItemShowOriginal,
                            searchQuery = inputs.searchQuery,
                        )
                    },
                )
            }
            if (inputs.items.size > first.size) {
                val rest = inputs.items.drop(first.size)
                val restMaps = if (readOnly) {
                    FeedDisplayCopySidecarSync.readDisplayMaps(
                        store = store,
                        items = rest,
                        translations = inputs.translations,
                        perItemShowOriginal = inputs.perItemShowOriginal,
                        searchQuery = inputs.searchQuery,
                    )
                } else {
                    FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(
                        store = store,
                        items = rest,
                        translations = inputs.translations,
                        perItemShowOriginal = inputs.perItemShowOriginal,
                        searchQuery = inputs.searchQuery,
                    )
                }
                applyDisplayCopyMaps(restMaps)
            }
            if (inputs.completeReady) scheduleFeedDisplayCopyTranslationBackfill(inputs)
        }
    }
    viewModelScope.launch(exceptionHandler) {
        if (consumeHomeFeedFiltersResetAfterCleanup()) {
            _state.update {
                it.copy(
                    feed = it.feed.copy(
                        selectedSources = emptySet(),
                        selectedFilterModes = emptySet(),
                        filterMode = FilterMode.ALL,
                        selectedDateLabels = emptySet(),
                        selectedDateLabel = null,
                    ),
                )
            }
        }
        selectedSourceFilterDataStore.homeFeedFilter.collect { saved ->
            _state.update { cur ->
                val next = cur.feed.withSavedHomeFilter(saved)
                if (next.selectedSources == cur.feed.selectedSources &&
                    next.selectedDateLabels == cur.feed.selectedDateLabels &&
                    next.selectedFilterModes == cur.feed.selectedFilterModes &&
                    next.filterMode == cur.feed.filterMode
                ) {
                    cur
                } else {
                    cur.copy(feed = next)
                }
            }
        }
    }
    viewModelScope.launch(exceptionHandler) {
        deps.awaitStartupReady()
        deps.library.podcastDataStore.getAll()
            .distinctUntilChanged()
            .collect { entries ->
                val links = entries
                    .filter { it.type == PodcastType.ARTICLE && it.status == PodcastStatus.SUCCESS }
                    .mapNotNull { it.articleLink }
                    .toSet()
                _articlePodcastLinksState.value = links
            }
    }
    viewModelScope.launch(exceptionHandler) {
        deps.process.translationCacheClearedEvents.collect {
            translationHelper.invalidateTranslationMapCache()
            articleSessionState.update { s ->
                s.copy(
                    article = s.article.copy(
                        itemTranslations = emptyMap(),
                        itemTitleShowOriginal = emptyMap(),
                        itemBodyShowOriginal = emptyMap(),
                        preloadedTranslatedBlocks = null,
                        translationHydratedFromDisk = false,
                        // PDF 译本文件已删；正在翻译的保留，发布时写新译本。
                        fileBody = (s.article.fileBody as? ArticleFileBody.PdfReady)
                            ?.takeUnless { it.translating }
                            ?.copy(translation = null, showTranslation = false, translationFailed = false)
                            ?: s.article.fileBody,
                    ),
                    translation = s.translation.copy(
                        translatedTitle = "",
                        translatedBody = "",
                        showOriginal = true,
                        isTranslating = false,
                        translationFailed = false,
                        translationPartial = false,
                    )
                )
            }
        }
    }
    viewModelScope.launch(exceptionHandler) {
        searchHistoryDataStore.history.collect { entries ->
            searchHelper.setSearchHistory(entries.map { it.keyword })
        }
    }
    // 1.2.8 主题分类迁移：进程级 TopicCoordinator 持有，首页 VM 销毁不中断
    topicActions.runMigrationClassificationIfNeeded()
    // 启动后延迟回填收藏封面（有 URL 未落盘则下载；无封面则拉取 og:image），避免与首屏加载争抢
    viewModelScope.launch(exceptionHandler) {
        kotlinx.coroutines.delay(8_000L)
        ConfigExportImport.backfillCoverImagesForFavorites(
            feedRepo,
            deps.library.imageCacheDataStore,
            deps.library.favoritesDataStore
        )
    }
    // 摘要卡等待态跟租约判定的输入走：任务进出、后端或依赖阶段变化时重判，不跟随每次推理进度更新。
    viewModelScope.launch(exceptionHandler) {
        deps.llm.inferenceTaskCoordinator.foregroundLeaseInputs.collect {
            summaryHelper.syncTaskQueue()
        }
    }
    viewModelScope.launch(exceptionHandler) {
        deps.process.inboxTriageDataStore.triageDoneLinksFlow.collect { links ->
            triageDoneLinksState.value = links
        }
    }
    viewModelScope.launch(exceptionHandler) {
        combine(
            deps.llm.onDeviceLlmDataStore.modelChoiceForCapability(AiCapability.HOME_INBOX_TRIAGE),
            deps.process.inboxTriageDataStore.homeListModeFlow,
        ) { choice, storedMode ->
            choice to storedMode
        }.collect { (choice, storedMode) ->
            val enabled = choice != ModelChoice.DISABLED
            _inboxTriageUiState.update { cur ->
                cur.copy(
                    capabilityEnabled = enabled,
                    listMode = if (enabled) cur.listMode else HomeFeedListMode.ORDINARY,
                    running = if (enabled) cur.running else false,
                )
            }
            if (!enabled) {
                withContext(Dispatchers.IO) {
                    if (storedMode == HomeFeedListMode.AI) {
                        deps.process.inboxTriageDataStore.setHomeListMode(HomeFeedListMode.ORDINARY)
                    }
                    if (deps.process.inboxTriageDataStore.getRunPending()) {
                        deps.process.inboxTriageDataStore.setRunPending(false)
                    }
                }
            }
        }
    }
}
