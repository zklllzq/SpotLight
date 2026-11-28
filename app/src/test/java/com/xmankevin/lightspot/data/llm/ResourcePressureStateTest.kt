package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
class ResourcePressureStateTest {

    @Test
    fun `anyPressure is true when any component true`() {
        assertTrue(ResourcePressureState(thermalThrottled = true).anyPressure)
        assertTrue(ResourcePressureState(lowMemory = true).anyPressure)
        assertTrue(ResourcePressureState(uiPerformanceProtected = true).anyPressure)
    }

    @Test
    fun `anyPressure is false when all clear`() {
        assertFalse(ResourcePressureState().anyPressure)
    }
}
