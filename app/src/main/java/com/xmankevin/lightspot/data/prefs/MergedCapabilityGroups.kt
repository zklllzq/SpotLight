package com.xmankevin.lightspot.data.prefs

/**
 * 在「AI 能力管理」中合并为一张卡的多能力子集；[groupId] 用于
 * [OnDeviceLlmDataStore] 的 `on_device_llm_variant_group_{id}` 单键存 Main|Main Lite。
 * 与 [LlmSettingsViewModel] 中展示分组保持一致。
 */
object MergedCapabilityGroups {
    val byId: Map<String, List<AiCapability>> = mapOf(
        "article_decision" to listOf(AiCapability.ARTICLE_QUICK_READ),
        "inbox_triage" to listOf(AiCapability.HOME_INBOX_TRIAGE),
        "topic_follow" to listOf(
            AiCapability.TOPIC_TIMELINE,
            AiCapability.TOPIC_DISAGREEMENT,
            AiCapability.TOPIC_MISSING_PERSPECTIVE,
            AiCapability.TOPIC_WATCHLIST_ANALYSIS
        ),
        "research_tracking" to listOf(
            AiCapability.QUESTION_BOX,
            AiCapability.BRIEF_BUILDER
        ),
        "review_insight" to listOf(
            AiCapability.HOME_AI_REVIEW,
            AiCapability.COGNITIVE_MAP,
            AiCapability.INTEREST_DRIFT
        )
    )

    /** 若 [cap] 属于某合并组，返回该组 [groupId]，否则 null（端侧模型 variant 用 per-capability 键）。 */
    fun groupIdFor(capability: AiCapability): String? =
        byId.entries.firstOrNull { capability in it.value }?.key
}

/** 与 DataStore 中 `on_device_llm_variant_*` 字符串一致。 */
object OnDeviceLlmVariant {
    const val MAIN = "MAIN"
    const val MAIN_LITE = "MAIN_LITE"

    /** 1.4.7.16：Main Lite 已拆除，读写一律 MAIN。 */
    fun forceMain(@Suppress("UNUSED_PARAMETER") raw: String? = null): String = MAIN
}

/**
 * 旧版 forced_level 1–5（L1–L5）→ 1.4.3.05 起 0–3：0 自动, 1 NPU, 2 GPU, 3 CPU.
 */
fun mapLegacyForcedLevelToTierV14305(old: Int): Int = when (old) {
    0 -> 0
    1, 2, 3 -> 1
    4 -> 2
    5 -> 3
    else -> 0
}
