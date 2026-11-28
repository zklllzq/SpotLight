package com.xmankevin.lightspot

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import com.xmankevin.lightspot.data.insight.favorite.PendingNotInterestedRequest
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.podcast.resolvePodcastArtworkUri
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.HomeNewsL2Slots
import com.xmankevin.lightspot.ui.adaptive.ChildPaneScrollStates
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackState
import com.xmankevin.lightspot.ui.adaptive.SettingsSubPageScrollStates
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel
import com.xmankevin.lightspot.ui.screens.ArticleFullscreenGalleryController
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import com.xmankevin.lightspot.ui.screens.HomeUiState
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.unified.chrome.AdaptiveShellChromeState
import kotlinx.coroutines.CoroutineScope

internal val LocalLightSpotAppChrome = staticCompositionLocalOf<LightSpotAppChrome> {
    error("LocalLightSpotAppChrome")
}

/**
 * 壳层每帧可变的**标量**快照。与 [LightSpotAppChrome] 分开，是为了把观察范围压在读取点：
 * chrome 本体是 `remember` 出来的稳定引用（static local 不会变），
 * 只有真正读 [LightSpotAppChrome.frame] 的作用域才会在值**结构性变化**时重组。
 *
 * **禁止**把 `*UiState` / 列表 / Map 等大对象塞进本类：它们走 [LightSpotAppChrome] 上的
 * `State<...>` 字段，避免每次重组做深比较。
 */
@Immutable
internal data class LightSpotAppFrame(
    val selectedTab: Int,
    val openSubPage: String?,
    val useNavigationRail: Boolean,
    val darkTheme: Boolean,
    val showArticleOverlay: Boolean,
    val showPortraitSettingsSubPages: Boolean,
    val portraitGlobalArticleDetailVisible: Boolean,
    val portraitArticleOverlayVisible: Boolean,
    val portraitPodcastFullScreenVisible: Boolean,
    val portraitChildOverlayHidesTabBar: Boolean,
    val settingsPortraitChildOverlayActive: Boolean,
    val podcastPortraitChildOverlayActive: Boolean,
    val portraitBottomTabScrollVisible: Boolean,
    val articlePresentationTab: Int,
    val isArticleClosing: Boolean,
    val sharedArticleKey: String?,
    val listBottomPadding: Dp,
    val navBarBottom: Dp,
)

/**
 * App 壳的**稳定**依赖包：ViewModel、协程作用域、滚动状态、控制器、回调，以及高频值的 [State] 句柄。
 *
 * 由 MainActivity 经 [LocalLightSpotAppChrome] 下发给 [LightSpotAppTabScaffold] /
 * [LightSpotAppBackAndL2] / [LightSpotAppPortraitOverlays]。
 *
 * **不得**再把每帧变化的值本身放进构造参数：`staticCompositionLocalOf` 在值变化时会让整个
 * provider 子树强制重组且无法 skip。文章开/关的 300ms 动画窗内会连发多次会话状态更新，
 * 一旦 chrome 每次都是新实例，整棵 UI 树会在动画窗里被反复全量重组（掉帧根因）。
 * 新增依赖请按下述分类落位：稳定引用直接放字段，高频标量进 [LightSpotAppFrame]，
 * 大对象放 `State<...>`。守卫见 `LightSpotAppChromeStabilityGuardTest`。
 */
