package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.ModelChoice
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.residency.ResidencyCpuDemandPolicy
class ResidencyCpuDemandPolicyTest {

    private fun allCloud(): Map<AiCapability, String> =
        AiCapability.entries.associateWith { ModelChoice.CLOUD_ONLY }

    private fun allAutoForced(): Map<AiCapability, Int> =
        AiCapability.entries.associateWith { ForcedBackendTier.AUTO }

    @Test
    fun allCloud_noDemand() {
        assertFalse(
            ResidencyCpuDemandPolicy.hasCpuOnDeviceDemand(
                choiceByCapability = allCloud(),
                forcedLevelByCapability = allAutoForced(),
                openClSupported = true,
            ),
        )
    }

    @Test
    fun alwaysOnDeviceCpu_hasDemand() {
        val choices = allCloud().toMutableMap()
        choices[AiCapability.MULTI_SUMMARY] = ModelChoice.ALWAYS_ON_DEVICE
        val forced = allAutoForced().toMutableMap()
        forced[AiCapability.MULTI_SUMMARY] = ForcedBackendTier.CPU
        assertTrue(
            ResidencyCpuDemandPolicy.hasCpuOnDeviceDemand(
                choiceByCapability = choices,
                forcedLevelByCapability = forced,
                openClSupported = true,
            ),
        )
    }

    @Test
    fun alwaysOnDeviceOpenCl_noDemand() {
        val choices = allCloud().toMutableMap()
        choices[AiCapability.TRANSLATION] = ModelChoice.ALWAYS_ON_DEVICE
        val forced = allAutoForced().toMutableMap()
        forced[AiCapability.TRANSLATION] = ForcedBackendTier.GPU_OPENCL
        assertFalse(
            ResidencyCpuDemandPolicy.hasCpuOnDeviceDemand(
                choiceByCapability = choices,
                forcedLevelByCapability = forced,
                openClSupported = true,
            ),
        )
    }

    @Test
    fun podcastAlwaysOnDeviceCpu_ignored() {
        val choices = allCloud().toMutableMap()
        choices[AiCapability.PODCAST] = ModelChoice.ALWAYS_ON_DEVICE
        val forced = allAutoForced().toMutableMap()
        forced[AiCapability.PODCAST] = ForcedBackendTier.CPU
        assertFalse(
            ResidencyCpuDemandPolicy.hasCpuOnDeviceDemand(
                choiceByCapability = choices,
                forcedLevelByCapability = forced,
                openClSupported = true,
            ),
        )
    }

    @Test
    fun offlineHybrid_notDemand() {
        val choices = allCloud().toMutableMap()
        choices[AiCapability.MULTI_SUMMARY] = ModelChoice.ON_DEVICE_WHEN_OFFLINE
        val forced = allAutoForced().toMutableMap()
        forced[AiCapability.MULTI_SUMMARY] = ForcedBackendTier.CPU
        assertFalse(
            ResidencyCpuDemandPolicy.hasCpuOnDeviceDemand(
                choiceByCapability = choices,
                forcedLevelByCapability = forced,
                openClSupported = true,
            ),
        )
    }

    @Test
    fun alwaysOnDeviceAuto_noOpenCl_hasDemand() {
        val choices = allCloud().toMutableMap()
        choices[AiCapability.FAVORITE_SUMMARY] = ModelChoice.ALWAYS_ON_DEVICE
        assertTrue(
            ResidencyCpuDemandPolicy.hasCpuOnDeviceDemand(
                choiceByCapability = choices,
                forcedLevelByCapability = allAutoForced(),
                openClSupported = false,
            ),
        )
    }
}
