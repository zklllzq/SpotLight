package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSessionFinalizeGuardTest {

    @Test
    fun closeJob_finalizesThroughViewModelPersistClear() {
        val helper = readMain("data/article/ArticleSessionCoordinator.kt")
        val closeFn = helper.let { KotlinAst.functionTail(it, "closeArticle") }
        assertTrue("关页 Job 尾须走 onFinalize，不得直接 helper.finalize", closeFn.hasCode("onFinalize()"))
        val vm = readMain("ui/article/ArticleSessionViewModel.kt")
        val closeVm = vm.let { KotlinAst.functionTail(it, "closeArticle") }
        assertTrue(closeVm.hasCode("onFinalize = { finalizeCloseArticle() }"))
        val finalizeVm = vm.let { KotlinAst.functionTail(it, "finalizeCloseArticle") }
        assertTrue(finalizeVm.hasCode("clearPersistedOpenArticleState()"))
        assertTrue(finalizeVm.hasCode("articleHelper.finalizeCloseArticle()"))
        val dropIdx = finalizeVm.indexOf("HomeArticleRestoreBridge.notifyDropArticleRoute")
        val helperIdx = finalizeVm.indexOf("articleHelper.finalizeCloseArticle()")
        assertTrue(
            "关页须先丢子栈文章路由再清会话，否则 reconcile 会按残留 ArticleFromSettings 再打开",
            dropIdx in 0 until helperIdx,
        )
    }

    @Test
    fun portraitTabSwitch_snapsThenResetsTarget() {
        val main = readMain("MainActivity.kt")
        val overlays = readMain("LightSpotAppPortraitOverlays.kt")
        assertTrue(main.hasCode("snapFinalizeArticleOnPortraitTabLeave"))
        assertTrue(overlays.hasCode("shouldComposePortraitArticleDetailOverlay"))
        assertTrue(
            "设置/播客 TAB 无会话须预挂文章宿主，否则推理列表首开资讯会吞掉进场",
            overlays.hasCode("hasArticleSession"),
        )
        assertTrue(overlays.hasCode("shouldRetainPortraitArticleOverlayHost"))
        assertTrue(overlays.hasCode("shouldSnapHidePortraitArticleOverlay"))
        assertTrue(
            "切走归属 TAB 须先 alpha=0 再卸树，禁止当帧硬卸叠出闪文章",
            overlays.hasCode("alpha = if (snapHidePortraitArticleOverlay) 0f else 1f"),
        )
        val tabSelect = main.substringAfter("val applyTabSelection: (Int) -> Unit = {")
            .substringBefore("val composeView")
        val snapIdx = tabSelect.indexOf("snapFinalizeArticleOnPortraitTabLeave")
        val resetIdx = tabSelect.indexOf("resetTabToHomeForPortraitSwitch")
        assertTrue("须先 snap finalize 再 reset 目标 TAB", snapIdx in 0 until resetIdx)
        assertTrue(
            "底栏与命令行切 TAB 须共用 applyTabSelection，禁止适配器另写 selectedTab",
            main.hasCode("onItemSelected = applyTabSelection") &&
                main.hasCode("CliHost.selectTab = applyTabSelection"),
        )
    }

    @Test
    fun restoreUsesRestoreIntent_userPathUnblocked() {
        val vm = readMain("ui/article/ArticleSessionViewModel.kt")
        assertTrue(vm.hasCode("OpenArticleIntent.Restore"))
        assertTrue(vm.hasCode("shouldBlockOpenArticle"))
        val openFn = vm.let { KotlinAst.functionTail(it, "openArticle") }
        assertTrue(openFn.hasCode("shouldBlockOpenArticle(item.link, intent)"))
        assertTrue(!openFn.hasCode("shouldBlockReopenAfterTranslationDismiss(item.link)"))
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
