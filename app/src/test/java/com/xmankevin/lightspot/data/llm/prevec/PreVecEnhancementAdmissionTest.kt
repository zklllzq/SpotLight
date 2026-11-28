package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreVecEnhancementAdmissionTest {
    @Test
    fun summaryOlderThanVectorIsAlreadyCovered() {
        val admission = admitEnhancement(
            vectorUpdatedAtMs = 2_000L,
            summaryGeneratedAtMs = 1_000L,
            translationGeneratedAtMs = null,
            hasSummaryText = true,
            hasTranslationText = false,
        )
        assertFalse(admission.needsBlend)
        assertTrue(admission.alreadyCoveredByBaseVector)
    }

    @Test
    fun summaryNewerThanVectorNeedsBlend() {
        val admission = admitEnhancement(
            vectorUpdatedAtMs = 1_000L,
            summaryGeneratedAtMs = 2_000L,
            translationGeneratedAtMs = null,
            hasSummaryText = true,
            hasTranslationText = false,
        )
        assertTrue(admission.needsBlend)
        assertFalse(admission.alreadyCoveredByBaseVector)
    }

    @Test
    fun missingVectorTimeDoesNotInventABlend() {
        val admission = admitEnhancement(
            vectorUpdatedAtMs = null,
            summaryGeneratedAtMs = 2_000L,
            translationGeneratedAtMs = null,
            hasSummaryText = true,
            hasTranslationText = false,
        )
        assertFalse(admission.needsBlend)
        assertFalse(admission.alreadyCoveredByBaseVector)
    }

    @Test
    fun standardBatchMarksLinksWhoseSummaryWasAlreadyInTheDocument() {
        val summary = FavoriteAutoSummaryEntry(
            oneLineSummary = "一句话",
            tags = listOf("标签"),
            generatedAt = 1_000L,
        )
        val translation = TranslationCacheEntry(
            translatedTitle = "",
            translatedBody = "",
            generatedAt = 1_000L,
        )
        assertTrue(favoriteSummaryHasEnhancementText(summary))
        assertFalse(translationHasEnhancementText(translation))
    }
}
