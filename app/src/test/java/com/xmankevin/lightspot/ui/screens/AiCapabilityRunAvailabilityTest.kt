package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.AiCapabilityRunAvailability
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.aiCapabilityCanEnable
import com.xmankevin.lightspot.data.prefs.aiCapabilityChoiceAllowed
import com.xmankevin.lightspot.data.prefs.aiCapabilityChoiceBlockMessage
import com.xmankevin.lightspot.data.prefs.aiCapabilityReconcileChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiCapabilityRunAvailabilityTest {
    private val none = AiCapabilityRunAvailability(
        deepSeekReady = false,
        volcReady = false,
        mainReady = false,
        embedReady = false,
    )

    @Test
    fun nothingConfiguredCannotEnable() {
        assertFalse(aiCapabilityCanEnable("multi", none))
        assertFalse(aiCapabilityCanEnable("podcast", none))
        assertFalse(aiCapabilityCanEnable("semantic_search", none))
    }

    @Test
    fun deepSeekMissingBlocksCloudModes() {
        val ready = none.copy(mainReady = true, embedReady = true, volcReady = true)
        assertTrue(aiCapabilityChoiceAllowed("multi", ModelChoice.ALWAYS_ON_DEVICE, ready))
        assertFalse(aiCapabilityChoiceAllowed("multi", ModelChoice.ON_DEVICE_WHEN_OFFLINE, ready))
        assertFalse(aiCapabilityChoiceAllowed("multi", ModelChoice.CLOUD_ONLY, ready))
        assertFalse(aiCapabilityChoiceAllowed("podcast", ModelChoice.CLOUD_TEXT_SYSTEM_TTS, ready))
    }

    @Test
    fun podcastCloudVoiceNeedsVolcAccount() {
        val ready = none.copy(deepSeekReady = true, mainReady = true)
        assertTrue(aiCapabilityChoiceAllowed("podcast", ModelChoice.CLOUD_TEXT_SYSTEM_TTS, ready))
        assertTrue(aiCapabilityChoiceAllowed("podcast", ModelChoice.ALWAYS_ON_DEVICE, ready))
        assertFalse(aiCapabilityChoiceAllowed("podcast", ModelChoice.CLOUD_ONLY, ready))
        assertFalse(aiCapabilityChoiceAllowed("podcast", ModelChoice.ON_DEVICE_WHEN_OFFLINE, ready))
        assertEquals(
            "需要先配置火山引擎账号",
            aiCapabilityChoiceBlockMessage("podcast", ModelChoice.CLOUD_ONLY, ready),
        )
    }

    @Test
    fun searchUsesEmbeddingNotMain() {
        val embedOnly = none.copy(embedReady = true)
        assertTrue(aiCapabilityChoiceAllowed("semantic_search", ModelChoice.ALWAYS_ON_DEVICE, embedOnly))
        assertFalse(aiCapabilityChoiceAllowed("multi", ModelChoice.ALWAYS_ON_DEVICE, embedOnly))
        assertNull(aiCapabilityChoiceBlockMessage("semantic_search", ModelChoice.ALWAYS_ON_DEVICE, embedOnly))
    }

    @Test
    fun reconcileCloudGoneFallsBackToOnDeviceOrDisables() {
        val deviceOnly = none.copy(mainReady = true)
        assertEquals(
            ModelChoice.ALWAYS_ON_DEVICE,
            aiCapabilityReconcileChoice("multi", ModelChoice.CLOUD_ONLY, deviceOnly),
        )
        assertEquals(
            ModelChoice.ALWAYS_ON_DEVICE,
            aiCapabilityReconcileChoice("multi", ModelChoice.ON_DEVICE_WHEN_OFFLINE, deviceOnly),
        )
        assertEquals(
            ModelChoice.DISABLED,
            aiCapabilityReconcileChoice("multi", ModelChoice.CLOUD_ONLY, none),
        )
        assertEquals(
            ModelChoice.CLOUD_TEXT_SYSTEM_TTS,
            aiCapabilityReconcileChoice("podcast", ModelChoice.CLOUD_ONLY, none.copy(deepSeekReady = true)),
        )
    }

    @Test
    fun reconcileOnDeviceGoneFallsBackToCloudOrDisables() {
        val cloudOnly = none.copy(deepSeekReady = true, volcReady = true)
        assertEquals(
            ModelChoice.CLOUD_ONLY,
            aiCapabilityReconcileChoice("multi", ModelChoice.ALWAYS_ON_DEVICE, cloudOnly),
        )
        assertEquals(
            ModelChoice.CLOUD_ONLY,
            aiCapabilityReconcileChoice("podcast", ModelChoice.ALWAYS_ON_DEVICE, cloudOnly),
        )
        assertEquals(
            ModelChoice.CLOUD_TEXT_SYSTEM_TTS,
            aiCapabilityReconcileChoice("podcast", ModelChoice.ALWAYS_ON_DEVICE, cloudOnly.copy(volcReady = false)),
        )
        assertEquals(
            ModelChoice.DISABLED,
            aiCapabilityReconcileChoice("multi", ModelChoice.ALWAYS_ON_DEVICE, none),
        )
    }

    @Test
    fun reconcileKeepsDisabledAndLegalChoices() {
        val both = none.copy(deepSeekReady = true, mainReady = true)
        assertEquals(
            ModelChoice.DISABLED,
            aiCapabilityReconcileChoice("multi", ModelChoice.DISABLED, both),
        )
        assertEquals(
            ModelChoice.CLOUD_ONLY,
            aiCapabilityReconcileChoice("multi", ModelChoice.CLOUD_ONLY, both),
        )
    }
}
