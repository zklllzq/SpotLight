package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.cli.UnfinishedCapabilityCommandGate
import com.xmankevin.lightspot.ui.FeatureFlags

/** AI 能力管理页单个能力组的展示行模型（由 [LlmSettingsUiState] 纯换算得到）。 */
internal data class AiCapabilityRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val currentChoice: String?,
    val choiceLabelOverride: String? = null,
    val forcedLevelDisplay: String,
)

internal fun aiCapabilityChoiceLabel(c: String?) = when (c) {
    ModelChoice.ALWAYS_ON_DEVICE -> "始终使用端侧"
    ModelChoice.ON_DEVICE_WHEN_OFFLINE -> "无网络时端侧"
    ModelChoice.DISABLED -> "不运行"
    ModelChoice.CLOUD_TEXT_SYSTEM_TTS -> "端云协同"
    ModelChoice.CLOUD_ONLY -> "始终使用云端"
    else -> "始终使用云端"
}

private fun forcedLevelLabel(level: Int) = ForcedBackendTier.label(level)

/** 单能力行（AI 摘要 / 收藏 / 翻译 / 分类 / 搜索 / 播客）。 */
internal fun aiCapabilityBaseRows(uiState: LlmSettingsUiState): List<AiCapabilityRow> = listOf(
    AiCapabilityRow(
        id = "multi",
        title = "AI 摘要",
        subtitle = "多篇聚合生成当日/周期摘要",
        currentChoice = uiState.choiceMulti,
        forcedLevelDisplay = forcedLevelLabel(uiState.capabilityForcedLevels[AiCapability.MULTI_SUMMARY.key] ?: 0)
    ),
    AiCapabilityRow(
        id = "favorite",
        title = "AI 收藏",
        subtitle = "收藏内容生成一句话总结与标签",
        currentChoice = uiState.choiceFavorite,
        forcedLevelDisplay = forcedLevelLabel(uiState.capabilityForcedLevels[AiCapability.FAVORITE_SUMMARY.key] ?: 0)
    ),
    AiCapabilityRow(
        id = "translation",
        title = "AI 翻译",
        subtitle = "将文章标题与正文翻译为系统语言",
        currentChoice = uiState.choiceTranslation,
        forcedLevelDisplay = forcedLevelLabel(uiState.capabilityForcedLevels[AiCapability.TRANSLATION.key] ?: 0)
    ),
    AiCapabilityRow(
        id = "topic_classify",
        title = "AI 分类",
        subtitle = "按主题自动归类并支持主题流转",
        currentChoice = uiState.choiceTopicClassify,
        forcedLevelDisplay = forcedLevelLabel(uiState.capabilityForcedLevels[AiCapability.AI_TOPIC_CLASSIFY.key] ?: 0)
    ),
    AiCapabilityRow(
        id = "semantic_search",
        title = "AI 搜索",
        subtitle = "语义召回相关文章并重排结果",
        currentChoice = uiState.choiceSemanticSearch,
        forcedLevelDisplay = forcedLevelLabel(uiState.capabilityForcedLevels[AiCapability.SEMANTIC_SEARCH.key] ?: 0)
    ),
    AiCapabilityRow(
        id = "podcast",
        title = "AI 播客",
        subtitle = "生成播客文案并进行语音合成，其中云端合成为双人播客，端云协同/端侧合成为单人播客",
        currentChoice = uiState.choicePodcast,
        forcedLevelDisplay = forcedLevelLabel(uiState.capabilityForcedLevels[AiCapability.PODCAST.key] ?: 0)
    ),
)

private fun groupChoiceDistinct(uiState: LlmSettingsUiState, groupId: String): List<String> =
    LlmSettingsViewModel.mergedCapabilityGroups.getValue(groupId)
        .map { uiState.capabilityChoices[it.key] ?: it.defaultChoice }
        .distinct()

private fun groupForcedDistinct(uiState: LlmSettingsUiState, groupId: String): List<Int> =
    LlmSettingsViewModel.mergedCapabilityGroups.getValue(groupId)
        .map { uiState.capabilityForcedLevels[it.key] ?: 0 }
        .distinct()

/** 合并能力组行（速览 / 分流 / 画像 / 主题跟进 / 问题与研究 / 回顾与认知洞察）。 */
internal fun aiCapabilityMergedRows(uiState: LlmSettingsUiState): List<AiCapabilityRow> {
    val rows = aiCapabilityMergedRowsUnfiltered(uiState)
    if (FeatureFlags.showResearchTools) return rows
    return rows.filterNot { it.id in UnfinishedCapabilityCommandGate.hiddenRowIds }
}

