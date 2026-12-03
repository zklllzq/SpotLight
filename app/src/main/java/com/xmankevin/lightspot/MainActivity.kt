package com.xmankevin.lightspot

import com.xmankevin.lightspot.ui.shell.ShellHostViewModel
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
import androidx.activity.compose.setContent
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
import com.xmankevin.lightspot.data.article.articleCovering
import com.xmankevin.lightspot.data.article.homePaneArticle
import com.xmankevin.lightspot.data.article.ownerTabOrHome
import com.xmankevin.lightspot.ui.adaptive.computePortraitOverlayVisibility
import com.xmankevin.lightspot.ui.business.syncArticlePdfScrollSessions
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
import com.xmankevin.lightspot.ui.unified.drawWithDialogBehindPageScale
import com.xmankevin.lightspot.ui.unified.fluxParentRecede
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
import com.xmankevin.lightspot.ui.unified.ProvideListScrollFlags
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
import com.xmankevin.lightspot.ui.screens.rememberHomeSearchViewModel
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
import androidx.compose.runtime.setValue





class MainActivity : ComponentActivity() {
    @Volatile
    internal var homeViewModelRef: HomeViewModel? = null
    internal var articleSessionRef: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel? = null

    internal val configChangeCount = mutableIntStateOf(0)
    /** 系统启动层只盖到品牌启动页首次组合，之后由系统自行移除；品牌页再盖到首页首帧。资讯预热在 Application 里与启动并行，不挡进页。 */
    internal val keepSplashScreen = mutableStateOf(true)

    internal var lastOrientation = Configuration.ORIENTATION_UNDEFINED

    /** 直板机方向状态（图片全屏计数 + Debug 横屏开关）：Activity 持有，经 LightSpotShellRoot 下发。 */
    internal val candybarOrientation = com.xmankevin.lightspot.ui.adaptive.CandybarOrientationState()

