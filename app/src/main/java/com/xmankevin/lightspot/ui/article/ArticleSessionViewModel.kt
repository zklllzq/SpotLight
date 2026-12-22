package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.insight.store.QuestionBoxEntry
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.article.ArticleDisplayCopySidecarStore
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.article.ArticleWafUnlockCoordinator
import com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate
import com.xmankevin.lightspot.data.article.ArticleBlockCachePolicy
import com.xmankevin.lightspot.data.article.ArticleBodyReadabilityPolicy
import com.xmankevin.lightspot.data.article.readableCachedBody
import com.xmankevin.lightspot.data.article.resolveDisplayBlocksForUi
import com.xmankevin.lightspot.data.article.ArticleReloadUiMessages
import com.xmankevin.lightspot.data.article.SummaryOnlyArticlePolicy
import com.xmankevin.lightspot.data.article.routeUserOpenFullTextAttempt
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.OpenArticleIntent
import com.xmankevin.lightspot.data.article.abortArticleCloseJob
import com.xmankevin.lightspot.data.article.reloadCurrentArticle
import com.xmankevin.lightspot.data.article.replaceArticleWithItemFromCard
import com.xmankevin.lightspot.data.article.toggleTitleShowOriginalInList
import com.xmankevin.lightspot.ui.adaptive.shouldSnapFinalizeArticleOnPortraitTabLeave
import com.xmankevin.lightspot.ui.screens.ArticleSessionUiState
import com.xmankevin.lightspot.ui.screens.ArticleState
import com.xmankevin.lightspot.ui.screens.HomeUiState
import com.xmankevin.lightspot.ui.screens.TranslationState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import com.xmankevin.lightspot.ui.screens.HomeViewModelDependencies
import com.xmankevin.lightspot.data.article.ArticleSessionCoordinator
import com.xmankevin.lightspot.data.llm.translate.TranslationCoordinator
import com.xmankevin.lightspot.ui.shell.HomeArticleRestoreBridge
import com.xmankevin.lightspot.util.perf.PerfLog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter

/**
 * 文章会话：Activity 级 ViewModel（开/关/恢复/翻译）。
 * 助手仍写 [HomeUiState] 的过渡期由 [bindHome] 注入；禁止再由 Home 自行 `ArticleSessionViewModel(`。
 */
