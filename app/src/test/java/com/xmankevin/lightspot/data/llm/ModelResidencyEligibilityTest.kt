package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.residency.ModelResidencyEligibility
class ModelResidencyEligibilityTest {

    @Test
    fun loadedCpu_isEligible() {
        assertTrue(
            ModelResidencyEligibility.isCpuResidencyEligible(
                loaded = true,
                backend = "mnn_cpu",
            ),
        )
    }

    @Test
    fun loadedOpenCl_notEligible() {
        assertFalse(
            ModelResidencyEligibility.isCpuResidencyEligible(
                loaded = true,
                backend = "mnn_opencl",
            ),
        )
    }

    @Test
    fun unloaded_notRetainEligible_butCanPreload() {
        assertFalse(
            ModelResidencyEligibility.isCpuResidencyEligible(
                loaded = false,
                backend = "",
            ),
        )
        assertTrue(
            ModelResidencyEligibility.shouldPreloadForceCpu(
                loaded = false,
                backend = "",
            ),
        )
    }

    @Test
    fun openClLoaded_blocksPreload() {
        assertFalse(
            ModelResidencyEligibility.shouldPreloadForceCpu(
                loaded = true,
                backend = "mnn_opencl",
            ),
        )
    }

    @Test
    fun cpuLoaded_allowsPreload() {
        assertTrue(
            ModelResidencyEligibility.shouldPreloadForceCpu(
                loaded = true,
                backend = "mnn_cpu",
            ),
        )
    }

    @Test
    fun effectiveRequiresSwitchOnPressureOffAndEligible() {
        assertTrue(
            ModelResidencyEligibility.isCpuResidencyEffective(
                residencyEnabled = true,
                anyPressure = false,
                cpuEligible = true,
            ),
        )
        assertFalse(
            ModelResidencyEligibility.isCpuResidencyEffective(
                residencyEnabled = true,
                anyPressure = false,
                cpuEligible = false,
            ),
        )
        assertFalse(
            ModelResidencyEligibility.isCpuResidencyEffective(
                residencyEnabled = true,
                anyPressure = true,
                cpuEligible = true,
            ),
        )
        assertFalse(
            ModelResidencyEligibility.isCpuResidencyEffective(
                residencyEnabled = false,
                anyPressure = false,
                cpuEligible = true,
            ),
        )
    }
}
