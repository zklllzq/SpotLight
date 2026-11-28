package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastScriptOrigin
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastSynthesisOrigin
import com.xmankevin.lightspot.data.prefs.PodcastType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastAudioOriginTest {


    @Test
    fun oldJson_missingOrigins_isNotEligible() {
        val json = """{"id":"x","type":"ARTICLE","style":"SINGLE_NARRATE","title":"t","status":"SUCCESS","createdAt":1}"""
        val entry = LightSpotJsonEngine.shared.decodeFromString(PodcastEntry.serializer(), json)
        assertNull(entry.scriptOrigin)
        assertNull(entry.synthesisOrigin)
        assertNull(entry.generatedByVersionCode)
        assertFalse(PodcastAudioOriginPolicy.isDynamicBgmEligible(entry))
    }

    @Test
    fun onDeviceScript_systemTts_eligible() {
        assertTrue(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(
                generatedByVersionCode = 14807,
                synthesisOrigin = PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE,
                narrationStartMs = 4000L,
            )
        )
    }

    @Test
    fun cloudScript_systemTts_eligible() {
        val entry = sample(
            script = PodcastScriptOrigin.CLOUD_LLM,
            synth = PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE,
            version = 14807,
            narration = 3500L,
        )
        assertEquals(PodcastScriptOrigin.CLOUD_LLM, entry.scriptOrigin)
        assertTrue(PodcastAudioOriginPolicy.isDynamicBgmEligible(entry))
    }

    @Test
    fun volcSingle_orDual_notEligible() {
        assertFalse(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(
                generatedByVersionCode = 14807,
                synthesisOrigin = PodcastSynthesisOrigin.VOLC_CLOUD_SINGLE,
                narrationStartMs = 4000L,
            )
        )
        assertFalse(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(
                generatedByVersionCode = 14807,
                synthesisOrigin = PodcastSynthesisOrigin.VOLC_CLOUD_DUAL,
                narrationStartMs = 4000L,
            )
        )
    }

    @Test
    fun unknownOrMissingNarration_notEligible() {
        assertFalse(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(
                generatedByVersionCode = 14807,
                synthesisOrigin = PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE,
                narrationStartMs = null,
            )
        )
        assertFalse(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(
                generatedByVersionCode = 14806,
                synthesisOrigin = PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE,
                narrationStartMs = 4000L,
            )
        )
    }

    private fun sample(
        script: PodcastScriptOrigin,
        synth: PodcastSynthesisOrigin,
        version: Int,
        narration: Long?,
    ) = PodcastEntry(
        id = "id",
        type = PodcastType.ARTICLE,
        style = PodcastStyle.SINGLE_NARRATE,
        title = "t",
        status = PodcastStatus.SUCCESS,
        createdAt = 1L,
        scriptOrigin = script,
        synthesisOrigin = synth,
        generatedByVersionCode = version,
        introAssetVersion = 1,
        narrationStartMs = narration,
    )
}
