package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 QA 第 1 轮回归守卫：FGS 后台启动捕获、全屏看图解码代际、标题字重。
 */
class QaRound1RegressionGuardTest {

    private fun readSrc(path: String): String = SourceGuard.readFamily(path)

    @Test
    fun `inference service start catches fgs not allowed`() {
        val src = readSrc("service/InferenceService.kt")
        val startFn = src.substringAfter("fun start(")
        assertTrue(
            "InferenceService.start 须捕获 ForegroundServiceStartNotAllowedException（后台/解锁瞬间禁止起 FGS）",
            startFn.substringBefore("fun stop(").hasCode("ForegroundServiceStartNotAllowedException"),
        )
    }

    @Test
    fun `fullscreen gallery decode effects restart after eviction`() {
        val src = readSrc("ui/screens/ArticleScreen.kt")
        assertTrue(
            "解码 effect 须含代际 key（逐出后重启）",
            src.hasCode("fullscreenDecodeGeneration"),
        )
        assertTrue(
            "远程图 effect key 须含代际",
            src.hasCode("LaunchedEffect(effectUrl, effectPage, fullscreenDecodeGeneration)"),
        )
    }

    @Test
    fun `article title weight is 650 in both title spots`() {
        val renderer = readSrc("ui/article/NativeArticleRenderer.kt")
        assertTrue(renderer.hasCode("ArticleTitleFontWeight = FontWeight(650)"))
        assertTrue(renderer.hasCode("fontWeight = ArticleTitleFontWeight"))
        val screen = readSrc("ui/screens/ArticleScreen.kt")
        assertTrue(
            "顶栏标题须用同一 ArticleTitleFontWeight",
            screen.hasCode("fontWeight = com.xmankevin.lightspot.ui.article.ArticleTitleFontWeight"),
        )
    }
}
