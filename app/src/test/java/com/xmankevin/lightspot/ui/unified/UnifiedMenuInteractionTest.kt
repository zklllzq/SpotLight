package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromePanelHost
import com.xmankevin.lightspot.ui.unified.chrome.shouldActivateOnRelease
/**
 * v14810 bug8/优化9：菜单多选 keepOpen + 滚动误触抑制。
 */
class UnifiedMenuInteractionTest {

    private val menuSrc = com.xmankevin.lightspot.test.guard.SourceGuard.readFamily("ui/unified/UnifiedMenu.kt")

    @Test
    fun `menu item supports keepOpenOnClick and multi select keeps open`() {
        assertTrue(
            "UnifiedMenuItem 须有 keepOpenOnClick 参数",
            menuSrc.hasCode("keepOpenOnClick"),
        )
        val itemFn = menuSrc.substringAfter("fun UnifiedMenuItem(")
        val activateBlock = itemFn.substringAfter("activateClick").substringBefore("CompositionLocalProvider")
        assertTrue(
            "多选/keepOpen 项点击不得走 closeMenuThen 收起",
            activateBlock.hasCode("!keepOpen"),
        )
    }

    @Test
    fun `menu panel host suppresses activate after scroll`() {
        val hostCall = menuSrc.substringAfter("UnifiedInteractiveChromePanelHost(")
        assertTrue(
            "菜单面板宿主须开启滚动后抑制选中",
            hostCall.substringBefore("content = {").hasCode("suppressActivateAfterScroll = true"),
        )
    }

    @Test
    fun `release activation policy`() {
        // 底栏/Rail：拖动选择是特性，不抑制
        assertTrue(shouldActivateOnRelease(displacementPx = 100f, touchSlopPx = 24f, suppressAfterScroll = false))
        // 菜单：位移超阈值 = 滚动翻找，松手不选中
        assertFalse(shouldActivateOnRelease(displacementPx = 100f, touchSlopPx = 24f, suppressAfterScroll = true))
        // 菜单：静止点按仍选中
        assertTrue(shouldActivateOnRelease(displacementPx = 5f, touchSlopPx = 24f, suppressAfterScroll = true))
    }
}
