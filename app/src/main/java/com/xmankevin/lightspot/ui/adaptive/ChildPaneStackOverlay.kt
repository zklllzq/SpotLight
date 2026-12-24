package com.xmankevin.lightspot.ui.adaptive

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.ui.unified.fluxCovered
import com.xmankevin.lightspot.ui.unified.FluxGrowPage
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.components.LocalPanelCoordinator
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import com.xmankevin.lightspot.debugpack.DebugHdrVerificationPage
import com.xmankevin.lightspot.debugpack.DebugLiveVerificationPage
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.InferenceTaskDetailPane
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import java.io.File

/** 设置/播客 Tab 右栏 L3/L4 栈顶覆盖层。播客全屏不在此渲染。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildPaneStackOverlay(
    stack: ChildPaneStackState,
    viewModel: HomeViewModel,
    podcastViewModel: PodcastViewModel,
    playbackState: PlaybackState,
    podcastEntries: List<PodcastEntry>,
    context: Context,
    scope: CoroutineScope,
    isDark: Boolean,
    articlePresentationTab: Int,
    modifier: Modifier = Modifier,
    /** 为 true 时外层（如竖屏 MainActivity AnimatedVisibility）已承担横向 slide，内层不再 AnimatedContent Push/Pop。 */
    externalHorizontalTransition: Boolean = false,
    childPaneScrollStates: ChildPaneScrollStates,
    /** 横屏父子级下未选中 TAB 时本 overlay 仍组合但内部文章窗格不接管返回键，避免抢隐藏 TAB 的返回；默认 true。 */
    backHandlingEnabled: Boolean = true,
    onOpenAiSearchFromHome: () -> Unit,
    playPodcastWithProgress: (
        PodcastEntry,
        File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onExpandPodcastFullScreen: (PodcastEntry, List<PodcastEntry>) -> Unit,
) {
    val overlayRoute = stack.overlayRouteOrNull()
    val globalPanelController = LocalPanelCoordinator.current
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val sessionState by articleSession.session.collectAsStateWithLifecycle()
    val homeState by viewModel.state.collectAsStateWithLifecycle()
    val articleCache by articleSession.paneArticleCache.collectAsStateWithLifecycle()
    val currentSelectedArticle = sessionState.article.selectedArticle
    SideEffect {
        if (currentSelectedArticle != null) {
            articleSession.rememberPaneArticle(currentSelectedArticle)
        }
    }

    // 水平路由（排除 None；Podcast 已不进子栈，过滤仅为兼容旧栈顶类型）
    val horizontalRoutes = stack.stack.filter { it !is ChildPaneRoute.Podcast && it !is ChildPaneRoute.None }
    val horizontalOverlayRoute = horizontalRoutes.lastOrNull()
    val precedingHorizontalRoute = if (horizontalRoutes.size >= 2) {
        horizontalRoutes[horizontalRoutes.size - 2]
    } else {
        null
    }
    val horizontalOverlayRouteKey = childPaneHorizontalTransitionKey(horizontalOverlayRoute)
    var lastNonNullHorizontalRoute by remember { mutableStateOf<ChildPaneRoute?>(null) }
    if (horizontalOverlayRoute != null) {
        lastNonNullHorizontalRoute = horizontalOverlayRoute
    }

    val paneTransition = com.xmankevin.lightspot.ui.article.LocalArticlePaneTransition.current
    val holdOutgoingForPop =
        horizontalOverlayRoute == null &&
            paneTransition?.isRunning == true &&
            lastNonNullHorizontalRoute != null

    // 外层（[LandscapeChildPaneStackAnimatedOverlay] / 竖屏 MainActivity）已完全负责显隐与退出动画：
    // 此时内层只要 [lastNonNullHorizontalRoute] 非空就同步渲染它（不依赖 transition.isRunning 时序），
    // 否则 pop 当帧 horizontalOverlayRoute 已变 null、而外层 transition 尚未在同一帧置真，会漏判一帧 → 返回时「先闪一下」。
    // 外层在退出动画结束后会整体卸载本 overlay，故不会出现「应隐藏却仍渲染」的残留。
    val renderExternalOutgoing = externalHorizontalTransition && lastNonNullHorizontalRoute != null

    if (
        overlayRoute == null &&
        horizontalOverlayRoute == null &&
        !holdOutgoingForPop &&
        !renderExternalOutgoing &&
        precedingHorizontalRoute == null
    ) {
        return
    }

    // overlay 是前台页：不得继承 MainActivity 全局 LocalSettingsChildOverlayActive=true，
    // 否则 HDR/实况验证等 L3 自己的回顶被关掉（竖屏上划不出回顶）。
    // LocalPaneActive 跟 backHandlingEnabled：未选中 TAB 保活 overlay 为 false，卸 HDR SurfaceView。
    CompositionLocalProvider(
        LocalSettingsChildOverlayActive provides false,
        LocalPaneActive provides backHandlingEnabled,
    ) {
    Box(modifier = modifier.fillMaxSize()) {
        // 静态渲染前序路由以防其在当前路由进入时直接消失（zIndex = 2f）。
        // 文章页 Push 时底层仅保留背景，避免与顶层 ArticleScreen 双倍 LazyColumn 组合。
        if (precedingHorizontalRoute != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f)
                    .fluxCovered(
                        covered = horizontalOverlayRoute != null,
                        pad = LocalAdaptiveInfo.current?.canUseDoublePane == true,
                        animateOnFirstCover = true,
                    ),
            ) {
                when (precedingHorizontalRoute) {
                    is ChildPaneRoute.ArticleFromSettings,
                    is ChildPaneRoute.InferenceTaskDetail,
                    is ChildPaneRoute.HdrVerification,
                    is ChildPaneRoute.LiveVerification,
                    is ChildPaneRoute.ProfileReadingMore -> {
                        // Push 详情/文章时底层只留背景，避免双 LazyColumn。
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(androidx.compose.material3.MaterialTheme.colorScheme.background),
                        )
                    }
                    else -> {
                        CompositionLocalProvider(LocalPaneActive provides false) {
                            RenderRoute(
                                route = precedingHorizontalRoute,
                                enableHeavyArticleContent = false,
                                articlePresentationTab = articlePresentationTab,
                                stack = stack,
                                viewModel = viewModel,
                                podcastViewModel = podcastViewModel,
                                playbackState = playbackState,
                                allPodcasts = podcastEntries,
                                articleCache = articleCache,
                                homeState = homeState,
                                context = context,
                                scope = scope,
                                isDark = isDark,
                                playPodcastWithProgress = playPodcastWithProgress,
                                onOpenAiSearchFromHome = onOpenAiSearchFromHome,
                                globalPanelController = globalPanelController,
                                podcastEntries = podcastEntries,
                                childPaneScrollStates = childPaneScrollStates,
                                onExpandPodcastFullScreen = onExpandPodcastFullScreen,
                            )
                        }
                    }
                }
            }
        }

        if (horizontalOverlayRoute != null || holdOutgoingForPop || renderExternalOutgoing) {
            if (externalHorizontalTransition) {
                val switchRoute = horizontalOverlayRoute ?: lastNonNullHorizontalRoute
                if (switchRoute != null) {
                    com.xmankevin.lightspot.ui.unified.FluxColumnSwitch(
                        targetState = switchRoute,
                        contentKey = ::childPaneRouteContentKey,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(4f)
                            .clipToPaneHorizontally(),
                    ) { route ->
                        HorizontalOverlayRouteContent(
                            route = route,
                            stack = stack,
                            viewModel = viewModel,
                            podcastViewModel = podcastViewModel,
                            playbackState = playbackState,
                            allPodcasts = podcastEntries,
                            articleCache = articleCache,
                            homeState = homeState,
                            context = context,
                            scope = scope,
                            isDark = isDark,
                            playPodcastWithProgress = playPodcastWithProgress,
                            onOpenAiSearchFromHome = onOpenAiSearchFromHome,
                            globalPanelController = globalPanelController,
                            podcastEntries = podcastEntries,
                            articlePresentationTab = articlePresentationTab,
                            childPaneScrollStates = childPaneScrollStates,
                            backHandlingEnabled = backHandlingEnabled,
                            onExpandPodcastFullScreen = onExpandPodcastFullScreen,
                        )
                    }
                }
            } else {
                AdaptivePaneAnimatedContent(
                    targetState = horizontalOverlayRouteKey,
                    direction = stack.lastDirection,
                    modifier = Modifier.fillMaxSize().zIndex(4f),
                    label = "childPaneStackOverlayHorizontal",
                ) { routeClass ->
                    // Pop 时 target 已变 null，须保持 outgoing 路由可见直至 initialContentExit 播完，否则无左→右退出动画。
                    val holdOutgoingInSlot =
                        routeClass == null && paneTransition?.isRunning == true && lastNonNullHorizontalRoute != null
                    if ((routeClass != null || holdOutgoingInSlot) && lastNonNullHorizontalRoute != null) {
                        HorizontalOverlayRouteContent(
                            route = lastNonNullHorizontalRoute!!,
                            stack = stack,
                            viewModel = viewModel,
                            podcastViewModel = podcastViewModel,
                            playbackState = playbackState,
                            allPodcasts = podcastEntries,
                            articleCache = articleCache,
                            homeState = homeState,
                            context = context,
                            scope = scope,
                            isDark = isDark,
                            playPodcastWithProgress = playPodcastWithProgress,
                            onOpenAiSearchFromHome = onOpenAiSearchFromHome,
                            globalPanelController = globalPanelController,
                            podcastEntries = podcastEntries,
                            articlePresentationTab = articlePresentationTab,
                            childPaneScrollStates = childPaneScrollStates,
                            backHandlingEnabled = backHandlingEnabled,
                            onExpandPodcastFullScreen = onExpandPodcastFullScreen,
                        )
                    }
                }
            }
        }
    }
    }
}

