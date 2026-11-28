package com.xmankevin.lightspot.data.insight.profile
/** 阅读事实已写入且画像 [generatedAtMillis] 不早于 [readingFactsUpdatedAtMillis]。 */
fun isReadingFactsProfileAlreadySynced(profile: AiUserProfile?): Boolean {
    val persisted = profile?.takeIf { it.hasPersistedProfile() } ?: return false
    return persisted.readingFactsUpdatedAtMillis <= persisted.generatedAtMillis
}

/** 每日分流前：解析实际应执行的画像刷新 trigger；null 表示跳过 LLM。 */
fun resolveDailyBeforeInboxTriageTrigger(
    profile: AiUserProfile?,
    pending: AiProfilePendingChanges,
): AiProfileRefreshTrigger? {
    val persisted = profile?.takeIf { it.hasPersistedProfile() }
        ?: return AiProfileRefreshTrigger.FullAfterClassification
    val pendingTrigger = pending.toTrigger()
    if (pendingTrigger != null && pendingTrigger != AiProfileRefreshTrigger.IncrementalReadingFacts) {
        return pendingTrigger
    }
    if (!isReadingFactsProfileAlreadySynced(persisted)) {
        return AiProfileRefreshTrigger.IncrementalReadingFacts
    }
    return null
}

/**
 * 阅读事实写入后是否应触发画像增量刷新：
 * 距上次画像生成累计 ≥ [READING_FACTS_REFRESH_MIN_NEW_FACTS] 条新事实才触发，
 * 不足阈值的事实由下一次任意画像运行顺带同步、或由每日分流前兜底。
 */
fun shouldEnqueueReadingFactsProfileRefresh(
    previousGeneratedAtMillis: Long,
    readingFacts: List<AiProfileReadingFactRecord>,
    readingFactsUpdatedAtMillis: Long,
): Boolean {
    if (readingFactsUpdatedAtMillis <= previousGeneratedAtMillis) return false
    return readingFacts.count { it.lastReadAtMillis > previousGeneratedAtMillis } >=
        READING_FACTS_REFRESH_MIN_NEW_FACTS
}

/** 本次 trigger 是否已无必要执行（阅读事实增量且已同步；分类/取消收藏后关注侧无 diff 且阅读事实已同步）。 */
fun shouldSkipAiProfileRefresh(
    trigger: AiProfileRefreshTrigger,
    profile: AiUserProfile?,
): Boolean {
    if (trigger == AiProfileRefreshTrigger.IncrementalReadingFacts &&
        isReadingFactsProfileAlreadySynced(profile)
    ) {
        return true
    }
    val persisted = profile?.takeIf { it.hasPersistedProfile() } ?: return false
    if (trigger == AiProfileRefreshTrigger.IncrementalAfterClassification ||
        trigger == AiProfileRefreshTrigger.IncrementalFavoriteRemoval
    ) {
        if (persisted.followLayerDiffHint.trim().isBlank() &&
            isReadingFactsProfileAlreadySynced(persisted)
        ) {
            return true
        }
    }
    return false
}
