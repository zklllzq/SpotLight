package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.FrostedChromeScrimAlphaLight
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCScrimAlphaMax
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCScrimAlphaMin
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCScrimFactor
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.glassEdgeSampleFillColor
import com.xmankevin.lightspot.ui.unified.glass.scaleSolutionCScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.params
class LiquidGlassSolutionCScrimTest {
    @Test
    fun scaleSolutionCScrim_reducesOpacity() {
        val base = FrostedChromeScrimAlphaLight // 0.50f
        val scaled = scaleSolutionCScrimAlpha(base)
        assertTrue(scaled < base)
        assertEquals(base * LiquidGlassSolutionCScrimFactor, scaled, 0.001f)
    }

    @Test
    fun scaleSolutionCScrim_clampsToMax() {
        val scaled = scaleSolutionCScrimAlpha(1f)
        assertEquals(LiquidGlassSolutionCScrimAlphaMax, scaled, 0.001f)
    }

    @Test
    fun scaleSolutionCScrim_clampsToMin() {
        val scaled = scaleSolutionCScrimAlpha(0.01f)
        assertEquals(LiquidGlassSolutionCScrimAlphaMin, scaled, 0.001f)
    }

    @Test
    fun topBarStyle_higherBlur_flat_noLens_noAberration() {
        val top = LiquidGlassSolutionCStyle.TopBar.params()
        val def = LiquidGlassSolutionCStyle.Default.params()
        assertTrue(top.blurRadius > def.blurRadius)
        // 顶栏：仅均匀 blur+scrim，无折射/立体感/色散（直角硬边）
        assertEquals(0.dp, top.refractionHeight)
        assertEquals(0.dp, top.refractionAmount)
        assertFalse(top.chromaticAberration)
    }

    @Test
    fun panelStyle_strongLensAndAberration() {
        val panel = LiquidGlassSolutionCStyle.Panel.params()
        val def = LiquidGlassSolutionCStyle.Default.params()
        assertTrue(panel.blurRadius > def.blurRadius)
        assertTrue(panel.refractionHeight > def.refractionHeight)
        assertTrue(panel.refractionAmount > def.refractionAmount)
        assertTrue(panel.chromaticAberration)
    }

    @Test
    fun menuStyle_strongerLensAndAberration_thanDefault() {
        val menu = LiquidGlassSolutionCStyle.Menu.params()
        val dialog = LiquidGlassSolutionCStyle.Dialog.params()
        val def = LiquidGlassSolutionCStyle.Default.params()
        // blur 仍高于 Default，但不过高以免糊掉透镜
        assertTrue(menu.blurRadius > def.blurRadius)
        assertTrue(menu.blurRadius >= 10.dp)
        // 折射/色散强于 Default，立体感可见
        assertTrue(menu.refractionHeight > def.refractionHeight)
        assertTrue(menu.refractionAmount > def.refractionAmount)
        assertTrue(menu.chromaticAberration)
        assertTrue(dialog.chromaticAberration)
        // 仍比 Default 更不透，但低于旧 0.88 以免盖住折射
        assertTrue(menu.scrimAlphaMax > def.scrimAlphaMax)
        assertTrue(menu.scrimFactor >= 0.65f)
        assertTrue(menu.scrimFactor < 0.85f)
    }

    @Test
    fun dialogAndPanelStyles_strongLensAndAberration() {
        val dialog = LiquidGlassSolutionCStyle.Dialog.params()
        val panel = LiquidGlassSolutionCStyle.Panel.params()
        val def = LiquidGlassSolutionCStyle.Default.params()
        assertTrue(dialog.refractionHeight > def.refractionHeight)
        assertTrue(dialog.refractionAmount > def.refractionAmount)
        assertTrue(panel.refractionHeight > def.refractionHeight)
        assertTrue(panel.refractionAmount > def.refractionAmount)
        assertTrue(dialog.chromaticAberration)
        assertTrue(panel.chromaticAberration)
        assertTrue(dialog.blurRadius > def.blurRadius)
        assertTrue(panel.blurRadius > def.blurRadius)
    }