class ArticleSessionViewModel(
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val mutableSession = MutableStateFlow(ArticleSessionUiState())

    /** 协作方写会话的唯一口（不暴露 MutableStateFlow）。 */
    val sessionWriter: ArticleSessionStateWriter = object : ArticleSessionStateWriter {
        override val value: ArticleSessionUiState get() = mutableSession.value
        override fun update(transform: (ArticleSessionUiState) -> ArticleSessionUiState) = mutableSession.update(transform)
    }
    val session: StateFlow<ArticleSessionUiState> = mutableSession.asStateFlow()
    val article: StateFlow<ArticleState> = mutableSession
        .map { it.article }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ArticleState())
    /**
     * 只有「文章是否打开」变化才发出。没有订阅时不收集。
     * 稍后阅读 / 不感兴趣用它收回左滑，不把整份 [ArticleState] 订进列表组合。
     */
    val articlePresented: SharedFlow<Boolean> = article
        .map { it.selectedArticle != null }
        .distinctUntilChanged()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
    val translation: StateFlow<TranslationState> = mutableSession
        .map { it.translation }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, TranslationState())
    private val _pdfFavoriteSummary = MutableStateFlow<FavoriteAutoSummaryEntry?>(null)
    /** PDF 收藏浮卡的内容：只有从文件生成、且这篇仍在收藏里的摘要；否则为 null。 */
    val pdfFavoriteSummary: StateFlow<FavoriteAutoSummaryEntry?> = _pdfFavoriteSummary.asStateFlow()
    private lateinit var deps: HomeViewModelDependencies
    private lateinit var state: MutableStateFlow<HomeUiState>
    private lateinit var exceptionHandler: CoroutineExceptionHandler
    private lateinit var articleHelper: ArticleSessionCoordinator
    private val openFullTextJobs = LinkedHashMap<String, Job>()
    private lateinit var translationHelper: TranslationCoordinator
    private lateinit var feedRepo: FeedRepository
    private lateinit var withFavoriteGenerating: HomeUiState.() -> HomeUiState
    /**
     * 子栈文章 FeedItem 只驻内存；SavedStateHandle 只存 link（≤ [MaxPaneArticleLinks]），
     * 进程被杀后经 [FeedRepository.getCachedItemByLink] 懒恢复。禁止把含正文 HTML 的 FeedItem 整包写进 Bundle。
     */
    private val _paneArticleCache = MutableStateFlow<Map<String, FeedItem>>(emptyMap())
    val paneArticleCache: StateFlow<Map<String, FeedItem>> = _paneArticleCache.asStateFlow()
    private var pendingPaneLinks: List<String> = readPersistedPaneLinks()
    val persistedPaneLinks: List<String> get() = savedStateHandle.get<ArrayList<String>>(KEY_PANE_ARTICLE_LINKS).orEmpty()

    fun bindHome(
        deps: HomeViewModelDependencies,
        state: MutableStateFlow<HomeUiState>,
        exceptionHandler: CoroutineExceptionHandler,
        articleHelper: ArticleSessionCoordinator,
        translationHelper: TranslationCoordinator,
        feedRepo: FeedRepository,
        withFavoriteGenerating: HomeUiState.() -> HomeUiState,
    ) {
        this.deps = deps
        this.state = state
        this.exceptionHandler = exceptionHandler
        this.articleHelper = articleHelper
        this.translationHelper = translationHelper
        this.feedRepo = feedRepo
        this.withFavoriteGenerating = withFavoriteGenerating
        restoreOpenArticleIfNeeded()
        hydratePaneArticlesIfNeeded()
        observeWafUnlockForOpenArticle()
        observePdfFavoriteSummary()
    }

    private fun observePdfFavoriteSummary() {
        viewModelScope.launch(exceptionHandler) {
            combine(
                mutableSession.map { it.article.selectedArticle?.link to it.article.currentArticleAutoSummary },
                state.map { it.feed.favoriteLinks },
            ) { (link, entry), favorites -> entry?.takeIf { it.fromPdf && link != null && link in favorites } }
                .distinctUntilChanged()
                .collect { _pdfFavoriteSummary.value = it }
        }
    }

    private fun observeWafUnlockForOpenArticle() {
        viewModelScope.launch(exceptionHandler) {
            mutableSession
                .map { it.article.selectedArticle?.link }
                .distinctUntilChanged()
                .collectLatest { link ->
                    ArticleWafUnlockCoordinator.dismissPresentedPage(keepLink = link)
                    if (link.isNullOrBlank()) {
                        clearWafUnlockUi()
                        return@collectLatest
                    }
                    ArticleWafUnlockCoordinator.observe(link).collect { observed ->
                        applyObservedWafUnlock(link, observed)
                    }
                }
        }
    }

    private fun clearWafUnlockUi() {
        mutableSession.update { session ->
            if (!session.article.wafUnlockInProgress && session.article.wafUnlockDeadlineUptimeMs == null) {
                session
            } else {
                session.copy(
                    article = session.article.copy(
                        wafUnlockInProgress = false,
                        wafUnlockDeadlineUptimeMs = null,
                    ),
                )
            }
        }
    }

    private suspend fun applyObservedWafUnlock(
        link: String,
        observed: ArticleWafUnlockCoordinator.LinkState?,
    ) {
        if (mutableSession.value.article.selectedArticle?.link != link) return
        // 浏览器完成不等于可显示：读回正文、格式化与撤掉进行中标志必须一次发布。
        when (observed?.phase) {
            ArticleWafUnlockCoordinator.Phase.Succeeded -> {
                applyWafUnlockSucceeded(link)
                return
            }
            ArticleWafUnlockCoordinator.Phase.Failed -> {
                applyWafUnlockFailed(link, clientRender = observed.reason == ArticleWafUnlockCoordinator.Reason.ClientRender)
                return
            }
            else -> Unit
        }
        val inProgress = observed?.inProgress == true
        mutableSession.update { session ->
            if (session.article.selectedArticle?.link != link) return@update session
            session.copy(
                article = session.article.copy(
                    wafUnlockInProgress = inProgress,
                    wafUnlockDeadlineUptimeMs = observed?.deadlineUptimeMs,
                    // 结束后保留最后一次进行中的原因，空页淡出时文案不翻转。
                    wafUnlockClientRender = if (inProgress) {
                        observed.reason == ArticleWafUnlockCoordinator.Reason.ClientRender
                    } else {
                        session.article.wafUnlockClientRender
                    },
                ),
            )
        }
    }

    private suspend fun applyWafUnlockSucceeded(link: String) {
        val title = mutableSession.value.article.selectedArticle?.takeIf { it.link == link }?.title ?: return
        val loaded = com.xmankevin.lightspot.util.coroutines.runCatchingCancellable {
            readBrowserBody(link, title)
        }.onFailure { android.util.Log.w("ArticleWafUnlock", "read browser body failed", it) }.getOrNull()
        if (loaded != null) SummaryOnlyArticlePolicy.markFullTextResolved(link)
        mutableSession.update { session ->
            if (session.article.selectedArticle?.link != link) return@update session
            session.copy(article = session.article.copy(
                preloadedBlocks = loaded ?: session.article.preloadedBlocks,
                preloadedBlocksIsFullText = loaded != null || session.article.preloadedBlocksIsFullText,
                bodyLoadFailed = loaded == null && !ArticleWafUnlockCoordinator.presentingPage.value &&
                    ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(
                        session.article.preloadedBlocks.orEmpty(),
                        session.article.selectedArticle.title,
                    ),
                wafUnlockInProgress = false,
                wafUnlockDeadlineUptimeMs = null,
            ))
        }
        ArticleWafUnlockCoordinator.acknowledge(link)
    }

    private suspend fun readBrowserBody(link: String, title: String): List<ArticleBlock>? =
        withContext(Dispatchers.IO) {
            val entry = feedRepo.getArticleBlockCache(link)
            // 浏览器任务成功不代表缓存已换成正文，旧 RSS 预览不能当本轮渲染结果。
            val raw = entry?.takeIf { it.isFullTextVersion }
                ?.let { readableCachedBody(link, title, it.blockVersion, it.blockJson, fullText = true) }
                ?.first
                ?: return@withContext null
            val display = resolveDisplayBlocksForUi(feedRepo, link, raw) ?: raw
            display.takeIf { ArticleBodyReadabilityPolicy.hasContent(it, title) }
        }

    private fun applyWafUnlockFailed(link: String, clientRender: Boolean) {
        val sessionNow = mutableSession.value
        val shownBlocks = sessionNow.article.preloadedBlocks.orEmpty()
        val title = sessionNow.article.selectedArticle?.title
        // 用户已看见合格正文时：静默结束通道，禁止 tip 倒计时后再弹「未能取到正文」误伤 toast。
        val bodyAlreadyUsable = !ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(shownBlocks, title)
        if (!bodyAlreadyUsable) {
            val toast = if (clientRender) {
                ArticleReloadUiMessages.clientRenderUnavailableToast()
            } else {
                SummaryOnlyArticlePolicy.markBrowserResolutionFailed(link)
                ArticleReloadUiMessages.wafBlockedPartialToast()
            }
            state.update { it.copy(toastMessage = toast) }
        }
        mutableSession.update { session ->
            if (session.article.selectedArticle?.link != link) return@update session
            session.copy(
                article = session.article.copy(
                    bodyLoadFailed = !bodyAlreadyUsable,
                    wafUnlockInProgress = false,
                    wafUnlockClientRender = clientRender,
                    wafUnlockDeadlineUptimeMs = null,
                ),
            )
        }
        ArticleWafUnlockCoordinator.acknowledge(link)
    }

    private fun hydratePaneArticlesIfNeeded() {
        val links = pendingPaneLinks.filter { it !in _paneArticleCache.value }
        pendingPaneLinks = emptyList()
        if (links.isEmpty()) return
        viewModelScope.launch(Dispatchers.Main.immediate + exceptionHandler) {
            val restored = withContext(Dispatchers.IO) {
                links.mapNotNull { link ->
                    (state.value.feed.items.firstOrNull { it.link == link } ?: feedRepo.getCachedItemByLink(link))
                        ?.let { link to it }
                }
            }
            if (restored.isEmpty()) {
                persistPaneLinks(_paneArticleCache.value.keys)
                return@launch
            }
            _paneArticleCache.update { it + restored }
            persistPaneLinks(_paneArticleCache.value.keys)
        }
    }
    // —— ArticleScreen 数据切片：文章会话所有者提供，Screen 不再向 Home 要文章数据 ——
    suspend fun getArticleTagToTopicSnapshot(): Map<String, String> =
        deps.insight.topicClassificationDataStore.getTagToTopic()

    suspend fun getArticleCustomTopicsSnapshot(): Set<String> =
        deps.insight.topicClassificationDataStore.getCustomTopics()
    suspend fun getArticleInsight(link: String): ArticleInsight? = deps.insight.articleInsightDataStore.get(link)
    suspend fun getArticleInsightsBatch(links: Collection<String>): Map<String, ArticleInsight> =
        deps.insight.articleInsightDataStore.getBatch(links)

    suspend fun getArticleBlockCacheEntry(link: String): ArticleBlockCacheEntry? =
        feedRepo.getArticleBlockCache(link)

    suspend fun saveArticleBlockCacheEntry(link: String, entry: ArticleBlockCacheEntry) =
        feedRepo.saveArticleBlockCache(link, entry)

    suspend fun getArticleDisplayCopySidecarEntry(
        link: String,
    ): ArticleDisplayCopySidecarStore.StoredEntry? =
        feedRepo.getArticleDisplayCopySidecarEntry(link)

    suspend fun saveArticleTranslatedDisplayCopy(
        link: String,
        translatedBlockJson: String,
        rawTranslatedBodyFingerprint: String,
    ) = feedRepo.saveArticleTranslatedDisplayCopy(link, translatedBlockJson, rawTranslatedBodyFingerprint)

    suspend fun getCachedFeedItemByLink(link: String): FeedItem? = feedRepo.getCachedItemByLink(link)

    /** RSS 正文 HTML：资讯列表里的条目不带，按 link 从缓存取。 */
    suspend fun getFeedDescriptionHtml(item: FeedItem): String? = feedRepo.descriptionHtmlOf(item)

    suspend fun isNativeArticleEnabled(): Boolean = deps.process.nativeArticleDataStore.isNativeArticleEnabled()

    suspend fun upsertQuestionBoxEntry(entry: QuestionBoxEntry) = deps.insight.questionBoxDataStore.upsert(entry)

    suspend fun removeReadLink(link: String) = deps.library.readLinksDataStore.removeRead(link)

    suspend fun addOrUpdateReadLaterEntry(entry: ReadLaterEntry) = deps.library.readLaterDataStore.addOrUpdate(entry)

    fun snapshotRecentPreVecChunkSummary(windowMs: Long): SemanticSearchHelper.RecentPreVecChunkSummary =
        deps.llm.semanticSearchHelper.snapshotRecentPreVecChunkSummary(windowMs)

    /**
     * 补全文挂在 ViewModel 上，不挂在页面组合上。
     * 组合离开或正文重组会取消组合里的请求，爱范儿就会停在一两段预览，直到用户点重新加载。
     */
    fun ensureOpenFullText(link: String, title: String, currentBlocks: List<ArticleBlock>) {
        openFullTextJobs.values.removeAll { !it.isActive }
        if (link.isBlank() || link in openFullTextJobs) return
        openFullTextJobs[link] = viewModelScope.launch(exceptionHandler) {
            val (attempt, display) = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("Article.blocks.fullFetch") {
                val attempt = mergeAndPersistArticleFullTextIfBetter(link, title, currentBlocks)
                val display = attempt.outcome?.blocks?.takeIf { blocks ->
                    ArticleBodyReadabilityPolicy.hasContent(blocks, title)
                }?.let { blocks ->
                    resolveDisplayBlocksForUi(feedRepo, link, blocks)
                        ?.takeIf { ArticleBodyReadabilityPolicy.hasContent(it, title) }
                        ?: blocks
                }
                attempt to display
            }
            sessionWriter.update { st ->
                val article = st.article
                if (article.selectedArticle?.link != link || article.isArticleClosing || article.isArticleReloading) {
                    return@update st
                }
                if (display == null) {
                    return@update st.copy(
                        article = article.copy(
                            preloadedBlocksSettled = true,
                            bodyLoadFailed = article.bodyLoadFailed || attempt.fetchFailed,
                        ),
                    )
                }
                val showingLength = ArticleContentQualityGate.evaluate(article.preloadedBlocks.orEmpty(), title).textLength
                val fetchedLength = ArticleContentQualityGate.evaluate(display, title).textLength
                if (fetchedLength < showingLength) {
                    return@update st.copy(article = article.copy(preloadedBlocksSettled = true))
                }
                val complete = attempt.outcome?.isFullTextVersion == true ||
                    ArticleWafUnlockPolicy.isCompleteDisplayedBody(display, title)
                if (complete) SummaryOnlyArticlePolicy.markFullTextResolved(link)
                st.copy(
                    article = article.copy(
                        preloadedBlocks = display,
                        preloadedBlocksIsFullText = complete,
                        preloadedBlocksSettled = true,
                        bodyLoadFailed = false,
                    ),
                )
            }
        }
    }

    suspend fun mergeAndPersistArticleFullTextIfBetter(
        link: String,
        title: String,
        currentBlocks: List<ArticleBlock>,
    ): ArticleContentEngine.FullTextFetchAttempt {
        val attempt = deps.process.articleContentEngine.mergeAndPersistFullTextIfBetter(
            link, title, currentBlocks,
        )
        routeUserOpenFullTextAttempt(link, title, attempt, sessionWriter, visibleBlocks = { currentBlocks }) { kind ->
            articleHelper.openArticleFileBody(link, kind)
        }
        return attempt
    }

    fun persistOpenArticleState(link: String, presentationTab: Int) {
        savedStateHandle[ArticleSessionCoordinator.KEY_OPEN_ARTICLE_LINK] = link
        savedStateHandle[ArticleSessionCoordinator.KEY_OPEN_ARTICLE_PRESENTATION_TAB] = presentationTab
    }

    fun clearPersistedOpenArticleState() {
        savedStateHandle.remove<String>(ArticleSessionCoordinator.KEY_OPEN_ARTICLE_LINK)
        savedStateHandle.remove<Int>(ArticleSessionCoordinator.KEY_OPEN_ARTICLE_PRESENTATION_TAB)
    }

    fun rememberPaneArticle(item: FeedItem) {
        if (item.link.isBlank()) return
        val current = _paneArticleCache.value
        if (current[item.link] == item) return
        val next = (current - item.link + (item.link to item)).let { merged ->
            if (merged.size <= MaxPaneArticleLinks) merged
            else merged.entries.drop(merged.size - MaxPaneArticleLinks).associate { it.key to it.value }
        }
        _paneArticleCache.value = next
        persistPaneLinks(next.keys)
    }

    private fun readPersistedPaneLinks(): List<String> =
        savedStateHandle.get<ArrayList<String>>(KEY_PANE_ARTICLE_LINKS)
            .orEmpty()
            .filter { it.isNotBlank() }
            .distinct()
            .takeLast(MaxPaneArticleLinks)

    private fun persistPaneLinks(links: Collection<String>) {
        val trimmed = links.distinct().takeLast(MaxPaneArticleLinks)
        if (trimmed.isEmpty()) {
            savedStateHandle.remove<ArrayList<String>>(KEY_PANE_ARTICLE_LINKS)
        } else {
            savedStateHandle[KEY_PANE_ARTICLE_LINKS] = ArrayList(trimmed)
        }
    }

    fun restoreOpenArticleIfNeeded() {
        val link = ArticleSessionCoordinator.persistableLink(
            savedStateHandle.get<String>(ArticleSessionCoordinator.KEY_OPEN_ARTICLE_LINK).orEmpty(),
        ) ?: return
        val tab = savedStateHandle.get<Int>(ArticleSessionCoordinator.KEY_OPEN_ARTICLE_PRESENTATION_TAB)
            ?: ArticlePresentationTab.HOME
        viewModelScope.launch(Dispatchers.Main.immediate + exceptionHandler) {
            val item = state.value.feed.items.firstOrNull { it.link == link }
                ?: withContext(Dispatchers.IO) { feedRepo.getCachedItemByLink(link) }
            if (item == null) {
                clearPersistedOpenArticleState()
                HomeArticleRestoreBridge.notifyMiss(link)
                return@launch
            }
            openArticle(
                item,
                isDark = false,
                presentationTab = tab,
                intent = OpenArticleIntent.Restore,
            )
        }
    }

    fun openArticleByLink(
        link: String,
        isDark: Boolean,
        presentationTab: Int = ArticlePresentationTab.HOME,
        intent: OpenArticleIntent = OpenArticleIntent.User,
    ) {
        viewModelScope.launch(Dispatchers.Main.immediate + exceptionHandler) {
            var item = state.value.feed.items.find { it.link == link }
            if (item == null) {
                val cached = withContext(Dispatchers.IO) { feedRepo.getCachedOnly() }
                item = cached.find { it.link == link }
            }
            if (item != null) {
                openArticle(item, isDark, presentationTab, intent)
            }
        }
    }

    fun openArticle(
        item: FeedItem,
        isDark: Boolean,
        presentationTab: Int = ArticlePresentationTab.HOME,
        intent: OpenArticleIntent = OpenArticleIntent.User,
    ) {
        if (articleHelper.shouldBlockOpenArticle(item.link, intent)) {
            return
        }
        PerfLog.start("openArticle")
        PerfLog.mark("openArticle", "vmEnter tab=$presentationTab")
        persistOpenArticleState(item.link, presentationTab)
        articleHelper.abortArticleCloseJob()
        deps.process.setArticleOpenForPreVectorization(true)
        viewModelScope.launch(Dispatchers.Main.immediate + exceptionHandler) {
            articleHelper.openArticle(
                item = item,
                isDark = isDark,
                presentationTab = presentationTab,
                intent = intent,
                launchIO = { block -> viewModelScope.launch(Dispatchers.IO + exceptionHandler) { block() } },
                launchDefault = { block -> viewModelScope.launch(Dispatchers.Default + exceptionHandler) { block() } },
            )
            state.update { it.withFavoriteGenerating() }
            PerfLog.mark("openArticle", "vmNavigated")
        }
    }

    fun openArticleFromReadLater(
        item: FeedItem,
        isDark: Boolean,
        presentationTab: Int = ArticlePresentationTab.SETTINGS,
    ) {
        if (articleHelper.shouldBlockOpenArticle(item.link, OpenArticleIntent.User)) {
            return
        }
        PerfLog.start("openArticle")
        PerfLog.mark("openArticle", "vmEnter tab=$presentationTab readLater")
        persistOpenArticleState(item.link, presentationTab)
        articleHelper.abortArticleCloseJob()
        deps.process.setArticleOpenForPreVectorization(true)
        viewModelScope.launch(Dispatchers.Main.immediate + exceptionHandler) {
            val enriched = withContext(Dispatchers.IO) {
                feedRepo.enrichFeedItemFromSideCaches(item)
            }
            articleHelper.openArticle(
                item = enriched,
                isDark = isDark,
                presentationTab = presentationTab,
                intent = OpenArticleIntent.User,
                launchIO = { block -> viewModelScope.launch(Dispatchers.IO + exceptionHandler) { block() } },
                launchDefault = { block -> viewModelScope.launch(Dispatchers.Default + exceptionHandler) { block() } },
            )
            PerfLog.mark("openArticle", "vmNavigated")
        }
    }

    fun replaceArticleWithItemFromCard(link: String, isDark: Boolean) {
        articleHelper.replaceArticleWithItemFromCard(link, isDark) { item, dark -> openArticle(item, dark) }
    }

    fun closeArticle() {
        articleHelper.translationJob = translationHelper.translationJob
        articleHelper.closeArticle(
            launchClose = { block ->
                viewModelScope.launch(Dispatchers.Main.immediate + exceptionHandler) { block() }
            },
            onFinalize = { finalizeCloseArticle() },
        )
        translationHelper.translationJob = null
    }

    /** 正文所在页面收回播完。 */
    fun onArticleCloseAnimationFinished() {
        articleHelper.onCloseAnimationFinished()
    }

    fun finalizeCloseArticle() {
        val link = mutableSession.value.article.selectedArticle?.link
            ?: ArticleSessionCoordinator.persistableLink(
                savedStateHandle.get<String>(ArticleSessionCoordinator.KEY_OPEN_ARTICLE_LINK).orEmpty(),
            )
        articleHelper.abortArticleCloseJob()
        if (!link.isNullOrBlank()) {
            HomeArticleRestoreBridge.notifyDropArticleRoute(link)
        }
        articleHelper.finalizeCloseArticle()
        clearPersistedOpenArticleState()
    }

    fun snapFinalizeArticleOnPortraitTabLeave(previousTab: Int, targetTab: Int) {
        val article = mutableSession.value.article
        if (!shouldSnapFinalizeArticleOnPortraitTabLeave(
                useNavigationRail = false,
                previousTab = previousTab,
                targetTab = targetTab,
                presentationTab = article.presentationTab,
                hasArticleSession = article.selectedArticle != null || article.isArticleClosing,
            )
        ) {
            return
        }
        finalizeCloseArticle()
    }

    fun consumeNavigateToArticle() = articleHelper.consumeNavigateToArticle()
    fun commitStagedArticleBlocks(link: String) = articleHelper.commitStagedArticleBlocks(link)

    fun startStagedArticlePostOpenWork(link: String) {
        articleHelper.startStagedArticlePostOpenWork(link) { block ->
            viewModelScope.launch(Dispatchers.Default + exceptionHandler) { block() }
        }
    }

    fun setCachedArticleHtml(link: String, html: String) = articleHelper.setCachedArticleHtml(link, html)

    fun toggleTitleShowOriginalInList(link: String) {
        articleHelper.toggleTitleShowOriginalInList(link) { block ->
            viewModelScope.launch(Dispatchers.IO + exceptionHandler) { block() }
        }
    }

    fun reloadCurrentArticle() {
        articleHelper.reloadCurrentArticle(
            launchIO = { block -> viewModelScope.launch(Dispatchers.IO + exceptionHandler) { block() } },
        )
    }

    fun translatePdf(article: FeedItem) {
        translationHelper.pdf.action(deps.process.appScope, article.link, article.title)
    }

    fun onPdfTranslationOpenFailed(link: String, uri: String) {
        if (mutableSession.value.article.selectedArticle?.link != link) return
        mutableSession.update { session ->
            val pdf = session.article.fileBody as? com.xmankevin.lightspot.data.article.ArticleFileBody.PdfReady
            if (session.article.selectedArticle?.link != link || pdf?.translation?.uri != uri) return@update session
            session.copy(article = session.article.copy(fileBody = pdf.copy(
                translation = null, showTranslation = false, translationFailed = true,
            )))
        }
        state.update { it.copy(toastMessage = com.xmankevin.lightspot.data.llm.translate.PdfTranslationOpenError) }
    }

    fun translateArticle(
        link: String,
        title: String,
        bodyPlainText: String,
        bodyHtml: String? = null,
        retryFailedOnly: Boolean = false,
    ) {
        translationHelper.translationJob = deps.process.appScope.launch {
            translationHelper.translateArticle(link, title, bodyPlainText, bodyHtml, retryFailedOnly)
        }
    }

    /** 译 RSS 摘要：资讯列表条目不带正文 HTML，先按 link 补回再取原文。 */
    fun translateArticleFromFeed(article: FeedItem, source: (FeedItem) -> Pair<String, String>) {
        translationHelper.translationJob = deps.process.appScope.launch {
            val (bodyPlain, bodyHtml) = source(feedRepo.withDescriptionHtml(article))
            translationHelper.translateArticle(article.link, article.title, bodyPlain, bodyHtml, false)
        }
    }

    fun retryFailedTranslationParts(link: String) {
        viewModelScope.launch(exceptionHandler) {
            val items = withContext(Dispatchers.IO) { feedRepo.getCachedOnly() }
            val item = items.find { it.link == link }
            if (item == null) {
                state.update { it.copy(toastMessage = "此文章已清理，无法重试") }
                return@launch
            }
            val (bodyPlain, bodyHtml) = resolveTranslationSource(item)
            if (bodyPlain.isBlank()) {
                state.update { it.copy(toastMessage = "暂无可翻译的摘要或正文") }
                return@launch
            }
            translateArticle(link, item.title, bodyPlain, bodyHtml, retryFailedOnly = true)
        }
    }

    fun cancelTranslate() = translationHelper.cancelTranslate()
    fun setShowOriginal(show: Boolean) = translationHelper.setShowOriginal(show)

    private suspend fun resolveTranslationSource(listItem: FeedItem): Pair<String, String> {
        val item = feedRepo.withDescriptionHtml(listItem)
        val link = item.link
        val cachedEntry = withContext(Dispatchers.IO) { feedRepo.getArticleBlockCache(link) }
        val cachedBlocks =
            if (cachedEntry != null && ArticleBlockCachePolicy.isReadable(cachedEntry.blockVersion, cachedEntry.blockJson)) {
                com.xmankevin.lightspot.data.model.ArticleBlockJson.fromJson(cachedEntry.blockJson)
                    .takeIf { it.isNotEmpty() }
            } else {
                null
            }
        val resolvedBlocks = cachedBlocks?.let {
            com.xmankevin.lightspot.data.parser.ArticleContentNormalizer.resolveBlockMediaUrls(it, link)
        }
        val blockPlainLen =
            resolvedBlocks?.let {
                com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource.toPlainText(it).length
            } ?: 0
        val useBlocks = com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource.shouldPreferBlocksForTranslation(
            item,
            resolvedBlocks,
            blockPlainLen,
        )
        return if (useBlocks && resolvedBlocks != null) {
            val p = com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource.toPlainText(resolvedBlocks)
            val h = com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource.toHtml(resolvedBlocks)
            if (p.isNotBlank() && h.isNotBlank()) p to h else fallbackFeedTranslationSource(item)
        } else {
            fallbackFeedTranslationSource(item)
        }
    }

    private fun fallbackFeedTranslationSource(item: FeedItem): Pair<String, String> {
        val plain = item.description.ifBlank {
            item.descriptionHtml?.let { org.jsoup.Jsoup.parse(it).text() } ?: ""
        }
        val html = item.descriptionHtml?.takeIf { it.isNotBlank() }
            ?: "<p>${item.description.ifBlank { "暂无更多内容" }.replace("\n", "<br>")}</p>"
        return plain to html
    }

    companion object {
        const val KEY_OPEN_ARTICLE_LINK = ArticleSessionCoordinator.KEY_OPEN_ARTICLE_LINK
        const val KEY_OPEN_ARTICLE_PRESENTATION_TAB = ArticleSessionCoordinator.KEY_OPEN_ARTICLE_PRESENTATION_TAB
        const val KEY_PANE_ARTICLE_LINKS = "article_session_pane_links"
        const val MaxPaneArticleLinks = 8

        fun Factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return ArticleSessionViewModel(extras.createSavedStateHandle()) as T
            }
        }
    }
}
