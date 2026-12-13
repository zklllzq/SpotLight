package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.insight.favorite.FavoriteActionsCoordinator
import com.xmankevin.lightspot.data.insight.favorite.FavoriteMutationService
import com.xmankevin.lightspot.data.insight.favorite.FavoriteSummaryCoordinator
import com.xmankevin.lightspot.data.insight.favorite.FavoriteSummaryHost
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun HomeFeedViewModel.asFavoriteSummaryHost(): FavoriteSummaryHost =
    object : FavoriteSummaryHost {
        override val appScope get() = deps.process.appScope
        override val scope get() = viewModelScope
        override val exceptionHandler get() = this@asFavoriteSummaryHost.exceptionHandler
        override val favoriteAutoSummaryDataStore get() = this@asFavoriteSummaryHost.favoriteAutoSummaryDataStore
        override val favoritesDataStore get() = this@asFavoriteSummaryHost.favoritesDataStore
        override val topicClassificationDataStore get() = deps.insight.topicClassificationDataStore
        override val articleInsightDataStore get() = deps.insight.articleInsightDataStore
        override val deepSeekDataStore get() = this@asFavoriteSummaryHost.deepSeekDataStore
        override val llmTaskRouter get() = this@asFavoriteSummaryHost.llmTaskRouter
        override val onDeviceTaskQueue get() = this@asFavoriteSummaryHost.onDeviceTaskQueue
        override val aiRunners get() = this@asFavoriteSummaryHost.aiRunners
        override val feedRepo get() = this@asFavoriteSummaryHost.feedRepo
        override val inferenceTaskCoordinator get() = this@asFavoriteSummaryHost.inferenceTaskCoordinator
        override val articleSessionState get() = this@asFavoriteSummaryHost.articleSessionState
        override val silentAutoSummaryLastTriggerMs get() = this@asFavoriteSummaryHost.silentAutoSummaryLastTriggerMs
        override val emptyOutputCounts get() = this@asFavoriteSummaryHost.emptyOutputCounts
        override val silentAutoSummaryRetryCooldownMs get() = SILENT_AUTO_SUMMARY_RETRY_COOLDOWN_MS
        override fun markFavoriteGenerating(link: String, generating: Boolean) =
            this@asFavoriteSummaryHost.markFavoriteGenerating(link, generating)
        override fun applyFavoriteGeneratingUi(
            skipReason: String?,
            toast: String?,
            favoriteToast: String?,
            favoriteLinks: Set<String>?,
        ) {
            _state.update {
                it.withFavoriteGenerating().copy(
                    favoriteAutoSummarySkipReason = skipReason ?: it.favoriteAutoSummarySkipReason,
                    toastMessage = toast ?: it.toastMessage,
                    favoriteToastMessage = when (favoriteToast) {
                        null -> it.favoriteToastMessage
                        "" -> null
                        else -> favoriteToast
                    },
                    feed = if (favoriteLinks != null) it.feed.copy(favoriteLinks = favoriteLinks) else it.feed,
                )
            }
        }
        override fun favoriteLinks(): Set<String> = _state.value.feed.favoriteLinks
        override fun feedItems() = _state.value.feed.items
        fun openedAsPdf(link: String): Boolean {
            val file = articleSessionState.value.article.takeIf { it.selectedArticle?.link == link }?.fileBody
            return file is ArticleFileBody.PdfReady || file is ArticleFileBody.PdfLoading || file == ArticleFileBody.PdfFailed
        }
        override suspend fun isPdfFavorite(link: String) = withContext(ioDispatcher) {
            deps.library.pdfArticleRepository.isPdfLink(link, knownPdf = openedAsPdf(link))
        }
        override suspend fun pdfFavoriteContent(link: String, localOnly: Boolean) = withContext(ioDispatcher) {
            deps.library.pdfArticleRepository.favoriteContent(
                link,
                knownPdf = openedAsPdf(link),
                localOnly = localOnly,
            )
        }
        override fun setAggregatedFavoriteTags(tags: List<String>) {
            _state.update { it.copy(feed = it.feed.copy(aggregatedFavoriteTags = tags)) }
        }
        override suspend fun refreshTopicTagSelectionCache() =
            this@asFavoriteSummaryHost.refreshTopicTagSelectionCache()
        override suspend fun runIncrementalTopicClassificationSuspending(tags: List<String>) =
            this@asFavoriteSummaryHost.runIncrementalTopicClassificationSuspending(tags)
        override fun triggerPreVectorizationAfterFavoriteSummary(links: Set<String>) =
            this@asFavoriteSummaryHost.triggerPreVectorizationAfterFavoriteSummary(links)
        override fun onFavoriteKept(link: String) {
            appScope.launch {
                if (!favoritesDataStore.isFavorite(link)) return@launch
                val fromFeed = _state.value.feed.items.find { it.link == link }
                val opened = articleSessionState.value.article.selectedArticle?.takeIf { it.link == link }
                com.xmankevin.lightspot.data.insight.triage.SkipToNowPolicy.apply(
                    inbox = deps.process.inboxTriageDataStore,
                    writer = deps.insight.aiProfileReadingFactsWriter,
                    link = link,
                    title = fromFeed?.title ?: opened?.title.orEmpty(),
                    source = fromFeed?.source ?: opened?.source.orEmpty(),
                )
            }
        }
    }

