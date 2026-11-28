package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 资讯内容页必须与 AdaptiveScaffold / UnifiedPanel 同一沉浸契约：
 * 外层不吃 navigationBars，背板+正文延伸到屏底；末段可达性由列表 contentPadding 自管。
 */
class ArticleScreenImmersiveInsetsTest {

    private val text = SourceGuard.readFamily("ui/screens/ArticleScreen.kt")

    @Test
    fun `article scaffold zeroes content window insets`() {
        val scaffoldCall = text.substringAfter("Scaffold(")
        val params = scaffoldCall.substringBefore("content =")
        assertTrue(
            "ArticleScreen Scaffold 须显式 contentWindowInsets = WindowInsets(0)，禁止默认 safeDrawing 把整页顶到小白条上方",
            params.hasCode("contentWindowInsets") && params.hasCode("WindowInsets(0)"),
        )
    }

    @Test
    fun `article body list content padding includes navigation bars`() {
        val listCall = text.substringAfter("ArticleBlockList(")
        val paddingBlock = listCall.substringAfter("contentPadding =").substringBefore("displayTitle")
        assertTrue(
            "ArticleBlockList contentPadding.bottom 须含 navBarBottom（navigationBars），末段才能滚过小白条",
            paddingBlock.hasCode("navBarBottom") && paddingBlock.hasCode("16.dp"),
        )
        assertTrue(
            "navBarBottom 须来自 WindowInsets.navigationBars",
            text.hasCode("WindowInsets.navigationBars"),
        )
    }

    @Test
    fun `article column does not consume scaffold navigation bottom padding`() {
        val columnBlock = text.substringAfter("val navBarBottom =")
            .substringAfter("Column(")
            .substringBefore("UnifiedBackHandler")
        assertFalse(
            "资讯页外层 Column 禁止再吃 Scaffold 的 bottom / calculateBottomPadding（那是首页曾经的错法）",
            columnBlock.hasCode("calculateBottomPadding") ||
                columnBlock.hasCode("contentBottomPadding") ||
                columnBlock.hasCode("bottom ="),
        )
    }
}
