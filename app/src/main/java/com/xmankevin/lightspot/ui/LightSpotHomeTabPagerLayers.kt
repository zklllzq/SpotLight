package com.xmankevin.lightspot.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import com.xmankevin.lightspot.ui.unified.ParentChildDividerGlowHost
import com.xmankevin.lightspot.ui.unified.fluxColumnPose
import com.xmankevin.lightspot.ui.unified.fluxPadChildTravel
import com.xmankevin.lightspot.ui.screens.measureCostProbe
import androidx.compose.ui.draw.clip
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.homePaneArticle
import com.xmankevin.lightspot.data.article.ownerTabOrHome
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackOverlay
import com.xmankevin.lightspot.ui.screens.PodcastFullScreenSlideLayer
import com.xmankevin.lightspot.ui.adaptive.popWithSideEffects
import com.xmankevin.lightspot.ui.adaptive.overlayRouteOrNull
import com.xmankevin.lightspot.ui.adaptive.ChildPaneRoute
import com.xmankevin.lightspot.cli.LocalCliHitLive
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.ArticlePaneHost
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackState
import com.xmankevin.lightspot.ui.adaptive.rememberAdaptivePaneWidthHolder
import com.xmankevin.lightspot.ui.adaptive.adaptiveListPaneWidth
import com.xmankevin.lightspot.ui.adaptive.adaptiveRightPaneWidth
import com.xmankevin.lightspot.ui.adaptive.clipToPaneHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.fluxCovered
import com.xmankevin.lightspot.ui.unified.reportEntryListViewport
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.podcast.PlaybackState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.xmankevin.lightspot.ui.screens.HomeScreen
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.rememberHomeSearchViewModel
import com.xmankevin.lightspot.ui.screens.PodcastScreen
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import com.xmankevin.lightspot.ui.screens.SettingsScreen
import com.xmankevin.lightspot.ui.screens.AiSearchResultScreen
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import com.xmankevin.lightspot.ui.unified.chrome.LandscapePaneUnderDetailHost
import com.xmankevin.lightspot.ui.unified.chrome.LandscapeSplitHomeListHost
import com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive
import com.xmankevin.lightspot.ui.unified.chrome.LocalLayerBackdropFloatingChromeActive
import com.xmankevin.lightspot.ui.unified.chrome.ProvideLayerBackdropFloatingChrome
import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
import com.xmankevin.lightspot.ui.unified.chrome.rememberListUnderOverlayHold
import com.xmankevin.lightspot.data.podcast.resolvePodcastArtworkUri
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import kotlinx.coroutines.CoroutineScope
import com.xmankevin.lightspot.cli.CliHost
import com.xmankevin.lightspot.ui.adaptive.AdaptiveLayoutTokens
import com.xmankevin.lightspot.ui.adaptive.ChildPaneScrollStates
import com.xmankevin.lightspot.ui.adaptive.SettingsL2PageStore
import com.xmankevin.lightspot.ui.adaptive.SettingsSubPageScrollStates
import com.xmankevin.lightspot.ui.adaptive.rememberPaneArticleListState
import com.xmankevin.lightspot.ui.article.rememberArticleHeavyContentReady
import com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel
import com.xmankevin.lightspot.ui.unified.EntryAnchorStore
import com.xmankevin.lightspot.ui.unified.FluxColumnLamp
import com.xmankevin.lightspot.ui.unified.FluxColumnSwitch
import com.xmankevin.lightspot.ui.unified.FluxPaneGroupLeaveHost
import com.xmankevin.lightspot.ui.unified.fluxPaneGroupMember
import com.xmankevin.lightspot.ui.screens.PODCAST_FULL_LAYER
import com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore
import com.xmankevin.lightspot.ui.unified.FluxGrowPage
import com.xmankevin.lightspot.ui.unified.FluxLampKind
import com.xmankevin.lightspot.ui.unified.LocalEntryListId
import com.xmankevin.lightspot.ui.unified.LocalFluxColumnTraveling
import com.xmankevin.lightspot.ui.unified.UnifiedPageBackHandler
import com.xmankevin.lightspot.ui.unified.bottomToolbarPortraitListBottomInset

/**
 * 资讯 L2（AI 搜索全量 / 专题列表）跨横竖屏共用实例：竖屏在 Scaffold 外盖住底栏，横屏在右栏。
 */
internal class HomeNewsL2Slots(
    val aiSearch: @Composable () -> Unit,
    val topicHeap: @Composable (heapId: String) -> Unit,
)

