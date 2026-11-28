package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.ui.navigation.NavTransitions
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.LandscapeSplitHomeListHost
import com.xmankevin.lightspot.ui.unified.chrome.ListUnderOverlayHold
import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
import com.xmankevin.lightspot.ui.unified.chrome.rememberListUnderOverlayHold
class ListUnderOverlayHoldTest {

    @Test
    fun isActive_holdsThroughOverlayAndSettle() {
        assertTrue(ListUnderOverlayHold.isActive(overlayActive = true, settling = false))
        assertTrue(ListUnderOverlayHold.isActive(overlayActive = false, settling = true))
        assertFalse(ListUnderOverlayHold.isActive(overlayActive = false, settling = false))
    }

    @Test
    fun settleAfterClose_coversHomeExitBlitAndTailStagger() {
        assertEquals(
            NavTransitions.HOME_SNAPSHOT_FREEZE_EXIT_MS +
                NavTransitions.DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS,
            ListUnderOverlayHold.SETTLE_AFTER_CLOSE_MS,
        )
        assertTrue(ListUnderOverlayHold.SETTLE_AFTER_CLOSE_MS > NavTransitions.DETAIL_TRANSITION_DURATION_MS)
    }

    @Test
    fun landscapeSplitHost_holdsListUnderOverlayAfterArticlePaneCloses() {
        val source = overlayFreezeSource()
        val host = source.let { KotlinAst.functionTail(it, "LandscapeSplitHomeListHost") }
        assertTrue(
            "横屏左栏须用 rememberListUnderOverlayHold，避免右栏 Pop 末帧与列表 item 动画同帧",
            host.hasCode("rememberListUnderOverlayHold(articlePaneOpen)"),
        )
    }

    @Test
    fun portraitHomeTabs_holdListUnderOverlayThroughArticleClose() {
        val source = homeTabPagerLayersSource()
        assertTrue(
            "竖屏资讯覆盖须含 isArticleClosing，不得只看 showArticleOverlay（关闭瞬间即 false）",
            source.hasCode("showArticleOverlay || sessionStateSync.article.isArticleClosing"),
        )
        assertTrue(
            source.hasCode("rememberListUnderOverlayHold(portraitArticleCoveringTabs)"),
        )
    }

    @Test
    fun closeArticle_unloadsHeavyStateBeforeExitAnimationEnds() {
        val source = articleHelperSource()
        assertTrue(
            "退场须在动画结束前卸 VM 大块，不得 stagingLeadMs = 0 与末帧叠载",
            source.hasCode("ArticleTransitionTiming.DETAIL_CLOSE_UNLOAD_LEAD_MS"),
        )
        assertFalse(
            source.hasCode("val stagingLeadMs = 0L"),
        )
        assertTrue(NavTransitions.DETAIL_CLOSE_UNLOAD_LEAD_MS > 0)
        assertTrue(
            "NavTransitions 须与 data 侧 ArticleTransitionTiming 同源，禁止两份常量",
            readMain("ui/navigation/NavTransitions.kt")
                .hasCode("DETAIL_CLOSE_UNLOAD_LEAD_MS = ArticleTransitionTiming.DETAIL_CLOSE_UNLOAD_LEAD_MS"),
        )
    }

    @Test
    fun homeSnapshotBlit_coversFirstFrameAfterArticleUncovers() {
        val source = mainActivitySource()
        assertTrue(
            "finalize 当帧 articleDetailCoversHome 已 false，须仍 wantBlit lastArticleDetailCoversHome，避免 live 重录整棵 Home",
            source.hasCode("lastArticleDetailCoversHome"),
        )
        assertTrue(source.hasCode("resolveHomeSnapshotDrawMode("))
        assertTrue(source.hasCode("HomeSnapshotDrawMode.DirectDraw"))
    }

    @Test
    fun unifiedCard_skipsContentSizeAnimationWhileListUnderOverlay() {
        val source = readMain("ui/unified/UnifiedCard.kt")
        assertEquals(
            1,
            Regex("LocalListUnderOverlayActive\\.current").findAll(source).count(),
        )
        assertTrue(source.hasCode("scrollSignals.isFastScrolling"))
        assertFalse(
            "快滑起停不得在组合阶段读 LocalFastScrolling 逼整表 UnifiedCard 重组",
            source.hasCode("LocalFastScrolling.current"),
        )
        assertFalse(
            "慢滑起停不得翻 LocalListScrollInProgress 逼整表 UnifiedCard 换 animationSpec",
            source.hasCode("LocalListScrollInProgress.current"),
        )
    }

    private fun overlayFreezeSource() = readMain("ui/unified/chrome/OverlayCompositionFreeze.kt")
    private fun homeTabPagerLayersSource() = readMain("ui/LightSpotHomeTabPagerLayers.kt")
    private fun articleHelperSource() = readMain("data/article/ArticleSessionCoordinator.kt")
    private fun mainActivitySource() = readMain("MainActivity.kt")

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
