@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
package com.xmankevin.lightspot

import android.content.Context
import com.xmankevin.lightspot.ui.screens.measureCostProbe
import com.xmankevin.lightspot.ui.adaptive.measureAtConfiguredOrientation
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
import com.xmankevin.lightspot.ui.business.IslandMiniPlayer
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
import com.xmankevin.lightspot.ui.unified.fluxParentRecede

@androidx.compose.runtime.Composable
internal fun LightSpotAppTabScaffold() {
    val c = LocalLightSpotAppChrome.current
    val frame = c.frame.value
    val selectedTab = frame.selectedTab
    val openSubPage = frame.openSubPage
    val useNavigationRail = frame.useNavigationRail
    val navVm = c.navVm
    val viewModel = c.homeViewModel
    val portraitChildOverlayHidesTabBar = frame.portraitChildOverlayHidesTabBar
    val applyTabSelection = c.applyTabSelection
    val navBarBottom = frame.navBarBottom
    val adaptiveShellChrome = c.adaptiveShellChrome
    val showArticleOverlay = frame.showArticleOverlay
    val portraitBottomTabScrollVisible = frame.portraitBottomTabScrollVisible
    val homeListState = c.homeListState
    val homePaneArticleListState = c.homePaneArticleListState
    val settingsSubPageScrollStates = c.settingsSubPageScrollStates
    val podcastTabListState = c.podcastTabListState
    val settingsChildPaneScrollStates = c.settingsChildPaneScrollStates
    val podcastChildPaneScrollStates = c.podcastChildPaneScrollStates
    val backToTopScrollInProgressState = c.backToTopScrollInProgressState
    val listBottomPadding = frame.listBottomPadding
    val podcastViewModel = c.podcastViewModel
    val playbackState = c.playbackState.value
    val podcastUiState = c.podcastUiState.value
    val podcastArticleMeta = c.podcastArticleMeta.value
    val scope = c.scope
    val context = c.appContext
    val settingsChildStack = c.settingsChildStack.value
    val podcastChildStack = c.podcastChildStack.value
    val expandedPodcastEntryLive = c.expandedPodcastEntryLive.value
    val playPodcastWithProgress = c.playPodcastWithProgress
    val homeNewsL2Slots = c.homeNewsL2Slots
    var aiSearchResultBackTarget by c.aiSearchResultBackTarget
    var expandedPodcastEntry by c.expandedPodcastEntry
    var expandedPodcastEntryId by c.expandedPodcastEntryId
    var lastExpandedPodcastEntry by c.lastExpandedPodcastEntry
    var expandedPodcastSourceTab by c.expandedPodcastSourceTab
    var expandedPodcastSourceSubPage by c.expandedPodcastSourceSubPage
    var expandedPodcastSourceArticleVisible by c.expandedPodcastSourceArticleVisible
    var expandedPodcastList by c.expandedPodcastList
    var expandedPodcastArtworkUri by c.expandedPodcastArtworkUri
                            val playingEntry = podcastUiState.podcasts.find { it.id == playbackState.currentPodcastId }
                            val miniProgress = if (playbackState.totalDurationMs > 0L) {
                                playbackState.currentPositionMs.toFloat() / playbackState.totalDurationMs.toFloat()
                            } else {
                                0f
                            }
                            val openMiniPlayer = {
                                val entry = playingEntry
                                if (entry != null) {
                                    expandedPodcastEntryId = entry.id
                                    expandedPodcastSourceTab = selectedTab
                                    expandedPodcastSourceSubPage = openSubPage
                                    expandedPodcastSourceArticleVisible = showArticleOverlay
                                    expandedPodcastEntry = entry
                                    lastExpandedPodcastEntry = entry
                                    expandedPodcastList = listOf(entry)
                                    expandedPodcastArtworkUri = resolvePodcastArtworkUri(context, entry)
                                }
                            }
                            var miniStopCountdown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                            var miniStopHide by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                            val miniCountdown by androidx.compose.animation.core.animateFloatAsState(
                                targetValue = if (miniStopCountdown) 0f else 1f,
                                animationSpec = androidx.compose.animation.core.tween(
                                    durationMillis = if (miniStopCountdown && !miniStopHide) 3000 else 0,
                                ),
                                label = "miniStopCountdown",
                            )
                            val playback = com.xmankevin.lightspot.ui.business.LocalPodcastPlayback.current
                            androidx.compose.runtime.LaunchedEffect(miniStopCountdown) {
                                if (!miniStopCountdown) return@LaunchedEffect
                                kotlinx.coroutines.delay(3000)
                                if (!miniStopCountdown) return@LaunchedEffect
                                miniStopHide = true
                                kotlinx.coroutines.delay(com.xmankevin.lightspot.ui.unified.MiniPlayerTravelMs.toLong())
                                if (!miniStopCountdown) return@LaunchedEffect
                                playback.stop()
                                miniStopHide = false
                                miniStopCountdown = false
                            }
                            val showMiniPlayer = playingEntry != null || miniStopCountdown
                            val miniPlayer: @Composable (Boolean) -> Unit = { growFromBottom ->
                                IslandMiniPlayer(
                                    progress = miniProgress,
                                    isPlaying = playbackState.isPlaying && !miniStopCountdown,
                                    onToggle = {
                                        if (miniStopCountdown) {
                                            miniStopCountdown = false
                                            miniStopHide = false
                                            playback.resume()
                                        } else if (playbackState.isPlaying) {
                                            playback.pause()
                                        } else {
                                            playback.resume()
                                        }
                                    },
                                    onStop = {
                                        if (miniStopCountdown) return@IslandMiniPlayer
                                        playback.pause()
                                        miniStopHide = false
                                        miniStopCountdown = true
                                    },
                                    onOpen = openMiniPlayer,
                                    visible = showMiniPlayer && !miniStopHide,
                                    stopCountdown = miniStopCountdown,
                                    countdownProgress = if (miniStopHide) 0f else miniCountdown,
                                    growFromBottom = growFromBottom,
                                )
                            }
                            val tabBarContent: @Composable () -> Unit = {
                                if (!portraitChildOverlayHidesTabBar) {
                                    if (useNavigationRail) {
                                        com.xmankevin.lightspot.ui.unified.UnifiedAdaptiveTabBar(
                                            items = DefaultBottomToolbarItems.map { it.toUnifiedTabBarItem() },
                                            selectedIndex = selectedTab,
                                            onItemSelected = applyTabSelection,
                                            useNavigationRail = true,
                                            orientationProgress = 1f,
                                            bottomBar = { visual, select ->
                                                BottomToolbarNavBar(
                                                    items = DefaultBottomToolbarItems,
                                                    selectedIndex = visual,
                                                    onItemSelected = select,
                                                )
                                            },
                                            railLeading = { miniPlayer(true) },
                                        )
                                    } else {
                                        val density = LocalDensity.current
                                        val portraitTabBarHeightPx = with(density) {
                                            com.xmankevin.lightspot.ui.unified.bottomToolbarPortraitScrollHideHeight(navBarBottom)
                                                .roundToPx()
                                                .toFloat()
                                        }
                                        val portraitTabBarOffsetY by animateFloatAsState(
                                            targetValue = if (portraitBottomTabScrollVisible) 0f else portraitTabBarHeightPx,
                                            animationSpec = tween(280, easing = FastOutSlowInEasing),
                                            label = "portraitBottomTabOffset",
                                        )
                                        Box(
                                            modifier = Modifier.graphicsLayer {
                                                translationY = portraitTabBarOffsetY
                                            },
                                        ) {
                                            com.xmankevin.lightspot.ui.unified.UnifiedAdaptiveTabBar(
                                                items = DefaultBottomToolbarItems.map { it.toUnifiedTabBarItem() },
                                                selectedIndex = selectedTab,
                                                onItemSelected = applyTabSelection,
                                                useNavigationRail = false,
                                                orientationProgress = 1f,
                                                bottomBar = { visual, select ->
                                                    BottomToolbarNavBar(
                                                        items = DefaultBottomToolbarItems,
                                                        selectedIndex = visual,
                                                        onItemSelected = select,
                                                        leadingSibling = { miniPlayer(false) },
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            androidx.compose.runtime.SideEffect {
                                if (!useNavigationRail || selectedTab == ArticlePresentationTab.SETTINGS) {
                                    adaptiveShellChrome.blendTopBarWithNavigationRail = false
                                    adaptiveShellChrome.measuredTopBarHeight = 0.dp
                                }
                            }
                            // 资讯 / 设置 L2 画在本脚手架之上、盖住整个栏目（含底栏）：栏目整体缩小压暗，
                            // 与统一弹窗 / 面板背后页面一套。正文、子栈压着外壳的那层由外壳统一做。
                            val tabsCoverDepth = when {
                                useNavigationRail -> 0
                                selectedTab == ArticlePresentationTab.HOME &&
                                    c.homeNewsL2.value !is com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route.None -> 1
                                selectedTab == ArticlePresentationTab.SETTINGS && openSubPage != null -> 1
                                expandedPodcastEntry != null -> 1
                                else -> 0
                            }
                            com.xmankevin.lightspot.ui.unified.AdaptiveScaffold(
                                useNavigationRail = useNavigationRail,
                                modifier = Modifier.fillMaxSize()
                                    .measureAtConfiguredOrientation(
                                        androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
                                            android.content.res.Configuration.ORIENTATION_LANDSCAPE,
                                    )
                                    .measureCostProbe("shell.scaffold")
                                    .fluxParentRecede(
                                    tabsCoverDepth,
                                    reportTo = com.xmankevin.lightspot.ui.unified.LocalFluxCoverCoordinator.current,
                                ),
                                contentPaddingStart = if (useNavigationRail) {
                                    com.xmankevin.lightspot.ui.adaptive.AdaptiveLayoutTokens.NavigationRailWidth
                                } else {
                                    0.dp
                                },
                                // v14810 QA：内容区不再按导航条整体上移——页面内容与页 Backdrop 延伸至屏底（沉浸），
                                // 列表可达性由列表自身 contentPadding（listBottomPadding 含 navBarBottom）保证
                                contentPaddingBottom = 0.dp,
                                tabBarVisible = useNavigationRail || !portraitChildOverlayHidesTabBar,
                                tabBar = tabBarContent,
                                content = {
                                    LightSpotHomeTabPagerLayers(
                                        modifier = Modifier.fillMaxSize(),
                                        selectedTab = selectedTab,
                                        onSelectedTabChange = { navVm.selectTab(it) },
                                        showArticleOverlay = showArticleOverlay,
                                        viewModel = viewModel,
                                        homeListState = homeListState,
                                        homePaneArticleListState = homePaneArticleListState,
                                        settingsSubPageScrollStates = settingsSubPageScrollStates,
                                        podcastTabListState = podcastTabListState,
                                        settingsChildPaneScrollStates = settingsChildPaneScrollStates,
                                        podcastChildPaneScrollStates = podcastChildPaneScrollStates,
                                        backToTopScrollInProgressState = backToTopScrollInProgressState,
                                        listBottomPadding = listBottomPadding,
                                        navBarBottom = navBarBottom,
                                        podcastViewModel = podcastViewModel,
                                        playbackState = playbackState,
                                        podcastUiState = podcastUiState,
                                        podcastArticleMeta = podcastArticleMeta,
                                        scope = scope,
                                        context = context,
                                        openSubPage = openSubPage,
                                        setOpenSubPage = { navVm.openSubPage(it) },
                                        onOpenAiSearchFromHome = {
                                            aiSearchResultBackTarget = null
                                            navVm.openSubPage("ai_search_result")
                                        },
                                        settingsChildStack = settingsChildStack,
                                        podcastChildStack = podcastChildStack,
                                        expandedPodcastSourceTab = expandedPodcastSourceTab,
                                        expandedPodcastEntry = expandedPodcastEntryLive,
                                        onCollapsePodcast = {
                                            expandedPodcastEntry = null
                                            expandedPodcastEntryId = null
                                        },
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
                                        onAdoptPlayingPodcastForPodcastTab = { entry ->
                                            expandedPodcastSourceTab = com.xmankevin.lightspot.data.article.ArticlePresentationTab.PODCAST
                                            expandedPodcastEntry = entry
                                            expandedPodcastEntryId = entry.id
                                            lastExpandedPodcastEntry = entry
                                        },
                                        playPodcastWithProgress = playPodcastWithProgress,
                                        homeNewsL2Slots = homeNewsL2Slots,
                                        settingsL2Pages = c.settingsL2Pages,
                                    )
                                },
                            )

}
