package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import kotlinx.serialization.Serializable

/**
 * 读者 AI 画像持久化快照：A 层自然语言总结 + B 层关注/NI 结构化特征 + C 层计数。
 */
@Serializable
data class AiUserProfile(
    val readerSummary: String = "",
    val topFollowTopics: List<String> = emptyList(),
    val topFollowTags: List<String> = emptyList(),
    val notInterestedThemes: List<String> = emptyList(),
    val notInterestedSampleTitles: List<String> = emptyList(),
    val followTopicCount: Int = 0,
    val followTagMappingCount: Int = 0,
    val notInterestedLinkCount: Int = 0,
    val notInterestedVectorCount: Int = 0,
    val generatedAtMillis: Long = 0L,
    val profileVersion: Int = 1,
    /** H0b：最后一次同步 B-关注 + 关注侧 C 的时间（通常 = 快照 updatedAtMillis）。 */
    val followLayerSyncedAtMillis: Long = 0L,
    /** H0b：供 A-only LLM 阅读；写 A 成功后清空。 */
    val followLayerDiffHint: String = "",
    /** B-阅读：有效阅读事实列表（≥3s 关页写入）。 */
    val readingFacts: List<AiProfileReadingFactRecord> = emptyList(),
    val readingFactsUpdatedAtMillis: Long = 0L,
    /** D 层：阅读洞察周期快照，与画像同一份物理存储。 */
    val readingInsightSnapshots: List<ReadingInsightSnapshot> = emptyList(),
) {
    fun hasFollowBLayer(): Boolean =
        topFollowTopics.isNotEmpty() || topFollowTags.isNotEmpty()

    fun hasNiBLayer(): Boolean =
        notInterestedThemes.isNotEmpty() || notInterestedSampleTitles.isNotEmpty()

    fun hasReaderSummary(): Boolean = readerSummary.isNotBlank()

    fun hasReadingFactsLayer(): Boolean = readingFacts.isNotEmpty()
}

/** 是否已有落库画像（用于分类完成后选择增量 vs 全量）。 */
fun AiUserProfile?.hasPersistedProfile(): Boolean =
    this != null && (
        generatedAtMillis > 0L ||
            hasReaderSummary() ||
            hasFollowBLayer() ||
            hasNiBLayer()
        )

/**
 * 主题分类排队画像：有历史 → 关注侧增量；无历史 → 全量重建。
 * 清理画像 pending 时 → [AfterCleanup]（M5）。
 */
fun resolveAiProfileTriggerAfterClassification(profile: AiUserProfile?): AiProfileRefreshTrigger =
    resolveAiProfileTriggerAfterClassification(profile, pendingFullRefreshAfterCleanup = false)

/** 主题分类后的增量刷新：Runner 仅 A；B-关注 + 关注侧 C 由 H0b 预写。 */
fun isClassificationIncrementalProfileRefresh(trigger: AiProfileRefreshTrigger): Boolean =
    trigger == AiProfileRefreshTrigger.IncrementalAfterClassification

/** H0c：纯 NI 增量 — 冻结 B-关注 + 关注侧 C（不含 FollowAndNi）。 */
fun isNiOnlyIncrementalProfileRefresh(trigger: AiProfileRefreshTrigger): Boolean =
    trigger == AiProfileRefreshTrigger.IncrementalNiConsolidation ||
        trigger == AiProfileRefreshTrigger.IncrementalNiRemoval

/** B-阅读增量 — 冻结 B-关注、B-NI、C；仅重算 A。 */
fun isReadingFactsOnlyIncrementalProfileRefresh(trigger: AiProfileRefreshTrigger): Boolean =
    trigger == AiProfileRefreshTrigger.IncrementalReadingFacts

fun resolveAiProfileTriggerAfterClassification(
    profile: AiUserProfile?,
    pendingFullRefreshAfterCleanup: Boolean = false,
): AiProfileRefreshTrigger {
    if (pendingFullRefreshAfterCleanup) {
        return AiProfileRefreshTrigger.AfterCleanup
    }
    return if (profile.hasPersistedProfile()) {
        AiProfileRefreshTrigger.IncrementalAfterClassification
    } else {
        AiProfileRefreshTrigger.FullAfterClassification
    }
}

