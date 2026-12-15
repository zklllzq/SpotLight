package com.xmankevin.lightspot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.ownerTabOrHome
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.adaptive.ChildPaneRoute
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackState
import com.xmankevin.lightspot.ui.adaptive.TabChildContentDetector
import com.xmankevin.lightspot.ui.adaptive.onSettingsSubPageChanged
import com.xmankevin.lightspot.ui.adaptive.shouldDeferSettingsStackClearToOwnerPage
import com.xmankevin.lightspot.ui.adaptive.overlayRouteOrNull
import com.xmankevin.lightspot.ui.adaptive.reconcilePodcastTabWithCrossTabPlayingPodcast
import com.xmankevin.lightspot.ui.adaptive.reconcilePortraitAfterLandscape
import com.xmankevin.lightspot.ui.adaptive.reconcileSettingsTabArticleWithStack
import com.xmankevin.lightspot.ui.adaptive.repairSettingsStackAfterOrientationChange
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import com.xmankevin.lightspot.ui.unified.UnifiedMenuNavigationDismissEffect

/**
 * 首页三 Tab 导航对齐：设置子页换页、子栈文章、跨 Tab 播客、旋转后竖屏修复、菜单导航消隐。
 * 从 [LightSpotHomeTabPagerLayers] 抽出，页面层只剩布局与窗格装配。
 */
@Composable
internal fun HomeTabReconcileEffects(
    useNavigationRail: Boolean,
    selectedTab: Int,
    openSubPage: String?,
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
    settingsChildStack: ChildPaneStackState,
    podcastChildStack: ChildPaneStackState,
    expandedPodcastEntry: PodcastEntry?,
    expandedPodcastSourceTab: Int,
    playbackState: PlaybackState,
    podcastUiState: PodcastViewModel.PodcastUiState,
    onCollapsePodcast: () -> Unit,
    onAdoptPlayingPodcastForPodcastTab: (PodcastEntry) -> Unit,
    setOpenSubPage: (String?) -> Unit,
) {
            var lastSettingsSubPage by remember { mutableStateOf(openSubPage) }
            LaunchedEffect(openSubPage, selectedTab) {
                if (selectedTab == ArticlePresentationTab.SETTINGS &&
                    !shouldDeferSettingsStackClearToOwnerPage(
                        landscapeSplit = useNavigationRail,
                        previousSubPage = lastSettingsSubPage,
                        currentSubPage = openSubPage,
                        settingsChildStack = settingsChildStack,
                    )
                ) {
                    onSettingsSubPageChanged(lastSettingsSubPage, openSubPage, settingsChildStack, viewModel, articleSession)
                }
                if (selectedTab == ArticlePresentationTab.SETTINGS) {
                    lastSettingsSubPage = openSubPage
                }
            }
            LaunchedEffect(useNavigationRail, selectedTab, settingsChildStack.stack) {
                reconcileSettingsTabArticleWithStack(selectedTab, settingsChildStack, viewModel, articleSession)
            }
            LaunchedEffect(
                useNavigationRail,
                selectedTab,
                expandedPodcastEntry?.id,
                expandedPodcastSourceTab,
                playbackState.currentPodcastId,
                playbackState.isPlaying,
                podcastChildStack.stack,
            ) {
                reconcilePodcastTabWithCrossTabPlayingPodcast(
                    useNavigationRail = useNavigationRail,
                    selectedTab = selectedTab,
                    expandedPodcastEntry = expandedPodcastEntry,
                    expandedPodcastSourceTab = expandedPodcastSourceTab,
                    playbackState = playbackState,
                    podcastChildStack = podcastChildStack,
                    onAdoptForPodcastTab = onAdoptPlayingPodcastForPodcastTab,
                )
            }
            var prevUseNavigationRail by remember { mutableStateOf(useNavigationRail) }
            val sessionStateSync by articleSession.session.collectAsStateWithLifecycle()
            UnifiedMenuNavigationDismissEffect(
                selectedTab,
                sessionStateSync.article.selectedArticle?.link,
                openSubPage,
                settingsChildStack.stack.size,
                settingsChildStack.stack.lastOrNull(),
                podcastChildStack.stack.size,
                podcastChildStack.stack.lastOrNull(),
                expandedPodcastEntry?.id,
                useNavigationRail,
            )
            LaunchedEffect(
                useNavigationRail,
                selectedTab,
                sessionStateSync.article.selectedArticle,
                expandedPodcastEntry,
                expandedPodcastSourceTab,
                openSubPage,
                podcastChildStack.stack,
                settingsChildStack.stack,
                podcastUiState.podcasts,
            ) {
                if (prevUseNavigationRail != useNavigationRail) {
                    repairSettingsStackAfterOrientationChange(selectedTab, settingsChildStack, viewModel, articleSession)
                }
                if (prevUseNavigationRail && !useNavigationRail) {
                    reconcilePortraitAfterLandscape(
                        selectedTab = selectedTab,
                        openSubPage = openSubPage,
                        settingsChildStack = settingsChildStack,
                        onOpenSubPage = { setOpenSubPage(it) },
                    )
                    when (selectedTab) {
                        0 -> {
                            val articleTab = sessionStateSync.article.ownerTabOrHome()
                            if (articleTab != ArticlePresentationTab.HOME &&
                                sessionStateSync.article.selectedArticle != null
                            ) {
                                articleSession.closeArticle()
                            }
                        }
                        1 -> {
                            val stackOverlay = podcastChildStack.overlayRouteOrNull()
                            when {
                                stackOverlay is ChildPaneRoute.Podcast -> {
                                    onCollapsePodcast()
                                }
                                expandedPodcastEntry != null &&
                                    expandedPodcastSourceTab == 1 &&
                                    TabChildContentDetector.podcastHasChild(expandedPodcastEntry, podcastChildStack) &&
                                    stackOverlay == null -> {
                                    // 横屏右栏播客已由 expandedPodcastEntry 承载，竖屏 MainActivity 全屏层会接续展示
                                }
                            }
                        }
                        2 -> {
                            when (settingsChildStack.overlayRouteOrNull()) {
                                is ChildPaneRoute.Podcast -> onCollapsePodcast()
                                else -> Unit
                            }
                        }
                    }
                }
                prevUseNavigationRail = useNavigationRail
                if (selectedTab == ArticlePresentationTab.SETTINGS) {
                    reconcileSettingsTabArticleWithStack(selectedTab, settingsChildStack, viewModel, articleSession)
                }
            }
}
