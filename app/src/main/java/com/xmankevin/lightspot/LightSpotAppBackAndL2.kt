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
internal fun LightSpotAppBackAndL2() {
    val c = LocalLightSpotAppChrome.current
    val frame = c.frame.value
    val selectedTab = frame.selectedTab
    val openSubPage = frame.openSubPage
    val useNavigationRail = frame.useNavigationRail
    val navVm = c.navVm
    val viewModel = c.homeViewModel
    val articleSession = c.articleSession
    val homeState = c.homeState.value
    val settingsChildStack = c.settingsChildStack.value
    val podcastChildStack = c.podcastChildStack.value
    val darkTheme = frame.darkTheme
    val showArticleOverlay = frame.showArticleOverlay
    val showPortraitSettingsSubPages = frame.showPortraitSettingsSubPages
    val portraitGlobalArticleDetailVisible = frame.portraitGlobalArticleDetailVisible
    val portraitArticleOverlayVisible = frame.portraitArticleOverlayVisible
    val portraitPodcastFullScreenVisible = frame.portraitPodcastFullScreenVisible
    val homeNewsL2 = c.homeNewsL2.value
    val homeNewsL2Slots = c.homeNewsL2Slots
    val settingsSubPageScrollStates = c.settingsSubPageScrollStates
    val podcastUiState = c.podcastUiState.value
    val articlePodcastLinks = c.articlePodcastLinks.value
    val closeExpandedPodcast = c.closeExpandedPodcast
    val context = c.appContext
    var returnToSubPage by c.returnToSubPage
    var aiSearchResultBackTarget by c.aiSearchResultBackTarget
    var expandedPodcastSourceTab by c.expandedPodcastSourceTab
    var expandedPodcastSourceSubPage by c.expandedPodcastSourceSubPage
    var expandedPodcastSourceArticleVisible by c.expandedPodcastSourceArticleVisible
    var expandedPodcastEntry by c.expandedPodcastEntry
    var lastExpandedPodcastEntry by c.lastExpandedPodcastEntry
    var expandedPodcastList by c.expandedPodcastList
    var expandedPodcastArtworkUri by c.expandedPodcastArtworkUri
    run {
                            val landscapePodcastAtRoot = useNavigationRail &&
                                selectedTab == com.xmankevin.lightspot.data.article.ArticlePresentationTab.PODCAST &&
                                podcastChildStack.overlayRouteOrNull() == null &&
                                expandedPodcastEntry == null
                            UnifiedBackHandler(
                                enabled = landscapePodcastAtRoot ||
                                    (selectedTab != 0 && openSubPage == null && !portraitGlobalArticleDetailVisible),
                            ) {
                                navVm.selectTab(0)
                            }
                            com.xmankevin.lightspot.ui.unified.UnifiedPageBackHandler(
                                enabled = !useNavigationRail &&
                                    selectedTab == 2 &&
                                    settingsChildStack.overlayRouteOrNull() != null,
                            ) {
                                settingsChildStack.popWithSideEffects(viewModel, articleSession, ArticlePresentationTab.SETTINGS)
                            }
                            com.xmankevin.lightspot.ui.unified.UnifiedPageBackHandler(
                                enabled = !useNavigationRail &&
                                    selectedTab == ArticlePresentationTab.PODCAST &&
                                    portraitArticleOverlayVisible &&
                                    podcastChildStack.overlayRouteOrNull() == null &&
                                    expandedPodcastEntry == null,
                            ) {
                                articleSession.closeArticle()
                            }
                            val popPortraitSettingsL2: () -> Unit = {
                                if (openSubPage == "ai_search_result") {
                                    navVm.returnToSubPage(aiSearchResultBackTarget)
                                    aiSearchResultBackTarget = null
                                    returnToSubPage = null
                                } else {
                                    navVm.openSubPage(null)
                                }
                            }
                            val portraitSettingsL2BackEnabled = showPortraitSettingsSubPages &&
                                openSubPage != null &&
                                !portraitGlobalArticleDetailVisible &&
                                settingsChildStack.overlayRouteOrNull() == null
                            com.xmankevin.lightspot.ui.unified.UnifiedPageBackHandler(
                                enabled = portraitSettingsL2BackEnabled,
                                onBack = popPortraitSettingsL2,
                            )
                            UnifiedBackHandler(enabled = portraitPodcastFullScreenVisible) {
                                closeExpandedPodcast()
                            }
                            if (!useNavigationRail) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .zIndex(4f)
                                ) {
                                // 设置 L2 / 竖屏资讯 L2 在 Scaffold 外：注册前台 Page，Dialog 采当前子页而非 Tab 底层
                                com.xmankevin.lightspot.ui.unified.PortraitForegroundPageCaptureHost(
                                    active = (showPortraitSettingsSubPages && openSubPage != null) ||
                                        (selectedTab == ArticlePresentationTab.HOME &&
                                            homeNewsL2 !is HomeNewsL2Route.None),
                                ) {
                                val portraitSettingsL2Callbacks = com.xmankevin.lightspot.ui.adaptive.rememberPortraitSettingsL2Callbacks(
                                    onBack = popPortraitSettingsL2,
                                    onAiSearchBack = popPortraitSettingsL2,
                                    setOpenSubPage = { navVm.openSubPage(it) },
                                    setReturnToSubPage = { returnToSubPage = it },
                                    setAiSearchResultBackTarget = { aiSearchResultBackTarget = it },
                                    openSubPage = openSubPage,
                                    viewModel = viewModel,
                                    settingsChildStack = settingsChildStack,
                                    isDark = darkTheme,
                                    onExpandPodcastFromInference = { taskId ->
                                        val entry = podcastUiState.podcasts.find { it.id == taskId }
                                        if (entry != null) {
                                            FluxGrowOriginStore.podcastMiniArmed = false
                                            expandedPodcastSourceTab = selectedTab
                                            expandedPodcastSourceSubPage = "inference_tasks"
                                            expandedPodcastSourceArticleVisible = false
                                            expandedPodcastEntry = entry
                                            lastExpandedPodcastEntry = entry
                                            expandedPodcastList = listOf(entry)
                                            expandedPodcastArtworkUri = resolvePodcastArtworkUri(context, entry)
                                        }
                                    },
                                )
                                com.xmankevin.lightspot.ui.adaptive.PortraitSettingsL2Host(
                                    visible = showPortraitSettingsSubPages,
                                    openSubPage = openSubPage,
                                    callbacks = portraitSettingsL2Callbacks,
                                    pages = c.settingsL2Pages,
                                    settingsChildStack = settingsChildStack,
                                    isDark = darkTheme,
                                )
                            // 仅在「从文章页关闭」时恢复子页（避免从推理列表进入 AI 搜索结果时因 returnToSubPage 非空被误当作需恢复而立即返回）
                            var wasShowingArticle by remember { mutableStateOf(false) }
                            LaunchedEffect(showArticleOverlay) {
                                if (wasShowingArticle && !showArticleOverlay && returnToSubPage != null) {
                                    val target = returnToSubPage
                                    returnToSubPage = null
                                    delay(NavTransitions.DETAIL_TRANSITION_DURATION_MS.toLong() + 24L)
                                    navVm.openSubPage(target)
                                    if (target == "podcast") navVm.selectTab(1)
                                }
                                wasShowingArticle = showArticleOverlay
                            }
                            // 竖屏资讯 L2（专题 / AI 搜索）：与设置 L2 同层盖住仍挂着的底栏再滑入。
                            // 禁止 tabBarVisible=false 抢在进场前卸 TAB。
                            PortraitHomeNewsL2Overlay(
                                visible = selectedTab == ArticlePresentationTab.HOME &&
                                    homeNewsL2 !is HomeNewsL2Route.None,
                                route = homeNewsL2,
                                slots = homeNewsL2Slots,
                                backEnabled = !portraitGlobalArticleDetailVisible,
                                onBack = { navVm.closeHomeNewsL2() },
                            )
                            } // PortraitForegroundPageCaptureHost content
                        } // Box
                    } // !useNavigationRail
    }
}
