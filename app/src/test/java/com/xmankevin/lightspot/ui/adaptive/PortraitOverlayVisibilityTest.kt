package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.ArticlePresentationTab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitOverlayVisibilityTest {

    private fun article(
        show: Boolean = true,
        tab: Int = ArticlePresentationTab.HOME,
        closing: Boolean = false,
        has: Boolean = true,
    ) = PortraitOverlayArticle(
        showArticleOverlay = show,
        articlePresentationTab = tab,
        isArticleClosing = closing,
        hasArticle = has,
    )

    @Test
    fun homeArticleOverlay_visibleOnMatchingTab() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        val vis = computePortraitOverlayVisibility(
            useNavigationRail = false,
            selectedTab = ArticlePresentationTab.HOME,
            article = article(),
            settingsChildStack = stack,
            podcastChildStack = stack,
        )
        assertTrue(vis.portraitArticleOverlayVisible)
        assertTrue(vis.blockUnderlyingHomeTouches)
        assertTrue(vis.articleDetailCoversHome)
    }

    @Test
    fun homeArticleClosing_stillCoversHomeForSnapshotBlit() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        val vis = computePortraitOverlayVisibility(
            useNavigationRail = false,
            selectedTab = ArticlePresentationTab.HOME,
            article = article(show = false, closing = true),
            settingsChildStack = stack,
            podcastChildStack = stack,
        )
        assertFalse(vis.portraitArticleOverlayVisible)
        assertTrue(vis.portraitArticleExitOnTab)
        assertTrue(vis.articleDetailCoversHome)
    }

    @Test
    fun shellCoverDepth_countsPagesAboveShell_closingArticleReleasesCover() {
        val none = ChildPaneStackState(listOf(ChildPaneRoute.None))
        fun depth(tab: Int, art: PortraitOverlayArticle, settings: ChildPaneStackState = none, rail: Boolean = false) =
            computePortraitOverlayVisibility(rail, tab, art, settings, none).shellCoverDepth
        assertEquals(1, depth(ArticlePresentationTab.HOME, article()))
        // 正文开始收回那一帧外壳就要往回放大，不能等退场结束。
        assertEquals(0, depth(ArticlePresentationTab.HOME, article(show = false, closing = true)))
        val detail = ChildPaneStackState(listOf(ChildPaneRoute.None, ChildPaneRoute.InferenceTaskDetail("t1")))
        assertEquals(1, depth(ArticlePresentationTab.SETTINGS, article(show = false, has = false), detail))
        assertEquals(
            2,
            depth(ArticlePresentationTab.SETTINGS, article(tab = ArticlePresentationTab.SETTINGS), detail),
        )
        assertEquals(0, depth(ArticlePresentationTab.HOME, article(), rail = true))
    }

    @Test
    fun settingsChildOverlay_blocksTouchesWithoutHomeArticleOverlay() {
        val settingsStack = ChildPaneStackState(listOf(ChildPaneRoute.InferenceTaskDetail("t1")))
        val podcastStack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        val vis = computePortraitOverlayVisibility(
            useNavigationRail = false,
            selectedTab = ArticlePresentationTab.SETTINGS,
            article = article(show = false, has = false),
            settingsChildStack = settingsStack,
            podcastChildStack = podcastStack,
        )
        assertFalse(vis.portraitArticleOverlayVisible)
        assertTrue(vis.settingsPortraitChildOverlayActive)
        assertTrue(vis.blockUnderlyingHomeTouches)
    }

    @Test
    fun settingsArticle_usesSessionOverlayNotThirdHost() {
        val settingsStack = ChildPaneStackState(
            listOf(ChildPaneRoute.ArticleFromSettings("https://example.com/a")),
        )
        val podcastStack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        val vis = computePortraitOverlayVisibility(
            useNavigationRail = false,
            selectedTab = ArticlePresentationTab.SETTINGS,
            article = article(tab = ArticlePresentationTab.SETTINGS),
            settingsChildStack = settingsStack,
            podcastChildStack = podcastStack,
        )
        assertTrue(vis.portraitArticleOverlayVisible)
        assertFalse(vis.settingsPortraitChildOverlayActive)
        assertTrue(vis.settingsChildOverlayActive)
        assertTrue(vis.portraitChildOverlayHidesTabBar)
    }

    @Test
    fun portraitHomeNewsL2_doesNotHideTabBar() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        val vis = computePortraitOverlayVisibility(
            useNavigationRail = false,
            selectedTab = ArticlePresentationTab.HOME,
            article = article(show = false, has = false),
            settingsChildStack = stack,
            podcastChildStack = stack,
        )
        assertFalse(vis.portraitChildOverlayHidesTabBar)
        assertFalse(vis.blockUnderlyingHomeTouches)
    }

    /**
     * 回归：横屏设置 TAB 打开 L3 子栈时，左栏（NavigationRail + 父级列表）必须照常渲染且可点。
     *
     * [portraitChildOverlayHidesTabBar] 一旦在横屏为 true，[LightSpotAppTabScaffold] 的
     * `if (!portraitChildOverlayHidesTabBar)` 会让 NavigationRail 整个不渲染（左栏看起来消失）；
     * [blockUnderlyingHomeTouches] 为 true 则让 MainActivity 底层 Box 吞掉左栏触摸。
     * 这两项只允许含竖屏条件，横屏语义走 [PortraitOverlayVisibility.settingsChildOverlayActive]。
     */
    @Test
    fun landscapeSettingsChildStack_keepsRailAndLeftPaneInteractive() {
        val podcastStack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        val landscapeL3Stacks = listOf(
            ChildPaneStackState(listOf(ChildPaneRoute.InferenceTaskDetail("t1"))),
            ChildPaneStackState(listOf(ChildPaneRoute.ArticleFromSettings("https://example.com/a"))),
        )
        landscapeL3Stacks.forEach { settingsStack ->
            val vis = computePortraitOverlayVisibility(
                useNavigationRail = true,
                selectedTab = ArticlePresentationTab.SETTINGS,
                article = article(show = false, has = false),
                settingsChildStack = settingsStack,
                podcastChildStack = podcastStack,
            )
            assertTrue(vis.settingsLandscapeChildOverlayActive)
            assertTrue(vis.settingsChildOverlayActive)
            assertFalse(
                "横屏设置 L3 不得隐藏 NavigationRail（stack=$settingsStack）",
                vis.portraitChildOverlayHidesTabBar,
            )
            assertFalse(
                "横屏设置 L3 不得拦截左栏触摸（stack=$settingsStack）",
                vis.blockUnderlyingHomeTouches,
            )
            assertFalse(vis.settingsPortraitChildOverlayActive)
        }
    }

    @Test
    fun landscapeHomeNewsL2_doesNotHideRail() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        val vis = computePortraitOverlayVisibility(
            useNavigationRail = true,
            selectedTab = ArticlePresentationTab.HOME,
            article = article(show = false, has = false),
            settingsChildStack = stack,
            podcastChildStack = stack,
        )
        assertFalse(vis.portraitChildOverlayHidesTabBar)
    }
}
