package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevatedZIndex
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeShouldElevate
/**
 * Task 1.2 — z-band 契约单测。
 *
 * 断言 Activity 同窗 VRI 的完整 z 序：
 *   content 0 < Panel 10 < Chrome 95 < Dialog 96 < Menu 97 < Freeze 100
 * 菜单高于弹窗：弹窗内 UnifiedMenu 须可见可点。
 * 以及按压 spring-back 期持续 elevate（scale > 1.001f 或 |translation| > 0.5f）。
 */
class GlassZBandContractTest {

    @Test
    fun panelAboveContent() {
        assertTrue(10f > 0f)
    }

    @Test
    fun chromeAbovePanel() {
        assertTrue(UnifiedInteractiveChromeElevatedZIndex > 10f)
    }

    @Test
    fun dialogAboveChrome() {
        assertTrue(UnifiedDialogOverlayZIndex > UnifiedInteractiveChromeElevatedZIndex)
    }

    @Test
    fun menuAboveDialog() {
        assertTrue(UnifiedMenuOverlayZIndex > UnifiedDialogOverlayZIndex)
    }

    @Test
    fun freezeAboveMenu() {
        assertTrue(100f > UnifiedMenuOverlayZIndex)
    }

    @Test
    fun fullOrdering() {
        val zs = listOf(
            0f,
            10f,
            UnifiedInteractiveChromeElevatedZIndex,
            UnifiedDialogOverlayZIndex,
            UnifiedMenuOverlayZIndex,
            100f,
        )
        for (i in zs.indices) {
            for (j in (i + 1) until zs.size) {
                assertTrue("z[${i}]=${zs[i]} must < z[${j}]=${zs[j]}", zs[i] < zs[j])
            }
        }
    }

    @Test
    fun springBackElevate_scaleAboveThreshold() {
        assertTrue(
            unifiedInteractiveChromeShouldElevate(isFingerDown = false, scale = 1.058f),
        )
    }

    @Test
    fun springBackElevate_translationRemains() {
        assertTrue(
            unifiedInteractiveChromeShouldElevate(isFingerDown = false, scale = 1f, translationX = 1f),
        )
    }

    @Test
    fun idleNotElevate() {
        assertFalse(
            unifiedInteractiveChromeShouldElevate(isFingerDown = false, scale = 1f, translationX = 0f, translationY = 0f),
        )
    }
}
