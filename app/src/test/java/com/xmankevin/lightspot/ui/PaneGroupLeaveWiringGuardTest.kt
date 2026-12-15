package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横屏资讯 / 播客右栏换 L2 时，L3 及更深的层随旧 L2 整组离场，新 L2 同时进来（2026-12-15 用户要求）。
 * 每一层都要挂进同一个离场编排；离场的层不能先自己收（播客全页先滑下、文章先收回卡片再长出 L2）。
 */
class PaneGroupLeaveWiringGuardTest {

    @Test
    fun homeRightPane_everyLayerJoinsTheGroup() {
        val src = SourceGuard.readExact("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(src.hasCode("FluxPaneGroupLeaveHost(homePaneGroup)"))
        assertTrue(src.hasCode("group = homePaneGroup,"))
        assertTrue(src.hasCode("fluxPaneGroupMember(homePaneGroup, HOME_ARTICLE_LAYER, articlePaneAnimTarget)"))
        assertTrue(src.hasCode("PODCAST_FULL_LAYER,"))
        assertTrue(src.hasCode("enterByTravel = homePaneGroup.isIncoming(HOME_ARTICLE_LAYER)"))
        val l2Layer = KotlinAst.functionTail(SourceGuard.readExact("ui/HomeNewsL2Overlay.kt"), "LandscapeHomeNewsL2PaneLayer")
        assertTrue(l2Layer.hasCode("fluxPaneGroupMember(group, HOME_NEWS_L2_LAYER, visible)"))
        assertTrue(l2Layer.hasCode("enterByTravel = group.isIncoming(HOME_NEWS_L2_LAYER)"))
        assertTrue(src.hasCode("leavesWithGroup = { homePaneGroup.isLeaving(PODCAST_FULL_LAYER) }"))
    }

    @Test
    fun homeOpenRoutes_leaveAsGroup_noDelayedOpen() {
        val src = SourceGuard.readExact("ui/HomeTabPagerOpenRoutes.kt")
        val article = KotlinAst.functionTail(src, "openHomeArticleFromList")
        assertTrue(article.hasCode("pane.group.leave("))
        assertTrue(
            "父栏卡片与查看更多是两个入口：卡片也在分组里，分组页照样整组离场（不得当成分组页的 L3 长出）",
            article.hasCode("if (openL2 is HomeNewsL2Route.TopicHeap) add(HOME_NEWS_L2_LAYER)"),
        )
        assertFalse(article.hasCode("heap.articles.any"))
        val layers = SourceGuard.readExact("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(
            "正文随整组离场时不再压着 L2：新进来的查看更多不得先压暗再恢复",
            layers.hasCode("val articleCovering = homePane.covering && !homePaneGroup.isLeaving(HOME_ARTICLE_LAYER)"),
        )
        val l2 = KotlinAst.functionTail(src, "openHomeNewsL2ClosingArticle")
        assertTrue(l2.hasCode("pane.group.leave("))
        assertFalse("L2 不得等文章收回再长出", l2.hasCode("delay("))
        assertTrue(
            "文章随整组离场，播完才关",
            l2.hasCode("if (HOME_ARTICLE_LAYER in leaving) articleSession.closeArticle()"),
        )
    }

    @Test
    fun podcastRightPane_everyLayerJoinsTheGroup() {
        val src = SourceGuard.readExact("ui/LightSpotPodcastTabLayer.kt")
        assertTrue(src.hasCode("FluxPaneGroupLeaveHost(podcastPaneGroup)"))
        assertTrue(src.hasCode("fluxPaneGroupMember(podcastPaneGroup, PODCAST_ARTICLE_LAYER, podcastChildOverlayActive)"))
        assertTrue(src.hasCode("enterByTravel = podcastPaneGroup.isIncoming(PODCAST_ARTICLE_LAYER)"))
        assertTrue(src.hasCode("enterByTravel = podcastPaneGroup.isIncoming(PODCAST_FULL_LAYER)"))
        assertTrue(src.hasCode("podcastPaneContext.beforeOpenArticleFromList(link)"))
        assertTrue(src.hasCode("podcastPaneContext.beforeExpandFromList(entry.id)"))
    }
}