internal class LightSpotAppChrome(
    val frame: State<LightSpotAppFrame>,
    val sessionState: State<ArticleSessionUiState>,
    val homeState: State<HomeUiState>,
    val settingsChildStack: State<ChildPaneStackState>,
    val podcastChildStack: State<ChildPaneStackState>,
    val homeNewsL2: State<HomeNewsL2Route>,
    val podcastUiState: State<PodcastViewModel.PodcastUiState>,
    val playbackState: State<PlaybackState>,
    val podcastArticleMeta: State<Map<String, Pair<String, String>>>,
    val articlePodcastLinks: State<Set<String>>,
    val pendingNotInterestedRequest: State<PendingNotInterestedRequest?>,
    val expandedPodcastEntryLive: State<PodcastEntry?>,
    val displayEntry: State<PodcastEntry?>,
    val navVm: AppShellNavigationViewModel,
    val homeViewModel: HomeViewModel,
    val articleSession: ArticleSessionViewModel,
    val panelCoordinator: PanelCoordinatorViewModel,
    val podcastViewModel: PodcastViewModel,
    val homeNewsL2Slots: HomeNewsL2Slots,
    val settingsL2Pages: com.xmankevin.lightspot.ui.adaptive.SettingsL2PageStore,
    val settingsSubPageScrollStates: SettingsSubPageScrollStates,
    val settingsChildPaneScrollStates: ChildPaneScrollStates,
    val podcastChildPaneScrollStates: ChildPaneScrollStates,
    val homeListState: LazyListState,
    val homePaneArticleListState: LazyListState,
    val podcastTabListState: LazyListState,
    val backToTopScrollInProgressState: MutableState<Boolean>,
    val adaptiveShellChrome: AdaptiveShellChromeState,
    val articleFullscreenGalleryController: ArticleFullscreenGalleryController,
    val scope: CoroutineScope,
    val appContext: Context,
    val onUnhideHiddenTag: (String) -> Unit,
    val closeExpandedPodcast: () -> Unit,
    val applyTabSelection: (Int) -> Unit,
    val playPodcastWithProgress: (
        PodcastEntry,
        java.io.File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    val returnToSubPage: MutableState<String?>,
    val aiSearchResultBackTarget: MutableState<String?>,
    val expandedPodcastEntryId: MutableState<String?>,
    val expandedPodcastEntry: MutableState<PodcastEntry?>,
    val expandedPodcastList: MutableState<List<PodcastEntry>?>,
    val expandedPodcastArtworkUri: MutableState<android.net.Uri?>,
    val lastExpandedPodcastEntry: MutableState<PodcastEntry?>,
    val expandedPodcastSourceTab: MutableIntState,
    val expandedPodcastSourceSubPage: MutableState<String?>,
    val expandedPodcastSourceArticleVisible: MutableState<Boolean>,
) {
    /**
     * 全屏页切到相邻条目（播放器没装着当前这条时）：只换展开中的条目，来源 TAB / 队列不动。
     * 写壳层这一份真相，横竖屏换宿主后仍展示切过去的那条。引用稳定，可直接下发给 static local。
     */
    val showExpandedPodcastEntry: (PodcastEntry) -> Unit = { entry ->
        expandedPodcastEntry.value = entry
        expandedPodcastEntryId.value = entry.id
        lastExpandedPodcastEntry.value = entry
        expandedPodcastArtworkUri.value = resolvePodcastArtworkUri(appContext, entry)
    }
}

/**
 * 把「当前重组算出来的值」装进一个引用稳定的 [State]，供 [LightSpotAppChrome] 下发。
 *
 * 写入发生在 composition 期间且**本作用域不读该 state**，因此不会触发自身再组；
 * 值结构性相同时 `mutableStateOf` 默认策略不会通知读取者，读取端自然 skip。
 */
@Composable
internal fun <T> rememberChromeValueState(value: T): State<T> {
    val state = remember { mutableStateOf(value) }
    state.value = value
    return state
}

/**
 * chrome 的唯一装配点：把 MainActivity 每帧算出来的值转成稳定 [State]，并把 chrome 本体
 * `remember` 成不变引用。回调一律经 `rememberUpdatedState`，避免被 `remember` 冻住旧捕获。
 *
 * 滚动对象（[settingsSubPageScrollStates] 等）也按第一份引用冻住。再进设置 L2 必须对
 * **同一** LazyListState/ScrollState 回顶，禁止 Idle 单例、禁止按 epoch 换新实例。
 */
@Composable
@Suppress("LongParameterList")
internal fun rememberLightSpotAppChrome(
    frame: LightSpotAppFrame,
    sessionState: ArticleSessionUiState,
    homeState: HomeUiState,
    settingsChildStack: ChildPaneStackState,
    podcastChildStack: ChildPaneStackState,
    homeNewsL2: HomeNewsL2Route,
    podcastUiState: PodcastViewModel.PodcastUiState,
    playbackState: PlaybackState,
    podcastArticleMeta: Map<String, Pair<String, String>>,
    articlePodcastLinks: Set<String>,
    pendingNotInterestedRequest: PendingNotInterestedRequest?,
    expandedPodcastEntryLive: PodcastEntry?,
    displayEntry: PodcastEntry?,
    navVm: AppShellNavigationViewModel,
    homeViewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
    panelCoordinator: PanelCoordinatorViewModel,
    podcastViewModel: PodcastViewModel,
    homeNewsL2Slots: HomeNewsL2Slots,
    settingsSubPageScrollStates: SettingsSubPageScrollStates,
    settingsChildPaneScrollStates: ChildPaneScrollStates,
    podcastChildPaneScrollStates: ChildPaneScrollStates,
    homeListState: LazyListState,
    homePaneArticleListState: LazyListState,
    podcastTabListState: LazyListState,
    backToTopScrollInProgressState: MutableState<Boolean>,
    adaptiveShellChrome: AdaptiveShellChromeState,
    articleFullscreenGalleryController: ArticleFullscreenGalleryController,
    scope: CoroutineScope,
    appContext: Context,
    onUnhideHiddenTag: (String) -> Unit,
    closeExpandedPodcast: () -> Unit,
    applyTabSelection: (Int) -> Unit,
    playPodcastWithProgress: (
        PodcastEntry,
        java.io.File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    returnToSubPage: MutableState<String?>,
    aiSearchResultBackTarget: MutableState<String?>,
    expandedPodcastEntryId: MutableState<String?>,
    expandedPodcastEntry: MutableState<PodcastEntry?>,
    expandedPodcastList: MutableState<List<PodcastEntry>?>,
    expandedPodcastArtworkUri: MutableState<android.net.Uri?>,
    lastExpandedPodcastEntry: MutableState<PodcastEntry?>,
    expandedPodcastSourceTab: MutableIntState,
    expandedPodcastSourceSubPage: MutableState<String?>,
    expandedPodcastSourceArticleVisible: MutableState<Boolean>,
): LightSpotAppChrome {
    val frameState = rememberChromeValueState(frame)
    val sessionStateHolder = rememberChromeValueState(sessionState)
    val homeStateHolder = rememberChromeValueState(homeState)
    val settingsChildStackHolder = rememberChromeValueState(settingsChildStack)
    val podcastChildStackHolder = rememberChromeValueState(podcastChildStack)
    val homeNewsL2Holder = rememberChromeValueState(homeNewsL2)
    val podcastUiStateHolder = rememberChromeValueState(podcastUiState)
    val playbackStateHolder = rememberChromeValueState(playbackState)
    val podcastArticleMetaHolder = rememberChromeValueState(podcastArticleMeta)
    val articlePodcastLinksHolder = rememberChromeValueState(articlePodcastLinks)
    val pendingNotInterestedHolder = rememberChromeValueState(pendingNotInterestedRequest)
    val expandedPodcastEntryLiveHolder = rememberChromeValueState(expandedPodcastEntryLive)
    val displayEntryHolder = rememberChromeValueState(displayEntry)
    val onUnhideHiddenTagStable = rememberUpdatedState(onUnhideHiddenTag)
    val closeExpandedPodcastStable = rememberUpdatedState(closeExpandedPodcast)
    val applyTabSelectionStable = rememberUpdatedState(applyTabSelection)
    val playPodcastWithProgressStable = rememberUpdatedState(playPodcastWithProgress)
    val settingsL2Pages = com.xmankevin.lightspot.ui.adaptive.rememberSettingsL2PageStore(
        scrollStates = settingsSubPageScrollStates,
        settingsChildStack = settingsChildStack,
        viewModel = homeViewModel,
    )
    return remember(
        navVm,
        homeViewModel,
        articleSession,
        panelCoordinator,
        podcastViewModel,
        adaptiveShellChrome,
        articleFullscreenGalleryController,
        scope,
        appContext,
    ) {
        LightSpotAppChrome(
            frame = frameState,
            sessionState = sessionStateHolder,
            homeState = homeStateHolder,
            settingsChildStack = settingsChildStackHolder,
            podcastChildStack = podcastChildStackHolder,
            homeNewsL2 = homeNewsL2Holder,
            podcastUiState = podcastUiStateHolder,
            playbackState = playbackStateHolder,
            podcastArticleMeta = podcastArticleMetaHolder,
            articlePodcastLinks = articlePodcastLinksHolder,
            pendingNotInterestedRequest = pendingNotInterestedHolder,
            expandedPodcastEntryLive = expandedPodcastEntryLiveHolder,
            displayEntry = displayEntryHolder,
            navVm = navVm,
            homeViewModel = homeViewModel,
            articleSession = articleSession,
            panelCoordinator = panelCoordinator,
            podcastViewModel = podcastViewModel,
            homeNewsL2Slots = homeNewsL2Slots,
            settingsL2Pages = settingsL2Pages,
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
            appContext = appContext,
            onUnhideHiddenTag = { tag -> onUnhideHiddenTagStable.value(tag) },
            closeExpandedPodcast = { closeExpandedPodcastStable.value() },
            applyTabSelection = { dest -> applyTabSelectionStable.value(dest) },
            playPodcastWithProgress = { entry, file, title, artwork, id, pos, queue ->
                playPodcastWithProgressStable.value(entry, file, title, artwork, id, pos, queue)
            },
            returnToSubPage = returnToSubPage,
            aiSearchResultBackTarget = aiSearchResultBackTarget,
            expandedPodcastEntryId = expandedPodcastEntryId,
            expandedPodcastEntry = expandedPodcastEntry,
            expandedPodcastList = expandedPodcastList,
            expandedPodcastArtworkUri = expandedPodcastArtworkUri,
            lastExpandedPodcastEntry = lastExpandedPodcastEntry,
            expandedPodcastSourceTab = expandedPodcastSourceTab,
            expandedPodcastSourceSubPage = expandedPodcastSourceSubPage,
            expandedPodcastSourceArticleVisible = expandedPodcastSourceArticleVisible,
        )
    }
}
