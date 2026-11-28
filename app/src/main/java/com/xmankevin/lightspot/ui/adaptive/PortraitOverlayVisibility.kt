package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.ArticlePresentationTab

/**
 * 竖屏/横屏下文章与子栈 overlay 可见性（Home [ArticleDetailOverlay] vs Settings/Podcast 子栈）。
 * 从 MainActivity 抽离，便于双轨保留并逐步收敛路由判断。
 */
data class PortraitOverlayVisibility(
    val portraitArticleOpenOnTab: Boolean,
    val portraitArticleExitOnTab: Boolean,
    val portraitGlobalArticleDetailVisible: Boolean,
    val portraitArticleOverlayVisible: Boolean,
    val settingsPortraitChildOverlayActive: Boolean,
    val podcastPortraitChildOverlayActive: Boolean,
    val settingsLandscapeChildOverlayActive: Boolean,
    val portraitChildOverlayHidesTabBar: Boolean,
    val settingsChildOverlayActive: Boolean,
    val blockUnderlyingHomeTouches: Boolean,
    val articleDetailCoversHome: Boolean,
    /** 压着整个外壳的竖屏页层数（正文、设置 / 播客子栈）；外壳按这个层数缩小压暗。 */
    val shellCoverDepth: Int,
)

/** 文章会话快照，避免 [computePortraitOverlayVisibility] 参数超过 5 个。 */
data class PortraitOverlayArticle(
    val showArticleOverlay: Boolean,
    val articlePresentationTab: Int,
    val isArticleClosing: Boolean,
    val hasArticle: Boolean,
)

fun computePortraitOverlayVisibility(
    useNavigationRail: Boolean,
    selectedTab: Int,
    article: PortraitOverlayArticle,
    settingsChildStack: ChildPaneStackState,
    podcastChildStack: ChildPaneStackState,
): PortraitOverlayVisibility {
    val portraitArticleOpenOnTab =
        article.showArticleOverlay &&
            !useNavigationRail &&
            article.articlePresentationTab == selectedTab
    val portraitArticleExitOnTab =
        article.isArticleClosing &&
            article.hasArticle &&
            !useNavigationRail &&
            article.articlePresentationTab == selectedTab
    val settingsArticleOnStack = settingsChildStack.top is ChildPaneRoute.ArticleFromSettings
    val settingsChildRoute = settingsChildStack.overlayRouteOrNull()
        ?.takeUnless { it is ChildPaneRoute.ArticleFromSettings }
    val settingsPortraitChildOverlayActive =
        !useNavigationRail &&
            selectedTab == ArticlePresentationTab.SETTINGS &&
            settingsChildRoute != null
    val podcastPortraitChildOverlayActive =
        !useNavigationRail &&
            selectedTab == ArticlePresentationTab.PODCAST &&
            when (podcastChildStack.overlayRouteOrNull()) {
                is ChildPaneRoute.Podcast,
                is ChildPaneRoute.InferenceTaskDetail -> true
                else -> false
            }
    val settingsLandscapeChildOverlayActive =
        useNavigationRail &&
            selectedTab == ArticlePresentationTab.SETTINGS &&
            settingsChildStack.overlayRouteOrNull() != null
    // 竖屏设置 TAB 上「子栈顶是资讯」也要藏底栏/拦底层触摸；这一项**只能**含竖屏条件。
    // 混入横屏会让 useNavigationRail 下打开 L3 时左侧 NavigationRail 整个不渲染（左栏看起来消失）
    // 且底层被 pointerInput 吞掉触摸，见 [LightSpotAppTabScaffold] 的 tabBarContent 分支。
    val settingsPortraitChildOrArticleActive =
        settingsPortraitChildOverlayActive ||
            (!useNavigationRail &&
                selectedTab == ArticlePresentationTab.SETTINGS &&
                settingsArticleOnStack)
    // 仅用于 [LocalSettingsChildOverlayActive]：竖屏与横屏都算「设置子栈盖住了右侧内容」。
    val settingsChildOverlayActive =
        settingsPortraitChildOrArticleActive || settingsLandscapeChildOverlayActive
    return PortraitOverlayVisibility(
        portraitArticleOpenOnTab = portraitArticleOpenOnTab,
        portraitArticleExitOnTab = portraitArticleExitOnTab,
        portraitGlobalArticleDetailVisible = portraitArticleOpenOnTab || portraitArticleExitOnTab,
        portraitArticleOverlayVisible = portraitArticleOpenOnTab,
        settingsPortraitChildOverlayActive = settingsPortraitChildOverlayActive,
        podcastPortraitChildOverlayActive = podcastPortraitChildOverlayActive,
        settingsLandscapeChildOverlayActive = settingsLandscapeChildOverlayActive,
        portraitChildOverlayHidesTabBar =
            settingsPortraitChildOrArticleActive ||
                podcastPortraitChildOverlayActive,
        settingsChildOverlayActive = settingsChildOverlayActive,
        blockUnderlyingHomeTouches =
            portraitArticleOpenOnTab ||
                settingsPortraitChildOrArticleActive ||
                podcastPortraitChildOverlayActive,
        articleDetailCoversHome = portraitArticleOpenOnTab || portraitArticleExitOnTab,
        shellCoverDepth = (
            (if (portraitArticleOpenOnTab) 1 else 0) +
                (if (settingsPortraitChildOverlayActive) {
                    settingsChildStack.stack.count {
                        it !is ChildPaneRoute.None && it !is ChildPaneRoute.ArticleFromSettings
                    }
                } else {
                    0
                }) +
                (if (podcastPortraitChildOverlayActive) {
                    podcastChildStack.stack.count {
                        it is ChildPaneRoute.Podcast || it is ChildPaneRoute.InferenceTaskDetail
                    }
                } else {
                    0
                })
            ).coerceAtMost(2),
    )
}
