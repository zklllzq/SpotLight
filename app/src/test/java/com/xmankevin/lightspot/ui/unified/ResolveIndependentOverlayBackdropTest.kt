package com.xmankevin.lightspot.ui.unified

import com.kyant.backdrop.Backdrop
import io.mockk.mockk
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.resolveIndependentOverlayBackdropFrom
/**
 * 方案 C 独立 VRI 背板：Dialog/Panel 必须能解析到页 Backdrop，禁止为「对齐 B」强制 null 再回落 Haze。
 */
class ResolveIndependentOverlayBackdropTest {

    private val explicit = mockk<Backdrop>()
    private val page = mockk<Backdrop>()
    private val shell = mockk<Backdrop>()

    @Test
    fun dialog_prefersExplicitPageBackdrop() {
        assertSame(
            explicit,
            resolveIndependentOverlayBackdropFrom(
                style = LiquidGlassSolutionCStyle.Dialog,
                explicit = explicit,
                pageContent = page,
                shellPage = shell,
            ),
        )
    }

    @Test
    fun panel_fallsBackToPageContentThenShell() {
        assertSame(
            page,
            resolveIndependentOverlayBackdropFrom(
                style = LiquidGlassSolutionCStyle.Panel,
                explicit = null,
                pageContent = page,
                shellPage = shell,
            ),
        )
        assertSame(
            shell,
            resolveIndependentOverlayBackdropFrom(
                style = LiquidGlassSolutionCStyle.Panel,
                explicit = null,
                pageContent = null,
                shellPage = shell,
            ),
        )
    }

    @Test
    fun dialog_nullOnlyWhenNoBackdropAvailable_neverForcedEmptyWhenPageExists() {
        assertNull(
            resolveIndependentOverlayBackdropFrom(
                style = LiquidGlassSolutionCStyle.Dialog,
                explicit = null,
                pageContent = null,
                shellPage = null,
            ),
        )
        assertSame(
            page,
            resolveIndependentOverlayBackdropFrom(
                style = LiquidGlassSolutionCStyle.Dialog,
                explicit = null,
                pageContent = page,
                shellPage = null,
            ),
        )
    }
}
