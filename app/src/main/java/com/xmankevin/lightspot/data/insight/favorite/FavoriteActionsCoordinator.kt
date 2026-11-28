package com.xmankevin.lightspot.data.insight.favorite

import android.util.Log
import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedEntry
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter

/**
 * Home 资讯域收藏 / 不感兴趣动作门面。
 * 收藏写路径一律经 [FavoriteMutationService]；本类只保留 NI 与 UI 调度。
 */
class FavoriteActionsCoordinator(
    private val scope: CoroutineScope,
    private val exceptionHandler: CoroutineExceptionHandler,
    private val appScope: CoroutineScope,
    private val mutations: FavoriteMutationService,
    private val notInterestedDataStore: NotInterestedDataStore,
    private val readLaterDataStore: ReadLaterDataStore,
    private val feedRepository: FeedRepository,
    private val inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore,
    private val semanticSearchHelper: SemanticSearchHelper,
    private val vectorizedLinksDataStore: VectorizedLinksDataStore,
    private val preVecScheduler: PreVecScheduler,
    private val articleSessionState: ArticleSessionStateWriter,
    private val feedItems: () -> List<FeedItem>,
    private val onToast: (String) -> Unit,
    private val onRemoveFeedLinks: (Set<String>) -> Unit,
    private val syncVisibleHeaps: () -> Unit,
    private val scheduleNotInterestedVectorIngest: suspend (NotInterestedEntry, FeedItem?) -> Unit,
    private val isAiProfileSchedulerInitialized: () -> Boolean,
    private val aiProfileScheduler: AiProfileScheduler,
) {
    private val _pendingNotInterestedRequest = MutableStateFlow<PendingNotInterestedRequest?>(null)
    val pendingNotInterestedRequest: StateFlow<PendingNotInterestedRequest?> =
        _pendingNotInterestedRequest.asStateFlow()

    fun addFavorite(link: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.addFavorite") {
        appScope.launch {
            Log.i(TAG, "addFavorite: link=$link, triggering silent summary")
            mutations.addFavorite(link)
        }
    }

    fun ensureFavoriteWithSilentSummary(link: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.ensureFavoriteWithSilentSummary") {
        appScope.launch {
            mutations.ensureFavoriteWithSilentSummary(link)
        }
    }

    fun removeFavorite(link: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.removeFavorite") {
        scope.launch(exceptionHandler) {
            mutations.removeFavorite(link)
        }
    }

    fun toggleFavorite(link: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.toggleFavorite") {
        scope.launch(exceptionHandler) {
            mutations.toggleFavorite(link)
        }
    }

    fun removeFromNotInterested(link: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.removeFromNotInterested") {
        scope.launch(exceptionHandler) {
            performRemoveFromNotInterested(link)
            onToast("已移出不感兴趣")
        }
    }

    internal suspend fun performRemoveFromNotInterested(link: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.performRemoveFromNotInterested") {
        withContext(Dispatchers.IO) {
            NotInterestedVectorRepository.completeNotInterestedRemoval(link)
        }
        val removedFromCache = withContext(Dispatchers.IO) {
            feedRepository.purgeFeedCacheLinksPastRetention(setOf(link))
        }
        if (removedFromCache.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                inferenceTaskHistoryDataStore.removeRecordsWithArticleLinks(removedFromCache)
                runCatchingCancellable { semanticSearchHelper.removeIds(removedFromCache) }
                runCatchingCancellable { vectorizedLinksDataStore.removeVectorized(removedFromCache) }
            }
            onRemoveFeedLinks(removedFromCache)
            syncVisibleHeaps()
        }
        if (isAiProfileSchedulerInitialized()) {
            aiProfileScheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalNiRemoval)
        }
    }

    fun toggleNotInterested(link: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.toggleNotInterested") {
        scope.launch(exceptionHandler) {
            val wasNotInterested = notInterestedDataStore.isNotInterested(link)
            if (wasNotInterested) {
                performRemoveFromNotInterested(link)
                onToast("已移出不感兴趣")
            } else {
                val feedItem = feedItems().firstOrNull { it.link == link }
                    ?: articleSessionState.value.article.selectedArticle?.takeIf { it.link == link }
                requestNotInterestedConfirm(link, NotInterestedEntrySource.ARTICLE, feedItem)
            }
        }
    }

    fun requestNotInterestedConfirm(
        link: String,
        source: NotInterestedEntrySource,
        feedItem: FeedItem? = null,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.requestNotInterestedConfirm") {
        if (link.isBlank()) return
        scope.launch(exceptionHandler) {
            val resolvedItem = feedItem
                ?: feedItems().firstOrNull { it.link == link }
                ?: articleSessionState.value.article.selectedArticle?.takeIf { it.link == link }
                ?: withContext(Dispatchers.IO) { feedRepository.getCachedItemByLink(link) }
            _pendingNotInterestedRequest.value = PendingNotInterestedRequest(link, source, resolvedItem)
        }
    }

    fun dismissNotInterestedConfirm() {
        _pendingNotInterestedRequest.value = null
    }

    fun confirmNotInterested(types: Set<NotInterestedReasonType>, note: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.confirmNotInterested") {
        val pending = _pendingNotInterestedRequest.value ?: return
        _pendingNotInterestedRequest.value = null
        scope.launch(exceptionHandler) {
            performConfirmNotInterested(pending, types, note)
        }
    }

    internal suspend fun performConfirmNotInterested(
        pending: PendingNotInterestedRequest,
        types: Set<NotInterestedReasonType>,
        note: String,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.performConfirmNotInterested") {
        val reasonTypes = types.ifEmpty { NotInterestedReasonType.LEGACY_DEFAULT }
        val feedItem = pending.feedItem
            ?: feedItems().firstOrNull { it.link == pending.link }
            ?: withContext(Dispatchers.IO) { feedRepository.getCachedItemByLink(pending.link) }
        withContext(Dispatchers.IO) {
            notInterestedDataStore.add(pending.link, reasonTypes, note)
            if (pending.source == NotInterestedEntrySource.READ_LATER) {
                readLaterDataStore.archive(pending.link, archived = true)
            }
        }
        val entry = NotInterestedEntry(
            link = pending.link,
            markedAtMillis = System.currentTimeMillis(),
            reasonTypes = reasonTypes,
            note = note.trim(),
        )
        onToast("已标记为不感兴趣")
        withContext(Dispatchers.IO) {
            scheduleNotInterestedVectorIngest(entry, feedItem)
        }
        preVecScheduler.wakeNotInterestedConsolidation()
    }

    fun markNotInterestedAndRemoveFromReadLater(
        link: String,
        reasonTypes: Set<NotInterestedReasonType> = NotInterestedReasonType.LEGACY_DEFAULT,
        note: String = "",
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteActionsCoordinator.markNotInterestedAndRemoveFromReadLater") {
        scope.launch(exceptionHandler) {
            performConfirmNotInterested(
                pending = PendingNotInterestedRequest(
                    link = link,
                    source = NotInterestedEntrySource.READ_LATER,
                    feedItem = feedItems().firstOrNull { it.link == link },
                ),
                types = reasonTypes,
                note = note,
            )
        }
    }

    companion object {
        private const val TAG = "FavoriteActions"
    }
}
