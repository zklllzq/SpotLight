package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 底栏 / 左栏按压时外条整条绕中心缩放，条内两层采页玻璃（外条背板、岛形滑块）都在这层缩放里。
 * Kyant 只反算本层 layerBlock，不反算外层缩放：重放的页面带着缩放，页内 HDR 独立表面被拖着位移露黑底，
 * 点左栏切父栏时还被甩到左栏与父栏之间闪一下（2026-12-15 真机）。
 * 两层页采样都须乘回外层缩放的逆（[com.xmankevin.lightspot.ui.unified.glass.OverlayAncestorScaleBackdropEngine]），
 * HDR 照常显示，不盖 SDR、不降玻璃。
 */
class BottomCapsuleAncestorScaleGuardTest {

    @Test
    fun capsuleShell_barGlassUndoesShellPressScale() {
        val shell = KotlinAst.functionTail(
            SourceGuard.readExact("ui/unified/UnifiedBottomToolbar.kt"),
            "UnifiedBottomToolbarCapsuleShell",
        )
        assertTrue("外条仍按压缩放（不降动效）", shell.hasCode("scaleX = scale"))
        assertTrue("缩放之内取坐标", shell.hasCode(".onPlaced { ancestorTransformHost.coordinates = it }"))
        assertTrue("外条背板带上外层缩放宿主", shell.hasCode("ancestorTransformHost = ancestorTransformHost,"))
    }

    @Test
    fun island_pageSamplingUndoesShellPressScale() {
        val island = KotlinAst.functionTail(
            SourceGuard.readExact("ui/unified/UnifiedBottomCapsuleIsland.kt"),
            "UnifiedBottomCapsuleIslandOverlay",
        )
        assertTrue(island.hasCode("OverlayAncestorScaleBackdropEngine(base, ancestorTransformHost)"))
        assertTrue(island.hasCode(".onPlaced { ancestorTransformHost.coordinates = it }"))
        assertTrue("岛透镜与隐藏染色行都采修正后的页", island.hasCode("pageBackdrop ?: tabsBackdrop"))
        assertTrue(island.hasCode("backdrop = pageBackdrop,"))
        assertFalse("页采样不得绕过修正直接用解析结果", island.hasCode("backdrop = resolvedPageBackdrop"))
    }

    @Test
    fun frostedBarLayer_forwardsAncestorHost() {
        val layer = KotlinAst.functionTail(
            SourceGuard.readExact("ui/unified/chrome/FrostedChrome.kt"),
            "FrostedBarBackgroundLayer",
        )
        assertTrue(layer.hasCode("ancestorTransformHost = ancestorTransformHost,"))
    }

    @Test
    fun hdrImage_isNotCoveredWhilePressing() {
        val image = SourceGuard.readExact("ui/unified/hdr/HdrImageSurfaceView.kt")
        assertTrue("按着滑块 HDR 不能没", image.hasCode("forceCover = !attach,"))
    }
}