private fun aiCapabilityMergedRowsUnfiltered(uiState: LlmSettingsUiState): List<AiCapabilityRow> = listOf(
    AiCapabilityRow(
        id = "capability_group:article_decision",
        title = "AI 速览",
        subtitle = "快速预览单篇资讯的信息",
        currentChoice = run {
            val v = groupChoiceDistinct(uiState, "article_decision")
            if (v.size == 1) v.first() else null
        },
        choiceLabelOverride = run {
            val v = groupChoiceDistinct(uiState, "article_decision")
            if (v.size == 1) null else "混合配置（按子能力）"
        },
        forcedLevelDisplay = run {
            val lv = groupForcedDistinct(uiState, "article_decision")
            if (lv.size == 1) forcedLevelLabel(lv.first()) else "混合配置（按子能力）"
        }
    ),
    AiCapabilityRow(
        id = "capability_group:inbox_triage",
        title = "AI 分流",
        subtitle = "分流 24 小时内未读资讯",
        currentChoice = run {
            val v = groupChoiceDistinct(uiState, "inbox_triage")
            if (v.size == 1) v.first() else null
        },
        choiceLabelOverride = run {
            val v = groupChoiceDistinct(uiState, "inbox_triage")
            if (v.size == 1) null else "混合配置（按子能力）"
        },
        forcedLevelDisplay = run {
            val lv = groupForcedDistinct(uiState, "inbox_triage")
            if (lv.size == 1) forcedLevelLabel(lv.first()) else "混合配置（按子能力）"
        }
    ),
    AiCapabilityRow(
        id = "capability:${AiCapability.AI_USER_PROFILE.key}",
        title = "AI 画像",
        subtitle = "读者关注与不感兴趣画像，供分流与速览个性化",
        currentChoice = uiState.capabilityChoices[AiCapability.AI_USER_PROFILE.key]
            ?: AiCapability.AI_USER_PROFILE.defaultChoice,
        forcedLevelDisplay = forcedLevelLabel(
            uiState.capabilityForcedLevels[AiCapability.AI_USER_PROFILE.key] ?: 0
        ),
    ),
    AiCapabilityRow(
        id = "capability_group:topic_follow",
        title = "AI 主题跟进",
        subtitle = "主题时间线、分歧对照、缺失视角、关注对象分析",
        currentChoice = run {
            val v = groupChoiceDistinct(uiState, "topic_follow")
            if (v.size == 1) v.first() else null
        },
        choiceLabelOverride = run {
            val v = groupChoiceDistinct(uiState, "topic_follow")
            if (v.size == 1) null else "混合配置（按子能力）"
        },
        forcedLevelDisplay = run {
            val lv = groupForcedDistinct(uiState, "topic_follow")
            if (lv.size == 1) forcedLevelLabel(lv.first()) else "混合配置（按子能力）"
        }
    ),
    AiCapabilityRow(
        id = "capability_group:research_tracking",
        title = "AI 问题与研究",
        subtitle = "问题盒子进展回捞与研究简报生成",
        currentChoice = run {
            val v = groupChoiceDistinct(uiState, "research_tracking")
            if (v.size == 1) v.first() else null
        },
        choiceLabelOverride = run {
            val v = groupChoiceDistinct(uiState, "research_tracking")
            if (v.size == 1) null else "混合配置（按子能力）"
        },
        forcedLevelDisplay = run {
            val lv = groupForcedDistinct(uiState, "research_tracking")
            if (lv.size == 1) forcedLevelLabel(lv.first()) else "混合配置（按子能力）"
        }
    ),
    AiCapabilityRow(
        id = "capability_group:review_insight",
        title = "AI 回顾与认知洞察",
        subtitle = "读后回顾、认知地图、兴趣漂移与盲点发现",
        currentChoice = run {
            val v = groupChoiceDistinct(uiState, "review_insight")
            if (v.size == 1) v.first() else null
        },
        choiceLabelOverride = run {
            val v = groupChoiceDistinct(uiState, "review_insight")
            if (v.size == 1) null else "混合配置（按子能力）"
        },
        forcedLevelDisplay = run {
            val lv = groupForcedDistinct(uiState, "review_insight")
            if (lv.size == 1) forcedLevelLabel(lv.first()) else "混合配置（按子能力）"
        }
    ),
)

/** 「端侧后端」菜单当前选中档位；合并组内子能力档位不一致时返回 -1（无选中）。 */
internal fun aiCapabilityRowForcedLevel(item: AiCapabilityRow, uiState: LlmSettingsUiState): Int = when (item.id) {
    "multi" -> uiState.capabilityForcedLevels[AiCapability.MULTI_SUMMARY.key] ?: 0
    "favorite" -> uiState.capabilityForcedLevels[AiCapability.FAVORITE_SUMMARY.key] ?: 0
    "translation" -> uiState.capabilityForcedLevels[AiCapability.TRANSLATION.key] ?: 0
    "topic_classify" -> uiState.capabilityForcedLevels[AiCapability.AI_TOPIC_CLASSIFY.key] ?: 0
    "semantic_search" -> uiState.capabilityForcedLevels[AiCapability.SEMANTIC_SEARCH.key] ?: 0
    "podcast" -> uiState.capabilityForcedLevels[AiCapability.PODCAST.key] ?: 0
    else -> {
        if (item.id.startsWith("capability:")) {
            uiState.capabilityForcedLevels[item.id.removePrefix("capability:")] ?: 0
        } else if (item.id.startsWith("capability_group:")) {
            val groupId = item.id.removePrefix("capability_group:")
            val levels = LlmSettingsViewModel.mergedCapabilityGroups[groupId]
                ?.map { uiState.capabilityForcedLevels[it.key] ?: 0 }
                ?.distinct()
                .orEmpty()
            if (levels.size == 1) levels.first() else -1
        } else {
            0
        }
    }
}
