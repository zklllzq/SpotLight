package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeDeformKind
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.computeLiquidGlassDeform
import com.xmankevin.lightspot.ui.unified.chrome.mapPaneDividerFingerToHandleLocalAfterPaneMove
import com.xmankevin.lightspot.ui.unified.chrome.mapPaneDividerTouchToHandleLocal
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.ui.unified.chrome.shouldUseHdrWindowPressGlow
import com.xmankevin.lightspot.ui.unified.chrome.toSpec
class PaneDividerHandleChromeMappingTest {

    @Test
    fun mapsTouchCenterToHandleCenter() {
        val touch = IntSize(32, 200)
        val handle = IntSize(12, 56)
        val mapped = mapPaneDividerTouchToHandleLocal(
            touchLocal = Offset(16f, 100f),
            touchSize = touch,
            handleSize = handle,
        )
        // originX=(32-12)/2=10, originY=(200-56)/2=72 → (16-10, 100-72)
        assertEquals(6f, mapped.x, 0.01f)
        assertEquals(28f, mapped.y, 0.01f)
    }

    @Test
    fun mapsTouchOriginRelativeToCenteredHandle() {
        val touch = IntSize(32, 100)
        val handle = IntSize(12, 56)
        val mapped = mapPaneDividerTouchToHandleLocal(
            touchLocal = Offset(10f, 22f),
            touchSize = touch,
            handleSize = handle,
        )
        // originX = (32-12)/2 = 10, originY = (100-56)/2 = 22
        assertEquals(0f, mapped.x, 0.01f)
        assertEquals(0f, mapped.y, 0.01f)
    }

    @Test
    fun oneToOnePaneMoveKeepsGrabPointOnHandle() {
        val touch = IntSize(32, 200)
        val handle = IntSize(12, 56)
        val down = mapPaneDividerFingerToHandleLocalAfterPaneMove(
            fingerRoot = Offset(116f, 150f),
            newTouchZoneRootTopLeft = Offset(100f, 50f),
            touchSize = touch,
            handleSize = handle,
        )
        assertEquals(6f, down.x, 0.01f)
        assertEquals(28f, down.y, 0.01f)

        val dragged = mapPaneDividerFingerToHandleLocalAfterPaneMove(
            fingerRoot = Offset(156f, 150f),
            newTouchZoneRootTopLeft = Offset(140f, 50f),
            touchSize = touch,
            handleSize = handle,
        )
        assertEquals(6f, dragged.x, 0.01f)
        assertEquals(28f, dragged.y, 0.01f)
    }

    @Test
    fun handleStoppedFingerContinuesMovesGlowWithFinger() {
        val mapped = mapPaneDividerFingerToHandleLocalAfterPaneMove(
            fingerRoot = Offset(156f, 150f),
            newTouchZoneRootTopLeft = Offset(100f, 50f),
            touchSize = IntSize(32, 200),
            handleSize = IntSize(12, 56),
        )
        assertEquals(46f, mapped.x, 0.01f)
        assertEquals(28f, mapped.y, 0.01f)
    }

    @Test
    fun verticalFingerMovesHandleLocalY() {
        val mapped = mapPaneDividerFingerToHandleLocalAfterPaneMove(
            fingerRoot = Offset(116f, 170f),
            newTouchZoneRootTopLeft = Offset(100f, 50f),
            touchSize = IntSize(32, 200),
            handleSize = IntSize(12, 56),
        )
        // local y = 120, originY = 72 → 48
        assertEquals(6f, mapped.x, 0.01f)
        assertEquals(48f, mapped.y, 0.01f)
    }

    @Test
    fun pastHandleEdge_glowCenterStaysInsideUnitSquare() {
        val handle = IntSize(12, 56)
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = Offset(-24f, 28f),
            contentSize = handle,
            screenSizePx = IntSize(1080, 2400),
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = Offset(6f, 28f),
        )
        assertTrue(deform.glowCenterNormalized.x in 0f..1f)
        assertTrue(deform.glowCenterNormalized.y in 0f..1f)
        assertEquals(0f, deform.glowCenterNormalized.x, 0.01f)
    }

    @Test
    fun paneDividerHandleUsesTheSameHdrWindowGlow() {
        val spec = UnifiedInteractiveChromeProfile.PaneDividerHandle.toSpec()
        assertFalse(spec.confineGlowToHostShape)
        val handle = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/chrome/UnifiedInteractiveChromeForm.kt",
        ).readCode()
        val handleChrome = KotlinAst.functionTail(handle, "UnifiedPaneDividerHandleChrome")
        assertTrue(
            "把手描边须与按钮同一套，按压时不再改成更深的 outlineVariant",
            handle.hasCode("unifiedInteractiveChromeBorderColor()") &&
                !handleChrome.hasCode("outlineVariant"),
        )
        assertTrue(
            "HDR 开着时把手必须登记现有窗口光晕",
            shouldUseHdrWindowPressGlow(
                confineGlowToHostShape = spec.confineGlowToHostShape,
                overlayCoordinatorPresent = true,
                hdrDisplayEnabled = true,
                deviceHdrCapable = true,
                sdkInt = 34,
            ),
        )
        assertFalse(
            shouldUseHdrWindowPressGlow(
                confineGlowToHostShape = true,
                overlayCoordinatorPresent = true,
                hdrDisplayEnabled = true,
                deviceHdrCapable = true,
                sdkInt = 34,
            ),
        )
    }
}
