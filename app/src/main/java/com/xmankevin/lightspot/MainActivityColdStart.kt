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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.xmankevin.lightspot.ui.screens.HomeSearchViewModel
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
internal fun MainActivity.MainActivityColdStartContent() {
            val configVersion = configChangeCount.intValue
            val systemDark = isSystemInDarkTheme()
            var darkTheme by remember(systemDark) { mutableStateOf(systemDark) }
            var statusBarColorOverride by remember { mutableStateOf<androidx.compose.ui.graphics.Color?>(null) }
            val hdrDisplayEnabled by AppContainer.hdrDisplaySettingsDataStore.hdrDisplayEnabled
                .collectAsStateWithLifecycle(initialValue = true)
            LaunchedEffect(configVersion) {
                darkTheme = systemDark
            }
            var brandSplashReleased by remember { mutableStateOf(false) }
            var brandSplashFinished by remember { mutableStateOf(false) }
            SideEffect {
                updateStatusBarAppearance(darkTheme || !brandSplashFinished)
            }
            SideEffect {
                statusBarColorOverride?.let { color ->
                    @Suppress("DEPRECATION")
                    window.statusBarColor = color.toArgb()
                }
            }
            val hdrGlowOverlayCoordinator = remember { com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayCoordinator() }
            var hdrGlowOverlayReady by remember { mutableStateOf(false) }
            var retryTick by remember { mutableIntStateOf(0) }
            val migrationUi by AppContainer.migrationEngine.ui.collectAsStateWithLifecycle()
            val coldStartSurface = com.xmankevin.lightspot.core.migration.ColdStartHomeGate.surface(
                showProgressChrome = migrationUi.showProgressChrome,
                failed = migrationUi.failed,
                blockingHome = migrationUi.blockingHome,
                phase = migrationUi.phase,
                terminalSuccess = AppContainer.migrationEngine.peekSucceededOrNothingToDo(),
            )
            val showDatabaseUpgrade =
                coldStartSurface == com.xmankevin.lightspot.core.migration.ColdStartSurface.UPGRADE
            val showHome =
                coldStartSurface == com.xmankevin.lightspot.core.migration.ColdStartSurface.HOME
            val reduceMotion = remember {
                com.xmankevin.lightspot.ui.screens.startup.ColdStartAccessibilityPolicy.isReduceMotion(
                    Settings.Global.getFloat(
                        contentResolver,
                        Settings.Global.ANIMATOR_DURATION_SCALE,
                        1f,
                    ),
                )
            }
            var seenDatabaseUpgrade by remember { mutableStateOf(false) }
            var upgradeHandoffFinished by remember { mutableStateOf(false) }
            var homeReadyForUpgradeHandoff by remember { mutableStateOf(false) }
            var latchedUpgradeUi by remember {
                mutableStateOf<com.xmankevin.lightspot.core.migration.MigrationPublicUi?>(null)
            }
            val feedPeekReady by AppContainer.coldStartFeed.homePeekReady.collectAsStateWithLifecycle()
            val inboxPeekReady by AppContainer.inboxTriageDataStore.homeDisplayPeekReady.collectAsStateWithLifecycle()
            val signaturesPeekReady by AppContainer.anomalyDismissStore.readSignaturesPeekReady.collectAsStateWithLifecycle()
            SideEffect {
                if (showDatabaseUpgrade) {
                    seenDatabaseUpgrade = true
                    latchedUpgradeUi = migrationUi
                }
            }
            val upgradeHandoffVisible = com.xmankevin.lightspot.core.migration.UpgradeHomeHandoffPolicy
                .shouldShowOverlay(seenDatabaseUpgrade, showHome, upgradeHandoffFinished)
            LaunchedEffect(feedPeekReady) {
                if (!feedPeekReady) return@LaunchedEffect
                withFrameNanos { }
                withFrameNanos { }
                withFrameNanos { }
                hdrGlowOverlayReady = true
            }
            LaunchedEffect(retryTick) {
                if (retryTick == 0 && AppContainer.migrationEngine.peekSucceededOrNothingToDo()) {
                    AppContainer.coldStartFeed.ensureColdStartFeedBootstrapStarted()
                    return@LaunchedEffect
                }
                withContext(Dispatchers.IO) {
                    var attempt = 0
                    while (true) {
                        val result = AppContainer.migrationEngine.run()
                        when (result) {
                            is com.xmankevin.lightspot.core.migration.MigrationRunResult.Succeeded,
                            com.xmankevin.lightspot.core.migration.MigrationRunResult.NothingToDo,
                            -> {
                                AppContainer.coldStartFeed.ensureColdStartFeedBootstrapStarted()
                                break
                            }
                            is com.xmankevin.lightspot.core.migration.MigrationRunResult.Failed -> {
                                val retry = com.xmankevin.lightspot.core.migration.ColdStartMigrationFailurePolicy
                                    .shouldAutoRetry(
                                        result.kind,
                                        attempt,
                                        stallWriterReleased = result.writerReleased,
                                    )
                                if (retry) {
                                    attempt++
                                    continue
                                }
                                break
                            }
                            com.xmankevin.lightspot.core.migration.MigrationRunResult.RejectedDifferentTarget ->
                                break
                        }
                    }
                }
            }
            val hdrSurfaceOverscrollFactory = remember { HdrSurfaceSafeOverscrollFactory() }
            val shellNavVm: AppShellNavigationViewModel = viewModel()
            com.xmankevin.lightspot.ui.shell.LightSpotShellRoot(
                hdrDisplayEnabled = hdrDisplayEnabled,
                hdrGlowOverlayCoordinator = hdrGlowOverlayCoordinator,
                paneDrag = shellNavVm.paneDrag,
                candybarOrientation = candybarOrientation,
                overscrollFactory = hdrSurfaceOverscrollFactory,
            ) {
                if (hdrGlowOverlayReady && showHome) {
                    if (!upgradeHandoffVisible) {
                        com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayRoot(
                            layerHdr = com.xmankevin.lightspot.ui.business.rememberHdrGlowLayerHdr(),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                LightSpotTheme(
                    darkTheme = darkTheme,
                    statusBarColorOverride = statusBarColorOverride
                ) {
                    Box(Modifier.fillMaxSize()) {
                    when {
                        showDatabaseUpgrade -> {
                            com.xmankevin.lightspot.ui.screens.startup.DatabaseUpgradeScreen(
                                ui = migrationUi,
                                onRetry = { retryTick++ },
                                onExit = { finish() },
                                onUpgradeChromeFirstFrame = { brandSplashReleased = true },
                            )
                        }
                        showHome -> {
                            val bootPeek = AppContainer.coldStartFeed.peekColdStartFeedBootstrap()
                            if (!com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldAttachHomeTree(
                                    true,
                                    feedPeekReady,
                                    inboxPeekReady,
                                    signaturesPeekReady,
                                    bootPeek?.inboxLayout != null,
                                    feedEmpty = bootPeek != null && bootPeek.items.isEmpty(),
                                )) {
                                Box(Modifier.fillMaxSize())
                            } else {
                            val articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel =
                                viewModel(factory = com.xmankevin.lightspot.ui.article.ArticleSessionViewModel.Factory())
                            val homeSearch: HomeSearchViewModel = viewModel(
                                factory = HomeSearchViewModel.Factory(articleSession.sessionWriter),
                            )
                            val viewModel: HomeViewModel = viewModel(
                                factory = HomeViewModel.Factory(articleSession, homeSearch),
                            )
                            homeViewModelRef = viewModel
                            articleSessionRef = articleSession
                            LightSpotApp(
                                viewModel = viewModel,
                                darkTheme = darkTheme,
                                onThemeToggle = { darkTheme = !darkTheme },
                                onStatusBarColorOverride = { statusBarColorOverride = it },
                                onFirstFrameReady = {
                                    brandSplashReleased = true
                                    reportFullyDrawn()
                                    android.util.Log.i("AppContainer", "onFirstFrameReady brandSplashReleased")
                                    AppContainer.startupGate.markReady()
                                    homeReadyForUpgradeHandoff = true
                                }
                            )
                            }
                        }
                        else -> {
                            check(
                                coldStartSurface ==
                                    com.xmankevin.lightspot.core.migration.ColdStartSurface.HOLD_SPLASH,
                            )
                            Box(Modifier.fillMaxSize())
                        }
                    }
                    if (upgradeHandoffVisible) {
                        val overlayUi = latchedUpgradeUi ?: migrationUi
                        com.xmankevin.lightspot.ui.screens.startup.DatabaseUpgradeHandoffOverlay(
                            ui = overlayUi,
                            homeFirstFrameReady = homeReadyForUpgradeHandoff,
                            reduceMotion = reduceMotion,
                            onFinished = { upgradeHandoffFinished = true },
                        )
                    }
                    if (!brandSplashFinished) {
                        com.xmankevin.lightspot.ui.screens.startup.ColdStartBrandSplash(
                            released = brandSplashReleased,
                            darkTheme = darkTheme,
                            reduceMotion = reduceMotion,
                            onFirstComposition = { keepSplashScreen.value = false },
                            onFinished = { brandSplashFinished = true },
                            modifier = Modifier.zIndex(2f),
                        )
                    }
                    }
                }
            }
}

internal fun ComponentActivity.installKeptColdStartSplash(keepOnScreen: () -> Boolean) {
    check(!com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldSkipSplashExitTransition())
    installSplashScreen().setKeepOnScreenCondition { keepOnScreen() }
}
