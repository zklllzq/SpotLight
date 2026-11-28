package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.articleCovering

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.xmankevin.lightspot.ui.unified.FluxGrowPage
import com.xmankevin.lightspot.ui.unified.fluxCovered
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.components.LocalPanelCoordinator
import com.xmankevin.lightspot.ui.screens.AiCapabilitySettingsScreen
import com.xmankevin.lightspot.ui.screens.AiSearchResultScreen
import com.xmankevin.lightspot.ui.screens.BriefBuilderScreen
import com.xmankevin.lightspot.ui.screens.CloudLlmSettingsScreen
import com.xmankevin.lightspot.ui.screens.ConfigImportExportScreen
import com.xmankevin.lightspot.debugpack.DebugSettingsPage
import com.xmankevin.lightspot.ui.screens.DataCleanupScreen
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.InferenceTaskListScreen
import com.xmankevin.lightspot.ui.screens.LlmSettingsScreen
import com.xmankevin.lightspot.ui.screens.MoreSettingsScreen
import com.xmankevin.lightspot.ui.screens.MyAiProfileScreen
import com.xmankevin.lightspot.ui.screens.NotInterestedScreen
import com.xmankevin.lightspot.ui.screens.PermissionCheckScreen
import com.xmankevin.lightspot.ui.screens.PodcastPersonalizationScreen
import com.xmankevin.lightspot.ui.screens.QuestionBoxScreen
import com.xmankevin.lightspot.ui.screens.ReadLaterScreen
import com.xmankevin.lightspot.ui.screens.ReadingInsightsScreen
import com.xmankevin.lightspot.ui.screens.RssSettingsScreen
import com.xmankevin.lightspot.ui.screens.TopicClassificationScreen
import com.xmankevin.lightspot.ui.screens.WatchlistScreen
import com.xmankevin.lightspot.ui.screens.rememberHomeSearchViewModel
import com.xmankevin.lightspot.ui.shell.SubPageRoute
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置 L2 子页共享内容表。横屏走 AdaptivePaneAnimatedContent，竖屏走 [PortraitSettingsL2Host]
 * 的进出场包装；页面本体只在本文件出现一次。
 */

internal suspend fun loadCachedFeedItemsByLinks(
    links: List<String>,
    cached: List<FeedItem>,
): List<FeedItem> {
    return withContext(Dispatchers.IO) {
        links.mapNotNull { link -> cached.find { it.link == link } }
    }
}

data class SettingsL2Callbacks(
    val onBack: () -> Unit,
    val onSetOpenSubPage: (String?) -> Unit,
    val onOpenArticleItem: (FeedItem, Boolean) -> Unit,
    val onOpenArticleLink: (String) -> Unit,
    val onImportSuccessDoBeforeFinish: suspend () -> Unit,
    val onRetryClassification: () -> Unit,
    val onRunIncrementalClassification: (List<String>) -> Unit,
    val onReclassifyAll: () -> Unit,
    val onRenameFavoriteTag: (String, String) -> Unit,
    val onOpenTaskDetail: (String) -> Unit,
    val onNavigateToAiSearchResult: (List<String>) -> Unit,
    val onNavigateToAiInsightScope: (List<String>) -> Unit,
    val onNavigateToPodcast: (String) -> Unit,
    val onRetryInterrupted: (com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor) -> Unit,
    val onRetryFailedTranslation: (String) -> Unit,
    val onAiSearchBack: () -> Unit,
    val onAiSearchOpenArticle: (FeedItem) -> Unit,
)

/**
 * 设置 L2 跨横竖屏共用实例（同 [com.xmankevin.lightspot.ui.HomeNewsL2Slots]）：每个子页一份可搬家内容，
 * 竖屏覆盖层与横屏右栏调用同一份，转屏时页面整体换宿主，不销毁重建。
 * 同一子页同一时刻只能出现在一个宿主里。
 */
@Stable
class SettingsL2PageStore internal constructor(
    private val create: (String) -> @Composable (SettingsL2Callbacks, String?, Boolean) -> Unit,
) {
    private val pages = HashMap<String, @Composable (SettingsL2Callbacks, String?, Boolean) -> Unit>()

    /** 参数依次为本宿主的回调、外层实际 openSubPage、是否深色。 */
    fun page(subPage: String): @Composable (SettingsL2Callbacks, String?, Boolean) -> Unit =
        pages.getOrPut(subPage) { create(subPage) }
}

