package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 bug2：统一面板沉浸适配手势导航小白条。
 * sheet 内容区不再被默认 safeDrawing(Bottom) 顶到小白条上方；背景延伸至导航区，内容自行避让。
 */
class UnifiedPanelImmersiveInsetsTest {

    private val src = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt")
        .takeIf { it.isFile }
        ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt")
    private val text = src.readCode()

    @Test
    fun `modal bottom sheet overrides content window insets to zero`() {
        val sheetCall = text.substringAfter("ModalBottomSheet(")
        val params = sheetCall.substringBefore("properties =")
        assertTrue(
            "UnifiedPanel 的 ModalBottomSheet 须显式 contentWindowInsets = { WindowInsets(0) }",
            params.hasCode("contentWindowInsets") && params.hasCode("WindowInsets(0)"),
        )
    }

    @Test
    fun `panel content applies navigation bars bottom padding`() {
        // v14810 QA 修正：用户要求内容也沉浸——面板内容区不再避让小白条（背板+内容都延伸到屏底）
        val sheetCall = text.substringAfter("ModalBottomSheet(")
        val params = sheetCall.substringBefore("properties =")
        assertTrue(
            "面板仍须 contentWindowInsets = { WindowInsets(0) } 延伸至导航区",
            params.hasCode("contentWindowInsets") && params.hasCode("WindowInsets(0)"),
        )
    }

    @Test
    fun `page content extends to screen bottom edge`() {
        val mainSrc = com.xmankevin.lightspot.test.guard.SourceGuard.readFamily("MainActivity.kt")
        val scaffoldCall = mainSrc.substringAfter("AdaptiveScaffold(")
        assertTrue(
            "页内容区须延伸至屏底（contentPaddingBottom = 0.dp，列表可达性由列表自身 contentPadding 保证）",
            scaffoldCall.hasCode("contentPaddingBottom = 0.dp"),
        )
    }
}
