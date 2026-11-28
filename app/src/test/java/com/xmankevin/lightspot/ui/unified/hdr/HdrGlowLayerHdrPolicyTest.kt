package com.xmankevin.lightspot.ui.unified.hdr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrGlowLayerHdrPolicyTest {

    @Test
    fun rgba8888MustNotRequestLayerHdr() {
        assertFalse(HdrGlowLayerHdrPolicy.shouldApplyPerLayerHdr(hasHdrBufferFormat = false))
        assertEquals(
            HdrGlowLayerHdrPolicy.IdleHeadroom,
            HdrGlowLayerHdrPolicy.layerHeadroom(visibleGlow = true, hasHdrBufferFormat = false),
            0f,
        )
    }

    @Test
    fun hdrBufferAppliesHeadroomOnlyWhileGlowIsVisible() {
        assertTrue(HdrGlowLayerHdrPolicy.shouldApplyPerLayerHdr(hasHdrBufferFormat = true))
        assertEquals(
            HdrGlowLayerHdrPolicy.ActiveHeadroom,
            HdrGlowLayerHdrPolicy.layerHeadroom(visibleGlow = true, hasHdrBufferFormat = true),
            0f,
        )
        assertEquals(
            HdrGlowLayerHdrPolicy.IdleHeadroom,
            HdrGlowLayerHdrPolicy.layerHeadroom(visibleGlow = false, hasHdrBufferFormat = true),
            0f,
        )
    }
}
