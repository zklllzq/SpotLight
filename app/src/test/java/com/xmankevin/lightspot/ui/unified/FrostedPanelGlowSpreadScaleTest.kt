package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedBottomToolbarPanelChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedFrostedPanelGlowSpreadScale
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuPanelChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuPanelGlowSpreadScale
import com.xmankevin.lightspot.ui.unified.chrome.resolveSpec
class FrostedPanelGlowSpreadScaleTest {

    @Test
    fun buttonsKeepDefaultGlowVolume() {
        val spec = UnifiedInteractiveChromeProfile.CircleButton.resolveSpec()
        assertEquals(1f, spec.glowSpreadScale, 0f)
        val capsule = UnifiedInteractiveChromeProfile.CapsuleButton.resolveSpec()
        assertEquals(1f, capsule.glowSpreadScale, 0f)
    }

    @Test
    fun menuGlowIsSlightlySmallerThanToolbar() {
        assertEquals(0.68f, UnifiedFrostedPanelGlowSpreadScale, 0f)
        assertEquals(0.60f, UnifiedMenuPanelGlowSpreadScale, 0f)
        val menu = UnifiedInteractiveChromeProfile.FrostedPanel.resolveSpec(
            UnifiedMenuPanelChromeTuning,
        )
        val toolbar = UnifiedInteractiveChromeProfile.FrostedPanel.resolveSpec(
            UnifiedBottomToolbarPanelChromeTuning,
        )
        assertEquals(UnifiedMenuPanelGlowSpreadScale, menu.glowSpreadScale, 0f)
        assertEquals(UnifiedFrostedPanelGlowSpreadScale, toolbar.glowSpreadScale, 0f)
    }

    @Test
    fun applyTuningDoesNotCapToHitZone() {
        val spec = UnifiedInteractiveChromeProfile.FrostedPanel.resolveSpec(
            UnifiedMenuPanelChromeTuning,
        )
        assertEquals(
            "只缩小体积，不得引入半径封顶字段",
            false,
            spec.toString().contains("glowMaxEdgeRadius"),
        )
    }
}