/**
 * 横屏双栏右栏 L3/L4（仅承载横向路由：资讯、推理执行情况）：
 * 外层 [FluxGrowPage] 承担进/退场：从被点的那一块长出、收回那一块（与竖屏子页一致），
 * 内层 [ChildPaneStackOverlay] 设 [externalHorizontalTransition] = true，由外层统一播放。
 *
 * 注意：播客全屏不走本 overlay，由 [com.xmankevin.lightspot.ui.screens.PodcastFullScreenSlideLayer] 竖向层承载。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LandscapeChildPaneStackAnimatedOverlay(
    visible: Boolean,
    stack: ChildPaneStackState,
    viewModel: HomeViewModel,
    podcastViewModel: PodcastViewModel,
    playbackState: PlaybackState,
    podcastEntries: List<PodcastEntry>,
    context: Context,
    scope: CoroutineScope,
    isDark: Boolean,
    articlePresentationTab: Int,
    modifier: Modifier = Modifier,
    zIndex: Float = 5f,
    label: String = "landscapeChildPaneStackOverlay",
    childPaneScrollStates: ChildPaneScrollStates,
    /** 横屏父子级下未选中 TAB 时本 overlay 仍组合但内部不接管返回键，避免抢隐藏 TAB 的返回；传 selectedTab == 归属 TAB。 */
    backHandlingEnabled: Boolean = true,
    onOpenAiSearchFromHome: () -> Unit,
    playPodcastWithProgress: (
        PodcastEntry,
        File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onExpandPodcastFullScreen: (PodcastEntry, List<PodcastEntry>) -> Unit,
    /** 大屏右栏整组换 L2：本层是新进来的那层时在位出现，由外层行程带进来。 */
    enterByTravel: Boolean = false,
) {
    val edgeArticleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    // 与竖屏子页同一套：从被点的那一块长出、收回那一块；右栏靠分割线一侧两角为直角。
    FluxGrowPage(
        visible = visible,
        modifier = modifier.zIndex(zIndex),
        pad = true,
        backEnabled = visible && backHandlingEnabled,
        onBack = {
            stack.popWithSideEffects(
                viewModel,
                edgeArticleSession,
                articlePresentationTab,
            )
        },
        onCloseFinished = { edgeArticleSession.onArticleCloseAnimationFinished() },
        sourceRefreshKey = when (val top = stack.top) {
            is ChildPaneRoute.ArticleFromSettings -> top.articleLink
            is ChildPaneRoute.InferenceTaskDetail -> top.taskId
            ChildPaneRoute.HdrVerification -> "hdr_verification"
            ChildPaneRoute.LiveVerification -> "live_verification"
            ChildPaneRoute.ProfileReadingMore -> "profile_reading_more"
            else -> null
        },
        anchorIdentity = rememberChildStackLayerIdentity(stack, articlePresentationTab),
        enterByTravel = enterByTravel,
    ) {
        ChildPaneStackOverlay(
            stack = stack,
            viewModel = viewModel,
            podcastViewModel = podcastViewModel,
            playbackState = playbackState,
            podcastEntries = podcastEntries,
            context = context,
            scope = scope,
            isDark = isDark,
            articlePresentationTab = articlePresentationTab,
            externalHorizontalTransition = true,
            childPaneScrollStates = childPaneScrollStates,
            backHandlingEnabled = backHandlingEnabled,
            onOpenAiSearchFromHome = onOpenAiSearchFromHome,
            playPodcastWithProgress = playPodcastWithProgress,
            onExpandPodcastFullScreen = onExpandPodcastFullScreen,
        )
    }
}

