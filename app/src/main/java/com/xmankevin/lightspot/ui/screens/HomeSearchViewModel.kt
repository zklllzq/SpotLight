package com.xmankevin.lightspot.ui.screens

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.aisearch.SearchCoordinator
import com.xmankevin.lightspot.data.llm.aisearch.SearchState
import com.xmankevin.lightspot.data.llm.engine.LlmEngineOperations
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.policy.InferenceEnqueuePolicy
import com.xmankevin.lightspot.data.llm.inference.taskFailed
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.ui.screens.home.HomeSearchListScenePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter

/** 首页搜索会话与 Feed 的晚绑定口；Factory 建 [SearchCoordinator] 时先挂上。 */
class HomeSearchHostBridge {
    @Volatile var feedItems: () -> List<FeedItem> = { emptyList() }
    @Volatile var onToast: (String) -> Unit = {}
    @Volatile var onMergeDisplayCopy: (FeedDisplayCopySidecarSync.DisplayMaps) -> Unit = {}
}

class HomeSearchViewModelDependencies(
    val search: SearchCoordinator,
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val onDeviceTaskQueue: OnDeviceTaskQueue,
    val foregroundTaskExecutor: ForegroundTaskExecutor,
    val llmEngine: LlmEngineOperations,
    val host: HomeSearchHostBridge,
)

/**
 * 首页搜索：Activity 级 Android ViewModel。
 * 搜索会话真相源是 [SearchCoordinator]；Screen 须订本 VM，禁止经 Home 再转一层、禁止吃 dump 列表。
 */
