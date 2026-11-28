package com.xmankevin.lightspot.ui.unified.hdr

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HdrGlowGlPrepareTest {

    @Before
    @After
    fun reset() {
        HdrGlowGlPrepare.resetForTest()
    }

    @Test
    fun sdr_doesNotDefer() {
        HdrGlowGlPrepare.arm(hdrOverlayEnabled = false)
        assertFalse(HdrGlowGlPrepare.shouldDeferPublish())
        assertFalse(HdrGlowGlPrepare.shouldDeferReleaseClock())
    }

    @Test
    fun hdr_defersUntilFirstVisibleGlow_notEmptyPipeline() {
        HdrGlowGlPrepare.arm(hdrOverlayEnabled = true)
        assertTrue(HdrGlowGlPrepare.shouldDeferPublish())
        assertTrue(HdrGlowGlPrepare.shouldDeferReleaseClock())

        HdrGlowGlPrepare.markPipelineReady()
        assertFalse(HdrGlowGlPrepare.shouldDeferPublish())
        assertTrue(
            "透明清帧不得当作消散时钟就绪（横竖屏 / 父子级相同）",
            HdrGlowGlPrepare.shouldDeferReleaseClock(),
        )

        HdrGlowGlPrepare.markFirstGlowPresented()
        assertFalse(HdrGlowGlPrepare.shouldDeferPublish())
        assertFalse(HdrGlowGlPrepare.shouldDeferReleaseClock())
    }
}
