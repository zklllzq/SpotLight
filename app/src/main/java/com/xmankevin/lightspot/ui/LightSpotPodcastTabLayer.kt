package com.xmankevin.lightspot.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import com.xmankevin.lightspot.ui.unified.ParentChildDividerGlowHost
import com.xmankevin.lightspot.ui.unified.fluxColumnPose
import com.xmankevin.lightspot.ui.unified.fluxPadChildTravel
import com.xmankevin.lightspot.ui.unified.fluxPadParentTravel
import com.xmankevin.lightspot.ui.unified.reportEntryListViewport
import com.xmankevin.lightspot.ui.unified.fluxPadRightFade
import com.xmankevin.lightspot.ui.unified.rememberFluxPaneFade
import androidx.compose.ui.draw.clip
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.adaptive.AdaptivePaneAnimatedContent
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.homePaneArticle
import com.xmankevin.lightspot.data.article.ownerTabOrHome
import com.xmankevin.lightspot.ui.adaptive.TabChildContentDetector
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackOverlay
import com.xmankevin.lightspot.ui.adaptive.LandscapeChildPaneStackAnimatedOverlay
import com.xmankevin.lightspot.ui.screens.PodcastFullScreenSlideLayer
import com.xmankevin.lightspot.ui.screens.PODCAST_FULL_LAYER
import com.xmankevin.lightspot.ui.unified.FluxPaneGroupLeaveCoordinator
import com.xmankevin.lightspot.ui.unified.FluxPaneGroupLeaveHost
import com.xmankevin.lightspot.ui.unified.fluxPaneGroupMember
import com.xmankevin.lightspot.ui.adaptive.pushSettingsArticle
import com.xmankevin.lightspot.ui.adaptive.popWithSideEffects
import com.xmankevin.lightspot.ui.adaptive.onSettingsSubPageChanged
import com.xmankevin.lightspot.ui.adaptive.reconcileSettingsTabArticleWithStack
import com.xmankevin.lightspot.ui.adaptive.repairSettingsStackAfterOrientationChange
import com.xmankevin.lightspot.ui.adaptive.overlayRouteOrNull
import com.xmankevin.lightspot.ui.adaptive.ChildPaneRoute
import com.xmankevin.lightspot.ui.unified.fluxCovered
import com.xmankevin.lightspot.cli.LocalCliHitLive
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackState
import com.xmankevin.lightspot.ui.adaptive.AdaptivePaneWidthHolder
import com.xmankevin.lightspot.ui.adaptive.LightSpotAdaptiveInfo
import com.xmankevin.lightspot.ui.adaptive.rememberAdaptivePaneWidthHolder
import com.xmankevin.lightspot.ui.adaptive.adaptiveListPaneWidth
import com.xmankevin.lightspot.ui.adaptive.adaptiveRightPaneWidth
import com.xmankevin.lightspot.ui.adaptive.reconcilePortraitAfterLandscape
import com.xmankevin.lightspot.ui.adaptive.reconcilePodcastTabWithCrossTabPlayingPodcast
import com.xmankevin.lightspot.ui.adaptive.PaneNavDirection
import com.xmankevin.lightspot.ui.navigation.NavTransitions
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.xmankevin.lightspot.ui.screens.ArticleScreen
import com.xmankevin.lightspot.ui.screens.HomeScreen
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.PodcastScreen
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import com.xmankevin.lightspot.ui.screens.SettingsScreen
import com.xmankevin.lightspot.ui.screens.AiSearchResultScreen
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import com.xmankevin.lightspot.ui.screens.TopicHeapArticlesScreen
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowNavigationGate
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
import com.xmankevin.lightspot.ui.unified.UnifiedMenuNavigationDismissEffect
import com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive
import com.xmankevin.lightspot.ui.unified.chrome.LocalLayerBackdropFloatingChromeActive
import com.xmankevin.lightspot.ui.unified.chrome.ProvideLayerBackdropFloatingChrome
import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
import com.xmankevin.lightspot.ui.unified.chrome.rememberListUnderOverlayHold
import com.xmankevin.lightspot.data.podcast.resolvePodcastArtworkUri
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.adaptive.AdaptiveLayoutTokens
import com.xmankevin.lightspot.ui.adaptive.ChildPaneScrollStates
import com.xmankevin.lightspot.ui.adaptive.LocalListExtendsUnderNavigationRail
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.unified.EntryAnchorStore
import com.xmankevin.lightspot.ui.unified.FluxColumnLamp
import com.xmankevin.lightspot.ui.unified.FluxLampKind
import com.xmankevin.lightspot.ui.unified.LocalFluxColumnTraveling
import com.xmankevin.lightspot.ui.unified.UnifiedPageBackHandler