@Composable
private fun HorizontalOverlayRouteContent(
    route: ChildPaneRoute,
    stack: ChildPaneStackState,
    viewModel: HomeViewModel,
    podcastViewModel: PodcastViewModel,
    playbackState: PlaybackState,
    allPodcasts: List<PodcastEntry>,
    articleCache: Map<String, com.xmankevin.lightspot.data.model.FeedItem>,
    homeState: com.xmankevin.lightspot.ui.screens.HomeUiState,
    context: Context,
    scope: CoroutineScope,
    isDark: Boolean,
    playPodcastWithProgress: (
        PodcastEntry,
        File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onOpenAiSearchFromHome: () -> Unit,
    globalPanelController: com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel,
    podcastEntries: List<PodcastEntry>,
    articlePresentationTab: Int,
    onExpandPodcastFullScreen: (PodcastEntry, List<PodcastEntry>) -> Unit,
    modifier: Modifier = Modifier,
    childPaneScrollStates: ChildPaneScrollStates,
    backHandlingEnabled: Boolean = true,
) {
    val sessionState by com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel().session.collectAsStateWithLifecycle()
    val gateReady = com.xmankevin.lightspot.ui.article.rememberArticleHeavyContentReady(
        contentKey = childPaneRouteContentKey(route),
        enabled = true,
        fastPath = sessionState.article.suppressHeavyContentOverlayHoldForSnapshot,
        isClosing = sessionState.article.isArticleClosing,
    )
    var heavyLatched by remember { mutableStateOf(false) }
    LaunchedEffect(gateReady) { if (gateReady) heavyLatched = true }
    // 和资讯子栏同一条：换篇当帧就把正文挂上，切换才看得到上下移动，而不是空页闪一下再冒出来。
    val renderHeavyContent = heavyLatched || gateReady || sessionState.article.inPlaceArticleSwitch
    Box(modifier = modifier.fillMaxSize().zIndex(4f)) {
        RenderRoute(
            route = route,
            enableHeavyArticleContent = renderHeavyContent,
            articlePresentationTab = articlePresentationTab,
            stack = stack,
            viewModel = viewModel,
            podcastViewModel = podcastViewModel,
            playbackState = playbackState,
            allPodcasts = allPodcasts,
            articleCache = articleCache,
            homeState = homeState,
            context = context,
            scope = scope,
            isDark = isDark,
            playPodcastWithProgress = playPodcastWithProgress,
            onOpenAiSearchFromHome = onOpenAiSearchFromHome,
            globalPanelController = globalPanelController,
            podcastEntries = podcastEntries,
            childPaneScrollStates = childPaneScrollStates,
            backHandlingEnabled = backHandlingEnabled,
            onExpandPodcastFullScreen = onExpandPodcastFullScreen,
        )
    }
}

@Composable
private fun RenderRoute(
    route: ChildPaneRoute,
    enableHeavyArticleContent: Boolean,
    articlePresentationTab: Int,
    stack: ChildPaneStackState,
    viewModel: HomeViewModel,
    podcastViewModel: PodcastViewModel,
    playbackState: PlaybackState,
    allPodcasts: List<PodcastEntry>,
    articleCache: Map<String, com.xmankevin.lightspot.data.model.FeedItem>,
    homeState: com.xmankevin.lightspot.ui.screens.HomeUiState,
    context: Context,
    scope: CoroutineScope,
    isDark: Boolean,
    playPodcastWithProgress: (
        PodcastEntry,
        File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onOpenAiSearchFromHome: () -> Unit,
    globalPanelController: com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel,
    podcastEntries: List<PodcastEntry>,
    childPaneScrollStates: ChildPaneScrollStates,
    backHandlingEnabled: Boolean = true,
    onExpandPodcastFullScreen: (PodcastEntry, List<PodcastEntry>) -> Unit,
) {
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val sessionState by articleSession.session.collectAsStateWithLifecycle()
    when (route) {
        is ChildPaneRoute.InferenceTaskDetail -> {
            val scrollSaveKey = childPaneScrollStates.inferenceDetailScrollSaveKey(route.taskId)
            InferenceTaskDetailPane(
                taskId = route.taskId,
                onBack = { stack.popWithSideEffects(viewModel, articleSession, articlePresentationTab) },
                scrollSaveKey = scrollSaveKey,
            )
        }
        is ChildPaneRoute.ArticleFromSettings -> {
            // 文章窗格只在横屏（父子级）右栏由 [ArticlePaneHost] 承载；竖屏文章一律
            // [com.xmankevin.lightspot.ArticleDetailOverlay]。竖屏本 overlay 仅在「文章压上 L3」退场当帧
            // 仍会拿到文章路由（外层 AnimatedVisibility 续渲染 outgoing），此时保持底色空板，不得再挂第二个 ArticleScreen。
            val landscapePane = LocalAdaptiveInfo.current?.canUseDoublePane == true
            // 每页只记自己那一篇：换篇时离开的这页仍画旧正文，不随会话里的新选中篇一起变。
            val shown = remember(route.articleLink) { arrayOfNulls<com.xmankevin.lightspot.data.model.FeedItem>(1) }
            sessionState.article.selectedArticle?.takeIf { it.link == route.articleLink }?.let { shown[0] = it }
            val paneArticle = articleCache[route.articleLink] ?: shown[0]
            val listState = rememberPaneArticleListState(
                route.articleLink, sessionState.article.selectedArticle?.link, childPaneScrollStates.articleListState,
            )
            if (landscapePane && paneArticle != null && paneArticle.link == route.articleLink) {
                ArticlePaneHost(
                    article = paneArticle,
                    viewModel = viewModel,
                    podcastViewModel = podcastViewModel,
                    playbackState = playbackState,
                    allPodcasts = allPodcasts,
                    context = context,
                    scope = scope,
                    onBack = { stack.popWithSideEffects(viewModel, articleSession, articlePresentationTab) },
                    backEnabled = backHandlingEnabled,
                    enableHeavyArticleContent = enableHeavyArticleContent,
                    articleListState = listState,
                    reportShellChrome = true,
                    playPodcastWithProgress = playPodcastWithProgress,
                    onExpandPodcast = { entry ->
                        val queue = podcastEntries.sortedByDescending {
                            it.generatedAt ?: it.createdAt
                        }
                        // 二.8：播客全屏统一抬升为全局 PodcastFullScreenSlideLayer（落在当前 Tab 子级 pane 内），
                        // 双栏下也必须 alsoExpandGlobally，否则压入不可渲染的 ChildPaneRoute.Podcast → 子级已有页面时无法拉起。
                        stack.openSettingsTabPodcastForCrossTabReconcile(
                            entry,
                            queue,
                            onExpandPodcastFullScreen,
                            alsoExpandGlobally = true,
                        )
                    },
                )
            } else {
                Box(Modifier.fillMaxSize())
            }
        }
        is ChildPaneRoute.Podcast -> {
            // 二.8：播客不在子栈渲染，统一抬升为全局 PodcastFullScreenSlideLayer。
            // 历史调用若把 Podcast 压入子栈，这里自愈：抬升全屏层并移除自身，避免落到空 RenderRoute 卡死。
            val podcastId = route.podcastEntryId
            LaunchedEffect(podcastId) {
                val entry = allPodcasts.firstOrNull { it.id == podcastId }
                if (entry != null) {
                    val queue = podcastEntries.sortedByDescending { it.generatedAt ?: it.createdAt }
                    onExpandPodcastFullScreen(entry, queue)
                }
                stack.popWithSideEffects(viewModel, articleSession, articlePresentationTab)
            }
            Box(Modifier.fillMaxSize())
        }
        is ChildPaneRoute.HdrVerification -> {
            DebugHdrVerificationPage(
                onBack = { stack.popWithSideEffects(viewModel, articleSession, articlePresentationTab) },
            )
        }
        is ChildPaneRoute.LiveVerification -> {
            DebugLiveVerificationPage(
                onBack = { stack.popWithSideEffects(viewModel, articleSession, articlePresentationTab) },
            )
        }
        is ChildPaneRoute.ProfileReadingMore -> {
            com.xmankevin.lightspot.ui.screens.MyAiProfileReadingMoreScreen(
                onBack = { stack.popWithSideEffects(viewModel, articleSession, articlePresentationTab) },
                onOpenArticle = { link ->
                    stack.pushSettingsArticle(link, viewModel, articleSession, isDark)
                },
            )
        }
        is ChildPaneRoute.None -> Box(Modifier.size(0.dp))
    }
}
