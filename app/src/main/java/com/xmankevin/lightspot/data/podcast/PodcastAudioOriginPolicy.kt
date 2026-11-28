package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastScriptOrigin
import com.xmankevin.lightspot.data.prefs.PodcastSynthesisOrigin

object PodcastAudioOriginPolicy {
    const val MinEligibleVersionCode = 14807

    fun isDynamicBgmEligible(
        generatedByVersionCode: Int?,
        synthesisOrigin: PodcastSynthesisOrigin?,
        narrationStartMs: Long?,
    ): Boolean {
        val version = generatedByVersionCode ?: return false
        if (version < MinEligibleVersionCode) return false
        if (synthesisOrigin != PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE) return false
        val start = narrationStartMs ?: return false
        return start >= 0L
    }

    fun isDynamicBgmEligible(entry: PodcastEntry): Boolean =
        isDynamicBgmEligible(
            generatedByVersionCode = entry.generatedByVersionCode,
            synthesisOrigin = entry.synthesisOrigin,
            narrationStartMs = entry.narrationStartMs,
        )

    fun narrationStartMsFromPreRoundBytes(preRoundAudioBytes: Long, sampleRateHz: Int): Long {
        if (preRoundAudioBytes <= 0L || sampleRateHz <= 0) return 0L
        return preRoundAudioBytes * 1000L / (sampleRateHz.toLong() * 2L)
    }

    fun withProvenance(
        entry: PodcastEntry,
        scriptOrigin: PodcastScriptOrigin,
        synthesisOrigin: PodcastSynthesisOrigin,
        narrationStartMs: Long?,
        generatedByVersionCode: Int,
        introAssetVersion: Int = 1,
    ): PodcastEntry = entry.copy(
        scriptOrigin = scriptOrigin,
        synthesisOrigin = synthesisOrigin,
        generatedByVersionCode = generatedByVersionCode,
        introAssetVersion = introAssetVersion,
        narrationStartMs = narrationStartMs,
    )
}