@Composable
internal fun LightSpotPodcastTabLayer(
    selectedTab: Int,
    useNavigationRail: Boolean,
    widthPx: Float,
    podcastOffset: Float,
    tabSpan: Float = 1f,
    tabShown: Boolean = true,
    tabLeaving: Boolean = false,
    composePodcastTabLayer: Boolean,
    podcastViewModel: PodcastViewModel,
    playbackState: PlaybackState,
    podcastUiState: PodcastViewModel.PodcastUiState,
    podcastArticleMeta: Map<String, Pair<String, String>>,
    listBottomPadding: Dp,
    podcastTabListState: LazyListState,
    backToTopScrollInProgressState: MutableState<Boolean>,
    podcastChildStack: ChildPaneStackState,
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
    scope: CoroutineScope,
    context: Context,
    expandedPodcastEntry: PodcastEntry?,
    expandedPodcastSourceTab: Int,
    onExpandPodcastFullScreen: (PodcastEntry, List<PodcastEntry>) -> Unit,
    playPodcastWithProgress: (
        PodcastEntry,
        java.io.File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onCollapsePodcast: () -> Unit,
    adaptiveInfo: LightSpotAdaptiveInfo,
    paneWidthHolder: AdaptivePaneWidthHolder,
    parentMaxWidthPx: Int,
    splitPaneRowOriginByTab: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Int>,
    podcastChildPaneScrollStates: ChildPaneScrollStates,
    onOpenAiSearchFromHome: () -> Unit,
    /** 竖屏播客全页长满盖住时停画；只在绘制阶段调用。 */
    tabsHiddenUnderFullPage: () -> Boolean,
) {
            val podcastRightEmpty = remember { androidx.compose.runtime.mutableStateOf(true) }
            val podcastRightFade = rememberFluxPaneFade(selectedTab == 1, podcastRightEmpty)
            val podcastTabFade = com.xmankevin.lightspot.ui.unified.rememberFluxTabFade(selectedTab == 1)
            val podcastChildTraveling = rememberFluxColumnTraveling(
                offset = { podcastOffset },
                fade = { podcastRightFade.value },
            )
            val podcastParentTraveling = rememberFluxColumnTraveling(
                offset = { podcastOffset },
                fade = { podcastTabFade.value },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (selectedTab == 1) 3f else 1f)
                    .then(
                        if (useNavigationRail) Modifier
                        else Modifier.fluxColumnPose(
                            podcastOffset,
                            vertical = false,
                            span = tabSpan,
                            shown = tabShown,
                            fade = podcastTabFade,
                        ),
                    )
                    .drawWithContent {
                        val podcastStillLeaving = tabLeaving &&
                            (podcastTabFade.value > 0f || podcastRightFade.value > 0f)
                        if ((shouldDrawKeptTabLayer(selectedTab == 1, podcastOffset) || podcastStillLeaving) && !tabsHiddenUnderFullPage()) {
                            drawContent()
                        }
                    }
                    .then(
                        if (selectedTab != 1) {
                            Modifier.pointerInput(Unit) {
                                awaitPointerEventScope { while (true) { awaitPointerEvent() } }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                CompositionLocalProvider(
                    LocalPaneActive provides (selectedTab == 1),
                    LocalFluxColumnTraveling provides podcastParentTraveling,
                    LocalCliHitLive provides rememberTabLayerHitLive(
                        isSelected = selectedTab == 1,
                        offset = { podcastOffset },
                        leavingVisible = {
                            tabLeaving && (podcastTabFade.value > 0f || podcastRightFade.value > 0f)
                        },
                    ),
                ) {
                if (composePodcastTabLayer) {
                    ProvideFirstTabMountSnap(visible = selectedTab == 1) {
                    LaunchedEffect(Unit) {
                        HomeTabTrace.i("podcast_layer first_compose")
                        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
                        podcastViewModel.playbackController.connect()
                        HomeTabTrace.i("podcast_connect")
                    }
                    // 跨横竖屏保留 PodcastScreen 实例（同 HomeScreen movableContentOf 策略）。
                    val podcastUseNavRailRef by rememberUpdatedState(useNavigationRail)
                    val podcastSelectedTabRef by rememberUpdatedState(selectedTab)
                    val podcastListBottomPaddingRef by rememberUpdatedState(listBottomPadding)
                    val podcastUiStateRef by rememberUpdatedState(podcastUiState)
                    val podcastPlaybackTransport = remember(
                        playbackState.currentPodcastId,
                        playbackState.isPlaying,
                        playbackState.autoContinueCountdownSec,
                        playbackState.totalDurationMs,
                        playbackState.playbackSpeed,
                        playbackState.isBuffering,
                    ) { playbackState }
                    val playbackStateRef by rememberUpdatedState(podcastPlaybackTransport)
                    val podcastArticleMetaRef by rememberUpdatedState(podcastArticleMeta)
                    val expandedPodcastEntryRef by rememberUpdatedState(expandedPodcastEntry)
                    val expandedPodcastSourceTabRef by rememberUpdatedState(expandedPodcastSourceTab)
                    val onExpandPodcastFullScreenRef by rememberUpdatedState(onExpandPodcastFullScreen)
                    val playPodcastWithProgressRef by rememberUpdatedState(playPodcastWithProgress)
                    val onCollapsePodcastRef by rememberUpdatedState(onCollapsePodcast)
                    val podcastPaneGroup = remember { FluxPaneGroupLeaveCoordinator() }
                    val podcastPaneContext = remember(podcastPaneGroup, podcastChildStack) {
                        PodcastPaneGroupCoordinator(
                            group = podcastPaneGroup,
                            stack = podcastChildStack,
                            podcastShownHere = {
                                expandedPodcastEntryRef != null && expandedPodcastSourceTabRef == 1
                            },
                            shownPodcastId = { expandedPodcastEntryRef?.id },
                            collapsePodcast = { onCollapsePodcastRef() },
                            dropArticle = {
                                if (podcastChildStack.overlayRouteOrNull() != null) {
                                    podcastChildStack.popWithSideEffects(
                                        viewModel,
                                        articleSession,
                                        ArticlePresentationTab.PODCAST,
                                    )
                                }
                            },
                        )
                    }
                    val podcastContent = remember {
                        movableContentOf {
                            val useNavRail = podcastUseNavRailRef
                            val isDark = isSystemInDarkTheme()
                            val fullScreenShown = expandedPodcastEntryRef != null && expandedPodcastSourceTabRef == 1
                            PodcastScreen(
                                viewModel = podcastViewModel,
                                playbackState = playbackStateRef,
                                isActivePage = podcastSelectedTabRef == 1,
                                listState = podcastTabListState,
                                animateScrollToSelectedOnSongChange = useNavRail,
                                onShowToolbar = null,
                                onBackToTopScrollInProgressChange = { inProgress ->
                                    backToTopScrollInProgressState.value = inProgress
                                },
                                onOpenArticleByLink = { link ->
                                    NavigationPerfBooster.onNavigationStart(articleContentTransition = true)
                                    if (useNavRail) podcastPaneContext.beforeOpenArticleFromList(link)
                                    podcastChildStack.pushSettingsArticle(
                                        link,
                                        viewModel,
                                        articleSession,
                                        isDark,
                                        ArticlePresentationTab.PODCAST,
                                        pushToStack = !useNavRail,
                                    )
                                },
                                onPlayPause = { entry ->
                                    podcastViewModel.playbackController.handleEntryPrimaryTransport(
                                        entryId = entry.id,
                                        scope = scope,
                                        playDifferentEntry = {
                                            val audioPath = entry.audioFilePath
                                            if (audioPath != null) {
                                                val file = java.io.File(context.filesDir, audioPath)
                                                if (file.exists()) {
                                                    playPodcastWithProgressRef(
                                                        entry,
                                                        file,
                                                        entry.title,
                                                        resolvePodcastArtworkUri(context, entry),
                                                        playbackStateRef.currentPodcastId,
                                                        playbackStateRef.currentPositionMs,
                                                        podcastUiStateRef.podcasts.sortedByDescending {
                                                            it.generatedAt ?: it.createdAt
                                                        },
                                                    )
                                                }
                                            }
                                        },
                                    )
                                },
                                onSkipToEntry = { entry ->
                                    scope.launch {
                                        val controller = podcastViewModel.playbackController
                                        val queue = podcastUiStateRef.podcasts.sortedByDescending {
                                            it.generatedAt ?: it.createdAt
                                        }
                                        controller.crossfadeAroundWithSettings(switchWithoutWaitingFadeOut = true) {
                                            val audioPath = entry.audioFilePath ?: return@crossfadeAroundWithSettings
                                            val file = java.io.File(context.filesDir, audioPath)
                                            if (file.exists()) {
                                                playPodcastWithProgressRef(
                                                    entry,
                                                    file,
                                                    entry.title,
                                                    resolvePodcastArtworkUri(context, entry),
                                                    playbackStateRef.currentPodcastId,
                                                    playbackStateRef.currentPositionMs,
                                                    queue,
                                                )
                                            }
                                        }
                                    }
                                },
                                onSeek = { entry, positionMs ->
                                    val file = entry.audioFilePath?.let { java.io.File(context.filesDir, it) }
                                    if (file != null && file.exists()) {
                                        scope.launch {
                                            val sp = podcastViewModel.currentPlaybackSpeed()
                                            podcastViewModel.playbackController.seekToOrLoad(
                                                entry.id,
                                                file,
                                                positionMs,
                                                entry.title,
                                                resolvePodcastArtworkUri(context, entry),
                                                playbackSpeed = sp,
                                            )
                                        }
                                    }
                                },
                                onExpandPodcast = { entry, list ->
                                    if (useNavRail) podcastPaneContext.beforeExpandFromList(entry.id)
                                    onExpandPodcastFullScreenRef(entry, list)
                                },
                                onToggleFavorite = { ent ->
                                    podcastViewModel.toggleFavorite(ent) { link ->
                                        viewModel.ensureFavoriteWithSilentSummary(link)
                                    }
                                },
                                listContentPaddingBottom = podcastListBottomPaddingRef + 8.dp,
                                articleMetaByLink = podcastArticleMetaRef,
                                fullScreenExpandedEntryId = if (fullScreenShown) {
                                    expandedPodcastEntryRef?.id
                                } else {
                                    null
                                },
                                blendTopBarWithNavigationRail = useNavRail,
                            )
                        }
                    }
                    if (useNavigationRail) {
                        val podcastTabIsDark = isSystemInDarkTheme()
                        // 播客全屏统一由全局 expandedPodcastEntry + [PodcastFullScreenSlideLayer] 竖向层承载，不进子栈。
                        // 与竖屏一致：播放/暂停都不自动拉起全屏，仅在用户点「拉起」或跨 Tab reconcile 时显示。
                        // 这样既不会把「最后播放/暂停的那条」在点开别的播客时误拉起，也不会旋转往返后又自动拉起已收起的播客。
                        val collapsePodcastLandscape: () -> Unit = { onCollapsePodcast() }
                        val landscapeExpandPodcast: (PodcastEntry, List<PodcastEntry>) -> Unit = { entry, list ->
                            onExpandPodcastFullScreen(entry, list)
                        }
                        // 子栈仅承载横向路由（资讯）；播客不在子栈。
                        val podcastChildOverlayActive = podcastChildStack.overlayRouteOrNull() != null
                        val podcastFullScreenShown = expandedPodcastEntry != null && expandedPodcastSourceTab == 1

                        UnifiedBackHandler(enabled = selectedTab == 1 && podcastFullScreenShown) {
                            collapsePodcastLandscape()
                        }
                        UnifiedPageBackHandler(
                            enabled = selectedTab == 1 && !podcastFullScreenShown && podcastChildOverlayActive,
                        ) {
                            podcastChildStack.popWithSideEffects(viewModel, articleSession, ArticlePresentationTab.PODCAST)
                        }

                        val podcastParentMod = if (adaptiveInfo.isFoldingVertical) {
                            Modifier.fillMaxHeight()
                        } else {
                            Modifier.adaptiveListPaneWidth(paneWidthHolder).fillMaxHeight()
                        }
                        val podcastChildMod = if (adaptiveInfo.isFoldingVertical) {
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
                                    if (x != splitPaneRowOriginByTab[1]) {
                                        splitPaneRowOriginByTab[1] = x
                                    }
                                },
                        ) {
                            // 横屏播客左栏（列表+顶栏）须与设置 Tab 左栏一致：始终 live compose，不得包 LandscapePaneUnderDetailHost。
                            // 右栏子栈/全屏播客只盖住右栏，误冻左栏会在「未开文章、仅进 Tab / 右栏播客」时概率性整页空白。
                            Box(
                                modifier = (if (adaptiveInfo.isFoldingVertical) {
                                    Modifier.weight(1f).then(podcastParentMod)
                                } else {
                                    podcastParentMod
                                }).fluxPadParentTravel(
                                    podcastOffset,
                                    span = tabSpan,
                                    shown = tabShown,
                                    fade = podcastTabFade,
                                    underNavigationRail = LocalListExtendsUnderNavigationRail.current,
                                )
                                    .reportEntryListViewport(EntryAnchorStore.LIST_PODCAST),
                            ) {
                                ProvideLayerBackdropFloatingChrome(
                                    // 与资讯左栏一致：子级打开时父级仍保留回顶，靠 pane 约束到左栏
                                    active = selectedTab == 1,
                                ) {
                                    CompositionLocalProvider(
                                        LocalSettingsChildOverlayActive provides false,
                                    ) {
                                        podcastContent()
                                    }
                                }
                            }

                            // 铰链避让 / 安全间距
                            if (adaptiveInfo.isHingeSeparating && adaptiveInfo.isFoldingVertical) {
                                val gap = AdaptiveLayoutTokens.HingeSafetyPadding * 2
                                Spacer(modifier = Modifier.width(gap))
                            }

                            // 右侧大屏播客播放页分栏
                            ParentChildDividerGlowHost(
                                modifier = if (adaptiveInfo.isFoldingVertical) {
                                    Modifier.weight(1f).then(podcastChildMod)
                                } else {
                                    podcastChildMod
                                },
                                contentModifier = Modifier
                                    .graphicsLayer { clip = false }
                                    .fluxPadChildTravel(podcastOffset, span = tabSpan, shown = tabShown)
                                    .reportEntryListViewport(EntryAnchorStore.LIST_PODCAST_CHILD)
                                    .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                                    .fluxPadRightFade(podcastRightFade),
                                contentAlignment = androidx.compose.ui.Alignment.Center,
                            ) {
                                // 右栏残留时整栏未选中，命中不能跟着左栏一起撤。
                                CompositionLocalProvider(
                                    LocalFluxColumnTraveling provides podcastChildTraveling,
                                    LocalCliHitLive provides true,
                                ) {
                                // 空页面也是父级：子栈压着时同样缩小压暗，返回时退回原样。
                                val lampCoverDepth = podcastChildStack.stack
                                    .count { it !is ChildPaneRoute.None && it !is ChildPaneRoute.Podcast } +
                                    (if (podcastFullScreenShown) 1 else 0)
                                FluxColumnLamp(
                                    FluxLampKind.Podcast,
                                    modifier = Modifier
                                        .fluxCovered(covered = lampCoverDepth > 0, pad = true, depth = lampCoverDepth.coerceIn(1, 2))
                                        .background(androidx.compose.material3.MaterialTheme.colorScheme.background),
                                )
                                androidx.compose.runtime.SideEffect {
                                    podcastRightEmpty.value = podcastChildStack.overlayRouteOrNull() == null
                                }
                                FluxPaneGroupLeaveHost(podcastPaneGroup)

                                Box(
                                    Modifier
                                        .fluxPaneGroupMember(podcastPaneGroup, PODCAST_ARTICLE_LAYER, podcastChildOverlayActive)
                                        .fluxCovered(
                                            covered = podcastFullScreenShown,
                                            pad = true,
                                        ),
                                ) {
                                ProvideLayerBackdropFloatingChrome(
                                    active = selectedTab == 1 && podcastChildOverlayActive,
                                ) {
                                    LandscapeChildPaneStackAnimatedOverlay(
                                        visible = podcastChildOverlayActive,
                                        stack = podcastChildStack,
                                        viewModel = viewModel,
                                        podcastViewModel = podcastViewModel,
                                        playbackState = playbackState,
                                        podcastEntries = podcastUiState.podcasts,
                                        context = context,
                                        scope = scope,
                                        isDark = podcastTabIsDark,
                                        articlePresentationTab = ArticlePresentationTab.PODCAST,
                                        childPaneScrollStates = podcastChildPaneScrollStates,
                                        backHandlingEnabled = selectedTab == 1,
                                        onOpenAiSearchFromHome = onOpenAiSearchFromHome,
                                        playPodcastWithProgress = playPodcastWithProgress,
                                        onExpandPodcastFullScreen = landscapeExpandPodcast,
                                        label = "podcastLandscapeChildOverlay",
                                        enterByTravel = podcastPaneGroup.isIncoming(PODCAST_ARTICLE_LAYER),
                                    )
                                }
                                }

                                // 播客全屏：独立竖向 slide 层（从下往上拉起 / 从上往下收起），单层、不进子栈。
                                val podcastTabQueue = podcastUiState.podcasts.sortedByDescending {
                                    it.generatedAt ?: it.createdAt
                                }
                                PodcastFullScreenSlideLayer(
                                    // visible 不得门控 selectedTab：切走父级再回来会重播进场动画。
                                    visible = podcastFullScreenShown,
                                    modifier = Modifier.fluxPaneGroupMember(
                                        podcastPaneGroup,
                                        PODCAST_FULL_LAYER,
                                        open = podcastFullScreenShown,
                                    ),
                                    entry = expandedPodcastEntry,
                                    trackQueue = podcastTabQueue,
                                    playQueueCandidates = podcastTabQueue,
                                    playbackState = playbackState,
                                    context = context,
                                    playPodcastWithProgress = playPodcastWithProgress,
                                    onBack = collapsePodcastLandscape,
                                    onToggleFavorite = { ent ->
                                    podcastViewModel.toggleFavorite(ent) { link ->
                                        viewModel.ensureFavoriteWithSilentSummary(link)
                                    }
                                    },
                                    zIndex = 20f,
                                    backHandlingEnabled = selectedTab == 1,
                                    enterByTravel = podcastPaneGroup.isIncoming(PODCAST_FULL_LAYER),
                                    group = podcastPaneGroup,
                                )
                                val podcastNavVm: AppShellNavigationViewModel = viewModel()
                                UnifiedBackHandler(
                                    enabled = selectedTab == 1 &&
                                        !podcastFullScreenShown &&
                                        !podcastChildOverlayActive,
                                ) {
                                    podcastNavVm.selectTab(0)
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
                        UnifiedPageBackHandler(
                            enabled = selectedTab == 1 &&
                                expandedPodcastEntry == null &&
                                podcastChildStack.overlayRouteOrNull() != null,
                        ) {
                            podcastChildStack.popWithSideEffects(viewModel, articleSession, ArticlePresentationTab.PODCAST)
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            CompositionLocalProvider(
                                LocalLayerBackdropFloatingChromeActive provides (
                                    selectedTab == 1 &&
                                        podcastChildStack.overlayRouteOrNull() == null &&
                                        !(expandedPodcastEntry != null && expandedPodcastSourceTab == 1)
                                    ),
                            ) {
                                podcastContent()
                            }
                            // 竖屏播客子栈资讯层由 MainActivity 顶层 AnimatedVisibility 承载 slide 进出场，此处不再叠一层。
                        }
                    }
                    }
                }
                }
            }
}
