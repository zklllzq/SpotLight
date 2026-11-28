package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.ArticlePresentationTab

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.FeatureFlags
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.rememberHomeSearchViewModel
import com.xmankevin.lightspot.ui.unified.DenseTagSubPageSlide
import com.xmankevin.lightspot.ui.unified.FluxGrowPage
import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import kotlinx.coroutines.launch

private val PortraitSettingsL2SlidePageIds = listOf(
    "cloud_llm",
    "deepseek",
    "ai_capability_settings",
    "rss",
    "more_settings",
    "debug_settings",
    "config_import_export",
    "podcast_personalization",
    "data_cleanup",
    "permission_check",
    "read_later",
    "watchlist",
    "question_box",
    "not_interested",
    "brief_builder",
    "reading_insights",
    "my_ai_profile",
)

/**
 * 竖屏设置 L2：进出场按页 FluxGrowPage（从被点的行长出），
 * 页面本体走 [SettingsL2PageStore]，与横屏右栏同一份实例。
 */
@Composable
fun PortraitSettingsL2Host(
    visible: Boolean,
    openSubPage: String?,
    callbacks: SettingsL2Callbacks,
    pages: SettingsL2PageStore,
    settingsChildStack: ChildPaneStackState,
    isDark: Boolean,
) {
    for (id in PortraitSettingsL2SlidePageIds) {
        key(id) {
            PortraitSettingsL2Slide(
                visible = portraitSettingsL2PageVisible(visible, openSubPage, id),
                covered = settingsChildStack.overlayRouteOrNull() != null,
                onBack = callbacks.onBack,
                anchorIdentity = "settings_l2:$id",
                fallbackAnchorKey = id,
            ) {
                pages.page(id)(callbacks, openSubPage, isDark)
            }
        }
    }
    val topicPageVisible = visible && openSubPage == "topic_classification"
    val topicSkipEnter = remember(topicPageVisible) {
        topicPageVisible &&
            RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION)
    }
    DenseTagSubPageSlide(
        visible = topicPageVisible,
        skipEnter = topicSkipEnter,
        modifier = Modifier.fillMaxSize(),
        onBack = callbacks.onBack,
        anchorIdentity = "settings_l2:topic_classification",
        fallbackAnchorKey = "topic_classification",
    ) {
        pages.page("topic_classification")(callbacks, openSubPage, isDark)
    }
    PortraitSettingsL2Slide(
        visible = visible &&
            (openSubPage == "inference_tasks" || openSubPage == "ai_search_result"),
        covered = settingsChildStack.overlayRouteOrNull() != null,
        onBack = callbacks.onBack,
        anchorIdentity = "settings_l2:inference_tasks",
        fallbackAnchorKey = "inference_tasks",
    ) {
        pages.page("inference_tasks")(callbacks, openSubPage, isDark)
    }
}

/**
 * 方案稿 `.a-lay`：从被点的设置行长成整屏，关页缩回那一行；栈顶时接左缘拖动跟手返回。
 * 被子栈 / 正文压住时的缩小压暗由外壳统一做（[com.xmankevin.lightspot.ui.adaptive.PortraitOverlayVisibility.shellCoverDepth]）。
 */
@Composable
private fun PortraitSettingsL2Slide(
    visible: Boolean,
    covered: Boolean,
    onBack: () -> Unit,
    anchorIdentity: String,
    fallbackAnchorKey: String,
    content: @Composable () -> Unit,
) {
    FluxGrowPage(
        visible = visible,
        backEnabled = !covered,
        onBack = onBack,
        revealsCoveredParent = true,
        anchorIdentity = anchorIdentity,
        fallbackAnchorKey = fallbackAnchorKey,
        content = content,
    )
}

private fun portraitSettingsL2PageVisible(
    hostVisible: Boolean,
    openSubPage: String?,
    id: String,
): Boolean {
    if (!hostVisible || openSubPage != id) return false
    return when (id) {
        "watchlist", "question_box", "brief_builder", "reading_insights" ->
            FeatureFlags.showResearchTools
        else -> true
    }
}

@Composable
fun rememberPortraitSettingsL2Callbacks(
    onBack: () -> Unit,
    onAiSearchBack: () -> Unit,
    setOpenSubPage: (String?) -> Unit,
    setReturnToSubPage: (String?) -> Unit,
    setAiSearchResultBackTarget: (String?) -> Unit,
    openSubPage: String?,
    viewModel: HomeViewModel,
    settingsChildStack: ChildPaneStackState,
    isDark: Boolean,
    onExpandPodcastFromInference: (String) -> Unit,
): SettingsL2Callbacks {
    val scope = rememberCoroutineScope()
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val homeSearch = rememberHomeSearchViewModel()
    return remember(
        onBack,
        onAiSearchBack,
        setOpenSubPage,
        setReturnToSubPage,
        setAiSearchResultBackTarget,
        openSubPage,
        viewModel,
        homeSearch,
        articleSession,
        settingsChildStack,
        isDark,
        onExpandPodcastFromInference,
    ) {
        SettingsL2Callbacks(
            onBack = onBack,
            onSetOpenSubPage = setOpenSubPage,
            onOpenArticleItem = { item, dark ->
                settingsChildStack.pushSettingsArticleItem(
                    openArticle = { articleSession.openArticleFromReadLater(item, dark) },
                    item = item,
                )
            },
            onOpenArticleLink = { link ->
                if (openSubPage == "inference_tasks" || openSubPage == "my_ai_profile") {
                    NavigationPerfBooster.onNavigationStart(articleContentTransition = true)
                }
                settingsChildStack.pushSettingsArticle(
                    link,
                    viewModel,
                    articleSession,
                    isDark,
                    beforeOpen = {
                        if (openSubPage == "inference_tasks") setReturnToSubPage("inference_tasks")
                    },
                )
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
                    setAiSearchResultBackTarget("inference_tasks")
                    val items = loadCachedFeedItemsByLinks(links, viewModel.getCachedFeedItemsOnly())
                    homeSearch.showAiSearchResultsFromLinks(items)
                    setOpenSubPage("ai_search_result")
                }
            },
            onNavigateToAiInsightScope = { },
            onNavigateToPodcast = onExpandPodcastFromInference,
            onRetryInterrupted = { viewModel.retryInterruptedTask(it) },
            onRetryFailedTranslation = { articleSession.retryFailedTranslationParts(it) },
            onAiSearchBack = onAiSearchBack,
            onAiSearchOpenArticle = { item: FeedItem ->
                settingsChildStack.pushSettingsArticleItem(
                    openArticle = {
                        articleSession.openArticle(
                            item,
                            isDark,
                            ArticlePresentationTab.SETTINGS,
                        )
                    },
                    item = item,
                    beforeOpen = {
                        if (openSubPage == "ai_search_result") setReturnToSubPage("ai_search_result")
                    },
                )
            },
        )
    }
}
