package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.resolveBottomCapsuleBarChromePolicy
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
class BottomCapsuleBarChromePolicyTest {

    @Test
    fun solutionCWithoutPersistentNeverShowsCatalogIsland() {
        for (mode in listOf(BottomCapsuleIslandMode.None, BottomCapsuleIslandMode.PressOnly)) {
            val policy = resolveBottomCapsuleBarChromePolicy(
                liquidMode = LiquidGlassRenderMode.SolutionC,
                islandMode = mode,
                hasHiddenTint = true,
            )
            assertFalse("C + $mode 不得出岛（含编辑栏 PressOnly）", policy.showCatalogIsland)
            assertFalse(policy.suppressPanelPressChrome)
            assertTrue(policy.keepPanelEdgeLighting)
        }
    }

    @Test
    fun solutionCPersistentWithoutHiddenTintHasNoIsland() {
        val policy = resolveBottomCapsuleBarChromePolicy(
            liquidMode = LiquidGlassRenderMode.SolutionC,
            islandMode = BottomCapsuleIslandMode.Persistent,
            hasHiddenTint = false,
        )
        assertFalse(policy.showCatalogIsland)
        assertTrue(policy.keepPanelEdgeLighting)
    }

    @Test
    fun solutionCPersistentWithHiddenTintShowsCatalogIsland() {
        val policy = resolveBottomCapsuleBarChromePolicy(
            liquidMode = LiquidGlassRenderMode.SolutionC,
            islandMode = BottomCapsuleIslandMode.Persistent,
            hasHiddenTint = true,
        )
        assertTrue(policy.showCatalogIsland)
        assertTrue(policy.suppressPanelPressChrome)
        assertTrue("有选中岛仍须外条缘光，与无选中背板一致", policy.keepPanelEdgeLighting)
        assertEquals(policy.showCatalogIsland, policy.suppressPanelPressChrome)
    }
}