internal fun HomeFeedViewModel.createFavoriteMutationService(
    summary: FavoriteSummaryCoordinator,
): FavoriteMutationService = FavoriteMutationService(
    appScope = deps.process.appScope,
    favoritesDataStore = favoritesDataStore,
    favoriteAutoSummaryDataStore = favoriteAutoSummaryDataStore,
    topicClassificationDataStore = deps.insight.topicClassificationDataStore,
    interruptedTaskDataStore = deps.llm.interruptedTaskDataStore,
    inferenceTaskCoordinator = inferenceTaskCoordinator,
    llmTaskRouter = llmTaskRouter,
    onDeviceTaskQueue = onDeviceTaskQueue,
    cancelFavoriteSummaryJob = { summary.cancelJobForLink(it) },
    enqueueFavoriteSummaryAfterUserAction = { summary.enqueueFavoriteSummaryAfterUserAction(it) },
    runMigrationBatchIfNeeded = { summary.runMigrationBatchIfNeeded(it) },
    isAiProfileSchedulerInitialized = deps.insight.isAiProfileSchedulerInitialized,
    aiProfileScheduler = deps.insight.aiProfileScheduler,
    onFavoriteToast = { toast, links ->
        _state.update {
            it.copy(favoriteToastMessage = toast, feed = it.feed.copy(favoriteLinks = links))
        }
    },
    onArticleAutoSummaryCleared = { link ->
        if (articleSessionState.value.article.selectedArticle?.link == link) {
            articleSessionState.update {
                it.copy(article = it.article.copy(currentArticleAutoSummary = null))
            }
        }
    },
)

/** 返回屏上分组是否有变化。 */
internal fun HomeFeedViewModel.applySkipPromotedToNowOnScreen(link: String): Boolean {
    if (link.isBlank()) return false
    val cur = _inboxTriageUiState.value
    val nextRecords = cur.heapRecords.map { record ->
        record.copy(
            members = record.members.map { member ->
                if (member.link == link && member.bucket.equals("SKIP", ignoreCase = true)) {
                    member.copy(bucket = "NOW")
                } else {
                    member
                }
            },
        )
    }
    val unfiltered = com.xmankevin.lightspot.data.insight.triage.promoteSkipToNowHeaps(cur.unfilteredHeaps, link)
    val visible = com.xmankevin.lightspot.data.insight.triage.promoteSkipToNowHeaps(cur.visibleHeaps, link)
    if (nextRecords == cur.heapRecords && unfiltered == cur.unfilteredHeaps && visible == cur.visibleHeaps) return false
    _inboxTriageUiState.update {
        it.copy(
            heapRecords = nextRecords,
            unfilteredHeaps = unfiltered,
            visibleHeaps = visible,
        )
    }
    return true
}

internal fun HomeFeedViewModel.createFavoriteActions(
    summary: FavoriteSummaryCoordinator,
    mutations: FavoriteMutationService = createFavoriteMutationService(summary),
): FavoriteActionsCoordinator = FavoriteActionsCoordinator(
    scope = viewModelScope,
    exceptionHandler = exceptionHandler,
    appScope = deps.process.appScope,
    mutations = mutations,
    notInterestedDataStore = deps.feed.notInterestedDataStore,
    readLaterDataStore = deps.library.readLaterDataStore,
    feedRepository = feedRepo,
    inferenceTaskHistoryDataStore = deps.llm.inferenceTaskHistoryDataStore,
    semanticSearchHelper = deps.llm.semanticSearchHelper,
    vectorizedLinksDataStore = deps.feed.vectorizedLinksDataStore,
    preVecScheduler = deps.feed.preVecScheduler,
    articleSessionState = articleSessionState,
    feedItems = { _state.value.feed.items },
    onToast = { msg -> _state.update { it.copy(toastMessage = msg) } },
    onRemoveFeedLinks = { removed ->
        _state.update { s -> s.copy(feed = s.feed.copy(items = s.feed.items.filter { it.link !in removed })) }
    },
    syncVisibleHeaps = { syncVisibleHeapsFromCurrentFeed() },
    scheduleNotInterestedVectorIngest = { entry, item -> scheduleNotInterestedVectorIngest(entry, item) },
    isAiProfileSchedulerInitialized = deps.insight.isAiProfileSchedulerInitialized,
    aiProfileScheduler = deps.insight.aiProfileScheduler,
)
