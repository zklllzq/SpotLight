package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.prefs.AiCapability
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudModelResolverTest {

    @Test
    fun `podcast override flash should flow to hybrid pipeline label`() {
        val label = CloudModelResolver.podcastHybridPipelineLabel(DeepSeekModel.V4_FLASH)
        assertEquals("${DeepSeekModel.DISPLAY_V4_FLASH} → ${CloudPipelineLabel.SYSTEM_TTS_DISPLAY}", label)
    }

    @Test
    fun `podcast default mapping without override uses V4 Pro`() {
        val label = CloudModelResolver.podcastHybridPipelineLabel(null)
        assertEquals("${DeepSeekModel.DISPLAY_V4_PRO} → ${CloudPipelineLabel.SYSTEM_TTS_DISPLAY}", label)
    }

    @Test
    fun `resolve pipeline label matches model id display name`() {
        assertEquals(
            DeepSeekModel.DISPLAY_V4_FLASH,
            CloudModelResolver.pipelineLabelForCapability(
                AiCapability.SEMANTIC_SEARCH,
                DeepSeekModel.V4_FLASH,
            ),
        )
        assertEquals(
            DeepSeekModel.DISPLAY_V4_PRO,
            CloudModelResolver.pipelineLabelForCapability(
                AiCapability.PODCAST,
                DeepSeekModel.V4_PRO,
            ),
        )
    }

    @Test
    fun `model id and display name stay aligned for all override combinations`() {
        listOf(
            AiCapability.PODCAST to DeepSeekModel.V4_FLASH,
            AiCapability.MULTI_SUMMARY to DeepSeekModel.V4_PRO,
            AiCapability.TRANSLATION to DeepSeekModel.V4_FLASH,
        ).forEach { (capability, override) ->
            val modelId = CloudModelResolver.modelIdForCapability(capability, override)
            val display = CloudModelResolver.displayNameForCapability(capability, override)
            assertEquals(modelId, override)
            assertEquals(DeepSeekModel.displayNameForModelId(override), display)
        }
    }
}
