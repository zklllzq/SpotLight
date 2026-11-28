package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevatedZIndex
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeShouldElevate
/** [unifiedInteractiveChromeShouldElevate] 守卫：按压/形变期间抬升层级。 */
class UnifiedInteractiveChromeElevateTest {

    @Test
    fun elevateWhenFingerDown() {
        assertTrue(
            unifiedInteractiveChromeShouldElevate(
                isFingerDown = true,
                scale = 1f,
            ),
        )
    }

    @Test
    fun elevateWhenScaleAboveThreshold() {
        assertTrue(
            unifiedInteractiveChromeShouldElevate(
                isFingerDown = false,
                scale = 1.002f,
            ),
        )
    }

    @Test
    fun elevateWhenTranslationRemains() {
        assertTrue(
            unifiedInteractiveChromeShouldElevate(
                isFingerDown = false,
                scale = 1f,
                translationX = 2f,
            ),
        )
        assertTrue(
            unifiedInteractiveChromeShouldElevate(
                isFingerDown = false,
                scale = 1f,
                translationY = -2f,
            ),
        )
    }

    @Test
    fun notElevateWhenIdle() {
        assertFalse(
            unifiedInteractiveChromeShouldElevate(
                isFingerDown = false,
                scale = 1f,
                translationX = 0f,
                translationY = 0f,
            ),
        )
    }

    @Test
    fun inLayerHandleTopLeftPlacesRingBelowCaret() {
        val placed = unifiedTextFieldInLayerHandleTopLeft(
            cursorX = 40f,
            cursorBottomY = 18f,
            touchTargetPx = 36f,
            visualSizePx = 12f,
            gapBelowCaretPx = 3f,
        )
        assertTrue(placed.x == 22)
        assertTrue(placed.y == 21)
        val centered = unifiedTextFieldInLayerHandleTopLeft(
            cursorX = 40f,
            cursorBottomY = 18f,
            touchTargetPx = 36f,
            visualSizePx = 12f,
            textOriginY = 10f,
            gapBelowCaretPx = 3f,
        )
        assertTrue(centered.y == 31)
        assertTrue(unifiedTextFieldInLayerHandleTextOriginY(80f, 40f) == 20f)
        assertTrue(unifiedTextFieldInLayerHandleTextOriginY(40f, 40f) == 0f)
        assertTrue(unifiedTextFieldDrawnCursorCenterX(40f, 2f) == 41f)
        assertTrue(unifiedTextFieldDrawnCursorCenterX(40f, 3f) == 41.5f)
        assertTrue(unifiedTextFieldHandleColorFromCursorBrush(SolidColor(Color.White)) == Color.White)
        assertTrue(unifiedTextFieldHandleColorFromCursorBrush(SolidColor(Color.Unspecified)) == null)
        assertTrue(unifiedTextFieldHandleColorFromCursorBrush(SolidColor(Color.Transparent)) == null)
    }

    @Test
    fun notElevateWhenScaleAtMountThreshold() {
        assertFalse(
            unifiedInteractiveChromeShouldElevate(
                isFingerDown = false,
                // 须严格小于 0.001 门槛；1.001f 在 float 下 abs(scale-1) 可能略大于 0.001f
                scale = 1.0005f,
            ),
        )
    }

    @Test
    fun elevatedZIndexBetweenPanelAndDialog() {
        // 内容树局部 elevate；根级 Menu 已高于 Dialog，不再与 Menu 比高低
        assertTrue(UnifiedInteractiveChromeElevatedZIndex > 10f)
        assertTrue(UnifiedInteractiveChromeElevatedZIndex < UnifiedDialogOverlayZIndex)
        assertTrue(UnifiedMenuOverlayZIndex > UnifiedDialogOverlayZIndex)
        assertTrue(UnifiedInteractiveChromeElevatedZIndex < 100f)
    }
}