@Composable
fun rememberSettingsL2PageStore(
    scrollStates: SettingsSubPageScrollStates,
    settingsChildStack: ChildPaneStackState,
    viewModel: HomeViewModel,
): SettingsL2PageStore {
    val stackRef by rememberUpdatedState(settingsChildStack)
    val viewModelRef by rememberUpdatedState(viewModel)
    return remember(scrollStates) {
        SettingsL2PageStore { subPage ->
            movableContentOf { callbacks: SettingsL2Callbacks, activeSubPage: String?, isDark: Boolean ->
                if (com.xmankevin.lightspot.BuildConfig.DEBUG) {
                    DisposableEffect(Unit) {
                        android.util.Log.d("RotationCost", "l2Mount $subPage")
                        onDispose { android.util.Log.d("RotationCost", "l2Dispose $subPage") }
                    }
                }
                SettingsL2Content(
                    subPage = subPage,
                    activeSubPage = activeSubPage,
                    callbacks = callbacks,
                    scrollStates = scrollStates,
                    settingsChildStack = stackRef,
                    viewModel = viewModelRef,
                    isDark = isDark,
                )
            }
        }
    }
}

@Composable
fun SettingsL2Content(
    subPage: String?,
    /** 外层实际 openSubPage（含 ai_search_result），用于推理任务内层叠层。 */
    activeSubPage: String?,
    callbacks: SettingsL2Callbacks,
    scrollStates: SettingsSubPageScrollStates,
    settingsChildStack: ChildPaneStackState,
    viewModel: HomeViewModel,
    isDark: Boolean,
) {
    val scroll = scrollStates
    val globalPanelController = LocalPanelCoordinator.current
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val sessionState by articleSession.session.collectAsStateWithLifecycle()
    if (subPage == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    // 搜索结果叠在推理列表上：底下这层始终是推理列表，搜索结果在下面自己再包一层。
    val listPage = if (SubPageRoute.fromId(subPage) == SubPageRoute.AiSearchResult) "inference_tasks" else subPage
    com.xmankevin.lightspot.ui.unified.EntryListScope("settings.$listPage") {
    when (SubPageRoute.fromId(subPage)) {
        SubPageRoute.CloudLlm -> {
            CloudLlmSettingsScreen(
                onBack = callbacks.onBack,
                scrollState = scroll.cloudLlm,
            )
        }
        SubPageRoute.Deepseek -> {
            LlmSettingsScreen(
                onBack = callbacks.onBack,
                scrollState = scroll.deepseek,
            )
        }
        SubPageRoute.AiCapabilitySettings -> {
            AiCapabilitySettingsScreen(
                onBack = callbacks.onBack,
                scrollState = scroll.aiCapability,
            )
        }
        SubPageRoute.Rss -> {
            RssSettingsScreen(
                onBack = callbacks.onBack,
                onRefreshRequest = {},
                listState = scroll.rss,
            )
        }
        SubPageRoute.MoreSettings -> {
            MoreSettingsScreen(
                onBack = callbacks.onBack,
                listState = scroll.moreSettings,
            )
        }
        SubPageRoute.DebugSettings -> {
            DebugSettingsPage(
                onBack = callbacks.onBack,
                listState = scroll.debugSettings,
                onHdrVerificationClick = { settingsChildStack.pushHdrVerification() },
                onLiveVerificationClick = { settingsChildStack.pushLiveVerification() },
                homeViewModel = viewModel,
            )
        }
        SubPageRoute.ConfigImportExport -> {
            ConfigImportExportScreen(
                onBack = callbacks.onBack,
                scrollState = scroll.configImportExport,
                onImportSuccessDoBeforeFinish = callbacks.onImportSuccessDoBeforeFinish,
            )
        }
        SubPageRoute.PodcastPersonalization -> {
            PodcastPersonalizationScreen(
                onBack = callbacks.onBack,
                scrollState = scroll.podcastPersonalization,
            )
        }
        SubPageRoute.DataCleanup -> {
            DataCleanupScreen(
                onBack = callbacks.onBack,
                scrollState = scroll.dataCleanup,
            )
        }
        SubPageRoute.PermissionCheck -> {
            PermissionCheckScreen(
                onBack = callbacks.onBack,
                scrollState = scroll.permissionCheck,
            )
        }
        SubPageRoute.ReadLater -> {
            ReadLaterScreen(
                onBack = callbacks.onBack,
                onOpenArticle = callbacks.onOpenArticleItem,
                isDark = isDark,
                onMarkNotInterested = { link, feedItem ->
                    viewModel.requestNotInterestedConfirm(
                        link = link,
                        source = com.xmankevin.lightspot.ui.screens.NotInterestedEntrySource.READ_LATER,
                        feedItem = feedItem,
                    )
                },
                deferListPlacementAnimation = sessionState.article.articleCovering() &&
                    sessionState.article.presentationTab ==
                    com.xmankevin.lightspot.data.article.ArticlePresentationTab.SETTINGS,
                listState = scroll.readLater,
                tagRowListState = scroll.readLaterCategoryRow,
            )
        }
        SubPageRoute.Watchlist -> {
            // v14810 优化6：未启用功能仅 debug 可达
            if (com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools) {
                WatchlistScreen(
                    onBack = callbacks.onBack,
                    listState = scroll.watchlist,
                )
            }
        }
        SubPageRoute.QuestionBox -> {
            if (com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools) {
                QuestionBoxScreen(
                    onBack = callbacks.onBack,
                    listState = scroll.questionBox,
                )
            }
        }
        SubPageRoute.NotInterested -> {
            NotInterestedScreen(
                onBack = callbacks.onBack,
                onOpenArticle = callbacks.onOpenArticleItem,
                isDark = isDark,
                listState = scroll.notInterested,
            )
        }
        SubPageRoute.BriefBuilder -> {
            if (com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools) {
                BriefBuilderScreen(
                    onBack = callbacks.onBack,
                    listState = scroll.briefBuilder,
                )
            }
        }
        SubPageRoute.ReadingInsights -> {
            if (com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools) {
                ReadingInsightsScreen(
                    onBack = callbacks.onBack,
                    listState = scroll.readingInsights,
                )
            }
        }
        SubPageRoute.MyAiProfile -> {
            MyAiProfileScreen(
                onBack = callbacks.onBack,
                onOpenArticle = callbacks.onOpenArticleLink,
                listState = scroll.myAiProfile,
            )
        }
        SubPageRoute.TopicClassification -> {
            TopicClassificationScreen(
                onBack = callbacks.onBack,
                onOpenArticle = callbacks.onOpenArticleLink,
                listState = scroll.topicClassification,
                tagRowListState = scroll.topicClassificationTopicRow,
            )
        }
        SubPageRoute.InferenceTasks, SubPageRoute.AiSearchResult -> {
            val inSearchResult = activeSubPage == "ai_search_result"
            val pad = LocalAdaptiveInfo.current?.canUseDoublePane == true
            Box(modifier = Modifier.fillMaxSize()) {
                // 搜索结果从「查看搜索结果」按钮长出、收回按钮；压着列表时列表与统一弹窗背后页面同一套缩小压暗。
                Box(Modifier.fillMaxSize().fluxCovered(covered = inSearchResult, pad = pad)) {
                    InferenceTaskListScreen(
                        listState = scroll.inferenceTasks,
                        onBack = callbacks.onBack,
                        onOpenTaskDetail = callbacks.onOpenTaskDetail,
                        coveredByUpperLayer = settingsChildStack.overlayRouteOrNull() != null,
                        onOpenArticleByLink = callbacks.onOpenArticleLink,
                        onNavigateToAiSearchResult = callbacks.onNavigateToAiSearchResult,
                        onNavigateToAiInsightScope = { links ->
                            NavigationPerfBooster.onNavigationStart()
                            globalPanelController.showAiInsightScope(
                                articleLinks = links,
                                onOpenArticle = { item ->
                                    callbacks.onAiSearchOpenArticle(item)
                                },
                                onCancel = {},
                            )
                        },
                        onNavigateToPodcast = { record ->
                            callbacks.onNavigateToPodcast(record.taskId)
                        },
                        onRetryInterrupted = callbacks.onRetryInterrupted,
                        onRetryFailedTranslation = callbacks.onRetryFailedTranslation,
                    )
                }
                FluxGrowPage(
                    visible = inSearchResult,
                    pad = pad,
                    backEnabled = inSearchResult && settingsChildStack.overlayRouteOrNull() == null,
                    onBack = callbacks.onAiSearchBack,
                    anchorIdentity = "settings_l2:ai_search_result",
                ) {
                    com.xmankevin.lightspot.ui.unified.EntryListScope("settings.ai_search_result") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(androidx.compose.material3.MaterialTheme.colorScheme.surface),
                    ) {
                        AiSearchResultScreen(
                            articleSession = articleSession,
                            homeFeedState = viewModel.feedState,
                            articlePodcastLinksState = viewModel.articlePodcastLinksState,
                            articleInsightsFlow = viewModel.articleInsightsAll,
                            coveredByUpperLayer = settingsChildStack.overlayRouteOrNull() != null,
                            onBack = callbacks.onAiSearchBack,
                            onOpenArticle = callbacks.onAiSearchOpenArticle,
                            listState = scroll.aiSearchResult,
                        )
                    }
                    }
                }
            }
        }
        // 空页面常驻在右栏子页下面（随上层缩小压暗），这里不再画第二份。
        else -> Box(Modifier.fillMaxSize())
    }
    }
}

