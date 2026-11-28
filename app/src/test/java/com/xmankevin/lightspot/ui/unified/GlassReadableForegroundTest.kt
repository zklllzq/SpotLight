package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.glass.GlassReadableForeground
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.params
class GlassReadableForegroundTest {

    @Test
    fun menuSelectionIconIsEighteenDpCheckOrCircle() {
        assertEquals(18f, GlassReadableForeground.MenuSelectionIconSizeDp, 0.01f)
    }

    @Test
    fun selectedTokenMixesTowardOnSurface() {
        assertTrue(GlassReadableForeground.OnSurfaceMix >= 0.35f)
        val boosted = GlassReadableForeground.boost(Color(0xFF88AAFF), Color.Black)
        assertTrue(boosted.red < 0.4f)
    }

    @Test
    fun menuAndBottomBarGlassScrimStayLocked() {
        val menu = LiquidGlassSolutionCStyle.Menu.params()
        val bottom = LiquidGlassSolutionCStyle.BottomBar.params()
        assertEquals(GlassReadableForeground.LockedMenuScrimFactor, menu.scrimFactor, 0.001f)
        assertEquals(GlassReadableForeground.LockedBottomBarScrimFactor, bottom.scrimFactor, 0.001f)
    }

    @Test
    fun settingRowMenuIsNestedInTrailingValueBox() {
        val src = locate("UnifiedMenuSettingRow.kt").readCode()
        assertTrue("SettingRow 仍把 menuContent 挂在整卡 Box 上", src.hasCode("UnifiedOptionValue"))
        val afterCard = src.substringAfter("UnifiedCard(")
        assertTrue(
            "menuContent 须在 UnifiedCard 之后的值区，且不得作为整卡 Box 的直接兄弟独占锚点",
            !src.contains("        menuContent()") ||
                src.hasCode("UnifiedOptionValue") && src.indexOf("menuContent()") > src.indexOf("UnifiedOptionValue"),
        )
        assertTrue(
            "值区须外包 Box 再放 menuContent，供 UnifiedMenu 取父锚点",
            src.hasCode("menuContent()"),
        )
        val optionIdx = src.indexOf("UnifiedOptionValue")
        val menuIdx = src.indexOf("menuContent()")
        assertTrue("menuContent 必须出现在 UnifiedOptionValue 之后（挂在值区）", menuIdx > optionIdx)
        assertTrue("不得再把 menuContent 放在 UnifiedCard 闭合后的外层 Box", !afterCard.contains("}\n        menuContent()"))
    }

    @Test
    fun unifiedMenuItemUsesBoostedTintAndLockedSize() {
        val src = SourceGuard.readFamily("ui/unified/UnifiedMenu.kt")
        assertTrue(src.hasCode("GlassReadableForeground.boost"))
        assertTrue(src.hasCode("MenuSelectionIconSizeDp"))
        assertTrue(src.hasCode("Icons.Default.Check"))
        assertTrue(src.hasCode("Icons.Default.Circle"))
        assertTrue(!src.hasCode("Icons.Default.CheckBox"))
        assertTrue(!src.hasCode("RadioButtonChecked"))
        val selectionBox = src.indexOf("MenuSelectionIconSizeDp.dp")
        val leadingIcon = src.indexOf("leadingIcon?.let")
        assertTrue("选中 icon 必须在选项 leadingIcon 左侧", selectionBox in 0 until leadingIcon)
        assertTrue("无单选/多选的菜单不得预留左侧空槽", src.hasCode("if (isSelectionItem)"))
        assertTrue(src.hasCode("selected: Boolean? = null"))
        assertTrue(src.hasCode("MenuDefaultMaxWidthDp = 320"))
        assertTrue(!src.hasCode("contentMaxWidthDp ?: 280"))
        assertTrue(!src.hasCode("tint = MaterialTheme.colorScheme.primary"))
    }

    @Test
    fun tabColorsUseBoostedTertiary() {
        val src = locate("IconScaffolding.kt").readCode()
        assertTrue(src.hasCode("GlassReadableForeground.boost"))
        assertTrue(src.hasCode("adaptiveTabSelectedColor"))
        assertTrue(src.hasCode("AdaptiveTabLabelLineHeight"))
        assertTrue(src.hasCode("AdaptiveTabLabelBoxHeight"))
    }

    @Test
    fun bottomToolbarLabeledActionUsesSelectedTabColor() {
        val labeled = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/BottomToolbarLabeledAction.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/BottomToolbarLabeledAction.kt")
        val src = labeled.readCode()
        val actionBlock = src.substringBefore("fun RowScope.BottomToolbarLabeledTintItem")
        assertTrue("无选中 TAB 的胶囊底栏操作须用选中 TAB 色", actionBlock.hasCode("adaptiveTabSelectedColor()"))
        assertTrue("不得默认 onSurface/primary 导致玻璃上发灰发糊", !actionBlock.hasCode("colorScheme.onSurface"))
        assertTrue(!actionBlock.hasCode("colorScheme.primary"))
        val inference = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/InferenceTaskListScreen.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/InferenceTaskListScreen.kt")
        val editBar = inference.readCode()
            .substringAfter("private fun InferenceTaskListEditModeActionBar")
            .substringBefore("\nprivate val InferenceTaskCardUiFadeSpec")
        assertTrue(
            "推理任务编辑底栏全选不得再写 primary",
            !editBar.hasCode("colorScheme.primary"),
        )
    }

    private fun locate(name: String): File =
        SourceGuard.locate(
            if (name.contains("/")) name else if (name == "MainActivity.kt") name else "ui/unified/$name",
        )

}
