package com.xmankevin.lightspot.data.insight.follow

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.FollowAttentionMatchSnapshot
import com.xmankevin.lightspot.data.insight.profile.isNiOnlyIncrementalProfileRefresh
import com.xmankevin.lightspot.data.insight.profile.isReadingFactsOnlyIncrementalProfileRefresh
import com.xmankevin.lightspot.data.insight.store.InsightStoreGraph
/** A-only 判定：H0b 写入时间与 snapshot 对齐容差（毫秒）。 */
const val FOLLOW_LAYER_SYNC_EPSILON_MS = 1_000L

enum class FollowLayerWriteMode {
    /** 沿用 previous 落库 B-关注 + 关注侧 C（A-only / H0c NI-only）。 */
    SkipFollowLayer,
    /** 当场 computeForProfile + computeRankInputs 写关注侧。 */
    RewriteFollowLayer,
}

fun resolveFollowLayerWriteMode(
    trigger: AiProfileRefreshTrigger,
    previous: AiUserProfile?,
    snapshotUpdatedAtMillis: Long,
): FollowLayerWriteMode {
    if (previous == null) return FollowLayerWriteMode.RewriteFollowLayer
    if (isNiOnlyIncrementalProfileRefresh(trigger) ||
        isReadingFactsOnlyIncrementalProfileRefresh(trigger)
    ) {
        return FollowLayerWriteMode.SkipFollowLayer
    }
    val classificationOrFavorite =
        trigger == AiProfileRefreshTrigger.IncrementalAfterClassification ||
            trigger == AiProfileRefreshTrigger.IncrementalFavoriteRemoval
    if (classificationOrFavorite) {
        val syncedAt = previous.followLayerSyncedAtMillis
        if (syncedAt > 0L &&
            syncedAt >= snapshotUpdatedAtMillis - FOLLOW_LAYER_SYNC_EPSILON_MS
        ) {
            return FollowLayerWriteMode.SkipFollowLayer
        }
    }
    return FollowLayerWriteMode.RewriteFollowLayer
}

fun buildFollowLayerDiffHint(
    old: AiUserProfile?,
    newTopics: List<String>,
    newTags: List<String>,
    newTopicCount: Int,
    newTagCount: Int,
): String {
    val oldTopics = old?.topFollowTopics?.toSet().orEmpty()
    val oldTags = old?.topFollowTags?.toSet().orEmpty()
    val addedTopics = newTopics.filter { it !in oldTopics }
    val removedTopics = oldTopics.filter { it !in newTopics.toSet() }
    val addedTags = newTags.filter { it !in oldTags }
    val removedTags = oldTags.filter { it !in newTags.toSet() }
    val oldTopicCount = old?.followTopicCount ?: 0
    val oldTagCount = old?.followTagMappingCount ?: 0
    val countChanged = oldTopicCount != newTopicCount || oldTagCount != newTagCount
    if (
        addedTopics.isEmpty() && removedTopics.isEmpty() &&
        addedTags.isEmpty() && removedTags.isEmpty() && !countChanged
    ) {
        return ""
    }
    return buildString {
        appendLine("【关注侧 Top 变更】")
        appendLine("- 新增主题：${addedTopics.joinToString("、").ifBlank { "（无）" }}")
        appendLine("- 移除主题：${removedTopics.joinToString("、").ifBlank { "（无）" }}")
        appendLine("- 新增标签：${addedTags.joinToString("、").ifBlank { "（无）" }}")
        appendLine("- 移除标签：${removedTags.joinToString("、").ifBlank { "（无）" }}")
        if (countChanged) {
            appendLine("- 有效主题总数：$oldTopicCount → $newTopicCount；标签—主题映射条数：$oldTagCount → $newTagCount")
        }
    }.trim()
}

/** H0b：快照刷新后 patch 画像 B-关注 + 关注侧 C；不 bump generatedAtMillis、不动 A/B-NI/NI 侧 C。 */
suspend fun syncProfileFollowLayerFromRank(
    snapshot: FollowAttentionMatchSnapshot,
    topTopics: List<String>,
    topTags: List<String>,
    topicCount: Int,
    tagCount: Int,
) {
    val old = InsightStoreGraph.require().aiUserProfileDataStore.getProfile() ?: return
    val hint = buildFollowLayerDiffHint(old, topTopics, topTags, topicCount, tagCount)
    InsightStoreGraph.require().aiUserProfileDataStore.updateProfile { current ->
        (current ?: old).copy(
            topFollowTopics = topTopics,
            topFollowTags = topTags,
            followTopicCount = topicCount,
            followTagMappingCount = tagCount,
            followLayerSyncedAtMillis = snapshot.updatedAtMillis,
            followLayerDiffHint = hint,
        )
    }
}
