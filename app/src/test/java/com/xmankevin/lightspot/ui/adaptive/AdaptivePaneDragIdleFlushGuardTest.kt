package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：资讯/播客卡不得在 Lazy 进出时登记分割线松手监听（竖屏列表掉帧）。
 * 1.4.9.03：拖动会话为 Activity 级实例（AppShellNavigationViewModel.paneDrag → LightSpotShellRoot 下发），禁止退回进程级 object。
 */
class AdaptivePaneDragIdleFlushGuardTest {

    @Test
    fun feedAndPodcastCardsDoNotRegisterPerItemIdleListeners() {
        val home = readMain("ui/business/feed/SwipeActionCard.kt")
        val podcast = readMain("ui/screens/PodcastScreen.kt")
        assertFalse(home.hasCode("addIdleListener"))
        assertFalse(podcast.hasCode("addIdleListener"))
        assertTrue(home.hasCode("FlushLiveSizeAfterPaneDragIdle("))
        assertTrue(podcast.hasCode("FlushLiveSizeAfterPaneDragIdle("))
    }

    @Test
    fun dragEndBumpsIdleEpochInsteadOfListenerFanout() {
        val session = readMain("ui/adaptive/AdaptivePaneDividerLayout.kt")
        assertFalse("拖动会话不得再是进程级 object", session.hasCode("object AdaptivePaneDragSession"))
        val fn = session.substringAfter("class AdaptivePaneDragSession")
            .substringBefore("val LocalAdaptivePaneDrag")
        assertTrue("松手只 bump 实例上的 idleEpoch", fn.hasCode("idleEpoch++"))
        assertFalse(fn.hasCode("idleListeners"))
        assertFalse(fn.hasCode("addIdleListener"))
        assertFalse(fn.hasCode("AdaptivePaneDragIdleEpoch"))
    }

    @Test
    fun cardsReadEpochViaCompositionLocalNotGlobalSnapshot() {
        val epochFile = readMain("ui/adaptive/PaneDragIdleFlush.kt")
        val flush = epochFile.substringAfter("fun FlushLiveSizeAfterPaneDragIdle")
        assertTrue(flush.hasCode("LocalPaneDragIdleEpoch.current"))
        assertFalse("flush 不得直读会话实例/全局 Snapshot", flush.hasCode("AdaptivePaneDragSession"))
        assertTrue(flush.hasCode("if (epoch <= 0) return"))
        val epochGuardIdx = flush.indexOf("if (epoch <= 0) return")
        val effectIdx = flush.indexOf("LaunchedEffect(epoch)")
        assertTrue("epoch=0 时不得启 LaunchedEffect（竖屏每张卡进 Lazy 会掉帧）", epochGuardIdx in 0 until effectIdx)
        val layers = readMain("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(layers.hasCode("LocalPaneDragIdleEpoch provides epoch"))
        assertTrue("epoch 须来自 Local 下发的会话实例", layers.hasCode("LocalAdaptivePaneDrag.current.idleEpoch"))
        assertTrue(layers.hasCode("ProvideHomeTabPagerLocals("))
    }

    @Test
    fun sessionIsSingleInstanceOwnedByShellViewModelAndProvidedByShellRoot() {
        val vm = SourceGuard.readExact("ui/shell/AppShellNavigationViewModel.kt")
        assertTrue(vm.hasCode("val paneDrag = AdaptivePaneDragSession()"))
        val root = SourceGuard.readExact("ui/shell/LightSpotShellRoot.kt")
        assertEquals(
            "LightSpotShellRoot 两条 Provide 分支都须下发 LocalAdaptivePaneDrag",
            2,
            Regex("""LocalAdaptivePaneDrag provides paneDrag""").findAll(root).count(),
        )
        val offenders = SourceGuard.relativePaths { _, text ->
            text.hasCode("object AdaptivePaneDragSession") || text.hasCode("AdaptivePaneDragIdleEpoch")
        }
        assertTrue("main 不得残留进程级会话 / IdleEpoch object：$offenders", offenders.isEmpty())
        val provideSites = SourceGuard.relativePaths { _, text ->
            text.hasCode("LocalAdaptivePaneDrag provides")
        }
        assertEquals(
            "LocalAdaptivePaneDrag 唯一 Provide 点为 LightSpotShellRoot",
            setOf("ui/shell/LightSpotShellRoot.kt"),
            provideSites,
        )
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