@Composable
internal fun LightSpotHomeTabPagerLayers(
    modifier: Modifier,
    selectedTab: Int,
    onSelectedTabChange: (Int) -> Unit,
    showArticleOverlay: Boolean,
    viewModel: HomeViewModel,
    homeListState: LazyListState,
    homePaneArticleListState: LazyListState,
    settingsSubPageScrollStates: SettingsSubPageScrollStates,
    podcastTabListState: LazyListState,
    settingsChildPaneScrollStates: ChildPaneScrollStates,
    podcastChildPaneScrollStates: ChildPaneScrollStates,
    backToTopScrollInProgressState: MutableState<Boolean>,
    listBottomPadding: Dp,
    navBarBottom: Dp,
    podcastViewModel: PodcastViewModel,
    playbackState: PlaybackState,
    podcastUiState: PodcastViewModel.PodcastUiState,
    podcastArticleMeta: Map<String, Pair<String, String>>,
    scope: CoroutineScope,
    context: Context,
    openSubPage: String?,
    setOpenSubPage: (String?) -> Unit,
    onOpenAiSearchFromHome: () -> Unit,
    settingsChildStack: ChildPaneStackState,
    podcastChildStack: ChildPaneStackState,
    expandedPodcastSourceTab: Int,
    expandedPodcastEntry: PodcastEntry?,
    onCollapsePodcast: () -> Unit,
    onExpandPodcastFullScreen: (PodcastEntry, List<PodcastEntry>) -> Unit,
    onAdoptPlayingPodcastForPodcastTab: (PodcastEntry) -> Unit,
    playPodcastWithProgress: (
        PodcastEntry,
        java.io.File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    homeNewsL2Slots: HomeNewsL2Slots,
    settingsL2Pages: SettingsL2PageStore,
) {
    val articleSession = rememberArticleSessionViewModel()
    val orientation = androidx.compose.ui.platform.LocalConfiguration.current.orientation
    FluxGrowOriginStore.onOrientation(orientation)
    EntryAnchorStore.onOrientation(orientation)
    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        val tabColumns = rememberHomeTabColumns(selectedTab)
        val tabJump = tabColumns.span
        val leavingTab = tabColumns.leaving
        val homeOffset by tabColumns.home
        val podcastOffset by tabColumns.podcast
        val settingsOffset by tabColumns.settings
        val adaptiveInfo = LocalAdaptiveInfo.current
        val useNavigationRail = adaptiveInfo?.canUseDoublePane == true
        // 设置 TAB 父级列表滚动态：横竖屏两处 SettingsScreen call site 复用同一实例，旋转不回顶（问题3）。
        // 必须在无条件位置 remember（不得放进 if(useNavigationRail)/if(composeSettingsTabLayer) 分支，否则分支切换丢状态）。
        val settingsParentListState = rememberLazyListState()
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = adaptiveInfo?.widthSizeClass == androidx.compose.material3.windowsizeclass.WindowWidthSizeClass.Expanded
            val widthPx = constraints.maxWidth.toFloat()
            val parentMaxWidthPx = constraints.maxWidth
            val maxAvailableWidth = maxWidth
            val paneMinWidth = AdaptiveLayoutTokens.AdaptiveListPaneMinWidth
            val paneMaxWidth = (maxAvailableWidth / 2).coerceAtLeast(300.dp)
            val paneWidthHolder = rememberAdaptivePaneWidthHolder(
                defaultWidth = if (isExpanded) 420.dp else 380.dp,
                maxPaneWidth = paneMaxWidth,
            )
            val sharedLeftPaneWidthDp = paneWidthHolder.widthDp
            val leftPaneSplitPx = if (useNavigationRail) {
                with(LocalDensity.current) { sharedLeftPaneWidthDp.roundToPx() }
            } else {
                0
            }
            var splitPaneRowOriginByTab = remember { mutableStateMapOf<Int, Int>() }
            val splitPaneRowOriginWindowX = splitPaneRowOriginByTab[selectedTab] ?: 0
            ProvideHomeTabPagerLocals(
                leftPaneSplitPx = leftPaneSplitPx,
                splitPaneRowOriginWindowX = splitPaneRowOriginWindowX,
            ) {
            // 设置 L2 变更检测：真相是 AppShellNavigationViewModel.subPage（[openSubPage] 即其 id）；
            // 这里只记「上一次已处理的值」做 diff，初值取当前值，进程恢复 / 重挂后不会把已恢复的子栈误判成换页清掉。
            HomeTabReconcileEffects(
                useNavigationRail = useNavigationRail,
                selectedTab = selectedTab,
                openSubPage = openSubPage,
                viewModel = viewModel,
                articleSession = articleSession,
                settingsChildStack = settingsChildStack,
                podcastChildStack = podcastChildStack,
                expandedPodcastEntry = expandedPodcastEntry,
                expandedPodcastSourceTab = expandedPodcastSourceTab,
                playbackState = playbackState,
                podcastUiState = podcastUiState,
                onCollapsePodcast = onCollapsePodcast,
                onAdoptPlayingPodcastForPodcastTab = onAdoptPlayingPodcastForPodcastTab,
                setOpenSubPage = setOpenSubPage,
            )

            val sessionStateSync by articleSession.session.collectAsStateWithLifecycle()
            val articlePresentationTab = sessionStateSync.article.ownerTabOrHome()
            val portraitArticleCoveringTabs =
                (showArticleOverlay || sessionStateSync.article.isArticleClosing) &&
                    !useNavigationRail &&
                    articlePresentationTab == selectedTab
            val portraitArticleOccludingTabs = rememberListUnderOverlayHold(portraitArticleCoveringTabs)
            val tabsHiddenUnderFullPage = rememberTabLayersHiddenUnderFullPage(portraitArticleOccludingTabs)
            var homeTabKeepAlive by remember { mutableStateOf(true) }
            var podcastTabKeepAlive by remember { mutableStateOf(false) }
            var settingsTabKeepAlive by remember { mutableStateOf(false) }
            HomeTabSettingsIdleKeepAlive(
                selectedTab = selectedTab,
                settingsTabKeepAlive = settingsTabKeepAlive,
                onKeepAlive = { settingsTabKeepAlive = true },
            )
            SideEffect {
                // 资讯/播客/设置：访问过后 sticky 保留实例。离屏 settle 后靠 shouldDrawKeptTabLayer
                // 跳过绘制，避免 homeSnapshotLayer 录隐藏 Feed，也避免切回资讯整棵重挂。
                if (shouldMarkHomeTabLayerKeepAlive(selectedTab == 0, homeOffset)) {
                    homeTabKeepAlive = true
                }
                if (shouldMarkHomeTabLayerKeepAlive(selectedTab == 1, podcastOffset)) {
                    podcastTabKeepAlive = true
                }
                if (shouldMarkHomeTabLayerKeepAlive(selectedTab == 2, settingsOffset)) {
                    settingsTabKeepAlive = true
                }
            }
            val composeHomeTabLayer = shouldComposeHomeTabLayer(
                isSelected = selectedTab == 0,
                keepAlive = homeTabKeepAlive,
                occluded = portraitArticleOccludingTabs,
            )
            val composePodcastTabLayer = shouldComposeHomeTabLayer(
                isSelected = selectedTab == 1,
                keepAlive = podcastTabKeepAlive,
                occluded = portraitArticleOccludingTabs,
            )
            val composeSettingsTabLayer = shouldComposeHomeTabLayer(
                isSelected = selectedTab == 2,
                keepAlive = settingsTabKeepAlive,
                occluded = portraitArticleOccludingTabs,
            )
            val homeTabNeedsSlideLayer = useNavigationRail || selectedTab != 0 || homeOffset != 0f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (selectedTab == 0) 3f else 1f)
                    .then(
                        if (homeTabNeedsSlideLayer && !useNavigationRail) {
                            Modifier.fluxColumnPose(
                                homeOffset,
                                vertical = false,
                                span = tabJump.floatValue,
                                shown = selectedTab == 0 || leavingTab.intValue == 0,
                                fade = tabColumns.homeTabFade,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .drawWithContent {
                        val homeLeaving = tabColumns.leavingVisible(0)
                        if ((shouldDrawKeptTabLayer(selectedTab == 0, homeOffset) || homeLeaving) && !tabsHiddenUnderFullPage()) {
                            drawContent()
                        }
                    }
                    .then(
                        if (selectedTab != 0) {
                            Modifier.pointerInput(Unit) {
                                awaitPointerEventScope { while (true) { awaitPointerEvent() } }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                CompositionLocalProvider(
                    LocalPaneActive provides (selectedTab == 0),
                    LocalCliHitLive provides rememberTabLayerHitLive(
                        isSelected = selectedTab == 0,
                        offset = { tabColumns.home.value },
                        leavingVisible = { tabColumns.leavingVisible(0) },
                    ),
                ) {
                // 资讯 L2（AI 搜索全量 / 专题列表）：横竖屏共享开关。横屏在子级 pane 内滑入/滑出，竖屏整页滑入/滑出。
                val navVm: AppShellNavigationViewModel = viewModel()
                val homeNewsL2 by navVm.homeNewsL2.collectAsStateWithLifecycle()
                val homeNewsL2Visible = homeNewsL2 !is HomeNewsL2Route.None
                var lastHomeNewsL2 by remember { mutableStateOf<HomeNewsL2Route>(HomeNewsL2Route.None) }
                if (homeNewsL2 !is HomeNewsL2Route.None) {
                    lastHomeNewsL2 = homeNewsL2
                }
                val homeNewsL2Content = if (homeNewsL2 !is HomeNewsL2Route.None) homeNewsL2 else lastHomeNewsL2
                // 返回顺序：文章 → 收起资讯 L2 → 退出搜索 → feed。
                // 收起 L2 由子页内部 BackHandler 负责（文章盖在其上时经 backHandlerEnabled 让位）；
                // 退出搜索由 HomeScreen 负责（文章盖在其上时经 searchCoveredByUpperLayer 让位）。
                val homeSearch = rememberHomeSearchViewModel()
                val homeSearchStateForAi by homeSearch.state.collectAsStateWithLifecycle()
                LaunchedEffect(homeSearchStateForAi.isSearchMode, homeNewsL2) {
                    if (!homeSearchStateForAi.isSearchMode && homeNewsL2 is HomeNewsL2Route.AiSearch) {
                        navVm.closeHomeNewsL2()
                    }
                }
                // 跨横竖屏保留 HomeScreen 实例：movableContentOf 让 HomeScreen 在 if(useNavigationRail)
                // 两分支间移动而非销毁重建，顶栏玻璃底板/Haze/topBarHeight state 跨旋转保留，
                // 消除旋转期间顶栏底板异常 + 内容闪上移。NavigationRail/TabBar/父子级结构不动。
                val useNavRailRef by rememberUpdatedState(useNavigationRail)
                val showArticleOverlayRef by rememberUpdatedState(showArticleOverlay)
                val selectedTabRef by rememberUpdatedState(selectedTab)
                val listBottomPaddingRef by rememberUpdatedState(listBottomPadding)
                val onSelectedTabChangeRef by rememberUpdatedState(onSelectedTabChange)
                val homePaneContext = rememberHomePaneGroupCoordinator(
                    podcastExpandedHere = expandedPodcastEntry != null && expandedPodcastSourceTab == 0,
                    collapsePodcast = onCollapsePodcast,
                )
                val homePaneGroup = homePaneContext.group
                val homeContent = remember {
                    movableContentOf {
                        val useNavRail = useNavRailRef
                        val homeUiState by viewModel.state.collectAsStateWithLifecycle()
                        val sessionState by articleSession.session.collectAsStateWithLifecycle()
                        val selectedArticle = sessionState.article.homePaneArticle()
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalEntryListId provides
                                EntryAnchorStore.LIST_HOME,
                        ) {
                        HomeScreen(
                            viewModel = viewModel,
                            listState = homeListState,
                            onOpenArticle = { item, isDark ->
                                openHomeArticleFromList(
                                    item, isDark, useNavRailRef,
                                    navVm, articleSession, scope, homePaneContext,
                                )
                            },
                            onOpenPodcastTab = {
                                onSelectedTabChangeRef(1)
                            },
                            onNavigateToArticle = {},
                            listContentPaddingBottom = listBottomPaddingRef,
                            onShowToolbar = null,
                            onBackToTopScrollInProgressChange = { inProgress ->
                                backToTopScrollInProgressState.value = inProgress
                            },
                            onToolbarScrollDelta = null,
                            showFavoriteToast = if (useNavRail) false else !showArticleOverlayRef,
                            showFavoriteSummaryToasts = if (useNavRail) false else !showArticleOverlayRef,
                            onOpenAiSearchResult = {
                                openHomeNewsL2ClosingArticle(
                                    HomeNewsL2Route.AiSearch, useNavRail, selectedArticle != null, navVm, articleSession, homePaneContext,
                                )
                            },
                            onOpenTopicHeap = { heapId ->
                                openHomeNewsL2ClosingArticle(
                                    HomeNewsL2Route.TopicHeap(heapId), useNavRail, selectedArticle != null, navVm, articleSession, homePaneContext,
                                )
                            },
                            searchCoveredByUpperLayer = showArticleOverlayRef,
                            splitPaneSelectedArticleLink = if (
                                useNavRail && !sessionState.article.selectionBorderReleased
                            ) {
                                selectedArticle?.link
                            } else {
                                null
                            },
                            blendTopBarWithNavigationRail = useNavRail,
                            reportShellChrome = selectedTabRef == ArticlePresentationTab.HOME,
                        )
                        }
                    }
                }
                if (useNavigationRail) {
                    val homeUiState by viewModel.state.collectAsStateWithLifecycle()
                    val sessionState by articleSession.session.collectAsStateWithLifecycle()
                    val homePaneStore = remember { HomePaneArticleStore() }
                    val homePane = homePaneStore.resolve(sessionState.article)
                    val selectedArticle = homePane.selected
                    val articleCovering = homePane.covering && !homePaneGroup.isLeaving(HOME_ARTICLE_LAYER)
                    val allPodcasts = podcastUiState.allPodcasts
                    val currentLink = selectedArticle?.link
                    val isArticleClosing = homePane.closing
                    val inPlaceArticleSwitch = sessionState.article.inPlaceArticleSwitch
                    // 方案C：右栏只在有/无文章间 Push/Pop；换篇复用同一 ArticleScreen。
                    val hasArticlePane = currentLink != null
                    // 开始关闭时置 false 以收回，selectedArticle 仍保留至 finalize 供收回绘制。
                    // 「有/无文章」布尔量（非具体 link）：换篇时仍为 true，不重新长出，由同一 ArticleScreen 实例承接。
                    val articlePaneAnimTarget = if (isArticleClosing) false else hasArticlePane
                    val closeHomePaneArticle = {
                        homePaneStore.close(sessionState.article) { articleSession.closeArticle() }
                    }
                    // 详情内换篇由 ViewModel 写入 inPlaceArticleSwitch；列表进入仍由转场门控错峰。
                    var lastArticleForPane by remember { mutableStateOf<FeedItem?>(null) }
                    if (selectedArticle != null) {
                        lastArticleForPane = selectedArticle
                    }

                    val parentPaneModifier = if (adaptiveInfo.isFoldingVertical) {
                        Modifier.fillMaxHeight()
                    } else {
                        Modifier.adaptiveListPaneWidth(paneWidthHolder).fillMaxHeight()
                    }
                    val childPaneModifier = if (adaptiveInfo.isFoldingVertical) {
                        Modifier.fillMaxHeight()
                    } else {
                        // 与播客 / 设置右栏一样裁在本栏内：进出场画在父栏下面，不盖住父栏。
                        Modifier.adaptiveRightPaneWidth(paneWidthHolder, parentMaxWidthPx).fillMaxHeight()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // 双栏勿裁子级采样 bleed（贴分割线 blur 核）
                            .graphicsLayer { clip = false },
                    ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { clip = false }
                            .onGloballyPositioned { coords ->
                                val x = coords.boundsInWindow().left.toInt()
                                if (x != splitPaneRowOriginByTab[0]) {
                                    splitPaneRowOriginByTab[0] = x
                                }
                            },
                    ) {
                        val parentHost: @Composable () -> Unit = {
                        ProvideLayerBackdropFloatingChrome(
                            active = selectedTab == 0,
                            portalEnabled = selectedTab == 0,
                        ) {
                            // 横屏左栏仍可见：不得继承「设置子栈已打开」全局旗把父级回顶关掉
                            CompositionLocalProvider(
                                LocalSettingsChildOverlayActive provides false,
                            ) {
                            LandscapeSplitHomeListHost(
                                articlePaneOpen = hasArticlePane,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                if (composeHomeTabLayer) {
                                    homeContent()
                                }
                            }
                            }
                        }
                        }
                        Box(
                            modifier = (if (adaptiveInfo.isFoldingVertical) {
                                Modifier.weight(1f).then(parentPaneModifier)
                            } else {
                                parentPaneModifier
                            }).homeTabPadParent(tabColumns, 0)
                                .reportEntryListViewport(EntryAnchorStore.LIST_HOME),
                        ) {
                            CompositionLocalProvider(
                                LocalFluxColumnTraveling provides rememberFluxColumnTraveling(
                                    offset = { tabColumns.offset(0) },
                                    fade = { tabColumns.tabFade(0).value },
                                ),
                            ) {
                                parentHost()
                            }
                        }

                        // 铰链避让 / 安全间距（分栏线 overlay 绘制，不占 Row 宽度）
                        if (adaptiveInfo.isHingeSeparating && adaptiveInfo.isFoldingVertical) {
                            val gap = AdaptiveLayoutTokens.HingeSafetyPadding * 2
                            Spacer(modifier = Modifier.width(gap))
                        }
                        // 右侧文章详情（栏宽由 layout 固定；勿再水平 extend 采样层，否则实色会盖住父级）
                        ParentChildDividerGlowHost(
                            modifier = if (adaptiveInfo.isFoldingVertical) {
                                Modifier.weight(1f).then(childPaneModifier)
                            } else {
                                childPaneModifier
                            },
                            contentModifier = Modifier
                                .graphicsLayer { clip = false }
                                .fluxPadChildTravel(
                                    tabColumns.offset(0),
                                    span = tabColumns.span.floatValue,
                                    shown = tabColumns.shown(0),
                                )
                                .reportEntryListViewport(EntryAnchorStore.LIST_HOME_CHILD)
                                .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                                .homeTabPadChild(tabColumns, 0),
                            contentAlignment = androidx.compose.ui.Alignment.Center,
                        ) {
                            // 右栏残留时整栏未选中，命中不能跟着左栏一起撤。
                            CompositionLocalProvider(
                                LocalFluxColumnTraveling provides rememberFluxColumnTraveling(
                                    offset = { tabColumns.offset(0) },
                                    fade = { tabColumns.rightFade(0).value },
                                ),
                                LocalCliHitLive provides true,
                            ) {
                            val panePodcastExpanded = expandedPodcastEntry != null &&
                                selectedTab == 0 &&
                                expandedPodcastSourceTab == 0
                            FluxPaneGroupLeaveHost(homePaneGroup)
                            CollapsePodcastWhenArticleChanges(
                                panePodcastExpanded,
                                currentLink,
                                onCollapsePodcast,
                                leavesWithGroup = { homePaneGroup.isLeaving(PODCAST_FULL_LAYER) },
                            )
                            UnifiedBackHandler(enabled = panePodcastExpanded) {
                                onCollapsePodcast()
                            }
                            UnifiedPageBackHandler(
                                enabled = selectedTab == 0 && selectedArticle != null && !panePodcastExpanded,
                            ) {
                                closeHomePaneArticle()
                            }
                            val homeRightIsEmpty = !panePodcastExpanded && selectedArticle == null &&
                                homeNewsL2 is HomeNewsL2Route.None
                            SideEffect { tabColumns.homeRightEmpty.value = homeRightIsEmpty }
                            // 空页面一直留在子页下面。播客全页拉起时也缩小压暗，不能先把灯卸掉。
                            val lampCoverDepth = (if (homeNewsL2Visible) 1 else 0) +
                                (if (articleCovering) 1 else 0) +
                                (if (panePodcastExpanded) 1 else 0)
                            FluxColumnLamp(
                                FluxLampKind.Home,
                                modifier = Modifier
                                    .fluxCovered(covered = lampCoverDepth > 0, pad = true, depth = lampCoverDepth.coerceAtLeast(1))
                                    .background(androidx.compose.material3.MaterialTheme.colorScheme.background),
                            )

                            var lastNonNullArticle by remember { mutableStateOf<FeedItem?>(null) }
                            if (selectedArticle != null) {
                                lastNonNullArticle = selectedArticle
                            }

                            LandscapeHomeNewsL2PaneLayer(
                                visible = homeNewsL2Visible,
                                route = homeNewsL2Content,
                                slots = homeNewsL2Slots,
                                group = homePaneGroup,
                                coveredByArticle = articleCovering,
                                backEnabled = homeNewsL2Visible && selectedTab == 0 && !articleCovering,
                                floatingChromeActive = selectedTab == 0 && homeNewsL2Visible && selectedArticle == null,
                                onBack = { navVm.closeHomeNewsL2() },
                            )

                            // 与播客 / 设置右栏子级同一个长出层：从卡片长出、收回卡片，收回播完才卸。
                            // 播客全页盖在这篇上面时，这篇要缩小并压暗，和别的子级盖住父级同一套。
                            Box(
                                Modifier
                                    .fluxPaneGroupMember(homePaneGroup, HOME_ARTICLE_LAYER, articlePaneAnimTarget)
                                    .fluxCovered(
                                        covered = expandedPodcastEntry != null && expandedPodcastSourceTab == 0,
                                        pad = true,
                                    ),
                            ) {
                            FluxGrowPage(
                                visible = articlePaneAnimTarget,
                                pad = true,
                                backEnabled = articlePaneAnimTarget && selectedTab == 0,
                                onBack = { closeHomePaneArticle() },
                                sourceRefreshKey = currentLink,
                                anchorIdentity = HOME_ARTICLE_LAYER,
                                enterByTravel = homePaneGroup.isIncoming(HOME_ARTICLE_LAYER),
                                onCloseFinished = {
                                    homePaneStore.onCloseFinished { articleSession.onArticleCloseAnimationFinished() }
                                },
                            ) {
                                val articleForPane = selectedArticle ?: lastArticleForPane ?: lastNonNullArticle
                                if (articleForPane != null) {
                                    // 详情内换篇立即挂载正文；列表进入由转场门控错峰，避免与 slide 进场叠帧。
                                    val renderHeavyContent = inPlaceArticleSwitch ||
                                        rememberArticleHeavyContentReady(
                                            contentKey = articleForPane.link,
                                            enabled = true,
                                            fastPath = sessionState.article.suppressHeavyContentOverlayHoldForSnapshot,
                                            isClosing = isArticleClosing,
                                        )
                                    FluxColumnSwitch(
                                        targetState = articleForPane,
                                        contentKey = { FluxGrowOriginStore.articlePaneMotionKey(it.link) },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clipToPaneHorizontally(),
                                        group = homePaneGroup,
                                    ) { switchedArticle ->
                                    val switchedListState = rememberPaneArticleListState(
                                        switchedArticle.link, currentLink, homePaneArticleListState,
                                    )
                                    ProvideLayerBackdropFloatingChrome(
                                        active = selectedTab == 0,
                                    ) {
                                    ArticlePaneHost(
                                        article = switchedArticle,
                                        viewModel = viewModel,
                                        podcastViewModel = podcastViewModel,
                                        playbackState = playbackState,
                                        allPodcasts = allPodcasts,
                                        context = context,
                                        scope = scope,
                                        onBack = { closeHomePaneArticle() },
                                        backEnabled = selectedTab == 0,
                                        enableHeavyArticleContent = renderHeavyContent,
                                        articleListState = switchedListState,
                                        reportShellChrome = false,
                                        playPodcastWithProgress = playPodcastWithProgress,
                                        onExpandPodcast = { entry -> onExpandPodcastFullScreen(entry, emptyList()) },
                                    )
                                    }
                                    }
                                } else {
                                    Box(Modifier.fillMaxSize())
                                }
                            }
                            }

                            PodcastFullScreenSlideLayer(
                                // visible 不得门控 selectedTab：切走父级再回来会重播进场动画。
                                // 不裁在本栏里：迷你播放器在父栏，收起要能一路飞过去，前段才不会被栏边切掉。
                                visible = expandedPodcastEntry != null &&
                                    expandedPodcastSourceTab == 0,
                                modifier = Modifier.fluxPaneGroupMember(
                                    homePaneGroup,
                                    PODCAST_FULL_LAYER,
                                    open = expandedPodcastEntry != null && expandedPodcastSourceTab == 0,
                                ),
                                entry = expandedPodcastEntry,
                                trackQueue = emptyList(),
                                playQueueCandidates = emptyList(),
                                playbackState = playbackState,
                                context = context,
                                playPodcastWithProgress = playPodcastWithProgress,
                                onBack = onCollapsePodcast,
                                onToggleFavorite = { ent ->
                                    podcastViewModel.toggleFavorite(ent) { link ->
                                        viewModel.ensureFavoriteWithSilentSummary(link)
                                    }
                                },
                                artworkUriFor = { entry ->
                                    val article = selectedArticle ?: lastArticleForPane ?: lastNonNullArticle
                                    if (article != null && entry.articleLink == article.link) {
                                        article.imageUrl?.let { android.net.Uri.parse(it) }
                                            ?: resolvePodcastArtworkUri(context, entry)
                                    } else {
                                        resolvePodcastArtworkUri(context, entry)
                                    }
                                },
                                zIndex = 5f,
                                backHandlingEnabled = selectedTab == 0,
                                reportShellChrome = false,
                            )

                            }
                        }
                    }
                    if (!adaptiveInfo.isFoldingVertical) {
                        ResizablePaneDividerOverlay(
                            widthHolder = paneWidthHolder,
                        )
                    }
                    }
                } else {
                    // 竖屏资讯详情盖住首页：不得在「仍停在资讯 TAB」时 dispose HomeScreen
                    //（曾用 OverlayCompositionFreezeHost → 退场整表重刷/封面重载）。文章覆盖期仅
                    // LocalListUnderOverlayActive + MainActivity homeSnapshotLayer blit。
                    // 切到播客/设置后资讯树 keepAlive；homeOffset settle 后 shouldDrawKeptTabLayer=false
                    // 跳过绘制，避免播客全宽滚动仍 record 隐藏 Feed 玻璃。
                    CompositionLocalProvider(
                        LocalListUnderOverlayActive provides portraitArticleOccludingTabs,
                    ) {
                    ProvideLayerBackdropFloatingChrome(
                        active = selectedTab == 0 &&
                            !portraitArticleOccludingTabs &&
                            !homeNewsL2Visible,
                        portalEnabled = selectedTab == 0 &&
                            !portraitArticleOccludingTabs &&
                            !homeNewsL2Visible,
                    ) {
                        if (composeHomeTabLayer) {
                            homeContent()
                        }
                    }
                    }
                }
                HomeTabLiteIdleWarmup(
                    enabled = selectedTab == 0 &&
                        (!podcastTabKeepAlive || !settingsTabKeepAlive),
                )
                }
            }
            LightSpotPodcastTabLayer(
                selectedTab = selectedTab,
                useNavigationRail = useNavigationRail,
                widthPx = widthPx,
                podcastOffset = podcastOffset,
                tabSpan = tabJump.floatValue,
                tabShown = selectedTab == 1 || leavingTab.intValue == 1,
                tabLeaving = leavingTab.intValue == 1 && selectedTab != 1,
                composePodcastTabLayer = composePodcastTabLayer,
                podcastViewModel = podcastViewModel,
                playbackState = playbackState,
                podcastUiState = podcastUiState,
                podcastArticleMeta = podcastArticleMeta,
                listBottomPadding = listBottomPadding,
                podcastTabListState = podcastTabListState,
                backToTopScrollInProgressState = backToTopScrollInProgressState,
                podcastChildStack = podcastChildStack,
                viewModel = viewModel,
                articleSession = articleSession,
                scope = scope,
                context = context,
                expandedPodcastEntry = expandedPodcastEntry,
                expandedPodcastSourceTab = expandedPodcastSourceTab,
                onExpandPodcastFullScreen = onExpandPodcastFullScreen,
                playPodcastWithProgress = playPodcastWithProgress,
                onCollapsePodcast = onCollapsePodcast,
                adaptiveInfo = requireNotNull(adaptiveInfo),
                paneWidthHolder = paneWidthHolder,
                parentMaxWidthPx = parentMaxWidthPx,
                splitPaneRowOriginByTab = splitPaneRowOriginByTab,
                podcastChildPaneScrollStates = podcastChildPaneScrollStates,
                onOpenAiSearchFromHome = onOpenAiSearchFromHome,
                tabsHiddenUnderFullPage = tabsHiddenUnderFullPage,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (selectedTab == 2) 3f else 1f)
                    .then(
                        if (useNavigationRail) Modifier
                        else Modifier.fluxColumnPose(
                            settingsOffset,
                            vertical = false,
                            span = tabJump.floatValue,
                            shown = selectedTab == 2 || leavingTab.intValue == 2,
                            fade = tabColumns.settingsTabFade,
                        ),
                    )
                    .drawWithContent {
                        val settingsLeaving = tabColumns.leavingVisible(2)
                        if ((shouldDrawKeptTabLayer(selectedTab == 2, settingsOffset) || settingsLeaving) && !tabsHiddenUnderFullPage()) {
                            drawContent()
                        }
                    }
                    .then(
                        when {
                            selectedTab != 2 -> Modifier.pointerInput(Unit) {
                                awaitPointerEventScope { while (true) { awaitPointerEvent() } }
                            }
                            openSubPage != null && !useNavigationRail -> Modifier.pointerInput(Unit) {
                                awaitPointerEventScope { while (true) { awaitPointerEvent() } }
                            }
                            else -> Modifier
                        },
                    ),
            ) {
                CompositionLocalProvider(
                    LocalPaneActive provides (selectedTab == 2),
                    LocalCliHitLive provides rememberTabLayerHitLive(
                        isSelected = selectedTab == 2,
                        offset = { tabColumns.settings.value },
                        leavingVisible = { tabColumns.leavingVisible(2) },
                    ),
                ) {
                if (composeSettingsTabLayer) {
                    ProvideFirstTabMountSnap(visible = selectedTab == 2) {
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        HomeTabTrace.i("settings_layer first_compose")
                    }
                    // 跨横竖屏保留 SettingsScreen 实例（同 HomeScreen/PodcastScreen movableContentOf 策略）。
                    val settingsUseNavRailRef by rememberUpdatedState(useNavigationRail)
                    val settingsNavBarBottomRef by rememberUpdatedState(navBarBottom)
                    val settingsOpenSubPageRef by rememberUpdatedState(openSubPage)
                    val settingsSetOpenSubPageRef by rememberUpdatedState(setOpenSubPage)
                    val settingsExpandedPodcastEntryRef by rememberUpdatedState(expandedPodcastEntry)
                    val settingsExpandedPodcastSourceTabRef by rememberUpdatedState(expandedPodcastSourceTab)
                    val settingsOnCollapsePodcastRef by rememberUpdatedState(onCollapsePodcast)
                    val settingsContent = remember {
                        movableContentOf {
                            val useNavRail = settingsUseNavRailRef
                            val activeSubPage = settingsOpenSubPageRef
                            val highlightedSubPage = when (activeSubPage) {
                                "ai_search_result" -> "inference_tasks"
                                else -> activeSubPage
                            }
                            val onSelectSubPage: (String) -> Unit = { page ->
                                if (useNavRail) {
                                    if (settingsExpandedPodcastEntryRef != null &&
                                        settingsExpandedPodcastSourceTabRef == ArticlePresentationTab.SETTINGS
                                    ) {
                                        settingsOnCollapsePodcastRef()
                                    }
                                    settingsSetOpenSubPageRef(page)
                                } else {
                                    NavigationPerfBooster.onNavigationStart()
                                    settingsSetOpenSubPageRef(page)
                                }
                            }
                            androidx.compose.runtime.SideEffect {
                                CliHost.selectSettingsPage = onSelectSubPage
                            }
                            SettingsScreen(
                                selectedSubPage = if (useNavRail) highlightedSubPage else null,
                                listState = settingsParentListState,
                                contentPaddingBottom = if (useNavRail) {
                                    16.dp + settingsNavBarBottomRef
                                } else {
                                    bottomToolbarPortraitListBottomInset(
                                        navBarBottom = settingsNavBarBottomRef,
                                        contentGap = 16.dp,
                                    )
                                },
                                onCloudLlmClick = { onSelectSubPage("cloud_llm") },
                                onOnDeviceLlmClick = { onSelectSubPage("deepseek") },
                                onAiCapabilitySettingsClick = { onSelectSubPage("ai_capability_settings") },
                                onPodcastPersonalizationClick = { onSelectSubPage("podcast_personalization") },
                                onInferenceTasksClick = { onSelectSubPage("inference_tasks") },
                                onMyAiProfileClick = { onSelectSubPage("my_ai_profile") },
                                onRssClick = { onSelectSubPage("rss") },
                                onTopicClassificationClick = { onSelectSubPage("topic_classification") },
                                onMoreSettingsClick = { onSelectSubPage("more_settings") },
                                onDebugSettingsClick = { onSelectSubPage("debug_settings") },
                                onReadLaterClick = { onSelectSubPage("read_later") },
                                onWatchlistClick = { onSelectSubPage("watchlist") },
                                onQuestionBoxClick = { onSelectSubPage("question_box") },
                                onBriefBuilderClick = { onSelectSubPage("brief_builder") },
                                onConfigImportExportClick = { onSelectSubPage("config_import_export") },
                                blendTopBarWithNavigationRail = useNavRail,
                                coveredBySubPage = !useNavRail && activeSubPage != null,
                                onDataCleanupClick = { onSelectSubPage("data_cleanup") },
                                onPermissionCheckClick = { onSelectSubPage("permission_check") },
                                onNotInterestedClick = { onSelectSubPage("not_interested") },
                            )
                        }
                    }
                    if (useNavigationRail) {
                        val activeSubPage = openSubPage
                        val isDark = isSystemInDarkTheme()
                        val homeState by viewModel.state.collectAsStateWithLifecycle()

                        UnifiedPageBackHandler(
                            enabled = selectedTab == 2 && settingsChildStack.overlayRouteOrNull() != null,
                        ) {
                            settingsChildStack.popWithSideEffects(viewModel, articleSession, ArticlePresentationTab.SETTINGS)
                        }

                        // 横屏父子级：设置 Tab L2 子页（子栈为空）返回时，退出 L2 显示右侧子级空页面，
                        // 与资讯 Tab「返回关闭文章回到空 pane」一致，而非直接退到后台（问题2）。
                        // ai_search_result 由 AiSearchResultScreen 内部 BackHandler 处理（返回 inference_tasks），此处排除。
                        UnifiedPageBackHandler(
                            enabled = selectedTab == 2 &&
                                settingsChildStack.overlayRouteOrNull() == null &&
                                openSubPage != null &&
                                openSubPage != "ai_search_result",
                        ) {
                            setOpenSubPage(null)
                        }

                        val settingsParentMod = if (adaptiveInfo.isFoldingVertical) {
                            Modifier.fillMaxHeight()
                        } else {
                            Modifier.adaptiveListPaneWidth(paneWidthHolder).fillMaxHeight()
                        }
                        val settingsChildMod = if (adaptiveInfo.isFoldingVertical) {
                            Modifier.fillMaxHeight()
                        } else {
                            Modifier.adaptiveRightPaneWidth(paneWidthHolder, parentMaxWidthPx).fillMaxHeight()
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { clip = false },
                        ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { clip = false }
                                .onGloballyPositioned { coords ->
                                    val x = coords.boundsInWindow().left.toInt()
                                    if (x != splitPaneRowOriginByTab[2]) {
                                        splitPaneRowOriginByTab[2] = x
                                    }
                                },
                        ) {
                            Box(
                                modifier = (if (adaptiveInfo.isFoldingVertical) {
                                    Modifier.weight(1f).then(settingsParentMod)
                                } else {
                                    settingsParentMod
                                }).homeTabPadParent(tabColumns, 2)
                                    .reportEntryListViewport(EntryAnchorStore.LIST_SETTINGS)
                                    .then(Modifier.measureCostProbe("shell.settingsParent")),
                            ) {
                                ProvideLayerBackdropFloatingChrome(
                                    // 与资讯左栏一致：L2/子栈打开时父级设置列表仍保留回顶，靠 pane 约束到左栏
                                    active = selectedTab == 2,
                                ) {
                                    CompositionLocalProvider(
                                        LocalSettingsChildOverlayActive provides false,
                                        LocalFluxColumnTraveling provides rememberFluxColumnTraveling(
                                            offset = { tabColumns.offset(2) },
                                            fade = { tabColumns.tabFade(2).value },
                                        ),
                                    ) {
                                        settingsContent()
                                    }
                                }
                            }

                            // 铰链避让 / 安全间距
                            if (adaptiveInfo.isHingeSeparating && adaptiveInfo.isFoldingVertical) {
                                val gap = AdaptiveLayoutTokens.HingeSafetyPadding * 2
                                Spacer(modifier = Modifier.width(gap))
                            }

                            // 右侧设置详情子页
                            ParentChildDividerGlowHost(
                                modifier = if (adaptiveInfo.isFoldingVertical) {
                                    Modifier.weight(1f).then(settingsChildMod)
                                } else {
                                    settingsChildMod
                                },
                                contentModifier = Modifier
                                    .graphicsLayer { clip = false }
                                    .fluxPadChildTravel(
                                        tabColumns.offset(2),
                                        span = tabColumns.span.floatValue,
                                        shown = tabColumns.shown(2),
                                    )
                                    .reportEntryListViewport(EntryAnchorStore.LIST_SETTINGS_CHILD)
                                    .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                                    .homeTabPadChild(tabColumns, 2)
                                    .measureCostProbe("shell.settingsRight"),
                                ) {
                                // 右栏残留时整栏未选中，返回钮还在窗口里，命中不能跟着左栏一起撤。
                                CompositionLocalProvider(
                                    LocalFluxColumnTraveling provides rememberFluxColumnTraveling(
                                        offset = { tabColumns.offset(2) },
                                        fade = { tabColumns.rightFade(2).value },
                                    ),
                                    LocalCliHitLive provides true,
                                ) {
                                val articlePodcastLinks by viewModel.articlePodcastLinksState.collectAsStateWithLifecycle()
                                // 横屏：仅冻结「盖住 L2 子页」的 overlay；文章/推理详情走 ChildPaneStackOverlay 横滑层，
                                // 勿冻推理任务等 L2（避免返回后列表 scroll 先错位再跳回记忆位置）。
                                val settingsOverlayRoute = settingsChildStack.overlayRouteOrNull()
                                SideEffect { tabColumns.settingsRightEmpty.value = openSubPage == null && settingsOverlayRoute == null }
                                val settingsSubPageFrozen = when (settingsOverlayRoute) {
                                    is ChildPaneRoute.ArticleFromSettings,
                                    is ChildPaneRoute.InferenceTaskDetail,
                                    is ChildPaneRoute.HdrVerification,
                                    is ChildPaneRoute.LiveVerification, is ChildPaneRoute.ProfileReadingMore,
                                    null -> false
                                    else -> true
                                }
                                LandscapePaneUnderDetailHost(
                                    detailOverlayActive = settingsSubPageFrozen,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                ProvideLayerBackdropFloatingChrome(
                                    active = selectedTab == 2 &&
                                        (openSubPage != null ||
                                            settingsChildStack.overlayRouteOrNull() != null),
                                ) {
                                LandscapeSettingsDetailContent(
                                    activeSubPage = activeSubPage,
                                    openSubPage = openSubPage,
                                    settingsTabSelected = selectedTab == 2,
                                    setOpenSubPage = setOpenSubPage,
                                    viewModel = viewModel,
                                    podcastViewModel = podcastViewModel,
                                    playbackState = playbackState,
                                    podcastEntries = podcastUiState.podcasts,
                                    settingsChildStack = settingsChildStack,
                                    settingsChildPaneScrollStates = settingsChildPaneScrollStates,
                                    settingsL2Pages = settingsL2Pages,
                                    podcastCoversSettings = expandedPodcastEntry != null && expandedPodcastSourceTab == 2,
                                    context = context,
                                    scope = scope,
                                    isDark = isDark,
                                    onExpandPodcastFullScreen = onExpandPodcastFullScreen,
                                    playPodcastWithProgress = playPodcastWithProgress,
                                )
                                }

                                // 设置 Tab（如推理任务→播客）打开的播客全屏：独立竖向 slide 层，单层、不进子栈。
                                val settingsTabPodcastQueue = podcastUiState.podcasts.sortedByDescending {
                                    it.generatedAt ?: it.createdAt
                                }
                                PodcastFullScreenSlideLayer(
                                    // visible 不得门控 selectedTab：切走父级再回来会重播进场动画。
                                    visible = expandedPodcastEntry != null &&
                                        expandedPodcastSourceTab == 2,
                                    entry = expandedPodcastEntry,
                                    trackQueue = settingsTabPodcastQueue,
                                    playQueueCandidates = settingsTabPodcastQueue,
                                    playbackState = playbackState,
                                    context = context,
                                    playPodcastWithProgress = playPodcastWithProgress,
                                    onBack = { onCollapsePodcast() },
                                    onToggleFavorite = { ent ->
                                    podcastViewModel.toggleFavorite(ent) { link ->
                                        viewModel.ensureFavoriteWithSilentSummary(link)
                                    }
                                    },
                                    zIndex = 20f,
                                    backHandlingEnabled = selectedTab == 2,
                                )
                                }
                                }
                            }
                        }
                        if (!adaptiveInfo.isFoldingVertical) {
                            ResizablePaneDividerOverlay(
                                widthHolder = paneWidthHolder,
                            )
                        }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                        CompositionLocalProvider(
                            LocalLayerBackdropFloatingChromeActive provides (
                                selectedTab == 2 &&
                                    openSubPage == null &&
                                    !LocalSettingsChildOverlayActive.current
                                ),
                        ) {
                            settingsContent()
                        }
                        }
                    }
                }
                }
                }
            }
        }
    }
}
}
