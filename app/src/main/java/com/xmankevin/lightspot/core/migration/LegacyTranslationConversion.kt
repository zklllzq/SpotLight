package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

/**
 * Room / 整包译文 → 分片的纯合并算法。目标写完且校验通过前不得删源。
 */
object LegacyTranslationConversion {
    fun mergePreferNewer(
        existing: TranslationCacheEntry?,
        incoming: TranslationCacheEntry,
    ): TranslationCacheEntry {
        return if (existing == null || incoming.generatedAt >= existing.generatedAt) {
            incoming
        } else {
            existing
        }
    }

    fun inspect(
        roomRowCount: Int,
        integralEntryCount: Int,
    ): StepInspection {
        val units = roomRowCount + integralEntryCount
        return StepInspection(
            requiresWork = units > 0,
            estimatedUnits = units.coerceAtLeast(0),
            reason = if (units > 0) "legacy_translations" else "none",
        )
    }

    inline fun validateTargets(
        sourceLinks: Set<String>,
        targetHas: (String) -> Boolean,
    ): Boolean = sourceLinks.all(targetHas)
}

data class TranslationWorkItem(
    val link: String,
    val entry: TranslationCacheEntry,
)

object TranslationBatchCheckpoint {
    const val BATCH_SIZE = 80

    fun nextBatch(remaining: List<TranslationWorkItem>, lastLink: String?): List<TranslationWorkItem> {
        val start = if (lastLink == null) remaining else remaining.dropWhile { it.link != lastLink }.drop(1)
        return start.take(BATCH_SIZE)
    }

    fun encode(lastLink: String?): String? = lastLink

    fun decode(checkpoint: String?): String? = checkpoint?.takeIf { it.isNotBlank() }
}
