package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityAvailabilityPolicyTest {

    @Test
    fun processCoordinator_usesPolicy_notReconcileRemap() {
        val coord = SourceGuard.read("data/prefs/AiCapabilityRunModeCoordinator.kt")
        assertTrue(coord.hasCode("CapabilityAvailabilityPolicy.capabilitiesToForceDisable("))
        assertTrue(coord.hasCode("ModelChoice.DISABLED"))
        assertFalse(
            "进程级不得再跑 aiCapabilityReconcileChoice 回退到端侧",
            coord.hasCode("aiCapabilityReconcileChoice("),
        )
        assertFalse(
            "配置失效只关、不自动换运行方式",
            SourceGuard.read("data/prefs/AiCapabilityRunModePolicy.kt").hasCode("fun aiCapabilityReconcileChoice"),
        )
        assertTrue(
            "首个快照只记不判（mem-143）",
            coord.hasCode("if (previous == null) { previousSnapshot.set(current)"),
        )
        assertTrue(
            SourceGuard.read("core/graph/LlmProcessGraph.kt").hasCode("bindAiCapabilityRunModeCoordinator"),
        )
    }

    private val hasAll = CapabilityAvailabilityPolicy.Snapshot(
        deepSeekKeyPresent = true,
        volcReady = true,
        mainDeployed = true,
        embedDeployed = true,
    )

    @Test
    fun firstSnapshot_noForceDisable() {
        val choices = AiCapability.entries.associate { it.key to ModelChoice.CLOUD_ONLY }
        assertTrue(
            CapabilityAvailabilityPolicy.capabilitiesToForceDisable(
                previous = null,
                current = hasAll.copy(deepSeekKeyPresent = false),
                currentChoiceByCapabilityKey = choices,
            ).isEmpty(),
        )
    }

    @Test
    fun gainOnly_noForceDisable() {
        val choices = AiCapability.entries.associate { it.key to ModelChoice.CLOUD_ONLY }
        assertTrue(
            CapabilityAvailabilityPolicy.capabilitiesToForceDisable(
                previous = hasAll.copy(deepSeekKeyPresent = false),
                current = hasAll,
                currentChoiceByCapabilityKey = choices,
            ).isEmpty(),
        )
    }

    @Test
    fun loseApiKey_disablesCloudOnlyChoices() {
        val choices = mapOf(
            AiCapability.MULTI_SUMMARY.key to ModelChoice.CLOUD_ONLY,
            AiCapability.HOME_INBOX_TRIAGE.key to ModelChoice.ALWAYS_ON_DEVICE,
        )
        val disabled = CapabilityAvailabilityPolicy.capabilitiesToForceDisable(
            previous = hasAll,
            current = hasAll.copy(deepSeekKeyPresent = false),
            currentChoiceByCapabilityKey = choices,
        )
        assertTrue(AiCapability.MULTI_SUMMARY.key in disabled)
        assertTrue(AiCapability.HOME_INBOX_TRIAGE.key !in disabled)
    }

    @Test
    fun loseVolc_disablesPodcastCloudVoiceOnly() {
        val choices = mapOf(
            AiCapability.PODCAST.key to ModelChoice.CLOUD_ONLY,
            AiCapability.MULTI_SUMMARY.key to ModelChoice.CLOUD_ONLY,
        )
        val disabled = CapabilityAvailabilityPolicy.capabilitiesToForceDisable(
            previous = hasAll,
            current = hasAll.copy(volcReady = false),
            currentChoiceByCapabilityKey = choices,
        )
        assertEquals(listOf(AiCapability.PODCAST.key), disabled)
    }

    @Test
    fun loseApiKey_doesNotDisablePodcastCloudOnly() {
        val choices = mapOf(
            AiCapability.PODCAST.key to ModelChoice.CLOUD_ONLY,
            AiCapability.MULTI_SUMMARY.key to ModelChoice.CLOUD_ONLY,
        )
        val disabled = CapabilityAvailabilityPolicy.capabilitiesToForceDisable(
            previous = hasAll,
            current = hasAll.copy(deepSeekKeyPresent = false),
            currentChoiceByCapabilityKey = choices,
        )
        assertTrue(AiCapability.MULTI_SUMMARY.key in disabled)
        assertTrue(AiCapability.PODCAST.key !in disabled)
    }

    @Test
    fun loseMain_disablesAlwaysOnDevice() {
        val choices = mapOf(
            AiCapability.HOME_INBOX_TRIAGE.key to ModelChoice.ALWAYS_ON_DEVICE,
            AiCapability.MULTI_SUMMARY.key to ModelChoice.CLOUD_ONLY,
        )
        val disabled = CapabilityAvailabilityPolicy.capabilitiesToForceDisable(
            previous = hasAll,
            current = hasAll.copy(mainDeployed = false),
            currentChoiceByCapabilityKey = choices,
        )
        assertTrue(AiCapability.HOME_INBOX_TRIAGE.key in disabled)
        assertEquals(false, AiCapability.MULTI_SUMMARY.key in disabled)
    }
}
