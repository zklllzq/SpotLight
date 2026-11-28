package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 退场动画与宿主内容变更不得同帧抢主线程：Menu 项须经 [closeMenuThen] /
 * [LocalUnifiedMenuItemActivation]；调用方 onClick 禁止再套一层 closeMenuThen。
 */
class OverlayDismissThenMutateRegressionTest {

    private fun locate(vararg parts: String): String {
        val rel = parts.dropWhile { it != "lightspot" }.drop(1).joinToString("/")
        return SourceGuard.readFamily(rel.ifEmpty { parts.last() })
    }


    @Test
    fun menuItem_usesActivationLocal_andProviderKeepsActionScope() {
        val menu = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedMenu.kt",
        )
        assertTrue(
            "Provider 须提供长生命周期 ActionScope",
            menu.hasCode("LocalUnifiedMenuActionScope provides actionScope"),
        )
        assertTrue(
            "OverlayHost 须注入 LocalUnifiedMenuItemActivation",
            menu.hasCode("LocalUnifiedMenuItemActivation provides itemActivation"),
        )
        assertTrue(
            "UnifiedMenuItem 须走 activation.activate",
            menu.hasCode("activation.activate { updatedOnClick() }"),
        )
        assertTrue(
            "exit 等待须覆盖 overlay 清理（MenuTransitionDuration）",
            menu.hasCode("UnifiedMenuExitDurationMs: Long = MenuTransitionDuration.toLong()"),
        )
    }

    @Test
    fun submenuParentItem_doesNotDismissPrimaryMenuOnClick() {
        val menu = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedMenu.kt",
        )
        val block = menu
            .substringAfter("fun UnifiedMenuItemWithSubmenu(")
            .substringBefore("/**\n * 统一弹出菜单")
        assertTrue(
            "带子项的一级项须绕过 closeMenuThen，否则二级菜单弹不出",
            block.hasCode("UnifiedMenuItemActivation { action -> action() }"),
        )
    }

    @Test
    fun callSites_doNotNestCloseMenuThenInsideMenuItem() {
        val topic = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "screens", "TopicClassificationScreen.kt",
        )
        val podcast = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "screens", "PodcastFullScreen.kt",
        )
        assertFalse(
            "关注主题更多菜单禁止再套 closeMenuThen",
            topic.hasCode("closeMenuThen(scope"),
        )
        assertFalse(
            "播客全屏菜单禁止再套 closeMenuThen",
            podcast.hasCode("closeMenuThen(scope"),
        )
        val hidden = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "business", "panel", "HiddenTagsPanelContent.kt",
        )
        assertTrue(
            "取消隐藏 onClick 仅突变，dismiss 交给 MenuItem",
            hidden.hasCode("onClick = { onUnhideTag(tag) }"),
        )
        assertFalse(
            "取消隐藏禁止在 onClick 同步 unhide+清 longPressedTag",
            hidden.contains("onUnhideTag(tag)\n                                                longPressedTag = null") ||
                hidden.hasCode("onUnhideTag(tag); longPressedTag = null"),
        )
    }
}
