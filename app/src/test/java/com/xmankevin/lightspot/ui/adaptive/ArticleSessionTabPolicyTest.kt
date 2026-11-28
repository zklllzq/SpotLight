package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.OpenArticleIntent
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.shouldBlockAutomaticArticleOpen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSessionTabPolicyTest {

    @Test
    fun portraitLeaveOwningTab_snaps() {
        assertTrue(
            shouldSnapFinalizeArticleOnPortraitTabLeave(
                useNavigationRail = false,
                previousTab = ArticlePresentationTab.HOME,
                targetTab = ArticlePresentationTab.SETTINGS,
                presentationTab = ArticlePresentationTab.HOME,
                hasArticleSession = true,
            ),
        )
    }

    @Test
    fun landscapeNeverSnaps() {
        assertFalse(
            shouldSnapFinalizeArticleOnPortraitTabLeave(
                useNavigationRail = true,
                previousTab = ArticlePresentationTab.HOME,
                targetTab = ArticlePresentationTab.SETTINGS,
                presentationTab = ArticlePresentationTab.HOME,
                hasArticleSession = true,
            ),
        )
    }

    @Test
    fun sameTabOrNoSession_doesNotSnap() {
        assertFalse(
            shouldSnapFinalizeArticleOnPortraitTabLeave(
                useNavigationRail = false,
                previousTab = ArticlePresentationTab.HOME,
                targetTab = ArticlePresentationTab.HOME,
                presentationTab = ArticlePresentationTab.HOME,
                hasArticleSession = true,
            ),
        )
        assertFalse(
            shouldSnapFinalizeArticleOnPortraitTabLeave(
                useNavigationRail = false,
                previousTab = ArticlePresentationTab.HOME,
                targetTab = ArticlePresentationTab.SETTINGS,
                presentationTab = ArticlePresentationTab.HOME,
                hasArticleSession = false,
            ),
        )
    }

    @Test
    fun leavingNonOwningTab_doesNotSnap() {
        assertFalse(
            shouldSnapFinalizeArticleOnPortraitTabLeave(
                useNavigationRail = false,
                previousTab = ArticlePresentationTab.HOME,
                targetTab = ArticlePresentationTab.SETTINGS,
                presentationTab = ArticlePresentationTab.SETTINGS,
                hasArticleSession = true,
            ),
        )
    }

    @Test
    fun overlayComposedOnlyOnOwningPortraitTab() {
        assertTrue(
            shouldComposePortraitArticleDetailOverlay(
                useNavigationRail = false,
                selectedTab = ArticlePresentationTab.HOME,
                articlePresentationTab = ArticlePresentationTab.HOME,
            ),
        )
        assertFalse(
            shouldComposePortraitArticleDetailOverlay(
                useNavigationRail = false,
                selectedTab = ArticlePresentationTab.SETTINGS,
                articlePresentationTab = ArticlePresentationTab.HOME,
            ),
        )
        assertFalse(
            shouldComposePortraitArticleDetailOverlay(
                useNavigationRail = true,
                selectedTab = ArticlePresentationTab.HOME,
                articlePresentationTab = ArticlePresentationTab.HOME,
            ),
        )
        assertTrue(
            "无文章时宿主仍须组合，打开才能走 AnimatedVisibility false→true 进场",
            shouldComposePortraitArticleDetailOverlay(
                useNavigationRail = false,
                selectedTab = ArticlePresentationTab.HOME,
                articlePresentationTab = ArticlePresentationTab.HOME,
            ),
        )
    }

    @Test
    fun overlayPreMountedOnSettingsAndPodcastWhenNoSession() {
        assertTrue(
            "设置 TAB 无会话须预挂宿主，推理列表首开资讯才能走进场",
            shouldComposePortraitArticleDetailOverlay(
                useNavigationRail = false,
                selectedTab = ArticlePresentationTab.SETTINGS,
                articlePresentationTab = ArticlePresentationTab.HOME,
                hasArticleSession = false,
            ),
        )
        assertTrue(
            shouldComposePortraitArticleDetailOverlay(
                useNavigationRail = false,
                selectedTab = ArticlePresentationTab.PODCAST,
                articlePresentationTab = ArticlePresentationTab.HOME,
                hasArticleSession = false,
            ),
        )
        assertFalse(
            "有其它 TAB 会话时不得在设置 TAB 预挂，避免切 TAB 把退场播到错页",
            shouldComposePortraitArticleDetailOverlay(
                useNavigationRail = false,
                selectedTab = ArticlePresentationTab.SETTINGS,
                articlePresentationTab = ArticlePresentationTab.HOME,
                hasArticleSession = true,
            ),
        )
    }

    @Test
    fun overlayHost_retainsOneFrameForSnapHideOffTab() {
        assertTrue(
            shouldRetainPortraitArticleOverlayHost(
                composeOnOwningTab = true,
                snapHideArmed = false,
            ),
        )
        assertTrue(
            shouldRetainPortraitArticleOverlayHost(
                composeOnOwningTab = false,
                snapHideArmed = true,
            ),
        )
        assertFalse(
            shouldRetainPortraitArticleOverlayHost(
                composeOnOwningTab = false,
                snapHideArmed = false,
            ),
        )
        assertTrue(
            shouldSnapHidePortraitArticleOverlay(
                composeOnOwningTab = false,
                snapHideArmed = true,
            ),
        )
        assertFalse(
            shouldSnapHidePortraitArticleOverlay(
                composeOnOwningTab = true,
                snapHideArmed = true,
            ),
        )
    }

    @Test
    fun userClickNeverBlockedByTranslationSuppress() {
        assertFalse(
            shouldBlockAutomaticArticleOpen(
                intent = OpenArticleIntent.User,
                suppressLinkMatches = true,
                hasSelectedArticle = false,
                isArticleClosing = false,
            ),
        )
        assertTrue(
            shouldBlockAutomaticArticleOpen(
                intent = OpenArticleIntent.Restore,
                suppressLinkMatches = true,
                hasSelectedArticle = false,
                isArticleClosing = false,
            ),
        )
        assertFalse(
            shouldBlockAutomaticArticleOpen(
                intent = OpenArticleIntent.StackReconcile,
                suppressLinkMatches = true,
                hasSelectedArticle = false,
                isArticleClosing = false,
            ),
        )
    }
}