    @Test
    fun bottomBarStyle_matchesDefaultLensStrength() {
        val bottom = LiquidGlassSolutionCStyle.BottomBar.params()
        val def = LiquidGlassSolutionCStyle.Default.params()
        assertEquals(def.refractionHeight, bottom.refractionHeight)
        assertEquals(def.refractionAmount, bottom.refractionAmount)
        assertTrue(bottom.chromaticAberration)
        assertTrue(bottom.blurRadius <= def.blurRadius)
    }

    @Test
    fun selectedTagStyle_preservesHighScrim_withLens() {
        val selected = LiquidGlassSolutionCStyle.SelectedTag.params()
        val def = LiquidGlassSolutionCStyle.Default.params()
        assertTrue(selected.scrimFactor > def.scrimFactor)
        assertTrue(selected.scrimAlphaMin > def.scrimAlphaMax)
        assertEquals(1f, selected.scrimFactor)
        assertTrue(selected.refractionHeight >= 16.dp)
        assertTrue(selected.refractionAmount >= 32.dp)
        assertTrue(selected.chromaticAberration)
        // 对齐 unifiedTagFrostedScrimAlpha(selected)：亮 0.78 / 暗 0.62，禁止再被 Default 压到 0.42
        val lightSelected = scaleSolutionCScrimAlpha(0.78f, LiquidGlassSolutionCStyle.SelectedTag)
        val darkSelected = scaleSolutionCScrimAlpha(0.62f, LiquidGlassSolutionCStyle.SelectedTag)
        assertEquals(0.78f, lightSelected, 0.001f)
        assertEquals(0.62f, darkSelected, 0.001f)
    }

    @Test
    fun compactChromeStyle_matchesDefaultLensStrength() {
        val compact = LiquidGlassSolutionCStyle.CompactChrome.params()
        val def = LiquidGlassSolutionCStyle.Default.params()
        assertEquals(def.refractionHeight, compact.refractionHeight)
        assertEquals(def.refractionAmount, compact.refractionAmount)
        assertTrue(compact.chromaticAberration)
    }

    @Test
    fun panelTagStyles_blurOnly_noLens_noAberration() {
        val panelTag = LiquidGlassSolutionCStyle.PanelTag.params()
        val panelSelected = LiquidGlassSolutionCStyle.PanelSelectedTag.params()
        assertTrue(panelTag.blurRadius > 0.dp)
        assertTrue(panelSelected.blurRadius > 0.dp)
        assertEquals(0.dp, panelTag.refractionHeight)
        assertEquals(0.dp, panelTag.refractionAmount)
        assertEquals(0.dp, panelSelected.refractionHeight)
        assertEquals(0.dp, panelSelected.refractionAmount)
        assertFalse(panelTag.chromaticAberration)
        assertFalse(panelSelected.chromaticAberration)
        assertTrue(panelSelected.scrimAlphaMin > panelTag.scrimAlphaMax)
    }

    @Test
    fun paneDividerHandleStyle_mildLens_withAberration() {
        val handle = LiquidGlassSolutionCStyle.PaneDividerHandle.params()
        val def = LiquidGlassSolutionCStyle.Default.params()
        assertTrue(handle.refractionHeight < def.refractionHeight)
        assertTrue(handle.chromaticAberration)
    }

    @Test
    fun selectedTagPastTheFilterRowKeepsItsOwnColor() {
        val primary = Color(0xFF6750A4)
        val page = Color.White
        assertEquals(
            primary,
            glassEdgeSampleFillColor(LiquidGlassSolutionCStyle.SelectedTag, primary.copy(alpha = 0.4f), page),
        )
        assertEquals(
            primary,
            glassEdgeSampleFillColor(LiquidGlassSolutionCStyle.PanelSelectedTag, primary, page),
        )
        assertEquals(
            page,
            glassEdgeSampleFillColor(LiquidGlassSolutionCStyle.Default, primary, page),
        )
        assertEquals(
            page,
            glassEdgeSampleFillColor(LiquidGlassSolutionCStyle.TopBar, primary, page),
        )
    }
}
