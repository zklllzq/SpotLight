package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.SearchHistoryDataStore
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbeddingSearchException
import com.xmankevin.lightspot.data.llm.aisearch.SEMANTIC_SEARCH_TOP_K
import com.xmankevin.lightspot.data.llm.withInferenceContext
import com.xmankevin.lightspot.data.llm.getInferenceTaskId
import com.xmankevin.lightspot.data.remote.CloudModelResolver
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.pipelineLabelFromEmbeddingBackend
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import java.util.UUID
import kotlin.coroutines.coroutineContext
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter
private const val TAG_AI_SEMANTIC = "LightSpot/AiSemanticSearch"
private const val FAVORITE_SUMMARY_CACHE_TTL_MS = 2500L

class SearchCoordinator(
    private val feedItems: () -> List<FeedItem>,
    private val onToast: (String) -> Unit,
    private val onMergeDisplayCopy: (com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync.DisplayMaps) -> Unit,
    private val _session: ArticleSessionStateWriter,
    private val feedRepo: FeedRepository,
    private val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    private val searchHistoryDataStore: SearchHistoryDataStore,
    private val appContext: Context, private val vectorStore: VectorStore,
    private val llmTaskRouter: LlmTaskRouter, private val semanticSearchHelper: SemanticSearchHelper,
    private val inferenceTaskCoordinator: InferenceTaskCoordinator,
    private val onDeviceLlmDataStore: OnDeviceLlmDataStore, private val aiRunners: AiCapabilityRunners,
    private val inferenceCoordinatorReady: () -> Boolean,
    private val embeddingBackend: () -> String, private val lastLoadBackend: () -> String,
) {
    /** 搜索域状态唯一所有者；Home / ArticleSessionCoordinator / HomeSearchViewModel 只订阅 [state]。 */
    private val _search = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _search.asStateFlow()
    private val _highlightQuery = MutableStateFlow("")
    val highlightQuery: StateFlow<String> = _highlightQuery.asStateFlow()

    fun setSearchHistory(keywords: List<String>) {
        _search.update { it.copy(searchHistory = keywords) }
    }

    fun noteTypedQuery(keyword: String) {
        typedQueryText = keyword
        publishHighlightFromTyped()
    }

    fun typedQuery(): String = typedQueryText

    private fun publishHighlightFromTyped() {
        val typed = typedQueryText
        if (SearchHighlightQueryPolicy.shouldPublishNeedle(_highlightQuery.value, typed)) {
            _highlightQuery.value = SearchHighlightQueryPolicy.needleForHighlight(typed)
        }
    }

    @Volatile
    private var latestAiQuery: String = ""
    /** 输入框最新原文；列表场景未变时不写入 [state]，避免结果页整表重组。 */
    @Volatile
    private var typedQueryText: String = ""
    private var favoriteSummaryCache: Pair<Long, Map<String, FavoriteAutoSummaryEntry>>? = null

    private fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun normalizeForMatching(s: String): String = normalizeSearchTextForMatching(s)

    /** 标题/正文整串或全词命中；排除 FeedRepository 松散按序匹配。 */
    private fun matchesTitleOrContentForDisplay(item: FeedItem, query: String, translationCache: Map<String, TranslationCacheEntry>? = null): Boolean {
        val k = query.trim()
        if (k.isBlank()) return false
        val normQuery = normalizeForMatching(k)
        if (normQuery.isBlank()) return false
        val normCombined = if (translationCache != null) feedRepo.getNormalizedTextWithTranslation(item, translationCache) else feedRepo.getNormalizedText(item)
        if (normCombined.contains(normQuery)) return true
        val tokens = splitSearchQueryTokens(k)
        if (tokens.isEmpty()) return false
        val normTokens = tokens.map { normalizeForMatching(it) }.filter { it.isNotEmpty() }
        if (normTokens.any { it.length < 2 }) return false
        return normTokens.all { normCombined.contains(it) }
    }

    /** AI 搜索兜底：真关键词匹配后按标题 > 描述 > 时间取 top 20。 */
    private fun buildKeywordFallbackList(query: String, candidates: List<FeedItem>, translationCache: Map<String, TranslationCacheEntry>? = null): List<FeedItem> {
        val normQuery = normalizeForMatching(query.trim())
        if (normQuery.isBlank()) return emptyList()
        return candidates
            .filter { matchesTitleOrContentForDisplay(it, query, translationCache) }
            .sortedWith(
                compareBy<FeedItem> { item ->
                    val hitTitle = normalizeForMatching(item.title).contains(normQuery)
                    val hitDesc = normalizeForMatching(item.description).contains(normQuery)
                    when {
                        hitTitle -> 0
                        hitDesc -> 1
                        else -> 2
                    }
                }.thenByDescending { parsePubDateForLabel(it.pubDate) }
            )
            .take(20)
    }

    /**
     * AI 搜索排序后的 link 列表。
     * 端侧：Embedding 初筛（k=60）+ 关键词有序列表做 RRF 融合 → 若有 Reranker 且 [linkToItem] 可提供文本则 Reranker 精排 → 取前 20。
     * 云端：SemanticSearchRunner.rerankLinksCloud。
     * @param linkToItem 可选；端侧精排时用于按 link 取标题+描述，为 null 时仅用 Embedding 初筛结果取前 20。
     * @param flowId 可选；用于全流程日志关联。
     */
    /** 语义置信度阈值：纯向量且 top-1 分数低于此时视为低相关性。 */
    private val SEMANTIC_LOW_RELEVANCE_THRESHOLD = 0.35f

    /** 仅端侧路径：Embedding KNN + 关键词 RRF 融合 + 可选 Reranker，返回最多 20 条 link 及是否低相关性。精排文档文本始终含标题与描述；[autoSummaryByLink] 仅用于在二者基础上追加一句话总结与标签以增强检索能力与效率。 */
    private suspend fun runOnDevicePath(
        query: String,
        rawKeywordResults: List<FeedItem>,
        linkToItem: Map<String, FeedItem>?,
        autoSummaryByLink: Map<String, FavoriteAutoSummaryEntry>,
        flowId: String?,
        llmExpandedSynonyms: Set<String>? = null,
        retrievalQuery: String = query,
    ): Pair<List<String>, Boolean> {
        // 第5项：确认 VectorStore 与预向量化数据一致，便于确认真实原因
        withContext(Dispatchers.IO) {
            val available = vectorStore.isAvailable()
            val sampleIds = linkToItem?.keys?.take(50)?.toSet() ?: emptySet()
            val inStore = if (available && sampleIds.isNotEmpty()) {
                try {
                    vectorStore.containsIds(sampleIds)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG_AI_SEMANTIC, "phase=vectorstore_check_failed flowId=$flowId", e)
                    emptySet<String>()
                }
            } else emptySet()
            Log.i(TAG_AI_SEMANTIC, "phase=vectorstore_check flowId=$flowId vectorStore_available=$available sample_candidate_ids=${sampleIds.size} prevectorized_in_sample=${inStore.size}")
        }
        val embeddingLoaded = llmTaskRouter.ensureEmbeddingLoaded(interactiveUserSearch = true)
        if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "computeAiOrderedLinks: ensureEmbeddingLoaded()=$embeddingLoaded")
        if (!embeddingLoaded) {
            Log.w(TAG_AI_SEMANTIC, "phase=embed_load_failed flowId=$flowId reason=ensureEmbeddingLoaded_returned_false")
            throw OnDeviceEmbeddingSearchException.loadFailed()
        }
        val tKnn = System.currentTimeMillis()
        val vectorWithScores = semanticSearchHelper.semanticSearchWithScores(retrievalQuery, k = SEMANTIC_SEARCH_TOP_K)
        val knnMs = System.currentTimeMillis() - tKnn
        Log.i(TAG_AI_SEMANTIC, "phase=embed_knn flowId=$flowId k=$SEMANTIC_SEARCH_TOP_K candidate_count=${vectorWithScores.size} knn_ms=$knnMs")
        val keywords = expandSearchQueryKeywords(query)
        val baseSynonymSet = searchQuerySynonyms(keywords)
        val synonymSet = if (llmExpandedSynonyms != null && llmExpandedSynonyms.isNotEmpty()) baseSynonymSet + llmExpandedSynonyms else baseSynonymSet
        if (vectorWithScores.isEmpty()) {
            Log.i(TAG_AI_SEMANTIC, "phase=embed_knn_empty flowId=$flowId")
            return emptyList<String>() to false
        }
        val tRrf = System.currentTimeMillis()
        val titleBoostById = if (linkToItem != null) {
            vectorWithScores.associate { (id, _) ->
                val item = linkToItem[id]
                id to if (item != null) searchTitleHitBoost(item, keywords, synonymSet, feedRepo::getNormalizedText).coerceAtMost(AiSearchRanking.TITLE_BOOST_CAP) else 0f
            }
        } else emptyMap()
        val withLightRules = AiSearchRanking.rerankVectorSubset(vectorWithScores, titleBoostById)
            .map { id -> id to ((vectorWithScores.firstOrNull { it.first == id }?.second ?: 0f).toDouble()) }
        val rrfMs = System.currentTimeMillis() - tRrf
        val scoreById = vectorWithScores.toMap()
        val relevanceAnchors = searchRelevanceAnchorTerms(query, llmExpandedSynonyms.orEmpty())
        val links = AiSearchRanking.filterByRelevanceFloor(
            rankedIds = AiSearchRanking.resolveSkippingBrokenHits(withLightRules.map { it.first }) { id ->
                linkToItem == null || linkToItem.containsKey(id)
            },
            scoreById = scoreById,
            lexicalHit = { id ->
                val item = linkToItem?.get(id)
                item != null && searchTitleHitsDistinctiveAnchor(item.title, relevanceAnchors)
            },
        )
        val isLowRelevance =
            vectorWithScores.firstOrNull()?.second?.let { it < SEMANTIC_LOW_RELEVANCE_THRESHOLD } == true
        coroutineContext.getInferenceTaskId()?.let { taskId ->
            inferenceTaskCoordinator.recordStage(
                taskId,
                "embed_vector_rerank",
                "向量子集轻量重排",
                rrfMs.coerceAtLeast(1L),
                detail = "候选=${withLightRules.size}",
            )
        }
        Log.i(TAG_AI_SEMANTIC, "phase=embed_and_rules flowId=$flowId candidates=${withLightRules.size} topN=20 isLowRelevance=$isLowRelevance")
        return links to isLowRelevance
    }

    private suspend fun computeAiOrderedLinks(
        query: String,
        rawKeywordResults: List<FeedItem>,
        linkToItem: Map<String, FeedItem>? = null,
        autoSummaryByLink: Map<String, FavoriteAutoSummaryEntry> = emptyMap(),
        flowId: String? = null,
        llmExpandedSynonyms: Set<String>? = null,
        retrievalQuery: String = query,
    ): Pair<List<String>, Boolean> {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
            return emptyList<String>() to false
        }
        val modelChoice = onDeviceLlmDataStore.modelChoiceSemanticSearch.first()
        val shouldUseOnDevice = modelChoice == ModelChoice.ALWAYS_ON_DEVICE ||
            (modelChoice == ModelChoice.ON_DEVICE_WHEN_OFFLINE && !isNetworkAvailable())
        return when {
            shouldUseOnDevice -> runOnDevicePath(
                query,
                rawKeywordResults,
                linkToItem,
                autoSummaryByLink,
                flowId,
                llmExpandedSynonyms,
                retrievalQuery,
            )
            !isNetworkAvailable() -> {
                Log.i(TAG_AI_SEMANTIC, "phase=cloud_skip flowId=$flowId reason=no_network")
                emptyList<String>() to false
            }
            else -> {
                val cached = feedRepo.getCachedOnly()
                val recent = cached.sortedByDescending { parsePubDateForLabel(it.pubDate) }.take(30)
                val candidates = buildSearchCandidatesForCloud(query, rawKeywordResults, recent, maxTotal = 50)
                Log.i(TAG_AI_SEMANTIC, "phase=cloud_request flowId=$flowId candidates=${candidates.size} topN=20")
                val cloudResult = aiRunners.semanticSearch.rerankLinksCloud(
                    query = query,
                    candidates = candidates,
                    summaryByLink = autoSummaryByLink,
                    topN = 20,
                    logFlowId = flowId,
                )
                val links = cloudResult.fold(
                    onSuccess = {
                        Log.i(TAG_AI_SEMANTIC, "phase=cloud_success flowId=$flowId result_count=${it.size}")
                        it
                    },
                    onFailure = { e ->
                        Log.i(TAG_AI_SEMANTIC, "phase=cloud_failure flowId=$flowId error=${e.message}")
                        emptyList<String>()
                    }
                )
                links to false
            }
        }
    }

    private suspend fun loadFavoriteSummaryMap(): Map<String, FavoriteAutoSummaryEntry> {
        val now = System.currentTimeMillis()
        val cached = favoriteSummaryCache
        if (cached != null && (now - cached.first) < FAVORITE_SUMMARY_CACHE_TTL_MS) return cached.second
        val fresh = favoriteAutoSummaryDataStore.getAll()
        favoriteSummaryCache = now to fresh
        return fresh
    }

    private fun rankKeywordHits(
        query: String,
        items: List<FeedItem>,
        autoSummaryByLink: Map<String, FavoriteAutoSummaryEntry>,
    ): List<FeedItem> {
        val normQuery = normalizeForMatching(query)
        return items.sortedWith(
            compareBy<FeedItem> { item ->
                val tags = autoSummaryByLink[item.link]?.tags.orEmpty()
                when {
                    tags.any { normalizeForMatching(it).contains(normQuery) } -> 0
                    normalizeForMatching(item.title).contains(normQuery) -> 1
                    normalizeForMatching(item.description).contains(normQuery) -> 2
                    else -> 3
                }
            }.thenByDescending { parsePubDateForLabel(it.pubDate) },
        )
    }

    private fun publishKeywordResults(keyword: String, results: List<FeedItem>, force: Boolean) {
        val trimmed = keyword.trim()
        _search.update { current ->
            val shouldWrite = force ||
                SearchResultWritePolicy.shouldReplaceResults(current.searchResults, results)
            val next = if (shouldWrite) {
                current.copy(
                    searchQuery = keyword,
                    searchResults = results,
                    aiSearchLoading = false,
                    aiSemanticSearchEnabled = true,
                    isSearchMode = trimmed.isNotBlank(),
                    searchResultsSettled = true,
                )
            } else {
                current
            }
            if (force || SearchListScenePolicy.shouldEmitListScene(current, next)) next else current
        }
    }

    /** 过滤与摘要并行，一次精排写回。进入搜索须 [forceWrite]。 */
    private suspend fun runKeywordSearch(keyword: String, forceWrite: Boolean) {
        noteTypedQuery(keyword)
        val trimmed = keyword.trim()
        if (trimmed.isBlank()) return
        coroutineScope {
            val translationMapDeferred = async(Dispatchers.IO) {
                feedRepo.getTranslationMap().takeIf { it.isNotEmpty() }
            }
            val filterDeferred = async(Dispatchers.Default) {
                val translationMap = translationMapDeferred.await()
                val feedItems = feedItems()
                val src = if (feedItems.isNotEmpty()) feedItems else feedRepo.getCachedOnly()
                val rawResults = if (src.isNotEmpty()) {
                    feedRepo.searchInItems(src, trimmed, translationMap)
                } else {
                    emptyList()
                }
                val filtered = rawResults.filter {
                    matchesTitleOrContentForDisplay(it, trimmed, translationMap)
                }
                if (BuildConfig.DEBUG) {
                    Log.d(
                        "LightSpot/Search",
                        "search keyword=\"$trimmed\" sourceSize=${src.size} rawResults=${rawResults.size} keywordFiltered=${filtered.size}",
                    )
                }
                filtered
            }
            val summaryDeferred = async(Dispatchers.IO) { loadFavoriteSummaryMap() }
            val filtered = filterDeferred.await()
            if (typedQueryText.trim() != trimmed) return@coroutineScope
            val summary = summaryDeferred.await()
            if (typedQueryText.trim() != trimmed) return@coroutineScope
            val ranked = withContext(Dispatchers.Default) {
                rankKeywordHits(trimmed, filtered, summary)
            }
            if (typedQueryText.trim() != trimmed) return@coroutineScope
            publishKeywordResults(keyword, ranked, force = forceWrite)
        }
    }

    suspend fun search(keyword: String) {
        runKeywordSearch(keyword, forceWrite = !_search.value.isSearchMode)
    }

    /**
     * 基于当前关键词执行一次 AI 搜索（不随搜索框内容实时变化，仅点击「执行」时调用）。
     * 端侧仅使用预向量化数据执行 KNN + 关键词 RRF 融合，不再在搜索期间做实时向量化。
     * 若 KNN 无结果则自动 fallback 到关键词匹配排序。
     */
    suspend fun runSemanticSearch(
        backfillScope: CoroutineScope? = null,
        onDeviceRunner: (suspend (block: suspend (taskId: String) -> Unit) -> Unit)? = null,
        onCloudRunner: (suspend (taskId: String, block: suspend () -> Unit) -> Unit)? = null,
        onPipelineReport: ((taskId: String, runningModeLabel: String, pipelineDescription: String) -> Unit)? = null,
        onSemanticSearchStarted: ((taskId: String, isCloud: Boolean) -> Unit)? = null,
        /** AI 搜索完成时回调结果 link 列表，用于写入推理任务历史以便「前往」查看。 */
        onAiSearchResultLinks: ((List<String>) -> Unit)? = null,
        isRefresh: Boolean = false,
        onRefreshEmptyResult: (() -> Unit)? = null
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SearchCoordinator.runSemanticSearch") {
        val searchTrimmed = typedQuery().trim()
        // 刷新时始终使用当前输入框搜索词，以便用户改词后点刷新带入最新词；未改词时点刷新即用同一词重新执行
        val keyword = searchTrimmed
        if (keyword.isBlank()) return
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
            onToast(AiCapability.SEMANTIC_SEARCH.disabledActionToast())
            return
        }
        val aiSearchEnabled = true
        if (!aiSearchEnabled) return
        val modelChoice = onDeviceLlmDataStore.modelChoiceSemanticSearch.first()
        val shouldUseOnDevice = modelChoice == ModelChoice.ALWAYS_ON_DEVICE ||
            (modelChoice == ModelChoice.ON_DEVICE_WHEN_OFFLINE && !isNetworkAvailable())
        val useCloudRunner = !shouldUseOnDevice
        val side = if (shouldUseOnDevice) "on_device" else "cloud"
        val flowId = UUID.randomUUID().toString().take(8)
        val overrideQuery = if (isRefresh) keyword else null
        Log.i(TAG_AI_SEMANTIC, "flow_start flowId=$flowId query=\"${keyword.take(80)}\" query_len=${keyword.length} side=$side modelChoice=$modelChoice isRefresh=$isRefresh")
        val tFlowStart = System.currentTimeMillis()
        _search.update { it.copy(aiSearchLoading = true) }
        try {
            when {
                shouldUseOnDevice && onDeviceRunner != null ->
                    onDeviceRunner { taskId -> runSemanticSearchCore(backfillScope, flowId, tFlowStart, overrideQuery = overrideQuery, isRefresh = isRefresh, onRefreshEmptyResult = onRefreshEmptyResult, onPipelineReport = { r, p -> onPipelineReport?.invoke(taskId, r, p) }, onAiSearchResultLinks = onAiSearchResultLinks) }
                useCloudRunner && onCloudRunner != null -> {
                    val taskId = UUID.randomUUID().toString()
                    Log.i(TAG_AI_SEMANTIC, "flow_cloud_task flowId=$flowId taskId=$taskId")
                    onSemanticSearchStarted?.invoke(taskId, true)
                    onCloudRunner(taskId) {
                        withInferenceContext(taskId) {
                            runSemanticSearchCore(
                                backfillScope, flowId, tFlowStart,
                                overrideQuery = overrideQuery, isRefresh = isRefresh, onRefreshEmptyResult = onRefreshEmptyResult,
                                onPipelineReport = { runLabel, pipelineDesc -> onPipelineReport?.invoke(taskId, runLabel, pipelineDesc) },
                                onAiSearchResultLinks = onAiSearchResultLinks,
                            )
                        }
                    }
                }
                else -> runSemanticSearchCore(backfillScope, flowId, tFlowStart, overrideQuery = overrideQuery, isRefresh = isRefresh, onRefreshEmptyResult = onRefreshEmptyResult, onAiSearchResultLinks = onAiSearchResultLinks)
            }
        } finally {
            val totalMs = System.currentTimeMillis() - tFlowStart
            Log.i(TAG_AI_SEMANTIC, "flow_end flowId=$flowId side=$side total_ms=$totalMs")
            _search.update { it.copy(aiSearchLoading = false) }
        }
    }

    /** 语义搜索核心：向量化、排序、写回 aiSearchResults。由 [runSemanticSearch] 在 runner 内或直接调用。完成时可选上报 [onPipelineReport] 用于任务卡片标签与历史「使用模型」。[isRefresh] 且新结果为空时不更新列表并调用 [onRefreshEmptyResult]。 */
    private suspend fun runSemanticSearchCore(
        backfillScope: CoroutineScope? = null,
        flowId: String? = null,
        flowStartMs: Long = 0L,
        overrideQuery: String? = null,
        isRefresh: Boolean = false,
        onRefreshEmptyResult: (() -> Unit)? = null,
        onPipelineReport: ((runningModeLabel: String, pipelineDescription: String) -> Unit)? = null,
        onAiSearchResultLinks: ((List<String>) -> Unit)? = null
    ) {
        Log.i(TAG_AI_SEMANTIC, "core_entering flowId=$flowId")
        val trimmed = overrideQuery ?: _search.value.searchQuery.trim()
        if (trimmed.isBlank()) {
            Log.i(TAG_AI_SEMANTIC, "core_early_exit flowId=$flowId reason=trimmed_blank")
            return
        }
        val rawResults = _search.value.searchResults
        val cached = feedRepo.getCachedOnly()
        val autoSummaryByLink = withContext(Dispatchers.IO) { favoriteAutoSummaryDataStore.getAll() }
        val translationMap = withContext(Dispatchers.IO) { feedRepo.getTranslationMap().takeIf { it.isNotEmpty() } }
        // 宽召回：rawResults 为空时用 searchInItems(当前 feed/cache) 补足，保证云/端候选集有与 query 相关的条目
        val wideKeywordResults = withContext(Dispatchers.Default) {
            val src = if (feedItems().isEmpty()) cached else feedItems()
            if (src.isEmpty()) emptyList() else feedRepo.searchInItems(src, trimmed, translationMap)
        }
        val rawKeywordResultsForAi = if (rawResults.isNotEmpty()) rawResults else wideKeywordResults
        // 必须与 KNN 可能命中的 id 并集一致：仅 rawResults+cached 会漏掉「仅在当前 feed / 宽召回里」的条目，mapNotNull 丢项后排序像乱序或与语义无关
        val feedItems = feedItems()
        val itemsForSearch = (rawResults + wideKeywordResults + cached + feedItems).distinctBy { it.link }
        val linkToItem = itemsForSearch.associateBy { it.link }
        // 标题命中加权与关键词兜底同步取归一化文字，正文部分先读进来。
        feedRepo.warmKeywordSearchText(itemsForSearch)
        val modelChoice = onDeviceLlmDataStore.modelChoiceSemanticSearch.first()
        val shouldUseOnDevice = modelChoice == ModelChoice.ALWAYS_ON_DEVICE ||
            (modelChoice == ModelChoice.ON_DEVICE_WHEN_OFFLINE && !isNetworkAvailable())
        val coreSide = if (shouldUseOnDevice) "on_device" else "cloud"
        val runningGeneration = inferenceCoordinatorReady() &&
            inferenceTaskCoordinator.queueState.value.runningTasks.any {
                !it.isBackgroundBatch &&
                    it.taskType != com.xmankevin.lightspot.data.llm.aisearch.AI_SEARCH_TASK_TYPE &&
                    !com.xmankevin.lightspot.data.llm.InferenceBackendLabels.isCloudLikeBackend(it.backend)
            }
        val storedVariant = try {
            onDeviceLlmDataStore.getAiSearchOnDeviceVariant()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG_AI_SEMANTIC, "phase=variant_read_failed flowId=$flowId", e)
            null
        }
        val variant = parseAiSearchOnDeviceVariant(storedVariant)
        val setting = resolveAiSearchSetting(modelChoice, variant, isNetworkAvailable())
        val dispatch = resolveAiSearchDispatch(runningGeneration, setting)
        val allowExpansion = allowsQueryExpansion(dispatch, setting)
        Log.i(TAG_AI_SEMANTIC, "core_start flowId=$flowId rawResults=${rawResults.size} wideRecall=${wideKeywordResults.size} itemsForSearch=${itemsForSearch.size} side=$coreSide dispatch=$dispatch allowExpansion=$allowExpansion")
        Log.i(TAG_AI_SEMANTIC, "core_compute_ai_links_start flowId=$flowId shouldUseOnDevice=$shouldUseOnDevice first_screen_timeout_ms=25000")
        val tOrder = System.currentTimeMillis()
        var expansionPipelineForReport: String? = null
        var expansionBackendForReport: String? = null
        var expansionParticipated = false
        val aiResult: Pair<List<String>, Boolean>? = try {
            if (shouldUseOnDevice) {
                withTimeoutOrNull(25_000) {
                    Log.i(TAG_AI_SEMANTIC, "core_entering_timeout_block flowId=$flowId timeout_ms=25000 first_screen_embed_only")
                    val tEmbed = System.currentTimeMillis()
                    val embeddingLoaded = llmTaskRouter.ensureEmbeddingLoaded(interactiveUserSearch = true)
                    val embedLoadMs = System.currentTimeMillis() - tEmbed
                    Log.i(TAG_AI_SEMANTIC, "phase=embed_load flowId=$flowId embed_load_ms=$embedLoadMs loaded=$embeddingLoaded")
                    if (!embeddingLoaded) {
                        throw OnDeviceEmbeddingSearchException.loadFailed()
                    }
                    coroutineContext.getInferenceTaskId()?.let { taskId ->
                        inferenceTaskCoordinator.recordStage(
                            taskId,
                            "embed_load_model",
                            "加载 Embedding 模型",
                            embedLoadMs.coerceAtLeast(1L),
                            status = if (embedLoadMs <= 5L) "skipped" else "ok",
                            detail = if (embedLoadMs <= 5L) "already_loaded" else null,
                        )
                    }
                    Log.i(TAG_AI_SEMANTIC, "phase=prevectorized_only flowId=$flowId")
                    computeAiOrderedLinks(
                        trimmed,
                        rawKeywordResults = rawKeywordResultsForAi,
                        linkToItem = linkToItem,
                        autoSummaryByLink = autoSummaryByLink,
                        flowId = flowId,
                        llmExpandedSynonyms = emptySet(),
                        retrievalQuery = trimmed,
                    )
                }
            } else {
                computeAiOrderedLinks(
                    trimmed,
                    rawKeywordResults = rawKeywordResultsForAi,
                    linkToItem = linkToItem,
                    autoSummaryByLink = autoSummaryByLink,
                    flowId = flowId,
                    retrievalQuery = trimmed,
                )
            }
        } catch (e: OnDeviceEmbeddingSearchException) {
            Log.w(TAG_AI_SEMANTIC, "phase=embed_failed flowId=$flowId kind=${e.kind} message=${e.message}")
            val (stageId, stageLabel) = when (e.kind) {
                OnDeviceEmbeddingSearchException.Kind.LOAD ->
                    "embed_load_failed" to "Embedding 加载失败"
                OnDeviceEmbeddingSearchException.Kind.ENCODE ->
                    "embed_encode_failed" to "Embedding 编码失败"
            }
            coroutineContext.getInferenceTaskId()?.let { taskId ->
                if (e.kind == OnDeviceEmbeddingSearchException.Kind.LOAD) {
                    inferenceTaskCoordinator.recordStage(
                        taskId = taskId,
                        stageId = stageId,
                        label = stageLabel,
                        durationMs = 0L,
                        status = "failed",
                        detail = e.message,
                    )
                }
            }
            _search.update { it.copy(aiSearchResults = emptyList(),
                        aiSearchQuery = trimmed,
                        aiSearchLoading = false,
                        aiSearchFallback = false,
                        aiSearchFailureMessage = e.message,) }
            return
        }
        var workingResult = aiResult
        if (allowExpansion && shouldUseOnDevice && workingResult != null) {
            val expansionTriple = try {
                aiRunners.semanticSearch.generateQueryExpansion(trimmed).getOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG_AI_SEMANTIC, "phase=query_expansion_failed flowId=$flowId", e)
                null
            }
            val terms = expansionTriple?.first ?: emptySet()
            expansionPipelineForReport = expansionTriple?.second
            expansionBackendForReport = expansionTriple?.third?.takeIf { it.isNotBlank() }
            Log.i(TAG_AI_SEMANTIC, "phase=query_expansion_after_first_screen flowId=$flowId llm_terms=${terms.size}")
            if (terms.isNotEmpty()) {
                expansionParticipated = true
                workingResult = computeAiOrderedLinks(
                    trimmed,
                    rawKeywordResults = rawKeywordResultsForAi,
                    linkToItem = linkToItem,
                    autoSummaryByLink = autoSummaryByLink,
                    flowId = flowId,
                    llmExpandedSynonyms = terms,
                    retrievalQuery = buildAiSearchRetrievalQuery(
                        trimmed,
                        searchRetrievalAnchorTerms(trimmed, terms),
                    ),
                )
            }
        }
        val aiIds = workingResult?.first
        val computeOrderMs = System.currentTimeMillis() - tOrder
        Log.i(TAG_AI_SEMANTIC, "core_compute_ai_links_done flowId=$flowId compute_ms=$computeOrderMs aiIds_null=${aiIds == null} aiIds_size=${aiIds?.size ?: -1}")
        val (aiOrdered, usedFallback) = when {
            aiIds == null && shouldUseOnDevice -> {
                Log.i(TAG_AI_SEMANTIC, "phase=on_device_timeout flowId=$flowId reason=timeout_ms=25000")
                val fallback = buildKeywordFallbackList(trimmed, rawKeywordResultsForAi, translationMap)
                fallback to true
            }
            aiIds != null && aiIds.isEmpty() && rawKeywordResultsForAi.isNotEmpty() -> {
                val fallback = buildKeywordFallbackList(trimmed, rawKeywordResultsForAi, translationMap)
                Log.i(TAG_AI_SEMANTIC, "phase=keyword_fallback flowId=$flowId fallback_count=${fallback.size}")
                fallback to true
            }
            else -> {
                val resolved = (aiIds ?: emptyList()).mapNotNull { linkToItem[it] }
                if (resolved.isEmpty() && rawKeywordResultsForAi.isNotEmpty()) {
                    val fb = buildKeywordFallbackList(trimmed, rawKeywordResultsForAi, translationMap)
                    Log.i(TAG_AI_SEMANTIC, "phase=link_resolve_fallback flowId=$flowId aiIds=${aiIds?.size ?: 0} resolved=0 fallback_count=${fb.size}")
                    fb to true
                } else {
                    resolved to false
                }
            }
        }
        Log.i(TAG_AI_SEMANTIC, "core_end flowId=$flowId compute_ordered_links_ms=$computeOrderMs result_count=${aiOrdered.size} top_ids=${(aiIds ?: emptyList()).take(5)} fallback=$usedFallback")
        if (isRefresh && aiOrdered.isEmpty()) {
            _search.update { it.copy(aiSearchLoading = false) }
            onRefreshEmptyResult?.invoke()
            return
        }
        val aiLowRelevance = !usedFallback && (workingResult?.second == true)
        val resultMode = resolveAiSearchResultMode(dispatch, usedFallback, expansionParticipated)
        val displayMaps = FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(
            store = feedRepo.feedDisplayCopySidecarStore(),
            items = aiOrdered,
            translations = _session.value.article.itemTranslations,
            perItemShowOriginal = _session.value.article.itemTitleShowOriginal,
            searchQuery = trimmed,
        )
        _search.update { it.copy(aiSearchResults = aiOrdered,
                    aiSearchQuery = trimmed,
                    aiSearchLoading = false,
                    aiSearchFallback = usedFallback,
                    aiSearchLowRelevance = aiLowRelevance,
                    aiSearchFailureMessage = null,
                    aiSearchResultMode = resultMode,) }
        onMergeDisplayCopy(displayMaps)
        onAiSearchResultLinks?.invoke(aiOrdered.map { it.link })
        when (coreSide) {
            "cloud" -> onPipelineReport?.invoke(
                "云端",
                CloudModelResolver.resolvePipelineLabel(
                    onDeviceLlmDataStore,
                    AiCapability.SEMANTIC_SEARCH,
                ),
            )
            "on_device" -> {
                val runModeLabel = withContext(Dispatchers.IO) {
                    pipelineLabelFromEmbeddingBackend(
                        expansionBackendForReport
                            ?: embeddingBackend().takeIf { it.isNotBlank() }
                            ?: lastLoadBackend(),
                    )
                }
                // 使用模型：Query 扩展阶段（Main / Main Lite）→ Embedding，与能力管理中的「AI 搜索」变体一致
                val expansionForDisplay = expansionPipelineForReport
                val pipelineDesc = when {
                    expansionForDisplay != null && expansionForDisplay.isNotBlank() ->
                        "$expansionForDisplay → Embedding"
                    else -> "Embedding"
                }
                onPipelineReport?.invoke(runModeLabel, pipelineDesc)
            }
            else -> { }
        }
    }

    /** 仅清空 AI 搜索结果与对应关键词，不退出搜索模式。用于用户点击「可重新使用 AI 搜索」的「执行」后先清空再执行新搜索。 */
    fun clearAiSearchResultsOnly() {
        _search.update { it.copy(aiSearchResults = emptyList(), aiSearchQuery = null, aiSearchFallback = false, aiSearchLowRelevance = false, aiSearchFailureMessage = null, aiSearchResultMode = null) }
    }

    /** 用历史任务的命中文章列表回填 AI 搜索结果，供横屏设置 TAB「查看更多」叠层直接复用（不重新跑检索）。 */
    fun showAiSearchResultsFromLinks(items: List<FeedItem>): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SearchCoordinator.showAiSearchResultsFromLinks") {
        val displayMaps = FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(
            store = feedRepo.feedDisplayCopySidecarStore(),
            items = items,
            translations = _session.value.article.itemTranslations,
            perItemShowOriginal = _session.value.article.itemTitleShowOriginal,
            searchQuery = _search.value.searchQuery,
        )
        _search.update { it.copy(aiSearchResults = items,
                    aiSearchLowRelevance = false,
                    aiSearchResultMode = com.xmankevin.lightspot.data.llm.aisearch.historyModeWithoutMarker(),) }
        onMergeDisplayCopy(displayMaps)
    }

    fun clearSearch(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SearchCoordinator.clearSearch") {
        typedQueryText = ""
        _highlightQuery.value = ""
        _search.update { it.copy(searchQuery = "",
                searchResults = emptyList(),
                aiSearchResults = emptyList(),
                aiSearchQuery = null,
                aiSearchLoading = false,
                aiSemanticSearchEnabled = true,
                isSearchMode = false,
                searchResultsSettled = true,
                aiSearchFallback = false,
                aiSearchLowRelevance = false,
                aiSearchFailureMessage = null,) }
    }

    suspend fun removeSearchHistory(keyword: String) {
        searchHistoryDataStore.remove(keyword)
    }

    /** 点历史关键词：一次精排写回。 */
    suspend fun applySearchHistoryKeyword(keyword: String) {
        runKeywordSearch(keyword, forceWrite = true)
    }
}
