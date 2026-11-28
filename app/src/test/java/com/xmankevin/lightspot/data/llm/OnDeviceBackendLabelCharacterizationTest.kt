package com.xmankevin.lightspot.data.llm

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Speed
import com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay
import com.xmankevin.lightspot.data.llm.policy.resolveCachedOpEncoderForLoad
import com.xmankevin.lightspot.service.InferenceLiveUpdateNotification
import com.xmankevin.lightspot.ui.business.resolveBackendTagVisual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锁住 OpenCL / CPU / 云端在标签、图标、通知短标签、模型名过滤、编码器缓存上的结果。
 * 拆 NPU 识别前后必须一致（mem-135：拆 NPU 不得影响 CPU/OpenCL/Main）。
 */
class OnDeviceBackendLabelCharacterizationTest {

    @Test
    fun backendIconKind_openClCpuCloud() {
        assertEquals(InferenceBackendLabels.BackendIconKind.Speed, InferenceBackendLabels.backendIconKind("mnn_opencl"))
        assertEquals(InferenceBackendLabels.BackendIconKind.Speed, InferenceBackendLabels.backendIconKind("GPU (OpenCL)"))
        assertEquals(InferenceBackendLabels.BackendIconKind.DeveloperBoard, InferenceBackendLabels.backendIconKind("mnn_cpu"))
        assertEquals(InferenceBackendLabels.BackendIconKind.DeveloperBoard, InferenceBackendLabels.backendIconKind("CPU"))
        assertEquals(InferenceBackendLabels.BackendIconKind.Memory, InferenceBackendLabels.backendIconKind("端侧"))
        assertEquals(InferenceBackendLabels.BackendIconKind.Cloud, InferenceBackendLabels.backendIconKind("云端"))
        assertEquals(InferenceBackendLabels.BackendIconKind.CloudSync, InferenceBackendLabels.backendIconKind("云端+端侧"))
    }

    @Test
    fun backendTagVisual_openClCpuCloud() {
        assertEquals(Icons.Outlined.Speed to "GPU (OpenCL)", resolveBackendTagVisual("GPU (OpenCL)"))
        assertEquals(Icons.Outlined.Speed to "GPU (OpenCL)", resolveBackendTagVisual("mnn_opencl"))
        assertEquals(Icons.Outlined.DeveloperBoard to "CPU", resolveBackendTagVisual("CPU"))
        assertEquals(Icons.Outlined.DeveloperBoard to "CPU", resolveBackendTagVisual("mnn_cpu"))
        assertEquals(Icons.Outlined.Smartphone to "端侧", resolveBackendTagVisual("端侧"))
        assertEquals(Icons.Outlined.Cloud to "云端", resolveBackendTagVisual("云端"))
        assertEquals(Icons.Outlined.CloudSync to "端云协同", resolveBackendTagVisual("云端+端侧"))
    }

    @Test
    fun liveUpdateShortLabel_openClCpuCloud() {
        assertEquals("OpenCL", InferenceLiveUpdateNotification.shortBackendLabel("GPU (OpenCL)"))
        assertEquals("OpenCL", InferenceLiveUpdateNotification.shortBackendLabel("mnn_opencl"))
        assertEquals("CPU", InferenceLiveUpdateNotification.shortBackendLabel("CPU"))
        assertEquals("CPU", InferenceLiveUpdateNotification.shortBackendLabel("mnn_cpu"))
        assertEquals("云端", InferenceLiveUpdateNotification.shortBackendLabel("云端"))
        assertEquals("端侧", InferenceLiveUpdateNotification.shortBackendLabel("端侧"))
        assertEquals("端云协同", InferenceLiveUpdateNotification.shortBackendLabel("云端+端侧"))
    }

    @Test
    fun runtimeBackendOnlyFilter_cpuAndOnDevice() {
        assertTrue(InferenceThroughputDisplay.isRuntimeBackendOnly("CPU"))
        assertTrue(InferenceThroughputDisplay.isRuntimeBackendOnly("端侧"))
        assertTrue(InferenceThroughputDisplay.isRuntimeBackendOnly("vulkan"))
        assertFalse(InferenceThroughputDisplay.isRuntimeBackendOnly("Main"))
        assertFalse(InferenceThroughputDisplay.isRuntimeBackendOnly("Qwen3-4B"))
    }

    @Test
    fun cachedOpEncoder_reusedForOpenClAndCpu() {
        assertEquals(-1, resolveCachedOpEncoderForLoad(null))
        assertEquals(-1, resolveCachedOpEncoderForLoad(0))
        assertEquals(-1, resolveCachedOpEncoderForLoad(-1))
        assertEquals(10, resolveCachedOpEncoderForLoad(10))
        assertEquals(5, resolveCachedOpEncoderForLoad(5))
        assertEquals(20, resolveCachedOpEncoderForLoad(20))
    }
}
