package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalHdrDisplayEnabledGateTest {

    @Test
    fun gate_enabledAndCapable_rendersHdr() {
        assertEquals(true, shouldRenderHdr(hdrDisplayEnabled = true, isHdrCapable = true))
    }

    @Test
    fun gate_disabled_fallsBackToSdrEvenWhenCapable() {
        assertEquals(false, shouldRenderHdr(hdrDisplayEnabled = false, isHdrCapable = true))
    }

    @Test
    fun gate_incableDevice_fallsBackToSdrEvenWhenEnabled() {
        assertEquals(false, shouldRenderHdr(hdrDisplayEnabled = true, isHdrCapable = false))
    }

    @Test
    fun gate_disabledAndIncapable_rendersSdr() {
        assertEquals(false, shouldRenderHdr(hdrDisplayEnabled = false, isHdrCapable = false))
    }
}
