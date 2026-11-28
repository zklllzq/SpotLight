package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.glass.resolveDialogPageBackdropCaptureAtCallSite
/**
 * 统一弹窗：同窗 overlay 采背板 + [unifiedDialogCardWidth] 禁止拉满。
 */
class UnifiedDialogWidthRegressionTest {

    @Test
    fun sourceLock_sharedWidthHelper_existsWithMaterialFloors() {
        val overlay = locate("UnifiedDialogOverlay.kt").readCode()
        assertTrue(overlay.hasCode("fun Modifier.unifiedDialogCardWidth("))
        assertTrue(overlay.hasCode("UnifiedDialogMinWidthDp = 280"))
        assertTrue(overlay.hasCode("UnifiedDialogMaxWidthDp = 560"))
        assertTrue(overlay.hasCode("UnifiedDialogHorizontalMarginDp = 24"))
        assertFalse("禁止 fillMaxWidth(0.9f)", overlay.hasCode("fillMaxWidth(0.9f)"))
        val helper = overlay
            .substringAfter("fun Modifier.unifiedDialogCardWidth(usePlatformDefaultWidth: Boolean): Modifier =")
            .substringBefore("\nprivate const val DialogOverlayScrimInMs")
        assertTrue(
            "必须先 widthIn(max=560) 再 fillMaxWidth，禁止先 fillMaxWidth 拉满",
            helper.hasCode("widthIn(") &&
                helper.indexOf("widthIn(") < helper.indexOf("fillMaxWidth()"),
        )
        assertFalse(
            "默认分支禁止以 fillMaxWidth() 开头（会在宽屏把背板拉满）",
            Regex("""if \(usePlatformDefaultWidth\) \{\s*this\s*\.fillMaxWidth\(\)""")
                .containsMatchIn(helper),
        )
    }

    @Test
    fun sourceLock_dialogUsesOverlayHostWithBackdropCapture() {
        val dialog = locate("UnifiedDialog.kt").readCode()
        assertTrue(dialog.hasCode("UnifiedDialogHost("))
        assertTrue(dialog.hasCode("resolveDialogPageBackdropCaptureAtCallSite("))
        assertFalse(dialog.hasCode("resolveDialogPageHazeCapture("))
        assertTrue(
            "同窗 Dialog overlay 挂在竖屏 overlay 层（LightSpotAppPortraitOverlays.kt），不在 MainActivity.kt 本体",
            SourceGuard.readExact("LightSpotAppPortraitOverlays.kt").hasCode("UnifiedDialogOverlayLayer"),
        )
    }

    @Test
    fun sourceLock_fillViewport_isOptIn_defaultScrollUnchanged() {
        val dialog = locate("UnifiedDialog.kt").readCode()
        val fillViewport = locate("UnifiedDialogFillViewport.kt").readCode()
        assertTrue(dialog.hasCode("contentFillViewport: Boolean = false"))
        assertTrue(dialog.hasCode("UnifiedDialogFillViewportBody("))
        assertTrue(fillViewport.hasCode("internal fun UnifiedDialogFillViewportBody("))
        assertTrue(dialog.hasCode("UnifiedDialogMeasuredScrollBody("))
        assertFalse("填满视口不得改默认宽度顺序", dialog.hasCode("fillMaxWidth(0.9f)"))
    }

    @Test
    fun runtime_widthConstants_matchSourceLock() {
        assertTrue(UnifiedDialogMinWidthDp == 280)
        assertTrue(UnifiedDialogMaxWidthDp == 560)
        assertTrue(UnifiedDialogHorizontalMarginDp == 24)
    }

    private fun locate(name: String): File =
        SourceGuard.locate(
            if (name.contains("/")) name else if (name == "MainActivity.kt") name else "ui/unified/$name",
        )

}
