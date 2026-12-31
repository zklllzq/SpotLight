package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import android.graphics.Shader
import com.xmankevin.lightspot.ui.components.panelUnderBackdropBlurTileMode
import com.xmankevin.lightspot.ui.components.panelWindowScaleForDialog
import com.xmankevin.lightspot.ui.components.shouldCommitWindowDim
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedOverlayBackdropScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.OverlayBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.overlayBackdropBlurIntensityFromProgress
import com.xmankevin.lightspot.ui.unified.glass.overlayBackdropBlurIntensityFromScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.overlayBackdropBlurIntensityMatchingDim
class UnifiedOverlayBackdropBlurTest {

    @Test
    fun windowDim_tailStillCommitsDownToZero() {
        assertTrue(shouldCommitWindowDim(Float.NaN, 0.5f))
        assertFalse(shouldCommitWindowDim(0.40f, 0.399f))
        assertTrue(shouldCommitWindowDim(0.40f, 0.39f))
        assertTrue(shouldCommitWindowDim(0.05f, 0.03f))
        assertTrue(shouldCommitWindowDim(0f, 0.01f))
        assertTrue(shouldCommitWindowDim(0.02f, 0f))
    }

    @Test
    fun panelUnderBackdrop_matchesExistingBlurAndScrim() {
        assertEquals(0f, panelUnderBackdropBlurRadiusPx(0f, 3f), 0.001f)
        assertEquals(0f, panelUnderBackdropBlurRadiusPx(1f, 0f), 0.001f)
        assertEquals(36f, panelUnderBackdropBlurRadiusPx(1f, 3f), 0.001f)
        assertEquals(18f, panelUnderBackdropBlurRadiusPx(0.5f, 3f), 0.001f)
        assertEquals(1f, panelUnderBackdropDarkenScale(0f), 0.001f)
        assertEquals(1f - UnifiedOverlayBackdropScrimAlpha, panelUnderBackdropDarkenScale(1f), 0.001f)
        assertEquals(1f - UnifiedOverlayBackdropScrimAlpha * 0.5f, panelUnderBackdropDarkenScale(0.5f), 0.001f)
        assertEquals(1f, panelWindowScaleForDialog(0f), 0.001f)
        assertEquals(0.97f, panelWindowScaleForDialog(1f), 0.001f)
        assertEquals(dialogBehindPageScale(0.5f), panelWindowScaleForDialog(0.5f), 0.001f)
        assertEquals(Shader.TileMode.DECAL, panelUnderBackdropBlurTileMode())
        val sheet = locateAppSource("ui/components/UnifiedPanelDragSheet.kt").readCode()
        assertTrue(
            "沉层模糊必须走窗口外透明采样，禁止边缘钳制把贴边光描边涂厚",
            sheet.hasCode("panelUnderBackdropBlurTileMode()") &&
                sheet.hasCode("Shader.TileMode.DECAL"),
        )
        assertFalse(
            "面板窗口沉层禁止再使用边缘钳制",
            sheet.hasCode("TileMode.CLAMP"),
        )
    }

    @Test
    fun overlayBackdropBlurIntensityFromScrimAlpha_atEndpoints() {
        assertEquals(0f, overlayBackdropBlurIntensityFromScrimAlpha(0f), 0.001f)
        assertEquals(1f, overlayBackdropBlurIntensityFromScrimAlpha(UnifiedOverlayBackdropScrimAlpha), 0.001f)
    }

    @Test
    fun overlayBackdropBlurIntensityMatchingDim_atEndpoints() {
        assertEquals(0f, overlayBackdropBlurIntensityMatchingDim(0f), 0.001f)
        assertEquals(1f, overlayBackdropBlurIntensityMatchingDim(1f), 0.001f)
    }

    @Test
    fun overlayBackdropBlurIntensityFromProgress_isLinearFromZero() {
        assertEquals(0f, overlayBackdropBlurIntensityFromProgress(0f), 0.001f)
        assertEquals(0.01f, overlayBackdropBlurIntensityFromProgress(0.01f), 0.001f)
        assertEquals(0.12f, overlayBackdropBlurIntensityFromProgress(0.12f), 0.001f)
        assertEquals(0.5f, overlayBackdropBlurIntensityFromProgress(0.5f), 0.001f)
        assertEquals(1f, overlayBackdropBlurIntensityFromProgress(1f), 0.001f)
    }

    @Test
    fun overlayBackdropBlurIntensityFromProgress_closePathDoesNotJumpToZero() {
        val samples = listOf(1f, 0.4f, 0.2f, 0.05f, 0.01f, 0f)
        samples.zipWithNext().forEach { (from, to) ->
            val a = overlayBackdropBlurIntensityFromProgress(from)
            val b = overlayBackdropBlurIntensityFromProgress(to)
            assertTrue("收起 $from→$to 糊须单调降到 0，禁止从 $a 跳到 0 再落到 $b", b <= a + 1e-4f)
            if (to > 0f) {
                assertTrue("收起尚未到 0 时糊不得已经是 0（progress=$to）", b > 0f)
            }
        }
    }

    @Test
    fun overlayBackdropBlurIntensityFromProgress_startsBeforeOldEasedRound() {
        val mismatch = (1..25).map { it / 100f }.firstOrNull { frac ->
            val old = kotlin.math.round(unifiedPanelScrimAlpha(frac) * 8f) / 8f
            val neu = overlayBackdropBlurIntensityFromProgress(frac)
            old <= 0f && neu > 0f
        }
        assertTrue("线性进度须在旧 eased+round 仍为 0 时已至少 1 档", mismatch != null)
    }

