package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.data.article.homePaneArticle
import com.xmankevin.lightspot.ui.unified.FluxGrowPage
import com.xmankevin.lightspot.ui.unified.FluxColumnSwitch
import com.xmankevin.lightspot.ui.unified.FluxPaneGroupLeaveCoordinator
import com.xmankevin.lightspot.ui.unified.fluxCovered
import com.xmankevin.lightspot.ui.unified.fluxPaneGroupMember
import com.xmankevin.lightspot.ui.unified.chrome.ProvideLayerBackdropFloatingChrome
import com.xmankevin.lightspot.ui.adaptive.clipToPaneHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import com.xmankevin.lightspot.ui.adaptive.rememberShellLazyScroll
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.AiSearchResultScreen
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import com.xmankevin.lightspot.ui.screens.TopicHeapArticlesScreen
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.shell.AppShellScrollKeys
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowNavigationGate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue

@Composable
internal fun rememberHomeNewsL2Slots(
    viewModel: HomeViewModel,
    scope: CoroutineScope,
    useNavigationRail: Boolean,
    showArticleOverlay: Boolean,
): HomeNewsL2Slots {
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val navVm: AppShellNavigationViewModel = viewModel()
    val useNavRailRef by rememberUpdatedState(useNavigationRail)
    val showArticleOverlayRef by rememberUpdatedState(showArticleOverlay)
    val navVmRef by rememberUpdatedState(navVm)
    val aiSearchContent = remember {
        movableContentOf {
            val useNavRail = useNavRailRef
            val navVm = navVmRef
            val sessionState by articleSession.session.collectAsStateWithLifecycle()
            val isDark = isSystemInDarkTheme()
            val selectedArticle = sessionState.article.homePaneArticle()
            val listState = rememberShellLazyScroll(AppShellScrollKeys.AI_SEARCH, navVm.scrollStore)
            com.xmankevin.lightspot.ui.unified.EntryListScope("home.ai_search") {
            AiSearchResultScreen(
                articleSession = articleSession,
                homeFeedState = viewModel.feedState,
                articlePodcastLinksState = viewModel.articlePodcastLinksState,
                articleInsightsFlow = viewModel.articleInsightsAll,
                onBack = { navVm.closeHomeNewsL2() },
                onOpenArticle = { item -> openNewsL2Article(item, isDark, articleSession, scope) },
                listState = listState,
                coveredByUpperLayer = if (useNavRail) selectedArticle != null else showArticleOverlayRef,
            )
            }
        }
    }
    val topicHeapContent = remember {
        movableContentOf { heapId: String ->
            val useNavRail = useNavRailRef
            val navVm = navVmRef
            val heapState by viewModel.state.collectAsStateWithLifecycle()
            val sessionState by articleSession.session.collectAsStateWithLifecycle()
            val isDark = isSystemInDarkTheme()
            val selectedArticle = sessionState.article.homePaneArticle()
            com.xmankevin.lightspot.ui.unified.EntryListScope("home.topic_heap.$heapId") {
            TopicHeapArticlesScreen(
                viewModel = viewModel,
                heapId = heapId,
                onBack = { navVm.closeHomeNewsL2() },
                onOpenArticle = { item, _ -> openNewsL2Article(item, isDark, articleSession, scope) },
                coveredByUpperLayer = if (useNavRail) selectedArticle != null else showArticleOverlayRef,
                splitPaneSelectedArticleLink = if (
                    useNavRail && !sessionState.article.selectionBorderReleased
                ) {
                    selectedArticle?.link
                } else {
                    null
                },
            )
            }
        }
    }
    return remember(aiSearchContent, topicHeapContent) {
        HomeNewsL2Slots(aiSearch = aiSearchContent, topicHeap = topicHeapContent)
    }
}
/** 首页查看更多 / 搜索结果层与首页文章层的身份，横竖屏宿主同名，转屏后收回同一张入口卡。 */
internal const val HOME_NEWS_L2_LAYER = "home_l2"
internal const val HOME_ARTICLE_LAYER = "home_article"

/** 资讯 L2 列表点开一篇：与首页同一套，在窗口里从被点的卡片长出。 */
private fun openNewsL2Article(
    item: com.xmankevin.lightspot.data.model.FeedItem,
    isDark: Boolean,
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
    scope: CoroutineScope,
) {
    NavigationPerfBooster.onNavigationStart(articleContentTransition = true)
    scope.launch {
        InteractiveChromeGlowNavigationGate.navigateCoveringGlow {
            articleSession.openArticle(item, isDark)
        }
    }
}

@Composable
internal fun PortraitHomeNewsL2Overlay(
    visible: Boolean,
    route: HomeNewsL2Route,
    slots: HomeNewsL2Slots,
    backEnabled: Boolean,
    onBack: () -> Unit,
) {
    var lastRoute by remember { mutableStateOf(route) }
    if (route !is HomeNewsL2Route.None) {
        lastRoute = route
    }
    val shown = if (route !is HomeNewsL2Route.None) route else lastRoute
    // 与设置 L2 同一套：从「查看更多」入口长出、收回入口，栈顶时接左缘拖动跟手返回。
    FluxGrowPage(
        visible = visible,
        backEnabled = backEnabled,
        onBack = onBack,
        revealsCoveredParent = true,
        anchorIdentity = HOME_NEWS_L2_LAYER,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            when (shown) {
                HomeNewsL2Route.AiSearch -> slots.aiSearch()
                is HomeNewsL2Route.TopicHeap -> slots.topicHeap(shown.heapId)
                HomeNewsL2Route.None -> Unit
            }
        }
    }
}

/**
 * 横屏资讯右栏的查看更多 / 搜索结果层：与设置子页同一个长出层，收回入口。
 * 本栏不裁水平方向，收回才能落到左栏的按钮上；内容自己收在栏内。
 * 分组页换分组页、换搜索结果页和正文换篇同一套行程；右栏整组换 L2 时随 [group] 离场或在位进来。
 */
@Composable
internal fun LandscapeHomeNewsL2PaneLayer(
    visible: Boolean,
    route: HomeNewsL2Route,
    slots: HomeNewsL2Slots,
    group: FluxPaneGroupLeaveCoordinator,
    coveredByArticle: Boolean,
    backEnabled: Boolean,
    floatingChromeActive: Boolean,
    onBack: () -> Unit,
) {
    FluxGrowPage(
        visible = visible,
        modifier = Modifier
            .fluxPaneGroupMember(group, HOME_NEWS_L2_LAYER, visible)
            .fluxCovered(covered = coveredByArticle, pad = true),
        pad = true,
        backEnabled = backEnabled,
        onBack = onBack,
        anchorIdentity = HOME_NEWS_L2_LAYER,
        enterByTravel = group.isIncoming(HOME_NEWS_L2_LAYER),
    ) {
        ProvideLayerBackdropFloatingChrome(active = floatingChromeActive) {
            FluxColumnSwitch(
                targetState = route,
                contentKey = ::homeNewsL2EntryKey,
                modifier = Modifier
                    .fillMaxSize()
                    .clipToPaneHorizontally(),
                group = group,
            ) { shown ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    when (shown) {
                        HomeNewsL2Route.AiSearch -> slots.aiSearch()
                        is HomeNewsL2Route.TopicHeap -> slots.topicHeap(shown.heapId)
                        HomeNewsL2Route.None -> Unit
                    }
                }
            }
        }
    }
}

/** Home / Podcast / Settings 三 Tab 滑动层。 */
