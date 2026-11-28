package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶段 1 · 3.3：`ui/components` 只留面板壳 + Host；业务 PanelContent 在 `ui/business/panel`。
 */
class ComponentsPanelShellGuardTest {

    @Test
    fun unifiedPanel_isShellAndHostOnly() {
        val panel = SourceGuard.readFamily("ui/components/UnifiedPanel.kt")
        val vm = SourceGuard.readFamily("ui/panel/PanelCoordinatorViewModel.kt")
        assertFalse("GlobalPanelController 必须删除", panel.hasCode("class GlobalPanelController"))
        assertTrue("Host 仍在 ui/components", panel.hasCode("fun GlobalPanelHost("))
        assertTrue("面板 CompositionLocal 已改名为 LocalPanelCoordinator", panel.hasCode("LocalPanelCoordinator"))
        assertFalse("不得残留 LocalGlobalPanelController", panel.hasCode("LocalGlobalPanelController"))
        assertTrue("栈由 PanelCoordinatorViewModel 持有", vm.hasCode("fun showTagSelection("))
        assertTrue(
            "TagSelection 本体在 business",
            SourceGuard.readFamily("ui/business/panel/TagSelectionPanelContent.kt")
                .hasCode("fun TagSelectionPanelContent("),
        )
        assertFalse("components 不得再定义 TagSelectionPanelContent", panel.hasCode("fun TagSelectionPanelContent("))
        assertFalse("components 不得再定义 HeapIndexPanelContent", panel.hasCode("fun HeapIndexPanelContent("))
        assertFalse("components 不得再定义 HiddenTagsPanelContent", panel.hasCode("fun HiddenTagsPanelContent("))
    }
}