class HomeSearchViewModel(
    private val deps: HomeSearchViewModelDependencies,
) : ViewModel() {
    private val exceptionHandler = CoroutineExceptionHandler { _, t -> Log.e(TAG, "Unhandled", t) }
    private val currentSemanticSearchTask = AtomicReference<Pair<String, Boolean>?>(null)
    private var semanticSearchJob: Job? = null
    private var searchDebounceJob: Job? = null
    private var defaultSearchJob: Job? = null

    val coordinator: SearchCoordinator get() = deps.search
    val state: StateFlow<SearchState> get() = deps.search.state
    val highlightQuery: StateFlow<String> get() = deps.search.highlightQuery

    fun bindHomeFeed(
        feedItems: () -> List<FeedItem>,
        onToast: (String) -> Unit,
        onMergeDisplayCopy: (FeedDisplayCopySidecarSync.DisplayMaps) -> Unit,
    ) {
        deps.host.feedItems = feedItems
        deps.host.onToast = onToast
        deps.host.onMergeDisplayCopy = onMergeDisplayCopy
    }

    private suspend fun runCloudSemanticSearchTask(
        taskId: String,
        searchKeyword: String?,
        block: suspend () -> Unit,
    ) {
        deps.inferenceTaskCoordinator.taskEnqueued(
            taskId,
            "AI 搜索",
            "云端",
            0,
            articleTitle = searchKeyword,
            insertAtFront = InferenceEnqueuePolicy.insertAtFront(explicitHoldBack = true),
        )
        deps.foregroundTaskExecutor.runWithLease(taskId, "请求中") {
            deps.inferenceTaskCoordinator.updateModelPipeline(
                taskId,
                "云端",
                deps.llmEngine.resolveCloudPipelineLabelForCapability(AiCapability.SEMANTIC_SEARCH),
            )
            try {
                block()
                deps.inferenceTaskCoordinator.taskCompleted(
                    taskId,
                    deps.search.state.value.aiSearchResults.map { it.link },
                )
            } catch (e: CancellationException) {
                deps.inferenceTaskCoordinator.taskCancelled(taskId)
                throw e
            } catch (e: Throwable) {
                deps.inferenceTaskCoordinator.taskFailed(taskId)
                throw e
            }
        }
    }

    fun search(keyword: String) {
        deps.search.noteTypedQuery(keyword)
        if (!HomeSearchListScenePolicy.shouldSearchOnFieldText(keyword)) {
            searchDebounceJob?.cancel()
            searchDebounceJob = null
            return
        }
        searchDebounceJob?.cancel()
        val k = keyword
        val debounceMs = HomeSearchListScenePolicy.searchDebounceMs(deps.search.state.value.isSearchMode)
        searchDebounceJob = viewModelScope.launch(exceptionHandler) {
            if (debounceMs > 0L) delay(debounceMs)
            searchDebounceJob = null
            defaultSearchJob?.cancel()
            defaultSearchJob = viewModelScope.launch(exceptionHandler) {
                deps.search.search(k)
                defaultSearchJob = null
            }
        }
    }

    fun clearSearch() {
        searchDebounceJob?.cancel()
        searchDebounceJob = null
        defaultSearchJob?.cancel()
        defaultSearchJob = null
        semanticSearchJob?.cancel()
        semanticSearchJob = null
        currentSemanticSearchTask.getAndSet(null)?.let { (taskId, isCloud) ->
            if (isCloud) deps.inferenceTaskCoordinator.requestTaskCancelled(taskId)
            else deps.onDeviceTaskQueue.cancelTask(taskId)
        }
        deps.search.clearSearch()
    }

    fun clearAiSearchResultsAndRunSemanticSearch() {
        deps.search.clearAiSearchResultsOnly()
        runSemanticSearch()
    }

    fun showAiSearchResultsFromLinks(items: List<FeedItem>) {
        deps.search.showAiSearchResultsFromLinks(items)
    }

    fun refreshSemanticSearch() {
        if (deps.search.state.value.aiSearchResults.isEmpty()) return
        semanticSearchJob?.cancel()
        val searchKeyword = deps.search.typedQuery().trim().takeIf { it.isNotBlank() }
        semanticSearchJob = viewModelScope.launch(exceptionHandler) {
            runSemanticSearchBody(searchKeyword, isRefresh = true)
        }
    }

    fun removeSearchHistory(keyword: String) {
        viewModelScope.launch(exceptionHandler) { deps.search.removeSearchHistory(keyword) }
    }

    fun applySearchHistoryKeyword(keyword: String) {
        searchDebounceJob?.cancel()
        searchDebounceJob = null
        defaultSearchJob?.cancel()
        defaultSearchJob = viewModelScope.launch(exceptionHandler) {
            deps.search.applySearchHistoryKeyword(keyword)
            defaultSearchJob = null
        }
    }

    fun runSemanticSearch() {
        semanticSearchJob?.cancel()
        val searchKeyword = deps.search.typedQuery().trim().takeIf { it.isNotBlank() }
        semanticSearchJob = viewModelScope.launch(exceptionHandler) {
            runSemanticSearchBody(searchKeyword, isRefresh = false)
        }
    }

    /** 推理列表待重试：用中断卡上的搜索词走同一套立即执行路径。 */
    fun retryInterruptedSemanticSearch(keyword: String): Boolean {
        val query = keyword.trim()
        if (query.isBlank()) return false
        deps.search.noteTypedQuery(query)
        runSemanticSearch()
        return true
    }

    private suspend fun runSemanticSearchBody(searchKeyword: String?, isRefresh: Boolean) {
        deps.search.runSemanticSearch(
            backfillScope = viewModelScope,
            onDeviceRunner = { block ->
                currentSemanticSearchTask.get()?.first?.let { oldId ->
                    runCatching { deps.onDeviceTaskQueue.cancelTask(oldId) }
                }
                deps.onDeviceTaskQueue.runImmediateWithTaskId(
                    ModelSlot.EMBED,
                    com.xmankevin.lightspot.data.llm.aisearch.AI_SEARCH_TASK_TYPE,
                    articleTitle = searchKeyword,
                    onEnqueued = { taskId -> currentSemanticSearchTask.set(Pair(taskId, false)) },
                ) { taskId -> block(taskId) }
            },
            onCloudRunner = { taskId, block ->
                runCloudSemanticSearchTask(taskId, searchKeyword) { block() }
            },
            onPipelineReport = { taskId, runningModeLabel, pipelineDescription ->
                deps.inferenceTaskCoordinator.updateModelPipeline(taskId, runningModeLabel, pipelineDescription)
            },
            onSemanticSearchStarted = { taskId, _ -> currentSemanticSearchTask.set(Pair(taskId, true)) },
            onAiSearchResultLinks = { links ->
                currentSemanticSearchTask.get()?.first?.let { id ->
                    deps.inferenceTaskCoordinator.setSearchResultLinksForTask(id, links)
                }
            },
            isRefresh = isRefresh,
            onRefreshEmptyResult = if (isRefresh) {
                { deps.host.onToast("未找到新的 AI 搜索结果") }
            } else {
                null
            },
        )
    }

    companion object {
        private const val TAG = "LS.Home.Session"

        fun Factory(articleSessionState: ArticleSessionStateWriter): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                    val host = HomeSearchHostBridge()
                    val search = SearchCoordinator(
                        { host.feedItems() },
                        { host.onToast(it) },
                        { host.onMergeDisplayCopy(it) },
                        articleSessionState,
                        AppContainer.feedRepository,
                        AppContainer.favoriteAutoSummaryDataStore,
                        AppContainer.searchHistoryDataStore,
                        AppContainer.appContext,
                        AppContainer.vectorStore,
                        AppContainer.llmTaskRouter,
                        AppContainer.semanticSearchHelper,
                        AppContainer.inferenceTaskCoordinator,
                        AppContainer.onDeviceLlmDataStore,
                        AppContainer.aiRunners,
                        { AppContainer.isInferenceTaskCoordinatorInitialized() },
                        { com.xmankevin.lightspot.data.llm.InferenceBackendLabels.embeddingBackend() },
                        { com.xmankevin.lightspot.data.llm.InferenceBackendLabels.lastLoadBackend() },
                    )
                    return HomeSearchViewModel(
                        HomeSearchViewModelDependencies(
                            search = search,
                            inferenceTaskCoordinator = AppContainer.inferenceTaskCoordinator,
                            onDeviceTaskQueue = AppContainer.onDeviceTaskQueue,
                            foregroundTaskExecutor = AppContainer.foregroundTaskExecutor,
                            llmEngine = LlmEngineOperations(AppContainer.llmTaskRouter),
                            host = host,
                        ),
                    ) as T
                }
            }
    }
}
