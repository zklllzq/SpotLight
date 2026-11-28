package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListUnderNavigationRailTest {

    @Test
    fun extraPx_enabled_matchesRailWidth() {
        assertEquals(80, navigationRailListViewportExtraPx(railWidthPx = 80, enabled = true))
        assertEquals(280, navigationRailListViewportExtraPx(railWidthPx = 280, enabled = true))
    }

    @Test
    fun extraPx_disabled_orNegative_isZero() {
        assertEquals(0, navigationRailListViewportExtraPx(railWidthPx = 80, enabled = false))
        assertEquals(0, navigationRailListViewportExtraPx(railWidthPx = -8, enabled = true))
    }

    @Test
    fun startPadding_matchesTokenWhenEnabled() {
        assertEquals(AdaptiveLayoutTokens.NavigationRailWidth, listUnderNavigationRailStartPadding(true))
        assertEquals(0, listUnderNavigationRailStartPadding(false).value.toInt())
    }

    @Test
    fun scaffoldProvidesLocal_listsApplyViewportExtend() {
        val cwd = SourceGuard.repoFile("app")
        fun read(rel: String): String {
            val candidates = listOf(
                java.io.File(cwd, rel),
                java.io.File(cwd, "app/$rel"),
            )
            return candidates.first { it.isFile }.readCode()
        }
        val scaffold = read("src/main/java/com/xmankevin/lightspot/ui/unified/AdaptiveScaffold.kt")
        val feed = read("src/main/java/com/xmankevin/lightspot/ui/screens/home/HomeFeedLazySection.kt")
        val podcast = read("src/main/java/com/xmankevin/lightspot/ui/screens/PodcastScreen.kt")
        assertTrue(scaffold.hasCode("LocalListExtendsUnderNavigationRail provides useNavigationRail"))
        assertTrue(feed.hasCode("extendListViewportUnderNavigationRail(underRail)"))
        assertTrue(feed.hasCode("listUnderNavigationRailStartPadding(underRail)"))
        assertTrue(feed.hasCode("clipVerticalAllowHorizontalOverflow()"))
        assertTrue(podcast.hasCode("extendListViewportUnderNavigationRail(underRail)"))
        assertTrue(podcast.hasCode("listUnderNavigationRailStartPadding(underRail)"))
        assertFalse(
            "禁止再把树内卡藏起来另画一份",
            feed.hasCode("hideVisual") && feed.hasCode("ListSwipe"),
        )
    }

    @Test
    fun summaryPagerAndHeapHero_useSameCardUnderRail() {
        val cwd = SourceGuard.repoFile("app")
        fun read(rel: String): String {
            val candidates = listOf(
                java.io.File(cwd, rel),
                java.io.File(cwd, "app/$rel"),
            )
            return candidates.first { it.isFile }.readCode()
        }
        val summary = read("src/main/java/com/xmankevin/lightspot/ui/business/UnifiedSummarySection.kt")
        val home = read("src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt") + "\n" +
            read("src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreenFeed.kt")
        assertTrue(summary.hasCode("pageSpacing = 0.dp"))
        assertTrue(summary.hasCode("startViewportExtra = summaryPagerStartExtra"))
        assertTrue(summary.hasCode("heightFollowsCurrentPage = true"))
        assertTrue(summary.hasCode("beyondViewportPageCount = 0"))
        assertTrue(summary.hasCode("LocalListExtendsUnderNavigationRail"))
        val pager = read("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedPager.kt")
        assertTrue(pager.hasCode("contentPadding = PaddingValues(start = startViewportExtra)"))
        assertTrue(pager.hasCode("heightFollowsCurrentPage"))
        assertTrue(pager.hasCode("fun unifiedPagerFollowHeightPx"))
        assertFalse(pager.hasCode("start = contentHorizontalPadding + startViewportExtra"))
        assertFalse(
            "摘要静止位置不得把 Rail 宽塞进 parentHorizontalPadding",
            summary.hasCode("parentHorizontalPadding = listUnderNavigationRailStartPadding"),
        )
        assertFalse(summary.hasCode("rememberLayerBackdrop"))
        assertTrue(home.hasCode("HomeFeedListItem"))
        assertTrue(home.hasCode("SwipeActionCard"))
        assertFalse(home.hasCode("HomeTopicHeapCard"))
        assertFalse(home.hasCode("hideVisual") && home.hasCode("HomeFeedListItem"))
    }
}
