package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 整页层长满后按屏幕圆角裁切。弹窗 / 面板背后缩小模糊时若仍裁着，透明四角被糊成一圈粗圆弧
 * （真机逐帧对照：设置子栈里的文章有，播客栏目根页没有）。会话期间整页按矩形缩小模糊。
 * 栏目平移时圆角离开屏幕角，角外露黑底，平移期间置零。
 *
 * 右栏子页层（[fluxPaneRole]，设置 L2）与整页层（[FluxGrowPage]）必须共用同一套口径：
 * L3 挂在 L2 层里面，L2 层还裁着圆角时 L3 一起被裁（2026-12-15 真机回归）。
 */
class FluxGrowBehindOverlayCornerGuardTest {

    private val source = SourceGuard.read("ui/unified/FluxPaneMotion.kt")

    @Test
    fun settledCornerClip_isGatedByLayerPhaseSwitch() {
        assertTrue(source.hasCode("if (corners != null && endCornerClip()) {"))
    }

    @Test
    fun sharedRules_dropClipDuringOverlaySession_andZeroCornersWhileTraveling() {
        val clip = KotlinAst.functionTail(source, "rememberFluxSettledCornerClip")
        assertTrue(clip.hasCode("!host.overlaySessionActive.value"))
        val corners = KotlinAst.functionTail(source, "rememberFluxSettledCorners")
        assertTrue(corners.hasCode("LocalFluxColumnTraveling.current"))
        // 横屏子栏（pad）右侧两角同样会被糊成圆弧，不得按栏位豁免。
        assertFalse(source.hasCode("if (pad || overlayBackdropHost == null) {"))
    }

    @Test
    fun growPageAndPaneRole_bothUseSharedRules() {
        val growPage = KotlinAst.functionTail(source, "FluxGrowPage")
        assertTrue(growPage.hasCode("rememberFluxSettledCorners(pad = pad)"))
        assertTrue(growPage.hasCode("endCornerClip = settledCornerClip,"))
        val paneRole = KotlinAst.functionTail(source, "fluxPaneRole")
        assertTrue(paneRole.hasCode("val corners = rememberFluxSettledCorners(pad)"))
        assertTrue(paneRole.hasCode("endCornerClip = settledCornerClip,"))
        assertFalse("子页层不得绕开共用口径直取屏幕圆角", paneRole.hasCode("rememberFluxPaneCorners(pad)"))
    }
}