/**
 * landscape 设置右栏用的默认 [SettingsL2Callbacks] 工厂。
 */
@Composable
fun rememberLandscapeSettingsL2Callbacks(
    setOpenSubPage: (String?) -> Unit,
    /** 从 AI 搜索结果返回推理列表：返回不清上一级滚动。 */
    returnToSubPage: (String?) -> Unit,
    viewModel: HomeViewModel,
    settingsChildStack: ChildPaneStackState,
    isDark: Boolean,
    podcastEntries: List<PodcastEntry>,
    onExpandPodcastFullScreen: (PodcastEntry, List<PodcastEntry>) -> Unit,
): SettingsL2Callbacks {
    val scope = rememberCoroutineScope()
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val homeSearch = rememberHomeSearchViewModel()
    return androidx.compose.runtime.remember(
        setOpenSubPage,
        returnToSubPage,
        viewModel,
        homeSearch,
        articleSession,
        settingsChildStack,
        isDark,
        podcastEntries,
        onExpandPodcastFullScreen,
    ) {
        SettingsL2Callbacks(
            onBack = { setOpenSubPage(null) },
            onSetOpenSubPage = setOpenSubPage,
            onOpenArticleItem = { item, dark ->
                NavigationPerfBooster.onNavigationStart(articleContentTransition = true)
                settingsChildStack.pushSettingsArticleItem(
                    openArticle = { articleSession.openArticleFromReadLater(item, dark) },
                    item = item,
                )
            },
            onOpenArticleLink = { link ->
                NavigationPerfBooster.onNavigationStart(articleContentTransition = true)
                settingsChildStack.pushSettingsArticle(link, viewModel, articleSession, isDark)
            },
            onImportSuccessDoBeforeFinish = { viewModel.loadFromCacheAfterImport() },
            onRetryClassification = { },
            onRunIncrementalClassification = { },
            onReclassifyAll = { },
            onRenameFavoriteTag = { _, _ -> },
            onOpenTaskDetail = { taskId ->
                NavigationPerfBooster.onNavigationStart()
                settingsChildStack.pushInferenceTaskDetail(taskId)
            },
            onNavigateToAiSearchResult = { links ->
                scope.launch {
                    val items = loadCachedFeedItemsByLinks(links, viewModel.getCachedFeedItemsOnly())
                    homeSearch.showAiSearchResultsFromLinks(items)
                    setOpenSubPage("ai_search_result")
                }
            },
            onNavigateToAiInsightScope = { },
            onNavigateToPodcast = { taskId ->
                val entry = podcastEntries.find { it.id == taskId }
                if (entry != null) {
                    settingsChildStack.openSettingsTabPodcastForCrossTabReconcile(
                        entry,
                        podcastEntries.sortedByDescending {
                            it.generatedAt ?: it.createdAt
                        },
                        onExpandPodcastFullScreen,
                        alsoExpandGlobally = true,
                    )
                }
            },
            onRetryInterrupted = { viewModel.retryInterruptedTask(it) },
            onRetryFailedTranslation = { articleSession.retryFailedTranslationParts(it) },
            onAiSearchBack = { returnToSubPage("inference_tasks") },
            onAiSearchOpenArticle = { item ->
                settingsChildStack.pushSettingsArticleItem(
                    openArticle = {
                        articleSession.openArticle(
                            item,
                            isDark,
                            ArticlePresentationTab.SETTINGS,
                        )
                    },
                    item = item,
                )
            },
        )
    }
}