fun resolveNiCountsForProfileRefresh(
    previous: AiUserProfile?,
    trigger: AiProfileRefreshTrigger,
    liveLinkCount: Int,
    liveVectorCount: Int,
): Pair<Int, Int> {
    if (liveLinkCount == 0) return 0 to 0
    if (
        (isClassificationIncrementalProfileRefresh(trigger) ||
            isReadingFactsOnlyIncrementalProfileRefresh(trigger)) &&
        previous != null
    ) {
        return previous.notInterestedLinkCount to previous.notInterestedVectorCount
    }
    return liveLinkCount to liveVectorCount
}

/** 稍后读 7.1 / 7.2：有落库画像时不读「关注主题（额外）」与「不感兴趣（额外）」。 */
fun AiUserProfile?.useExtraFollowAndNiForReadLater(): Boolean = !hasPersistedProfile()

/** 稍后读排序 prompt 用的读者背景与 NI 附加块（与 §7.2 一致）。 */
@Serializable
data class ReadLaterSortPromptExtras(
    val followBlock: String,
    val notInterestedLinks: Set<String>,
    val affinityByLink: Map<String, Float>,
)

/** AI 主题侧 Top10/20 字面匹配兜底（无 LLM）。 */
@Serializable
data class FollowAttentionMatchSnapshot(
    val topFollowTopics: List<String> = emptyList(),
    val topFollowTags: List<String> = emptyList(),
    val followTopicCount: Int = 0,
    val followTagMappingCount: Int = 0,
    val updatedAtMillis: Long = 0L,
)

/** 消费方字面匹配子集（画像 B-关注 优先，否则 snapshot）。 */
@Serializable
data class FollowMatchSlice(
    val topicNamesForMatch: Set<String>,
    val tagsForMatch: Set<String>,
    val topicFollowCount: Int,
    val tagFollowCount: Int,
)

@Serializable
enum class AiProfileRefreshTrigger {
    /** 主题分类完成后、本地尚无画像时的首次/重建全量。 */
    FullAfterClassification,
    /** 主题分类完成后、已有画像：Runner 仅 A；B+C 由 H0b 预写。 */
    IncrementalAfterClassification,
    /** 推理期间关注与不感兴趣同时变化：一次性刷新 A + B-关注 + B-NI + C。 */
    IncrementalFollowAndNi,
    IncrementalFavoriteRemoval,
    /** 新增 NI 且向量整理完成后：主要更新 B-NI 与 A 层文案（带上一轮总结 + 增量 hint）。 */
    IncrementalNiConsolidation,
    IncrementalNiRemoval,
    ManualRefresh,
    AfterCleanup,
    /** B-阅读变化：仅重算 A，冻结 B-关注/B-NI/C。 */
    IncrementalReadingFacts,
    /** 每日首次进应用、分流前时机标记（Scheduler 解析为全量或增量）。 */
    DailyBeforeInboxTriage,
}

/** 云端 AI 画像全量重建（无上一轮增量 hint 或清理后重写）→ Pro；其余增量 → Flash。 */
fun AiProfileRefreshTrigger.isFullCloudRebuild(): Boolean = when (this) {
    AiProfileRefreshTrigger.FullAfterClassification,
    AiProfileRefreshTrigger.ManualRefresh,
    AiProfileRefreshTrigger.AfterCleanup,
    -> true
    AiProfileRefreshTrigger.IncrementalAfterClassification,
    AiProfileRefreshTrigger.IncrementalFollowAndNi,
    AiProfileRefreshTrigger.IncrementalFavoriteRemoval,
    AiProfileRefreshTrigger.IncrementalNiConsolidation,
    AiProfileRefreshTrigger.IncrementalNiRemoval,
    AiProfileRefreshTrigger.IncrementalReadingFacts,
    -> false
    AiProfileRefreshTrigger.DailyBeforeInboxTriage,
    -> false
}

/**
 * NI 向量整理完成后应触发的画像刷新类型：
 * - 清理后 pending 全量 → [AfterCleanup]（无增量 hint，重写 A）
 * - 否则 → [IncrementalNiConsolidation]
 *
 * 调用方在返回 [AfterCleanup] 后须自行 [AiUserProfileDataStore.consumePendingFullRefreshAfterCleanup]。
 */
fun resolveAiProfileTriggerAfterNiConsolidation(
    pendingFullRefreshAfterCleanup: Boolean,
): AiProfileRefreshTrigger =
    if (pendingFullRefreshAfterCleanup) {
        AiProfileRefreshTrigger.AfterCleanup
    } else {
        AiProfileRefreshTrigger.IncrementalNiConsolidation
    }
