package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.article.ArticleDisplayCopySidecarStore
import com.xmankevin.lightspot.data.article.ArticleSessionCoordinator
import com.xmankevin.lightspot.data.article.ArticleSessionHost
import com.xmankevin.lightspot.data.article.TranslatedDisplayCopyResolver
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.article.ArticleHeavyContentGateMemory
import com.xmankevin.lightspot.data.article.ArticleTranslatedDisplayCopy
import kotlinx.coroutines.flow.update

/** Home 作为文章会话宿主：列表态读取、toast、资讯项替换、性能保护窗、重正文门控记忆。 */
internal fun HomeFeedViewModel.asArticleSessionHost(): ArticleSessionHost = object : ArticleSessionHost {
    override val favoriteLinks: Set<String> get() = _state.value.feed.favoriteLinks
    override val readLinks: Set<String> get() = _state.value.feed.readLinks
    override val feedItems: List<FeedItem> get() = _state.value.feed.items
    override fun formattedTitle(link: String): String? = _state.value.displayCopy.formattedTitles[link]
    override fun showToast(message: String?) {
        _state.update { it.copy(toastMessage = message) }
    }
    override fun replaceFeedItem(link: String, item: FeedItem) {
        _state.update { st ->
            st.copy(feed = st.feed.copy(items = st.feed.items.map { if (it.link == link) item else it }))
        }
    }
    override fun setUiPerformanceProtected(protected: Boolean) = deps.setUiPerformanceProtected(protected)
    override fun resetHeavyContentGateMemory() = ArticleHeavyContentGateMemory.reset()
}

internal object UiTranslatedDisplayCopyResolver : TranslatedDisplayCopyResolver {
    override suspend fun resolveForUi(
        link: String,
        translatedBody: String,
        originalBlocks: List<ArticleBlock>?,
        sidecarEntry: ArticleDisplayCopySidecarStore.StoredEntry?,
        persist: suspend (String, String) -> Unit,
    ): List<ArticleBlock> = ArticleTranslatedDisplayCopy.resolveForUi(link, translatedBody, originalBlocks, sidecarEntry, persist)
}

internal fun HomeFeedViewModel.createArticleHelper(): ArticleSessionCoordinator = ArticleSessionCoordinator(
    host = asArticleSessionHost(),
    translatedDisplayCopy = UiTranslatedDisplayCopyResolver,
    searchState = searchHelper.state,
    _session = articleSessionState,
    feedRepo = feedRepo,
    onDeviceTaskQueue = onDeviceTaskQueue,
    deepSeekDataStore = deepSeekDataStore,
    readLinksDataStore = readLinksDataStore,
    showOriginalDataStore = showOriginalDataStore,
    showOriginalTitleInListDataStore = showOriginalTitleInListDataStore,
    favoriteAutoSummaryDataStore = favoriteAutoSummaryDataStore,
    searchHistoryDataStore = searchHistoryDataStore,
    checkBalanceAndSync = ::checkBalanceAndSync,
    runSilentAutoSummaryIfNeeded = { link, bypassCooldown ->
        runSilentAutoSummaryIfNeeded(link, bypassCooldown = bypassCooldown)
    },
    isNetworkAvailable = { ArticleReloadNetworkGate.isAvailable(deps.process.appContext) },
    nativeArticleDataStore = deps.process.nativeArticleDataStore,
    articleDetailSnapshotRepository = deps.process.articleDetailSnapshotRepository,
    readLaterDataStore = deps.library.readLaterDataStore,
    articleContentEngine = deps.process.articleContentEngine,
    appScope = deps.process.appScope,
    appContext = deps.process.appContext,
    appendReadingFacts = { snapshot, links ->
        deps.insight.aiProfileReadingFactsWriter.appendOrAccumulateSession(snapshot, links)
    },
    setArticleOpenForPreVectorization = deps.process.setArticleOpenForPreVectorization,
    pdfRepository = deps.library.pdfArticleRepository,
    ioDispatcher = ioDispatcher,
    activePdfTranslation = translationHelper.pdf::activeJob,
)
