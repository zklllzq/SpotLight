@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
package com.xmankevin.lightspot

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.CompositionLocalProvider
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.isOwnedByTab
import com.xmankevin.lightspot.data.article.homePaneArticle
import com.xmankevin.lightspot.data.article.ownerTabOrHome
import com.xmankevin.lightspot.ui.adaptive.computePortraitOverlayVisibility
import com.xmankevin.lightspot.ui.adaptive.PortraitOverlayArticle
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import com.xmankevin.lightspot.ui.adaptive.overlayArticleLinkOrNull
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackOverlay
import com.xmankevin.lightspot.ui.adaptive.overlayRouteOrNull
import com.xmankevin.lightspot.ui.adaptive.popWithSideEffects
import com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore
import com.xmankevin.lightspot.ui.unified.fluxEdgeBack
import com.xmankevin.lightspot.ui.unified.behindOverlayPageBackdrop
import com.xmankevin.lightspot.ui.unified.LocalSharedArticleKey
import com.xmankevin.lightspot.ui.components.GlobalPanelHost
import com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.components.LocalPanelCoordinator
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.rememberOverlayBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.applyUnifiedOverlayBackdropBlur
import kotlin.math.max
import com.xmankevin.lightspot.ui.unified.UnifiedSharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import com.xmankevin.lightspot.ui.unified.hdr.HdrSurfaceSafeOverscrollFactory
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.geometry.Offset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.activity.compose.BackHandler
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.ui.business.DefaultBottomToolbarItems
import com.xmankevin.lightspot.ui.business.BottomToolbarNavBar
import com.xmankevin.lightspot.ui.business.toUnifiedTabBarItem
import com.xmankevin.lightspot.ui.unified.LocalProgrammaticScrollInProgress
import com.xmankevin.lightspot.ui.business.NotInterestedConfirmDialog
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.orchestration.ScreenStateMonitor
import com.xmankevin.lightspot.data.article.autocache.ArticleAutoCacheRuntimeScheduler
import com.xmankevin.lightspot.util.power.PowerThermalTelemetry
import com.xmankevin.lightspot.util.platform.LiveUpdatePermissionHelper
import com.xmankevin.lightspot.ui.screens.PodcastFullScreen
import com.xmankevin.lightspot.ui.screens.PodcastCapabilityToastEffect
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import com.xmankevin.lightspot.data.podcast.toPlaybackState
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.navigation.NavTransitions
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.ArticleFullscreenGalleryController
import com.xmankevin.lightspot.ui.screens.ArticleFullscreenGalleryHost
import com.xmankevin.lightspot.ui.screens.LocalArticleFullscreenGalleryController
import com.xmankevin.lightspot.data.podcast.resolvePodcastArtworkUri
import com.xmankevin.lightspot.util.video.AppEmbeddedVideoBackgroundPause
import com.xmankevin.lightspot.ui.LightSpotHomeTabPagerLayers
import com.xmankevin.lightspot.ui.PortraitHomeNewsL2Overlay
import com.xmankevin.lightspot.ui.rememberHomeNewsL2Slots
import com.xmankevin.lightspot.ui.HomeSnapshotDrawMode
import com.xmankevin.lightspot.ui.resolveHomeSnapshotDrawMode
import com.xmankevin.lightspot.ui.adaptive.rememberLightSpotAdaptiveInfo
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import com.xmankevin.lightspot.ui.adaptive.LightSpotAdaptiveInfo
import com.xmankevin.lightspot.ui.adaptive.AdaptiveLayoutTokens
import com.xmankevin.lightspot.ui.unified.AdaptiveScaffold
import com.xmankevin.lightspot.ui.unified.chrome.AdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import android.app.Activity
import com.xmankevin.lightspot.ui.theme.LightSpotTheme
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.setValue

