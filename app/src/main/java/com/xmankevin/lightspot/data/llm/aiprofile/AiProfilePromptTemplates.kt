package com.xmankevin.lightspot.data.llm.aiprofile

import com.xmankevin.lightspot.data.insight.profile.AiProfileNiFeatures
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.buildNoNotInterestedRecordsProfileHint
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationUserContext
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType

/**
 * 画像 prompt 的结构化特征块与增量说明文案：关注侧 / 不感兴趣侧 / 增量修订提示。
 * 纯字符串拼接，不碰 Router 与 DataStore；由 [AiProfileRunner] 组装成端侧 / 云端 userPrompt。
 */

internal fun buildAiProfileIncrementalHint(
    trigger: AiProfileRefreshTrigger,
    followLayerDiffHint: String,
    liveNiLinkCount: Int,
): String? {
    if (liveNiLinkCount <= 0) {
        return buildNoNotInterestedRecordsProfileHint(trigger, followLayerDiffHint)
    }
    val base = when (trigger) {
        AiProfileRefreshTrigger.IncrementalFavoriteRemoval ->
            "本次仅收藏偏好有变化：请在上轮完整总结基础上微调关注侧；排斥侧与未变表述须保留。"
        AiProfileRefreshTrigger.IncrementalNiRemoval ->
            "本次仅不感兴趣列表有变化：请在上轮完整总结基础上微调排斥侧；关注侧须保留。"
        AiProfileRefreshTrigger.IncrementalNiConsolidation ->
            "本次新增不感兴趣条目：请在上轮完整总结基础上更新排斥侧，输出仍须是全局可读画像。"
        AiProfileRefreshTrigger.IncrementalAfterClassification ->
            "本次仅主题/标签映射有变化：请在上轮完整总结基础上微调关注侧；排斥侧表述保持与上轮一致。"
        AiProfileRefreshTrigger.IncrementalFollowAndNi ->
            "本次关注与不感兴趣均有变化：请在上轮完整总结基础上同时修订，输出须为完整全局画像。"
        AiProfileRefreshTrigger.IncrementalReadingFacts ->
            "本次仅阅读事实有变化：请在上轮**完整总结**基础上更新阅读习惯与深度表述；" +
                "关注倾向与排斥倾向（不感兴趣）须**原义保留**，不得删减或弱化。"
        else -> null
    } ?: return followLayerDiffHint.takeIf { it.isNotBlank() }
    if (followLayerDiffHint.isBlank()) return base
    return "$base\n$followLayerDiffHint"
}

internal fun buildAiProfileFollowBlock(
    topTopics: List<String>,
    topTags: List<String>,
    topicCount: Int,
    tagCount: Int,
    ctx: TopicClassificationUserContext,
): String = buildString {
    appendLine("有效主题名=$topicCount；标签—主题映射=$tagCount")
    if (ctx.customTopics.isNotEmpty()) {
        appendLine("自定义主题：${ctx.customTopics.sorted().joinToString("、")}")
    }
    if (topTopics.isNotEmpty()) appendLine("Top 主题：${topTopics.joinToString("、")}")
    if (topTags.isNotEmpty()) appendLine("Top 标签：${topTags.joinToString("、")}")
    if (ctx.hiddenTags.isNotEmpty()) appendLine("（存在 ${ctx.hiddenTags.size} 个隐藏标签，不在匹配中使用）")
}.trim()

internal fun buildAiProfileNiBlock(features: AiProfileNiFeatures, linkCount: Int, vectorCount: Int): String =
    buildString {
        appendLine("不感兴趣条数=$linkCount；已向量化=$vectorCount")
        if (linkCount == 0) {
            appendLine("（当前无用户标注的不感兴趣记录；禁止输出排斥主题或编造跳过倾向）")
        } else {
            if (features.reasonTypeCounts.isNotEmpty()) {
                val distribution = features.reasonTypeCounts.entries
                    .sortedByDescending { it.value }
                    .joinToString("、") { (type, count) ->
                        "${NotInterestedReasonType.displayLabel(type)}=$count"
                    }
                appendLine("用户标注方向分布：$distribution")
            }
            if (features.userAnnotatedThemes.isNotEmpty()) {
                appendLine("用户标注主题/主体：${features.userAnnotatedThemes.joinToString("、")}")
            }
            if (features.noteSamples.isNotEmpty()) {
                appendLine("用户备注摘要：${features.noteSamples.joinToString("；")}")
            }
            if (features.themes.isNotEmpty()) {
                appendLine("主题概括：${features.themes.joinToString("、")}")
            }
            if (features.sampleTitles.isNotEmpty()) {
                appendLine("样例标题：${features.sampleTitles.joinToString("；")}")
            }
        }
    }.trim()
