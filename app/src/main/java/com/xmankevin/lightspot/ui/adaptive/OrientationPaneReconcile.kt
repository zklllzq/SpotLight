package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.OpenArticleIntent
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.isOwnedByTab

import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.screens.HomeViewModel

/**
 * 以 [ChildPaneStackState] 为准同步设置 Tab 资讯 VM；**不**因栈暂时为空而 closeArticle（避免旋转首帧误清）。
 */
internal fun reconcileSettingsTabArticleWithStack(
    selectedTab: Int,
    settingsChildStack: ChildPaneStackState,
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
) {
    if (selectedTab != ArticlePresentationTab.SETTINGS) return
    val activeArticleLink = settingsChildStack.stack
        .filterIsInstance<ChildPaneRoute.ArticleFromSettings>()
        .lastOrNull()
        ?.articleLink ?: return
    val articleState = articleSession.article.value
    if (articleState.selectedArticle?.link != activeArticleLink ||
        !articleState.isOwnedByTab(ArticlePresentationTab.SETTINGS)
    ) {
        articleSession.openArticleByLink(
            activeArticleLink,
            isDark = false,
            presentationTab = ArticlePresentationTab.SETTINGS,
            intent = OpenArticleIntent.StackReconcile,
        )
    }
}

/**
 * 横竖屏切换后子栈若丢失但 VM 仍持有设置 Tab 资讯，按当前文章重新压栈。
 */
internal fun repairSettingsStackAfterOrientationChange(
    selectedTab: Int,
    settingsChildStack: ChildPaneStackState,
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
) {
    if (selectedTab != ArticlePresentationTab.SETTINGS) return
    val articleState = articleSession.article.value
    val link = articleState.selectedArticle?.link
        ?.takeIf { articleState.isOwnedByTab(ArticlePresentationTab.SETTINGS) }
        ?: return
    val hasRoute = settingsChildStack.stack.any {
        it is ChildPaneRoute.ArticleFromSettings && it.articleLink == link
    }
    if (!hasRoute) {
        settingsChildStack.push(ChildPaneRoute.ArticleFromSettings(link))
    }
    reconcileSettingsTabArticleWithStack(selectedTab, settingsChildStack, viewModel, articleSession)
}

/**
 * 横屏 → 竖屏：确保子级 overlay / 子栈与竖屏可见层一致。
 * 设置 Tab 有 L3/L4 子栈但无 L2 openSubPage 时，按栈顶类型补全 openSubPage。
 */
internal fun reconcilePortraitAfterLandscape(
    selectedTab: Int,
    openSubPage: String?,
    settingsChildStack: ChildPaneStackState,
    onOpenSubPage: (String) -> Unit,
) {
    if (selectedTab != ArticlePresentationTab.SETTINGS) return
    if (openSubPage != null) return
    when (settingsChildStack.overlayRouteOrNull()) {
        is ChildPaneRoute.InferenceTaskDetail,
        is ChildPaneRoute.ArticleFromSettings -> onOpenSubPage("inference_tasks")
        is ChildPaneRoute.HdrVerification -> onOpenSubPage("debug_settings")
        is ChildPaneRoute.LiveVerification -> onOpenSubPage("debug_settings")
        is ChildPaneRoute.ProfileReadingMore -> onOpenSubPage("my_ai_profile")
        else -> Unit
    }
}

/** 设置 L2 子页在右栏落在哪一页：AI 搜索结果叠在推理列表那一页上。 */
internal fun settingsL2PageKey(subPage: String?): String? =
    if (subPage == "ai_search_result") "inference_tasks" else subPage

/**
 * 横屏父栏换到另一个子页时子栏不当场清：子栏画在归属子页里随整页离场，离场播完后由那一页清栈。
 * 同一页内（推理列表 ↔ AI 搜索结果）照旧当场清。
 */
internal fun shouldDeferSettingsStackClearToOwnerPage(
    landscapeSplit: Boolean,
    previousSubPage: String?,
    currentSubPage: String?,
    settingsChildStack: ChildPaneStackState,
): Boolean = landscapeSplit &&
    settingsChildStack.overlayRouteOrNull() != null &&
    settingsL2PageKey(previousSubPage) != settingsL2PageKey(currentSubPage)

/** 设置 L2 子页切换时清空 L3/L4 子栈，并释放不再属于当前子页的资讯详情。 */
internal fun onSettingsSubPageChanged(
    previousSubPage: String?,
    currentSubPage: String?,
    settingsChildStack: ChildPaneStackState,
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
) {
    if (previousSubPage == null || previousSubPage == currentSubPage) return
    if (settingsChildStack.stack.any { it !is ChildPaneRoute.None }) {
        settingsChildStack.clearWithSideEffects(viewModel, articleSession)
    } else if (articleSession.article.value.isOwnedByTab(ArticlePresentationTab.SETTINGS)) {
        articleSession.closeArticle()
    }
}

/**
 * 横屏切到播客 Tab 时：若其它 Tab 右栏已展开并正在播放某条播客，而播客 Tab 子栈仍缓存旧条目，
 * 则将全屏播客归属切到播客 Tab，并同步子栈顶播客路由，避免右栏仍显示旧播客 B。
 */
internal fun shouldReconcilePodcastTabWithCrossTabPlayingPodcast(
    useNavigationRail: Boolean,
    selectedTab: Int,
    expandedPodcastEntry: PodcastEntry?,
    expandedPodcastSourceTab: Int,
    playbackState: PlaybackState,
): Boolean {
    if (!useNavigationRail) return false
    if (selectedTab != ArticlePresentationTab.PODCAST) return false
    val entry = expandedPodcastEntry ?: return false
    if (expandedPodcastSourceTab == ArticlePresentationTab.PODCAST) return false
    val playingId = playbackState.currentPodcastId ?: return false
    return playingId == entry.id && playbackState.isPlaying
}

internal fun reconcilePodcastTabWithCrossTabPlayingPodcast(
    useNavigationRail: Boolean,
    selectedTab: Int,
    expandedPodcastEntry: PodcastEntry?,
    expandedPodcastSourceTab: Int,
    playbackState: PlaybackState,
    podcastChildStack: ChildPaneStackState,
    onAdoptForPodcastTab: (PodcastEntry) -> Unit,
) {
    if (!shouldReconcilePodcastTabWithCrossTabPlayingPodcast(
            useNavigationRail,
            selectedTab,
            expandedPodcastEntry,
            expandedPodcastSourceTab,
            playbackState,
        )
    ) {
        return
    }
    val entry = expandedPodcastEntry!!
    // 播客全屏统一由全局 expandedPodcastEntry 竖向层承载，不再操作子栈。
    onAdoptForPodcastTab(entry)
}

internal fun childPaneHorizontalTransitionKey(route: ChildPaneRoute?): Any? = when (route) {
    // 方案C：文章不再按 link 区分 → 换篇时复用同一 ArticleScreen 实例，顶栏/框架不重建，
    // 仅内容区随 selectedArticle 变化（对齐资讯 Tab），消除「先闪没旧内容再闪出新内容」的整页重建。
    is ChildPaneRoute.ArticleFromSettings -> "article"
    is ChildPaneRoute.InferenceTaskDetail -> "inference:${route.taskId}"
    is ChildPaneRoute.Podcast -> "podcast:${route.podcastEntryId}"
    is ChildPaneRoute.HdrVerification -> "hdr_verification"
    is ChildPaneRoute.LiveVerification -> "live_verification"
    is ChildPaneRoute.ProfileReadingMore -> "profile_reading_more"
    is ChildPaneRoute.None, null -> null
}