@androidx.compose.runtime.Composable
internal fun LightSpotAppPortraitOverlays() {
    val c = LocalLightSpotAppChrome.current
    val frame = c.frame.value
    val selectedTab = frame.selectedTab
    val openSubPage = frame.openSubPage
    val useNavigationRail = frame.useNavigationRail
    val navVm = c.navVm
    val viewModel = c.homeViewModel
    val sessionState = c.sessionState.value
    val panelCoordinator = c.panelCoordinator
    val settingsChildStack = c.settingsChildStack.value
    val podcastChildStack = c.podcastChildStack.value
    val showArticleOverlay = frame.showArticleOverlay
    val portraitArticleOverlayVisible = frame.portraitArticleOverlayVisible
    val portraitPodcastFullScreenVisible = frame.portraitPodcastFullScreenVisible
    val settingsPortraitChildOverlayActive = frame.settingsPortraitChildOverlayActive
    val podcastPortraitChildOverlayActive = frame.podcastPortraitChildOverlayActive
    val settingsChildPaneScrollStates = c.settingsChildPaneScrollStates
    val podcastChildPaneScrollStates = c.podcastChildPaneScrollStates
    val homePaneArticleListState = c.homePaneArticleListState
    val podcastViewModel = c.podcastViewModel
    val playbackState = c.playbackState.value
    val podcastUiState = c.podcastUiState.value
    val scope = c.scope
    val context = c.appContext
    val articlePresentationTab = frame.articlePresentationTab
    val isArticleClosing = frame.isArticleClosing
    val sharedArticleKey = frame.sharedArticleKey
    val expandedPodcastEntryLive = c.expandedPodcastEntryLive.value
    val displayEntry = c.displayEntry.value
    val pendingNotInterestedRequest = c.pendingNotInterestedRequest.value
    val articleFullscreenGalleryController = c.articleFullscreenGalleryController
    val onUnhideHiddenTag = c.onUnhideHiddenTag
    val closeExpandedPodcast = c.closeExpandedPodcast
    val edgeArticleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val playPodcastWithProgress = c.playPodcastWithProgress
    var aiSearchResultBackTarget by c.aiSearchResultBackTarget
    var expandedPodcastEntry by c.expandedPodcastEntry
    var expandedPodcastEntryId by c.expandedPodcastEntryId
    var lastExpandedPodcastEntry by c.lastExpandedPodcastEntry
    var expandedPodcastSourceTab by c.expandedPodcastSourceTab
    var expandedPodcastSourceSubPage by c.expandedPodcastSourceSubPage
    var expandedPodcastSourceArticleVisible by c.expandedPodcastSourceArticleVisible
    var expandedPodcastList by c.expandedPodcastList
    var expandedPodcastArtworkUri by c.expandedPodcastArtworkUri
    run {
                    if (!useNavigationRail) {
                    // 竖屏设置 Tab 资讯/推理详情子级覆盖层：外层 FluxGrowPage 承载长出 / 收回，收回播完才卸；
                    // ChildPaneStackOverlay 内层不再重复 Push/Pop slide，避免双动画或 Pop 时内容瞬间清空导致无退出动画。
                    com.xmankevin.lightspot.ui.unified.FluxGrowPage(
                        visible = settingsPortraitChildOverlayActive,
                        modifier = Modifier
                            .zIndex(5f)
                            .behindOverlayPageBackdrop(),
                        onBack = {
                            settingsChildStack.popWithSideEffects(
                                viewModel,
                                edgeArticleSession,
                                com.xmankevin.lightspot.data.article.ArticlePresentationTab.SETTINGS,
                            )
                        },
                        anchorIdentity = com.xmankevin.lightspot.ui.adaptive.rememberChildStackLayerIdentity(
                            settingsChildStack,
                            com.xmankevin.lightspot.data.article.ArticlePresentationTab.SETTINGS,
                        ),
                    ) {
                        run {
                            val settingsPortraitDark = isSystemInDarkTheme()
                            com.xmankevin.lightspot.ui.unified.PortraitForegroundPageCaptureHost {
                            ChildPaneStackOverlay(
                                stack = settingsChildStack,
                                viewModel = viewModel,
                                podcastViewModel = podcastViewModel,
                                playbackState = playbackState,
                                podcastEntries = podcastUiState.podcasts,
                                context = context,
                                scope = scope,
                                isDark = settingsPortraitDark,
                                articlePresentationTab = ArticlePresentationTab.SETTINGS,
                                externalHorizontalTransition = true,
                                childPaneScrollStates = settingsChildPaneScrollStates,
                                onOpenAiSearchFromHome = {
                                    // 统一数据源：AI 搜索结果只读 viewModel.search.aiSearchResults（问题1）。
                                    aiSearchResultBackTarget = null
                                    navVm.openSubPage("ai_search_result")
                                },
                                playPodcastWithProgress = playPodcastWithProgress,
                                onExpandPodcastFullScreen = { entry, list ->
                                    FluxGrowOriginStore.podcastMiniArmed = false
                                    expandedPodcastEntryId = entry.id
                                    expandedPodcastSourceTab = selectedTab
                                    expandedPodcastSourceSubPage = openSubPage
                                    expandedPodcastSourceArticleVisible = showArticleOverlay
                                    expandedPodcastEntry = entry
                                    lastExpandedPodcastEntry = entry
                                    expandedPodcastList = list
                                    expandedPodcastArtworkUri = resolvePodcastArtworkUri(context, entry)
                                },
                            )
                            }
                        }
                    }

                    com.xmankevin.lightspot.ui.unified.FluxGrowPage(
                        visible = podcastPortraitChildOverlayActive,
                        modifier = Modifier
                            .zIndex(5f)
                            .behindOverlayPageBackdrop(),
                        // 播客全页盖在这篇文章上时，返回先收播客页，不能先把底下的文章关掉。
                        backEnabled = podcastPortraitChildOverlayActive && expandedPodcastEntry == null,
                        onBack = {
                            podcastChildStack.popWithSideEffects(
                                viewModel,
                                edgeArticleSession,
                                com.xmankevin.lightspot.data.article.ArticlePresentationTab.PODCAST,
                            )
                        },
                        anchorIdentity = com.xmankevin.lightspot.ui.adaptive.rememberChildStackLayerIdentity(
                            podcastChildStack,
                            com.xmankevin.lightspot.data.article.ArticlePresentationTab.PODCAST,
                        ),
                    ) {
                        run {
                            val podcastPortraitDark = isSystemInDarkTheme()
                            com.xmankevin.lightspot.ui.unified.PortraitForegroundPageCaptureHost {
                            ChildPaneStackOverlay(
                                stack = podcastChildStack,
                                viewModel = viewModel,
                                podcastViewModel = podcastViewModel,
                                playbackState = playbackState,
                                podcastEntries = podcastUiState.podcasts,
                                context = context,
                                scope = scope,
                                isDark = podcastPortraitDark,
                                articlePresentationTab = ArticlePresentationTab.PODCAST,
                                externalHorizontalTransition = true,
                                childPaneScrollStates = podcastChildPaneScrollStates,
                                onOpenAiSearchFromHome = {
                                    // 统一数据源：AI 搜索结果只读 viewModel.search.aiSearchResults（问题1）。
                                    aiSearchResultBackTarget = null
                                    navVm.openSubPage("ai_search_result")
                                    navVm.selectTab(ArticlePresentationTab.SETTINGS)
                                },
                                playPodcastWithProgress = playPodcastWithProgress,
                                onExpandPodcastFullScreen = { entry, list ->
                                    FluxGrowOriginStore.podcastMiniArmed = false
                                    expandedPodcastEntryId = entry.id
                                    expandedPodcastSourceTab = selectedTab
                                    expandedPodcastSourceSubPage = openSubPage
                                    expandedPodcastSourceArticleVisible = showArticleOverlay
                                    expandedPodcastEntry = entry
                                    lastExpandedPodcastEntry = entry
                                    expandedPodcastList = list
                                    expandedPodcastArtworkUri = resolvePodcastArtworkUri(context, entry)
                                },
                            )
                            }
                        }
                    }

                    // Fix 4: 播客 Flow 提到 AnimatedVisibility 外层，避免每次开文章重新订阅
                    val allPodcasts = podcastUiState.allPodcasts
                    val articlePodcastEntry = remember(sessionState.article.selectedArticle?.link, allPodcasts) {
                        sessionState.article.selectedArticle?.link?.let { link ->
                            allPodcasts.firstOrNull { it.articleLink == link }
                        }
                    }
                    val composePortraitArticleOverlayOnTab =
                        com.xmankevin.lightspot.ui.adaptive.shouldComposePortraitArticleDetailOverlay(
                            useNavigationRail = false,
                            selectedTab = selectedTab,
                            articlePresentationTab = articlePresentationTab,
                            hasArticleSession = sessionState.article.selectedArticle != null ||
                                isArticleClosing,
                        )
                    var portraitArticleOverlaySnapHideArmed by remember { mutableStateOf(false) }
                    androidx.compose.runtime.SideEffect {
                        if (composePortraitArticleOverlayOnTab) {
                            portraitArticleOverlaySnapHideArmed = true
                        }
                    }
                    androidx.compose.runtime.LaunchedEffect(composePortraitArticleOverlayOnTab) {
                        if (!composePortraitArticleOverlayOnTab && portraitArticleOverlaySnapHideArmed) {
                            withFrameNanos { }
                            portraitArticleOverlaySnapHideArmed = false
                        }
                    }
                    val retainPortraitArticleOverlayHost =
                        com.xmankevin.lightspot.ui.adaptive.shouldRetainPortraitArticleOverlayHost(
                            composeOnOwningTab = composePortraitArticleOverlayOnTab,
                            snapHideArmed = portraitArticleOverlaySnapHideArmed,
                        )
                    val snapHidePortraitArticleOverlay =
                        com.xmankevin.lightspot.ui.adaptive.shouldSnapHidePortraitArticleOverlay(
                            composeOnOwningTab = composePortraitArticleOverlayOnTab,
                            snapHideArmed = portraitArticleOverlaySnapHideArmed,
                        )
                    if (retainPortraitArticleOverlayHost) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(6f)
                            .behindOverlayPageBackdrop()
                            .graphicsLayer {
                                alpha = if (snapHidePortraitArticleOverlay) 0f else 1f
                            },
                    ) {
                    // 文章是前台页：设置里打开的资讯也压在设置子栈上，不得继承全局「设置子栈盖住」=true，否则回顶不组合。
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive provides false,
                    ) {
                    ArticleDetailOverlay(
                        visible = portraitArticleOverlayVisible,
                        sharedArticleKey = sharedArticleKey,
                        inPlaceArticleSwitch = sessionState.article.inPlaceArticleSwitch,
                        isArticleClosing = isArticleClosing,
                        fastPath = sessionState.article.suppressHeavyContentOverlayHoldForSnapshot,
                        articleListState = when (sessionState.article.presentationTab) {
                            ArticlePresentationTab.PODCAST ->
                                podcastChildPaneScrollStates.articleListState
                            ArticlePresentationTab.SETTINGS ->
                                settingsChildPaneScrollStates.articleListState
                            else -> homePaneArticleListState
                        },
                        viewModel = viewModel,
                        articlePodcastEntry = articlePodcastEntry,
                        playbackState = playbackState,
                        expandedPodcastEntry = expandedPodcastEntryLive,
                        podcastViewModel = podcastViewModel,
                        scope = scope,
                        context = context,
                        selectedArticle = sessionState.article.selectedArticle,
                        playPodcastWithProgress = playPodcastWithProgress,
                        onExpandFromArticle = { entry ->
                            FluxGrowOriginStore.podcastMiniArmed = false
                            expandedPodcastSourceTab = selectedTab
                            expandedPodcastSourceSubPage = openSubPage
                            expandedPodcastSourceArticleVisible = true
                            expandedPodcastEntry = entry
                            lastExpandedPodcastEntry = entry
                            expandedPodcastList = null
                            expandedPodcastArtworkUri = sessionState.article.selectedArticle?.imageUrl?.let { url -> android.net.Uri.parse(url) }
                        },
                    )
                    }
                    }
                    }
                    // 全屏播客放在 ArticleScreen 之上，从文章页点击展开时能盖住文章页；收起时由统一层用上次条目播完 exit 动效。
                    // 与横屏共用 [PodcastFullScreenSlideLayer]（竖向滑入/滑出 + 统一播放/拖动/切歌/倍速/收藏回调）。
                    com.xmankevin.lightspot.ui.unified.PortraitForegroundPageCaptureHost(
                        modifier = Modifier
                            .zIndex(7f)
                            .behindOverlayPageBackdrop(),
                        active = portraitPodcastFullScreenVisible,
                    ) {
                    com.xmankevin.lightspot.ui.screens.PodcastFullScreenSlideLayer(
                        visible = portraitPodcastFullScreenVisible,
                        entry = displayEntry,
                        trackQueue = expandedPodcastList,
                        playQueueCandidates = expandedPodcastList
                            ?: podcastUiState.podcasts.sortedByDescending { it.generatedAt ?: it.createdAt },
                        playbackState = playbackState,
                        context = context,
                        playPodcastWithProgress = playPodcastWithProgress,
                        onBack = { closeExpandedPodcast() },
                        onToggleFavorite = { ent ->
                            podcastViewModel.toggleFavorite(ent) { link ->
                                viewModel.ensureFavoriteWithSilentSummary(link)
                            }
                        },
                        artworkUriFor = { expandedPodcastArtworkUri ?: resolvePodcastArtworkUri(context, it) },
                    )
                    }
                    }
                pendingNotInterestedRequest?.let { pending ->
                    NotInterestedConfirmDialog(
                        articleTitle = pending.feedItem?.title?.takeIf { it.isNotBlank() } ?: pending.link,
                        onDismissRequest = { viewModel.dismissNotInterestedConfirm() },
                        onConfirm = { types, note -> viewModel.confirmNotInterested(types, note) },
                    )
                }
            ArticleFullscreenGalleryHost(controller = articleFullscreenGalleryController)
            GlobalPanelHost(
                panelCoordinator = panelCoordinator,
                onUnhideHiddenTag = onUnhideHiddenTag,
            )
            com.xmankevin.lightspot.ui.unified.UnifiedMenuOverlayLayer(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(com.xmankevin.lightspot.ui.unified.UnifiedMenuOverlayZIndex),
            )
            com.xmankevin.lightspot.ui.unified.UnifiedDialogAbovePanelWindow(
                layerHdr = com.xmankevin.lightspot.ui.business.rememberHdrGlowLayerHdr(),
            )
            com.xmankevin.lightspot.ui.unified.UnifiedDialogOverlayLayer(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(com.xmankevin.lightspot.ui.unified.UnifiedDialogOverlayZIndex),
            )
            // 进程级 WAF 解锁：同窗隐形 WebView，不随文章页离树而中断。
            com.xmankevin.lightspot.ui.business.ArticleWafUnlockHost()
            // 须在导航类 BackHandler 之后组合：IME/刚收起宽限期内优先消费返回，避免 OEM 键盘「收起」退后台。
            com.xmankevin.lightspot.ui.unified.ImeBackGuard()
    }
}
