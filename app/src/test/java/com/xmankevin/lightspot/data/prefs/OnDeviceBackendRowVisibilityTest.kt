package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceBackendRowVisibilityTest {

    @Test
    fun hideUntilProbeKnown() {
        assertFalse(OnDeviceBackendRowVisibility.shouldShowBackendRows(probeKnown = false, openClSupported = true))
        assertFalse(OnDeviceBackendRowVisibility.shouldPersistCpu(probeKnown = false, openClSupported = false))
    }

    @Test
    fun hideAndPersistCpuWhenNoOpenCl() {
        assertFalse(OnDeviceBackendRowVisibility.shouldShowBackendRows(probeKnown = true, openClSupported = false))
        assertTrue(OnDeviceBackendRowVisibility.shouldPersistCpu(probeKnown = true, openClSupported = false))
    }

    @Test
    fun showWhenOpenClKnown() {
        assertTrue(OnDeviceBackendRowVisibility.shouldShowBackendRows(probeKnown = true, openClSupported = true))
        assertFalse(OnDeviceBackendRowVisibility.shouldPersistCpu(probeKnown = true, openClSupported = true))
    }
}
