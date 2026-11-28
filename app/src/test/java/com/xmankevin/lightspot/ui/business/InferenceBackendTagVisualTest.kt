package com.xmankevin.lightspot.ui.business

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Speed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class InferenceBackendTagVisualTest {

    @Test
    fun cpuIcon_differsFromOnDeviceAndMatchesGpuPattern() {
        val cpu = resolveBackendTagVisual("CPU")
        val onDevice = resolveBackendTagVisual("端侧")
        val gpu = resolveBackendTagVisual("GPU (OpenCL)")
        assertEquals("CPU", cpu.second)
        assertEquals("端侧", onDevice.second)
        assertEquals("GPU (OpenCL)", gpu.second)
        assertEquals(Icons.Outlined.DeveloperBoard, cpu.first)
        assertEquals(Icons.Outlined.Smartphone, onDevice.first)
        assertEquals(Icons.Outlined.Speed, gpu.first)
        assertNotEquals("CPU 不得再与端侧共用 Memory", cpu.first, onDevice.first)
        assertNotEquals(cpu.first, gpu.first)
    }

    @Test
    fun cpuAliases_useDeveloperBoard() {
        assertEquals(Icons.Outlined.DeveloperBoard, resolveBackendTagVisual("mnn_cpu").first)
        assertEquals(Icons.Outlined.DeveloperBoard, resolveBackendTagVisual("cpu").first)
        assertEquals(Icons.Outlined.Speed, resolveBackendTagVisual("mnn_opencl").first)
    }
}
