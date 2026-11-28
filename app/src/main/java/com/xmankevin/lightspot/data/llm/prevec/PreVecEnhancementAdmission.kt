package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

/**
 * 增强预向量化只融合「向量已经写好之后才到的」收藏一句话或译文。
 * 标准预向量化写向量时已经把当时的一句话和标签编进去了，不能因为还没登记已增强再整批做一遍。
 */
internal data class EnhancementAdmission(
    val needsBlend: Boolean,
    val alreadyCoveredByBaseVector: Boolean,
)

internal fun admitEnhancement(
    vectorUpdatedAtMs: Long?,
    summaryGeneratedAtMs: Long?,
    translationGeneratedAtMs: Long?,
    hasSummaryText: Boolean,
    hasTranslationText: Boolean,
): EnhancementAdmission {
    if (!hasSummaryText && !hasTranslationText) {
        return EnhancementAdmission(needsBlend = false, alreadyCoveredByBaseVector = false)
    }
    val materialAt = listOfNotNull(
        summaryGeneratedAtMs?.takeIf { hasSummaryText && it > 0L },
        translationGeneratedAtMs?.takeIf { hasTranslationText && it > 0L },
    ).maxOrNull()
    val vectorAt = vectorUpdatedAtMs?.takeIf { it > 0L }
    if (vectorAt == null || materialAt == null) {
        return EnhancementAdmission(needsBlend = false, alreadyCoveredByBaseVector = false)
    }
    return if (materialAt > vectorAt) {
        EnhancementAdmission(needsBlend = true, alreadyCoveredByBaseVector = false)
    } else {
        EnhancementAdmission(needsBlend = false, alreadyCoveredByBaseVector = true)
    }
}

internal fun favoriteSummaryHasEnhancementText(entry: FavoriteAutoSummaryEntry?): Boolean =
    entry?.hasSuccessfulEnhancePayload() == true

internal fun translationHasEnhancementText(entry: TranslationCacheEntry?): Boolean {
    if (entry == null) return false
    return entry.translatedTitle.isNotBlank() || entry.translatedBody.isNotBlank()
}

internal data class EnhancementSelection(
    val needsBlend: List<FeedItem>,
    val coveredByBaseVector: Set<String>,
)

internal fun selectEnhancement(
    items: List<FeedItem>,
    existingIds: Set<String>,
    enhancedLinks: Set<String>,
    summaryByLink: Map<String, FavoriteAutoSummaryEntry>,
    translationByLink: Map<String, TranslationCacheEntry>,
    vectorUpdatedAtMs: Map<String, Long>,
): EnhancementSelection {
    val needs = ArrayList<FeedItem>()
    val covered = LinkedHashSet<String>()
    for (item in items) {
        if (item.link !in existingIds || item.link in enhancedLinks) continue
        val summary = summaryByLink[item.link]
        val translation = translationByLink[item.link]
        val admission = admitEnhancement(
            vectorUpdatedAtMs = vectorUpdatedAtMs[item.link],
            summaryGeneratedAtMs = summary?.generatedAt,
            translationGeneratedAtMs = translation?.generatedAt,
            hasSummaryText = favoriteSummaryHasEnhancementText(summary),
            hasTranslationText = translationHasEnhancementText(translation),
        )
        when {
            admission.needsBlend -> needs.add(item)
            admission.alreadyCoveredByBaseVector -> covered.add(item.link)
        }
    }
    return EnhancementSelection(needsBlend = needs, coveredByBaseVector = covered)
}