    @Test
    fun overlaySessionActive_whenPanelVisibleEvenIfIntensityZero() {
        val host = OverlayBackdropHost()
        assertFalse(host.overlaySessionActive.value)
        host.updatePanelBackdropFromProgress(0f, panelVisible = true)
        assertTrue(host.overlaySessionActive.value)
        assertEquals(0f, host.panelBlurIntensity.value, 0.001f)
        host.updatePanelBackdropFromProgress(0.05f, panelVisible = true)
        assertEquals(0.05f, host.panelBlurIntensity.value, 0.001f)
        host.updatePanelBackdropFromProgress(0f, panelVisible = false)
        assertFalse(host.overlaySessionActive.value)
        assertEquals(0f, host.panelBlurIntensity.value, 0.001f)
    }

    @Test
    fun onDialogShown_activatesSessionWithoutSlammingBlur() {
        val host = OverlayBackdropHost()
        host.onDialogShown()
        assertTrue(host.overlaySessionActive.value)
        assertEquals(0f, host.dialogBlurIntensity.value, 0.001f)
        host.updateDialogBackdropFromScrimAlpha(UnifiedOverlayBackdropScrimAlpha)
        assertEquals(1f, host.dialogBlurIntensity.value, 0.001f)
        host.onDialogHidden()
        assertFalse(host.overlaySessionActive.value)
        assertEquals(0f, host.dialogBlurIntensity.value, 0.001f)
    }

    @Test
    fun overlayBackdropHost_combinedBlurIntensity_usesMaxOfPanelAndDialog() {
        val host = OverlayBackdropHost()
        host.updatePanelBackdropFromScrimAlpha(
            sheetScrimAlpha = unifiedPanelScrimAlpha(0.5f),
            displayScrimAlpha = unifiedPanelScrimAlpha(0.5f),
            panelVisible = true,
        )
        val panelOnly = host.combinedBlurIntensity()
        host.onDialogShown()
        assertEquals(panelOnly, host.combinedBlurIntensity(), 0.001f)
        host.updateDialogBackdropFromScrimAlpha(UnifiedOverlayBackdropScrimAlpha)
        assertEquals(1f, host.combinedBlurIntensity(), 0.001f)
        host.onDialogHidden()
        assertEquals(panelOnly, host.combinedBlurIntensity(), 0.001f)
    }

    @Test
    fun updateDialogBackdropFromScrimAlpha_followsDimAndClearsWhenHidden() {
        val host = OverlayBackdropHost()
        host.updateDialogBackdropFromScrimAlpha(UnifiedOverlayBackdropScrimAlpha)
        assertEquals(0f, host.dialogBlurIntensity.value, 0.001f)
        host.onDialogShown()
        host.updateDialogBackdropFromScrimAlpha(UnifiedOverlayBackdropScrimAlpha * 0.5f)
        assertEquals(
            overlayBackdropBlurIntensityFromScrimAlpha(UnifiedOverlayBackdropScrimAlpha * 0.5f),
            host.dialogBlurIntensity.value,
            0.001f,
        )
        host.onDialogHidden()
        assertEquals(0f, host.dialogBlurIntensity.value, 0.001f)
    }

    @Test
    fun updatePanelBackdropFromScrimAlpha_sheetFollowsDimCurve() {
        val host = OverlayBackdropHost()
        val scrim = unifiedPanelScrimAlpha(0.3f)
        host.updatePanelBackdropFromScrimAlpha(
            sheetScrimAlpha = scrim,
            displayScrimAlpha = 0f,
            panelVisible = true,
        )
        assertEquals(
            overlayBackdropBlurIntensityFromScrimAlpha(scrim),
            host.panelBlurIntensity.value,
            0.001f,
        )
    }

    @Test
    fun updatePanelBackdropFromProgress_hiddenKeepsProgressUntilZero() {
        val host = OverlayBackdropHost()
        host.updatePanelBackdropFromProgress(1f, panelVisible = true)
        assertEquals(1f, host.panelBlurIntensity.value, 0.001f)
        host.updatePanelBackdropFromProgress(0.4f, panelVisible = false)
        assertEquals(0.4f, host.panelBlurIntensity.value, 0.001f)
        assertTrue(host.overlaySessionActive.value)
        host.updatePanelBackdropFromProgress(0f, panelVisible = false)
        assertEquals(0f, host.panelBlurIntensity.value, 0.001f)
        assertFalse(host.overlaySessionActive.value)
    }

    @Test
    fun sourceLock_panelUsesLinearProgressAndMainFreezesOnSession() {
        val panel = locateAppSource("ui/components/UnifiedPanel.kt").readCode()
        assertTrue(
            "面板须用线性 sheet fraction 更新糊，禁止再套 unifiedPanelScrimAlpha",
            panel.hasCode("updatePanelBackdropFromProgress(") &&
                panel.hasCode("progress = frac.coerceIn(0f, 1f)"),
        )
        assertFalse(
            "面板 sheet 回调禁止再走 updatePanelBackdropFromScrimAlpha",
            panel.hasCode("updatePanelBackdropFromScrimAlpha("),
        )
        val main = locateAppSource("MainActivity.kt").readCode()
        assertTrue(
            "冻结 Home 须读 overlaySessionActive，禁止等第一档糊才 record",
            main.hasCode("overlaySessionActiveState.value") &&
                main.hasCode("overlayBackdropHost.overlaySessionActive"),
        )
        assertFalse(
            "禁止再按 overlayBackdropIntensity > 0 才冻 Home",
            main.hasCode("overlayBackdropIntensityForGate") ||
                main.hasCode("overlayBackdropIntensity > 0f"),
        )
    }

    private fun locateAppSource(relative: String): File =
        com.xmankevin.lightspot.test.guard.SourceGuard.locate(relative)
}
