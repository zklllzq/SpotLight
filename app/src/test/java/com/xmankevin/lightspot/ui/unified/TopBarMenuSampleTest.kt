package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
class TopBarMenuSampleTest {

    @Test
    fun sourceLock_hostDoesNotObserveMenuEntryOrToggleLayerBackdrop() {
        val host = locateSource("TopBarFrostedBackdrop.kt").readCode()
        assertFalse(
            "页树禁止读 LocalUnifiedMenuOverlayState（会与 publish 互踢）",
            host.hasCode("LocalUnifiedMenuOverlayState"),
        )
        assertFalse(
            "禁止按菜单开合门控 layerBackdrop",
            host.hasCode("recordMenuSample") || host.hasCode("shouldRecordTopBarMenuSample"),
        )
        assertTrue(
            "Menu 打开捕获须优先脚手架全页 Backdrop（LocalPageContentBackdrop）",
            host.hasCode("LocalPageContentBackdrop") &&
                host.hasCode("activeTopBarBackdrop = pageContentBackdrop"),
        )
        assertTrue(
            "列表节点须常挂 layerBackdrop(listBackdrop)（顶栏玻璃源）",
            host.hasCode("layerBackdrop(listBackdrop)"),
        )
        assertFalse(
            "首页顶栏首帧不得读 LocalSkipUnifiedCardSolutionCBackdrop（Displayed 临界路径）",
            host.hasCode("LocalSkipUnifiedCardSolutionCBackdrop"),
        )
        assertFalse(
            "禁止再挂 hazeSource",
            host.hasCode("hazeSource("),
        )
    }

    private fun locateSource(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")

}