    /**
     * 启动后主动请求通知 + Live Update；回调广播状态变化（权限页双刷之一），拒绝不挡进页、不挡首页。
     * 必须在 Activity 创建期 register，不得等到进权限检查页。
     */
    internal val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        // 未授权不阻挡；但须广播让权限页立即重读（v14810 bug4）
        LiveUpdatePermissionHelper.notifyPermissionRequestFinished()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        com.xmankevin.lightspot.cli.CliHost.windowHasFocus = hasFocus
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        lastOrientation = newConfig.orientation
        com.xmankevin.lightspot.ui.screens.markRotationConfigChange()
        super.onConfigurationChanged(newConfig)
        configChangeCount.intValue++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installKeptColdStartSplash { keepSplashScreen.value }
        super.onCreate(savedInstanceState)
        lastOrientation = resources.configuration.orientation
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // 主窗口保持 SDR（COLOR_MODE_DEFAULT）；HDR 仅在局部 SurfaceView 载体按需启用（1.4.7.09 局部 HDR 架构）。
        // 整窗 HDR 会导致 SDR 内容被系统 dimming 压暗、功耗升高、设备发热、截图变 SDR。
        setupImmersiveBars()
        com.xmankevin.lightspot.util.perf.WindowRefreshRateCoordinator.attach(window, display)
        com.xmankevin.lightspot.util.perf.NavigationPerfBooster.init(this, window)
        com.xmankevin.lightspot.cli.CliFrameMetrics.attach(window)
        com.xmankevin.lightspot.ui.screens.attachRotationFrameProbe(window)

        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                com.xmankevin.lightspot.cli.CliHost.activityResumed = true
                ScreenStateMonitor.refresh(this@MainActivity)
                val app = application as? LightSpotApp
                val overlayHadMaskedProcessStart = app?.isKeepAliveOverlayShowing() == true
                app?.dismissKeepAliveOverlayIfShowing()
                lifecycleScope.launch {
                    AppContainer.startupGate.awaitReady()
                    if (!owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                        return@launch
                    }
                    maybeRequestStartupNotificationPermissions()
                    com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate.setActivityResumed(true)
                    notifyCliPageReady()
                    if (overlayHadMaskedProcessStart) {
                        AppContainer.setLowMemoryPressure(false)
                        AppContainer.onAppResumed()
                        ArticleAutoCacheRuntimeScheduler.onAppForeground(this@MainActivity)
                        PowerThermalTelemetry.init(this@MainActivity)
                        PowerThermalTelemetry.start()
                    }
                }
            }

            override fun onPause(owner: LifecycleOwner) {
                com.xmankevin.lightspot.cli.CliHost.activityResumed = false
                com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate.setActivityResumed(false)
            }

            override fun onStop(owner: LifecycleOwner) {
                if (!isChangingConfigurations) {
                    com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().prepareBackgroundKeepAlive()
                }
            }
        })
        candybarOrientation.latchQaForceLandscape(intent)
        candybarOrientation.sync(this)
        handleQaOpenArticleIntent(intent)
        setContent {
            MainActivityColdStartContent()
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleQaOpenArticleIntent(intent)
    }

    override fun onNewIntent(intent: android.content.Intent, caller: android.app.ComponentCaller) {
        super.onNewIntent(intent, caller)
        setIntent(intent)
        handleQaOpenArticleIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        AppEmbeddedVideoBackgroundPause.onUserLeaveHostActivity()
    }

    /** 进程内只弹一次；自动化 extra 占名额但不弹，避免抢走焦点。 */
    internal fun maybeRequestStartupNotificationPermissions() {
        if (!LiveUpdatePermissionHelper.takeStartupPromptSlot()) return
        val toRequest = LiveUpdatePermissionHelper.runtimePermissionsToRequest(this)
        if (toRequest.isEmpty()) return
        notificationPermissionLauncher.launch(toRequest)
    }

    /** Debug manual-qa：adb -e qa_open_article_link <url> 打开缓存文章（须已在 feed 缓存）。 */
    internal fun handleQaOpenArticleIntent(intent: android.content.Intent?) {
        if (!BuildConfig.DEBUG) return
        val link = intent?.getStringExtra(EXTRA_QA_OPEN_ARTICLE_LINK)?.takeIf { it.isNotBlank() } ?: return
        lifecycleScope.launch {
            repeat(40) {
                val cached = withContext(Dispatchers.IO) {
                    AppContainer.feedRepository.getCachedItemByLink(link)
                }
                if (cached != null) {
                    repeat(80) {
                        if (articleSessionRef != null) {
                            articleSessionRef?.openArticleByLink(cached.link, isDark = false)
                            android.util.Log.i("ManualQa", "qa_open_article_link opened link=${cached.link}")
                            return@launch
                        }
                        delay(250)
                    }
                    return@launch
                }
                delay(500)
            }
            android.util.Log.w("ManualQa", "qa_open_article_link not in cache: $link")
        }
    }

    companion object {
        const val EXTRA_QA_OPEN_ARTICLE_LINK = "qa_open_article_link"
    }

    @Suppress("DEPRECATION")
    internal fun setupImmersiveBars() {
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }

    internal fun updateStatusBarAppearance(darkTheme: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !darkTheme
        controller.isAppearanceLightNavigationBars = !darkTheme
    }

    internal fun notifyCliPageReady() {
        if (!BuildConfig.DEBUG) return
        runCatching {
            Class.forName("com.xmankevin.lightspot.debug.cli.CliRuntime")
                .getMethod("markPageReady")
                .invoke(null)
        }
    }

}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LightSpotApp(
    viewModel: HomeViewModel,
    darkTheme: Boolean = isSystemInDarkTheme(),
    onThemeToggle: () -> Unit = {},
    onStatusBarColorOverride: (Color?) -> Unit = {},
    onFirstFrameReady: () -> Unit = {}
) {
        val context = LocalContext.current
        var composeAppContent by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            androidx.compose.runtime.withFrameNanos { }
            composeAppContent = true
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            androidx.compose.runtime.withFrameNanos { }
            onFirstFrameReady()
            val token = AppContainer.startupGate.requireReady()
            AppContainer.startDeferredRuntime(token)
            AppContainer.packedVectors.hydratePackedVectorIndexesAfterFirstFrame()
        }
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .semantics { testTagsAsResourceId = true },
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            if (!composeAppContent) {
                return@Surface
            }
            com.xmankevin.lightspot.ui.unified.hdr.HdrImageSurfaceOverlayProvider {
            com.xmankevin.lightspot.ui.unified.UnifiedMenuOverlayProvider {
            com.xmankevin.lightspot.ui.unified.UnifiedDialogOverlayProvider {
            val overlayBackdropHost = rememberOverlayBackdropHost()
            val articleFullscreenGalleryController = remember { ArticleFullscreenGalleryController() }
            val panelCoordinator: PanelCoordinatorViewModel =
                viewModel(factory = com.xmankevin.lightspot.ui.panel.PanelCoordinatorDependencies.factory())
            val navVm: AppShellNavigationViewModel = viewModel()
            androidx.compose.runtime.DisposableEffect(viewModel, navVm) {
                com.xmankevin.lightspot.ui.shell.HomeArticleRestoreBridge.bind { navVm.dropArticleRoute(it) }
                onDispose { com.xmankevin.lightspot.ui.shell.HomeArticleRestoreBridge.bind(null) }
            }
            WarmUpActivityScopedSettingsViewModels()
            val adaptiveShellChrome = remember { AdaptiveShellChromeState() }
            androidx.compose.runtime.SideEffect {
                com.xmankevin.lightspot.cli.CliHost.glassRoles = {
                    com.xmankevin.lightspot.cli.CliGlassRoles.capture(
                        page = adaptiveShellChrome.activePageContentBackdrop != null ||
                            adaptiveShellChrome.activeForegroundPageContentBackdrop != null,
                        topBar = adaptiveShellChrome.activeTopBarBackdrop != null,
                        overlay = adaptiveShellChrome.activeForegroundPageContentBackdrop != null,
                        gallery = com.xmankevin.lightspot.cli.CliHost.galleryAttached,
                    )
                }
            }
            val forceCandybarLandscapeUi by
                AppContainer.debugAdaptiveSettingsDataStore.forceCandybarLandscapeUi
                    .collectAsStateWithLifecycle(initialValue = false)
            val candybarOrientation = com.xmankevin.lightspot.ui.adaptive.LocalCandybarOrientation.current
            val adaptiveInfo = rememberLightSpotAdaptiveInfo(
                context as Activity,
                forceCandybarLandscapeUi = forceCandybarLandscapeUi || candybarOrientation.forceLandscapeUi,
            )
            androidx.compose.runtime.LaunchedEffect(
                forceCandybarLandscapeUi,
                adaptiveInfo.shortestWindowDp,
                adaptiveInfo.isHingeSeparating,
            ) {
                candybarOrientation.setForceLandscapeUi(forceCandybarLandscapeUi)
                candybarOrientation.sync(
                    activity = context,
                    shortestWindowDp = adaptiveInfo.shortestWindowDp,
                    isHingeSeparating = adaptiveInfo.isHingeSeparating,
                )
                com.xmankevin.lightspot.cli.CliHost.isCandybarPhone = {
                    com.xmankevin.lightspot.ui.adaptive.isCandybarPhone(
                        adaptiveInfo.shortestWindowDp,
                        adaptiveInfo.isHingeSeparating,
                    )
                }
            }
            var settingsChildOverlayActiveState by remember { mutableStateOf(false) }
            val summaryOnlyFailedLinks by com.xmankevin.lightspot.data.article.SummaryOnlyArticlePolicy.failedLinks
                .collectAsStateWithLifecycle()
            CompositionLocalProvider(
                LocalPanelCoordinator provides panelCoordinator,
                LocalOverlayBackdropHost provides overlayBackdropHost,
                LocalArticleFullscreenGalleryController provides articleFullscreenGalleryController,
                LocalAdaptiveInfo provides adaptiveInfo,
                LocalAdaptiveShellChromeState provides adaptiveShellChrome,
                com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive provides settingsChildOverlayActiveState,
                com.xmankevin.lightspot.ui.adaptive.LocalSettingsL2SystemBackCovered provides settingsChildOverlayActiveState,
                com.xmankevin.lightspot.ui.screens.LocalSummaryOnlyFailedLinks provides summaryOnlyFailedLinks,
            ) {
            val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
            val sessionState by articleSession.session.collectAsStateWithLifecycle()
            val homeState by viewModel.state.collectAsStateWithLifecycle()
            val homeSearchState by rememberHomeSearchViewModel().state.collectAsStateWithLifecycle()
            val homeNewsL2 by navVm.homeNewsL2.collectAsStateWithLifecycle()
            val articlePodcastLinks by viewModel.articlePodcastLinksState.collectAsStateWithLifecycle()
            val pendingNotInterestedRequest by viewModel.pendingNotInterestedRequest.collectAsStateWithLifecycle()
            val hasArticle = sessionState.article.selectedArticle != null
            val isArticleClosing = sessionState.article.isArticleClosing
            val articlePresentationTab =
                sessionState.article.presentationTab ?: com.xmankevin.lightspot.data.article.ArticlePresentationTab.HOME
            val showArticleOverlay = sessionState.article.articleCovering()
            val selectedTab by navVm.selectedTab.collectAsStateWithLifecycle()
            val subPageRoute by navVm.subPage.collectAsStateWithLifecycle()
            val openSubPage = subPageRoute?.id
            LaunchedEffect(openSubPage) {
                com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
                    .onOpenSubPageChanged(openSubPage)
            }
            val scope = rememberCoroutineScope()
            val shellHost: ShellHostViewModel = viewModel(factory = ShellHostViewModel.Factory())
            val onUnhideHiddenTag: (String) -> Unit = remember(shellHost) { shellHost::unhideHiddenTag }
            // 从推理任务列表打开文章后，关闭文章时需回到推理任务列表（延至文章退出动画结束后再恢复）
            val returnToSubPageState = remember { mutableStateOf<String?>(null) }
            var returnToSubPage by returnToSubPageState
            val aiSearchResultBackTargetState = remember { mutableStateOf<String?>(null) }
            var aiSearchResultBackTarget by aiSearchResultBackTargetState
            /** 当前展开全屏的播客条目，非空时显示 PodcastFullScreen（播客文案与播放控制） */
            val expandedPodcastEntryIdState = remember { mutableStateOf<String?>(null) }
            var expandedPodcastEntryId by expandedPodcastEntryIdState
            val expandedPodcastEntryState = remember { mutableStateOf<PodcastEntry?>(null) }
            var expandedPodcastEntry by expandedPodcastEntryState
            /** 从播客页展开时的列表，用于全屏上一首/下一首；从文章页展开为 null */
            val expandedPodcastListState = remember { mutableStateOf<List<PodcastEntry>?>(null) }
            var expandedPodcastList by expandedPodcastListState
            /** 从文章页展开时的文章封面 Uri，用于系统媒体控制中心显示 */
            val expandedPodcastArtworkUriState = remember { mutableStateOf<android.net.Uri?>(null) }
            var expandedPodcastArtworkUri by expandedPodcastArtworkUriState
            /** 收起时保留条目以播完 exit 动效，动效结束后再清空 */
            val lastExpandedPodcastEntryState = remember { mutableStateOf<PodcastEntry?>(null) }
            var lastExpandedPodcastEntry by lastExpandedPodcastEntryState
            /** 与全屏同步切歌：仅当「全屏正在展示的 id 等于切换前的 currentPodcastId」时才跟随播放器换条目，避免用户点开另一篇文章播客时仍被强制切回正在播的那条。 */
            val lastPlaybackIdForExpandFollowState = remember { mutableStateOf<String?>(null) }
            /** 全屏播客来源：用于“从哪打开回哪儿” */
            val expandedPodcastSourceTabState = remember { mutableIntStateOf(1) }
            var expandedPodcastSourceTab by expandedPodcastSourceTabState
            val expandedPodcastSourceSubPageState = remember { mutableStateOf<String?>(null) }
            var expandedPodcastSourceSubPage by expandedPodcastSourceSubPageState
            val expandedPodcastSourceArticleVisibleState = remember { mutableStateOf(false) }
            var expandedPodcastSourceArticleVisible by expandedPodcastSourceArticleVisibleState
            fun closeExpandedPodcast() {
                expandedPodcastEntry = null
                expandedPodcastEntryId = null
                if (expandedPodcastSourceArticleVisible) return
                navVm.selectTab(expandedPodcastSourceTab)
                navVm.openSubPage(expandedPodcastSourceSubPage)
            }
            LaunchedEffect(expandedPodcastEntry) {
                if (expandedPodcastEntry == null) {
                    delay(280)
                    lastExpandedPodcastEntry = null
                    expandedPodcastList = null
                    expandedPodcastArtworkUri = null
                    expandedPodcastSourceArticleVisible = false
                } else {
                    expandedPodcastEntryId = expandedPodcastEntry?.id
                }
            }
            /** 文章 link -> (来源, 发布时间)，供播客页历史卡片显示；合并 feed 与缓存 */
            var podcastArticleMeta by remember { mutableStateOf<Map<String, Pair<String, String>>>(emptyMap()) }
            LaunchedEffect(homeState.feed.items) {
                val fromFeed = homeState.feed.items.associate { it.link to (it.source to it.pubDate) }
                podcastArticleMeta = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val cached = AppContainer.feedRepository.getCachedOnly()
                    val fromCache = cached.associate { it.link to (it.source to it.pubDate) }
                    fromFeed + fromCache
                }
            }
            val topBarColor = MaterialTheme.colorScheme.surfaceContainerHigh
            // 底部 Tab 显隐由 portraitBottomTabScrollVisible 驱动；不再维护无效 toolbarVisible 写读。
            val backToTopScrollInProgressState = remember { mutableStateOf(false) }
            val useNavigationRail = adaptiveInfo.canUseDoublePane
            val settingsChildStack = navVm.settingsChildStack
            val podcastChildStack = navVm.podcastChildStack
            // 问题2（方案B）：竖屏下切换 TAB 一律落到目标 TAB 首页。
            // 横屏父子级架构下子级与父级并列，切走再切回保留子级是合理的；但旋转到竖屏后，
            // 此前在横屏为某 TAB 打开的子级（子设置页 / 子栈 / 展开播客）会残留，竖屏切回该 TAB 时被自动拉起，
            // 与「竖屏切 TAB 即进入该 TAB 首页」的用户预期不符。故竖屏切 TAB 时重置目标 TAB 的子级状态。
            fun resetTabToHomeForPortraitSwitch(target: Int) {
                when (target) {
                    ArticlePresentationTab.PODCAST -> podcastChildStack.clear()
                    ArticlePresentationTab.SETTINGS -> {
                        settingsChildStack.clear()
                        navVm.openSubPage(null)
                    }
                    else -> Unit
                }
                if (articleSession.article.value.isOwnedByTab(target)) {
                    articleSession.closeArticle()
                }
                if (expandedPodcastSourceTab == target) {
                    expandedPodcastEntry = null
                    expandedPodcastEntryId = null
                }
            }
            val showPortraitSettingsSubPages =
                !useNavigationRail && selectedTab == 2
            val shellCoverRing = remember { com.xmankevin.lightspot.ui.unified.FluxCoverCoordinator() }
            val overlayVis = computePortraitOverlayVisibility(
                useNavigationRail = useNavigationRail,
                selectedTab = selectedTab,
                article = PortraitOverlayArticle(
                    showArticleOverlay = showArticleOverlay,
                    articlePresentationTab = articlePresentationTab,
                    isArticleClosing = isArticleClosing,
                    hasArticle = hasArticle,
                ),
                settingsChildStack = settingsChildStack,
                podcastChildStack = podcastChildStack,
            )
            val homeNewsL2Slots = rememberHomeNewsL2Slots(
                viewModel = viewModel,
                scope = scope,
                useNavigationRail = useNavigationRail,
                showArticleOverlay = showArticleOverlay,
            )
            val portraitArticleOpenOnTab = overlayVis.portraitArticleOpenOnTab
            val portraitArticleExitOnTab = overlayVis.portraitArticleExitOnTab
            val portraitGlobalArticleDetailVisible = overlayVis.portraitGlobalArticleDetailVisible
            // 正文长出层可见标志只含「打开态」：关页一开始即翻 false 立刻收回（与横屏右栏同一个长出层）；
            // 底层 Home 快照冻结/拦触摸/返回键仍用 portraitGlobalArticleDetailVisible（含 exit 项）覆盖整个收回窗口。
            val portraitArticleOverlayVisible = overlayVis.portraitArticleOverlayVisible
            // 设置 Tab 竖屏 L3/L4 子栈覆盖层（稍后阅读/主题/推理详情→资讯等）；与首页 ArticleDetailOverlay 分离，避免误入 Home 快照 blit 路径。
            val settingsPortraitChildOverlayActive = overlayVis.settingsPortraitChildOverlayActive
            // 竖屏播客资讯走与首页相同的 ArticleDetailOverlay；此处仅推理详情/播客子页等非文章子栈。
            val podcastPortraitChildOverlayActive = overlayVis.podcastPortraitChildOverlayActive
            val portraitChildOverlayHidesTabBar = overlayVis.portraitChildOverlayHidesTabBar
            androidx.compose.runtime.SideEffect {
                settingsChildOverlayActiveState = overlayVis.settingsChildOverlayActive
            }
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val listBottomPadding = if (useNavigationRail) {
                8.dp + navBarBottom
            } else {
                com.xmankevin.lightspot.ui.unified.bottomToolbarPortraitListBottomInset(navBarBottom)
            }
            // 首页滚动只活在本次进程：开文章返回不回顶。禁止 rememberLazyListState 把上次离场位置存盘，
            // 冷启动会先画出旧下标再闪回摘要顶。
            val homeListState = remember { LazyListState() }
            val homePaneArticleListState =
                com.xmankevin.lightspot.ui.adaptive.rememberHomePaneArticleScrollState(navVm.scrollStore)
            val settingsSubPageScrollStates =
                com.xmankevin.lightspot.ui.adaptive.rememberSettingsSubPageScrollStates(navVm.scrollStore)
            val settingsChildPaneScrollStates =
                com.xmankevin.lightspot.ui.adaptive.rememberChildPaneScrollStates(
                    settingsChildStack,
                    saveableNamespace = com.xmankevin.lightspot.ui.shell.AppShellScrollKeys.SETTINGS_CHILD_NS,
                    store = navVm.scrollStore,
                )
            val podcastChildPaneScrollStates =
                com.xmankevin.lightspot.ui.adaptive.rememberChildPaneScrollStates(
                    podcastChildStack,
                    saveableNamespace = com.xmankevin.lightspot.ui.shell.AppShellScrollKeys.PODCAST_CHILD_NS,
                    store = navVm.scrollStore,
                )
            val podcastTabListState =
                com.xmankevin.lightspot.ui.adaptive.rememberPodcastTabListScrollState(navVm.scrollStore)

            val pdfArticleSurfaces = mapOf(
                "home" to sessionState.article.homePaneArticle()?.link,
                "podcast-overlay" to sessionState.article.selectedArticle?.link?.takeIf { sessionState.article.ownerTabOrHome() == ArticlePresentationTab.PODCAST },
                "settings-stack" to settingsChildStack.overlayArticleLinkOrNull(),
                "podcast-stack" to podcastChildStack.overlayArticleLinkOrNull(),
            )
            SideEffect { syncArticlePdfScrollSessions(pdfArticleSurfaces) }
            LaunchedEffect(sessionState.article.homePaneArticle()?.link) {
                val link = sessionState.article.homePaneArticle()?.link
                // 仅打开/换篇时回顶；关闭时 link 变 null 但退出动画仍组合正文，scrollToItem(0) 会先闪回顶再 Pop（设置/播客子栈同理）。
                if (link != null) {
                    homePaneArticleListState.scrollToItem(0)
                }
            }
            // 播客 Tab 文章（竖屏 overlay 路径）打开/换篇时回顶，与首页文章独立滚读。
            // 竖屏 overlay 与横屏子栈共用 podcastChildPaneScrollStates.articleListState，保证横竖屏滚读位置一致。
            LaunchedEffect(
                sessionState.article.selectedArticle?.link,
                sessionState.article.ownerTabOrHome(),
            ) {
                if (sessionState.article.ownerTabOrHome() == ArticlePresentationTab.PODCAST) {
                    val link = sessionState.article.selectedArticle?.link
                    if (link != null) podcastChildPaneScrollStates.articleListState.scrollToItem(0)
                }
            }
            LaunchedEffect(settingsChildStack.overlayArticleLinkOrNull()) {
                val link = settingsChildStack.overlayArticleLinkOrNull()
                if (link != null) {
                    settingsChildPaneScrollStates.articleListState.scrollToItem(0)
                }
            }
            LaunchedEffect(podcastChildStack.overlayArticleLinkOrNull()) {
                val link = podcastChildStack.overlayArticleLinkOrNull()
                if (link != null) {
                    podcastChildPaneScrollStates.articleListState.scrollToItem(0)
                }
            }

            val focusManager = LocalFocusManager.current
            LaunchedEffect(selectedTab) {
                focusManager.clearFocus()
            }
            // 关闭协程被取消或卡住时，避免 isArticleClosing 长期为 true 却无 overlay（底层误拦触摸已在上方拆开）。
            LaunchedEffect(isArticleClosing, hasArticle) {
                if (!isArticleClosing || !hasArticle) return@LaunchedEffect
                // 正常收尾等页面收回播完；兜底只在那条等待也超时之后才动手，不得抢在淡出途中撤掉正文。
                delay(NavTransitions.DETAIL_CLOSE_FALLBACK_MS.toLong())
                if (articleSession.article.value.isArticleClosing) {
                    articleSession.finalizeCloseArticle()
                }
            }
            LaunchedEffect(openSubPage, topBarColor, selectedTab) {
                onStatusBarColorOverride(
                    when {
                        openSubPage != null -> null
                        selectedTab == 2 -> Color.Transparent
                        else -> topBarColor
                    },
                )
            }
            LaunchedEffect(openSubPage) {
                if (openSubPage != null) {
                    com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationStart()
                    delay(500)
                    com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationEnd()
                }
            }
            LaunchedEffect(useNavigationRail, selectedTab, sessionState.article.selectedArticle?.link) {
                com.xmankevin.lightspot.ui.adaptive.repairSettingsStackAfterOrientationChange(
                    selectedTab,
                    settingsChildStack,
                    viewModel,
                    articleSession,
                )
            }

            val podcastViewModel: PodcastViewModel = viewModel(factory = PodcastViewModel.Factory())
            val podcastUiState by podcastViewModel.state.collectAsStateWithLifecycle()
            PodcastCapabilityToastEffect(
                toastMessage = podcastUiState.toastMessage,
                onConsumed = { podcastViewModel.consumeToast() },
            )
            // 条目从 DataStore 移除时同步视为未展开（不等 LaunchedEffect），避免全屏/字幕仍挂已删播客
            val expandedPodcastEntryLive = expandedPodcastEntry?.let { e ->
                podcastUiState.podcasts.find { it.id == e.id }
            }
            val portraitPodcastFullScreenVisible =
                expandedPodcastEntryLive != null &&
                    !useNavigationRail &&
                    selectedTab == expandedPodcastSourceTab
            val playback = podcastViewModel.playback
            val transport by playback.transport.collectAsStateWithLifecycle()
            val playbackState = remember(transport) { transport.toPlaybackState(positionMs = 0L) }
            suspend fun playPodcastWithProgressBlocking(
                entry: PodcastEntry,
                file: java.io.File,
                title: String?,
                artworkUri: android.net.Uri?,
                currentId: String?,
                currentPos: Long,
                queueCandidates: List<PodcastEntry>? = null
            ) {
                playback.playRemembered(
                    entry = entry,
                    audioFile = file,
                    title = title,
                    artworkUri = artworkUri,
                    queueCandidates = queueCandidates ?: emptyList(),
                    filesDir = context.filesDir,
                    resolveArtwork = { resolvePodcastArtworkUri(context, it) },
                )
            }

            fun playPodcastWithProgress(
                entry: PodcastEntry,
                file: java.io.File,
                title: String?,
                artworkUri: android.net.Uri?,
                currentId: String?,
                currentPos: Long,
                queueCandidates: List<PodcastEntry>? = null
            ) {
                scope.launch {
                    playPodcastWithProgressBlocking(
                        entry, file, title, artworkUri, currentId, currentPos, queueCandidates
                    )
                }
            }
            // 全屏展示时用 DataStore 实时数据，保证字幕 script 与已存音频一致（避免展示过期 entry）
            val expandedEntryRef = expandedPodcastEntryLive ?: lastExpandedPodcastEntry
            val expandedId = expandedEntryRef?.id ?: ""
            val latestExpandedEntry by podcastViewModel.getEntryById(expandedId).collectAsStateWithLifecycle(initialValue = expandedEntryRef)
            val displayEntry = latestExpandedEntry
                ?: expandedEntryRef?.takeIf { ref ->
                    podcastUiState.podcasts.any { it.id == ref.id }
                }

            ExpandedPodcastEntrySyncEffects(
                context = context,
                podcasts = podcastUiState.podcasts,
                playbackState = playbackState,
                expandedPodcastEntryLive = expandedPodcastEntryLive,
                expandedPodcastEntry = expandedPodcastEntryState,
                expandedPodcastEntryId = expandedPodcastEntryIdState,
                expandedPodcastList = expandedPodcastListState,
                expandedPodcastArtworkUri = expandedPodcastArtworkUriState,
                lastExpandedPodcastEntry = lastExpandedPodcastEntryState,
                lastPlaybackIdForExpandFollow = lastPlaybackIdForExpandFollowState,
            )

            UnifiedSharedTransitionLayout(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                val sharedArticleKey = sessionState.article.selectedArticle?.link
                // 首页全屏文章层 + 设置 Tab 竖屏子级资讯 overlay：均冻结底层 Home 快照（仅 blit、不每帧 record），
                // 避免稍后阅读等大列表在进/退资讯动画期间与 slide 叠帧。子级 overlay 自身仍正常 compose 以播放 slide。
                val showArticle = overlayVis.portraitGlobalArticleDetailVisible
                // 仅首页全屏文章层冻结/拦截底层；设置 Tab 子栈 overlay 在 Home 快照 Box 外（zIndex 5），勿误冻关注主题等子页。
                val articleDetailCoversHome = overlayVis.articleDetailCoversHome
                // 触摸拦截只跟「用户能看见的 overlay」对齐；勿用 exitOnTab（退场时 overlay 已 invisible 但 exit 项仍为 true），
                // 否则 isArticleClosing 卡住时底层列表完全滑不动，切 Tab 后因 selectedTab 变化才「复活」。
                val blockUnderlyingHomeTouches = overlayVis.blockUnderlyingHomeTouches
                // 底层 Home 快照策略（[resolveHomeSnapshotDrawMode]）：正常直绘；正文压着 / 进出短窗 / 面板弹窗只 blit；
                // 进窗首帧、尺寸不符（旋转）、正文开始收回各重录一帧（收回落到卡片静止态，不落在点开那帧的按下态）。
                var homeEnterBlitFreeze by remember { mutableStateOf(false) }
                var homeExitBlitFreeze by remember { mutableStateOf(false) }
                var lastArticleDetailCoversHome by remember { mutableStateOf(articleDetailCoversHome) }
                LaunchedEffect(articleDetailCoversHome, sharedArticleKey) {
                    if (!articleDetailCoversHome) {
                        homeEnterBlitFreeze = false
                        return@LaunchedEffect
                    }
                    if (showArticle && sharedArticleKey == null) return@LaunchedEffect
                    homeEnterBlitFreeze = true
                    delay(NavTransitions.HOME_SNAPSHOT_FREEZE_ENTER_MS.toLong())
                    homeEnterBlitFreeze = false
                }
                LaunchedEffect(articleDetailCoversHome) {
                    if (articleDetailCoversHome) {
                        homeExitBlitFreeze = false
                    } else if (lastArticleDetailCoversHome) {
                        homeExitBlitFreeze = true
                        try {
                            delay(NavTransitions.HOME_SNAPSHOT_FREEZE_EXIT_MS.toLong())
                        } finally {
                            homeExitBlitFreeze = false
                        }
                    }
                    lastArticleDetailCoversHome = articleDetailCoversHome
                }
                val freezeHomeForTransition =
                    (articleDetailCoversHome && homeEnterBlitFreeze) ||
                        (!articleDetailCoversHome && homeExitBlitFreeze)
                val homeSnapshotLayer = rememberGraphicsLayer()
                var wasHomeSnapshotWantBlit by remember { mutableStateOf(false) }
                val homeSnapshotReseed = com.xmankevin.lightspot.ui.rememberHomeSnapshotReseedGate(portraitArticleExitOnTab, articleDetailCoversHome)
                // 底层在文章打开时仍参与绘制：滑入/滑出过程中用户能持续看到前序页面，避免左侧整屏纯色「闪空」。
                // 文章层叠在上层并 consume 触摸；重正文在 [NavTransitions.DETAIL_TRANSITION_DURATION_MS] 之后再挂载，避免与滑入动画同帧抢主线程。
                val panelBlurIntensityState = overlayBackdropHost.panelBlurIntensity
                val dialogBlurIntensityState = overlayBackdropHost.dialogBlurIntensity
                val dialogBehindPageProgress = overlayBackdropHost.dialogBehindPageProgress
                val overlaySessionActiveState = overlayBackdropHost.overlaySessionActive
                val overlaySessionActive = overlaySessionActiveState.value
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(contentAreaBackground()),
                ) {
                    // ── 底层：HomeScreen + SubPages；文章打开时仅禁用触摸 ──
                    // 壳装配与 overlay 层必须在「Home 快照 blit」Box 之外：该 Box 在弹窗/面板打开时
                    // 走 BlitOnly 不 drawContent()，overlay 留在里面会把自己冻掉（守卫见 OverlayLayerOutsideSnapshotBlitGuardTest）
                    // composition 侧跟踪上一帧 wantBlit，供 draw 进入冻结窗时灌帧（不得在 draw 里写 Snapshot state）
                    val wantHomeSnapshotBlitForGate =
                        freezeHomeForTransition ||
                            articleDetailCoversHome ||
                            lastArticleDetailCoversHome ||
                            overlaySessionActive
                    SideEffect {
                        wasHomeSnapshotWantBlit = wantHomeSnapshotBlitForGate
                    }
                    ProvideListScrollFlags(
                        programmaticScrolling = { backToTopScrollInProgressState.value },
                    ) {
                    CompositionLocalProvider(LocalSharedArticleKey provides sharedArticleKey) {
                        val inSearchResultsPage = selectedTab == 0 &&
                            (homeSearchState.isSearchMode || openSubPage == "ai_search_result")
                        // 竖屏底栏叠在内容之上；收起/拉起只位移底栏，不改内容区 bottom padding，
                        // 避免「先腾出 TAB 高度空白再滑入底栏」的错位时序（列表滚动留白仍由 listBottomPadding 保证）。
                        val portraitBottomTabScrollVisible =
                            !useNavigationRail &&
                                !inSearchResultsPage &&
                                !portraitChildOverlayHidesTabBar
                        val applyTabSelection: (Int) -> Unit = { dest ->
                            if (useNavigationRail) {
                                if (dest != selectedTab) {
                                    com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationStart()
                                }
                                navVm.selectTab(dest)
                            } else {
                                if (dest != selectedTab) {
                                    com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationStart()
                                    articleSession.snapFinalizeArticleOnPortraitTabLeave(
                                        previousTab = selectedTab,
                                        targetTab = dest,
                                    )
                                    resetTabToHomeForPortraitSwitch(dest)
                                }
                                navVm.selectTab(dest)
                            }
                        }
                        val composeView = androidx.compose.ui.platform.LocalView.current
                        BindCliHostToAppShell(
                            context = context,
                            composeView = composeView,
                            scope = scope,
                            homeListState = homeListState,
                            applyTabSelection = applyTabSelection,
                            useNavigationRail = useNavigationRail,
                            navVm = navVm,
                            articleSession = articleSession,
                            panelCoordinator = panelCoordinator,
                            viewModel = viewModel,
                            darkTheme = darkTheme,
                        )
                        // chrome 装配统一在 [rememberLightSpotAppChrome]：高频值转 State、
                        // chrome 本体 remember 成稳定引用。若 chrome 每帧新建，
                        // staticCompositionLocalOf 会强制整棵壳子树重组且无法 skip——
                        // 文章开/关 300ms 动画窗内的会话连发会被放大成全树重组（掉帧根因）。
                        val lightSpotAppChrome = rememberLightSpotAppChrome(
                            frame = LightSpotAppFrame(
                                selectedTab = selectedTab,
                                openSubPage = openSubPage,
                                useNavigationRail = useNavigationRail,
                                darkTheme = darkTheme,
                                showArticleOverlay = showArticleOverlay,
                                showPortraitSettingsSubPages = showPortraitSettingsSubPages,
                                portraitGlobalArticleDetailVisible = portraitGlobalArticleDetailVisible,
                                portraitArticleOverlayVisible = portraitArticleOverlayVisible,
                                portraitPodcastFullScreenVisible = portraitPodcastFullScreenVisible,
                                portraitChildOverlayHidesTabBar = portraitChildOverlayHidesTabBar,
                                settingsPortraitChildOverlayActive = settingsPortraitChildOverlayActive,
                                podcastPortraitChildOverlayActive = podcastPortraitChildOverlayActive,
                                portraitBottomTabScrollVisible = portraitBottomTabScrollVisible,
                                articlePresentationTab = articlePresentationTab,
                                isArticleClosing = isArticleClosing,
                                sharedArticleKey = sharedArticleKey,
                                listBottomPadding = listBottomPadding,
                                navBarBottom = navBarBottom,
                            ),
                            sessionState = sessionState,
                            homeState = homeState,
                            settingsChildStack = settingsChildStack,
                            podcastChildStack = podcastChildStack,
                            homeNewsL2 = homeNewsL2,
                            podcastUiState = podcastUiState,
                            playbackState = playbackState,
                            podcastArticleMeta = podcastArticleMeta,
                            articlePodcastLinks = articlePodcastLinks,
                            pendingNotInterestedRequest = pendingNotInterestedRequest,
                            expandedPodcastEntryLive = expandedPodcastEntryLive,
                            displayEntry = displayEntry,
                            navVm = navVm,
                            homeViewModel = viewModel,
                            articleSession = articleSession,
                            panelCoordinator = panelCoordinator,
                            podcastViewModel = podcastViewModel,
                            homeNewsL2Slots = homeNewsL2Slots,
                            settingsSubPageScrollStates = settingsSubPageScrollStates,
                            settingsChildPaneScrollStates = settingsChildPaneScrollStates,
                            podcastChildPaneScrollStates = podcastChildPaneScrollStates,
                            homeListState = homeListState,
                            homePaneArticleListState = homePaneArticleListState,
                            podcastTabListState = podcastTabListState,
                            backToTopScrollInProgressState = backToTopScrollInProgressState,
                            adaptiveShellChrome = adaptiveShellChrome,
                            articleFullscreenGalleryController = articleFullscreenGalleryController,
                            scope = scope,
                            appContext = context,
                            onUnhideHiddenTag = onUnhideHiddenTag,
                            closeExpandedPodcast = { closeExpandedPodcast() },
                            applyTabSelection = applyTabSelection,
                            playPodcastWithProgress = ::playPodcastWithProgress,
                            returnToSubPage = returnToSubPageState,
                            aiSearchResultBackTarget = aiSearchResultBackTargetState,
                            expandedPodcastEntryId = expandedPodcastEntryIdState,
                            expandedPodcastEntry = expandedPodcastEntryState,
                            expandedPodcastList = expandedPodcastListState,
                            expandedPodcastArtworkUri = expandedPodcastArtworkUriState,
                            lastExpandedPodcastEntry = lastExpandedPodcastEntryState,
                            expandedPodcastSourceTab = expandedPodcastSourceTabState,
                            expandedPodcastSourceSubPage = expandedPodcastSourceSubPageState,
                            expandedPodcastSourceArticleVisible = expandedPodcastSourceArticleVisibleState,
                        )
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalLightSpotAppChrome provides lightSpotAppChrome,
                            com.xmankevin.lightspot.ui.screens.LocalPodcastFullScreenShowEntry provides lightSpotAppChrome.showExpandedPodcastEntry,
                            com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive provides
                                overlayVis.settingsChildOverlayActive,
                            com.xmankevin.lightspot.ui.adaptive.LocalSettingsL2SystemBackCovered provides
                                overlayVis.settingsChildOverlayActive,
                            com.xmankevin.lightspot.ui.unified.LocalFluxCoverCoordinator provides shellCoverRing,
                        ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .fluxParentRecede(overlayVis.shellCoverDepth, ring = shellCoverRing) // 须在快照 blit 之外，冻结时照样缩放压暗
                                .drawWithContent {
                                    // 页面缩放和糊都只在绘制里读，弹窗进出不把首页整树拖进逐帧重组。
                                    drawWithDialogBehindPageScale(
                                        dialogProgress = dialogBehindPageProgress.value,
                                        panelProgress = panelBlurIntensityState.value,
                                    ) {
                                    // Draw 阶段读取 blur 强度（与 window dimAmount 同源 scrim），避免 composition 批处理不跟手
                                    val overlayBackdropIntensity = max(
                                        panelBlurIntensityState.value,
                                        dialogBlurIntensityState.value,
                                    )
                                    val cw = size.width.roundToInt()
                                    val ch = size.height.roundToInt()
                                    val ls = homeSnapshotLayer.size
                                    val layerMatches =
                                        ls.width == cw && ls.height == ch && cw > 0 && ch > 0
                                    // 面板/弹窗背后 blur、文章覆盖：冻结快照只 blit，避免拖拽/遮罩每帧重录。
                                    // 普通列表滚动：DirectDraw，禁止 record+drawLayer 双次全屏离屏（资讯/播客共用掉帧主因）。
                                    val freezeHomeForOverlayBackdrop = overlaySessionActiveState.value
                                    val wantHomeSnapshotBlit =
                                        freezeHomeForTransition ||
                                            articleDetailCoversHome ||
                                            lastArticleDetailCoversHome ||
                                            freezeHomeForOverlayBackdrop
                                    val snapshotMode = resolveHomeSnapshotDrawMode(
                                        wantBlit = wantHomeSnapshotBlit,
                                        layerMatches = layerMatches,
                                        wasWantBlit = wasHomeSnapshotWantBlit,
                                        reseed = homeSnapshotReseed.pending(),
                                    )
                                    if (snapshotMode != HomeSnapshotDrawMode.BlitOnly) homeSnapshotReseed.consume()
                                    when (snapshotMode) {
                                        HomeSnapshotDrawMode.DirectDraw -> {
                                            com.xmankevin.lightspot.util.perf.PerfTrace.section("Home.direct.draw") {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                        HomeSnapshotDrawMode.RecordThenBlit -> {
                                            com.xmankevin.lightspot.util.perf.PerfTrace.section("Home.snapshot.seed") {
                                                homeSnapshotLayer.record {
                                                    this@drawWithContent.drawContent()
                                                }
                                            }
                                            homeSnapshotLayer.applyUnifiedOverlayBackdropBlur(
                                                overlayBackdropIntensity,
                                                this@drawWithContent,
                                            )
                                            com.xmankevin.lightspot.util.perf.PerfTrace.section("Home.freeze.blit") {
                                                drawLayer(homeSnapshotLayer)
                                            }
                                        }
                                        HomeSnapshotDrawMode.BlitOnly -> {
                                            homeSnapshotLayer.applyUnifiedOverlayBackdropBlur(
                                                overlayBackdropIntensity,
                                                this@drawWithContent,
                                            )
                                            com.xmankevin.lightspot.util.perf.PerfTrace.section("Home.freeze.blit") {
                                                drawLayer(homeSnapshotLayer)
                                            }
                                        }
                                    }
                                    }
                                }
                                .then(
                                    if (blockUnderlyingHomeTouches) Modifier.pointerInput(Unit) {
                                        awaitPointerEventScope { while (true) { awaitPointerEvent() } }
                                    } else Modifier
                                )
                        ) {
                            LightSpotAppTabScaffold()
                            LightSpotAppBackAndL2()
                        }  // ← Home 快照 blit Box 到此为止
                        LightSpotAppPortraitOverlays()  // 弹窗/菜单/面板/图库：画在 blit Box 之上
                    }  // CompositionLocalProvider(LocalLightSpotAppChrome)
                }  // CompositionLocalProvider(LocalSharedArticleKey)
                }  // ProvideListScrollFlags(programmaticScrolling)
                }  // 外层 Box
            } // UnifiedSharedTransitionLayout
            }
            }
            }
            } // HdrImageSurfaceOverlayProvider
            } // Box
        } // Surface
}


