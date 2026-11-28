package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy
class EmbeddingResidencyUnloadPolicyTest {

    @Test
    fun `residency ON skips idle embedding unload`() {
        assertFalse(
            ResidencyRetryUnloadPolicy.shouldForceUnloadEmbedding(
                residencySkipIdleUnload = true,
                resourcePressure = ResourcePressureState(),
                forceUnload = false,
                backendMismatch = false,
            ),
        )
    }

    @Test
    fun `backend mismatch always unloads`() {
        assertTrue(
            ResidencyRetryUnloadPolicy.shouldForceUnloadEmbedding(
                residencySkipIdleUnload = true,
                resourcePressure = ResourcePressureState(),
                forceUnload = false,
                backendMismatch = true,
            ),
        )
    }

    @Test
    fun `resource pressure unloads embedding`() {
        assertTrue(
            ResidencyRetryUnloadPolicy.shouldForceUnloadEmbedding(
                residencySkipIdleUnload = true,
                resourcePressure = ResourcePressureState(thermalThrottled = true),
                forceUnload = false,
                backendMismatch = false,
            ),
        )
    }
}
