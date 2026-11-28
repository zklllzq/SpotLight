package com.xmankevin.lightspot.data.insight.profile
data class AiProfilePendingChanges(
    val classificationFollow: Boolean = false,
    val favoriteFollow: Boolean = false,
    val niSide: Boolean = false,
    /** 仅当 [niSide] 且从未发生 NI 新增/整理时，解析为 [AiProfileRefreshTrigger.IncrementalNiRemoval]。 */
    val niRemovalOnly: Boolean = true,
    val readingFactsSide: Boolean = false,
    val fullRebuild: AiProfileRefreshTrigger? = null,
) {
    val followSide: Boolean get() = classificationFollow || favoriteFollow

    val isEmpty: Boolean get() = fullRebuild == null && !followSide && !niSide && !readingFactsSide

    fun merge(other: AiProfilePendingChanges): AiProfilePendingChanges {
        if (other.isEmpty) return this
        if (isEmpty) return other
        val mergedNi = niSide || other.niSide
        return AiProfilePendingChanges(
            classificationFollow = classificationFollow || other.classificationFollow,
            favoriteFollow = favoriteFollow || other.favoriteFollow,
            niSide = mergedNi,
            niRemovalOnly = when {
                !mergedNi -> true
                niSide && other.niSide -> niRemovalOnly && other.niRemovalOnly
                niSide -> niRemovalOnly
                else -> other.niRemovalOnly
            },
            readingFactsSide = readingFactsSide || other.readingFactsSide,
            fullRebuild = mergeFullRebuildTrigger(fullRebuild, other.fullRebuild),
        )
    }

    /** 解析为单次 [AiProfileRefreshTrigger]；无法解析时返回 null。 */
    fun toTrigger(): AiProfileRefreshTrigger? {
        fullRebuild?.let { return it }
        return when {
            followSide && niSide -> AiProfileRefreshTrigger.IncrementalFollowAndNi
            classificationFollow && !favoriteFollow ->
                AiProfileRefreshTrigger.IncrementalAfterClassification
            followSide -> AiProfileRefreshTrigger.IncrementalFavoriteRemoval
            niSide && niRemovalOnly -> AiProfileRefreshTrigger.IncrementalNiRemoval
            niSide -> AiProfileRefreshTrigger.IncrementalNiConsolidation
            readingFactsSide -> AiProfileRefreshTrigger.IncrementalReadingFacts
            else -> null
        }
    }
}

fun AiProfileRefreshTrigger.toPendingDelta(): AiProfilePendingChanges = when (this) {
    AiProfileRefreshTrigger.FullAfterClassification,
    AiProfileRefreshTrigger.ManualRefresh,
    AiProfileRefreshTrigger.AfterCleanup,
    AiProfileRefreshTrigger.DailyBeforeInboxTriage,
    -> AiProfilePendingChanges(fullRebuild = this)

    AiProfileRefreshTrigger.IncrementalAfterClassification ->
        AiProfilePendingChanges(classificationFollow = true)

    AiProfileRefreshTrigger.IncrementalFavoriteRemoval ->
        AiProfilePendingChanges(favoriteFollow = true)

    AiProfileRefreshTrigger.IncrementalNiConsolidation,
    AiProfileRefreshTrigger.IncrementalFollowAndNi,
    -> AiProfilePendingChanges(niSide = true, niRemovalOnly = false)

    AiProfileRefreshTrigger.IncrementalNiRemoval ->
        AiProfilePendingChanges(niSide = true, niRemovalOnly = true)

    AiProfileRefreshTrigger.IncrementalReadingFacts ->
        AiProfilePendingChanges(readingFactsSide = true)
}

/** 全量类 trigger 合并：清理后全量优先于其它全量。 */
private fun mergeFullRebuildTrigger(
    existing: AiProfileRefreshTrigger?,
    incoming: AiProfileRefreshTrigger?,
): AiProfileRefreshTrigger? {
    if (incoming == AiProfileRefreshTrigger.AfterCleanup) return incoming
    if (existing == AiProfileRefreshTrigger.AfterCleanup) return existing
    return incoming ?: existing
}

/** B-NI merge 策略：关注+NI 联合增量按 NI 整理增量合并。 */
fun niMergeTriggerForProfileRefresh(trigger: AiProfileRefreshTrigger): AiProfileRefreshTrigger =
    when (trigger) {
        AiProfileRefreshTrigger.IncrementalFollowAndNi ->
            AiProfileRefreshTrigger.IncrementalNiConsolidation
        else -> trigger
    }
