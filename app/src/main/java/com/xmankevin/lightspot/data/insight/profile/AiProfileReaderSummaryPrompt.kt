package com.xmankevin.lightspot.data.insight.profile
/** 端侧 / 云侧 AI 画像 readerSummary 生成共用文案。 */
object AiProfileReaderSummaryPrompt {

    const val SYSTEM =
        "你是 LightSpot 的读者画像助手。用温和、具体的第二人称（「你」）写读者画像，像朋友在概括阅读偏好。" +
            "只输出合法 JSON：readerSummary（简体中文）与 notInterestedThemes（字符串数组，最多 10 项）。"

    fun appendOutputRequirements(
        builder: StringBuilder,
        hasReadingFacts: Boolean,
        isIncremental: Boolean,
        hasNotInterestedRecords: Boolean = true,
    ) {
        builder.appendLine("输出要求：")
        builder.appendLine("1) 只输出一个 JSON 对象，不要 markdown 代码块、不要解释。")
        builder.appendLine("2) JSON 字段必须为：readerSummary(string)、notInterestedThemes(string[]，最多 10 项)。")
        builder.appendLine(
            "3) readerSummary 为 2～4 句完整段落，须同时体现：你常关注什么、通常会跳过/排斥什么、近期阅读习惯（若有阅读事实）；" +
                "用具体主题/领域词，避免「广泛涉猎」等空话。",
        )
        builder.appendLine("4) notInterestedThemes 须与【不感兴趣侧特征】一致，提炼短主题词，禁止空洞词。")
        if (!hasNotInterestedRecords) {
            builder.appendLine(
                "5) 【不感兴趣侧特征】显示条数为 0：notInterestedThemes 必须为 []；" +
                    "readerSummary 不得描述用户排斥、跳过或不感兴趣的主题/领域（含删除上轮总结中的此类表述）。",
            )
        }
        if (isIncremental && hasNotInterestedRecords) {
            builder.appendLine(
                "5) 【增量模式】须输出**完整可独立阅读**的全局画像，在上轮总结基础上修订；" +
                    "未变化的关注/排斥表述须保留原义，不得只写本次变化片段，不得删除仍有效的排斥倾向。",
            )
        }
        if (hasReadingFacts) {
            val nextIndex = when {
                !hasNotInterestedRecords && isIncremental -> "6"
                !hasNotInterestedRecords -> "6"
                isIncremental -> "6"
                else -> "5"
            }
            builder.appendLine(
                "$nextIndex) 须基于 B-阅读事实归纳阅读深度（扫读/深读）与 NOW/LATER/SKIP 一致性，禁止编造未出现的标题。",
            )
        }
        builder.appendLine("""格式示例：{"readerSummary":"...","notInterestedThemes":["主题1","主题2"]}""")
    }
}

/** 本地无不感兴趣记录时写入画像的增量/全量约束（含手动重新生成）。 */
internal fun buildNoNotInterestedRecordsProfileHint(
    trigger: AiProfileRefreshTrigger,
    followLayerDiffHint: String,
): String {
    val clearNiHint =
        "当前不感兴趣列表为空：notInterestedThemes 必须为 []；" +
            "readerSummary 不得描述用户排斥、跳过或不感兴趣的主题/领域，" +
            "若【上一轮总结】含此类表述须全部删除。"
    val triggerHint = when (trigger) {
        AiProfileRefreshTrigger.ManualRefresh,
        AiProfileRefreshTrigger.AfterCleanup,
        AiProfileRefreshTrigger.FullAfterClassification,
        -> "请根据最新特征完整重写读者画像（关注侧与阅读习惯可保留有效表述）。"
        AiProfileRefreshTrigger.IncrementalAfterClassification ->
            "本次仅主题/标签映射有变化：请在上轮完整总结基础上微调关注侧。"
        AiProfileRefreshTrigger.IncrementalReadingFacts ->
            "本次仅阅读事实有变化：请更新阅读习惯表述，不得保留已无效的排斥倾向。"
        else -> null
    }
    return buildString {
        append(clearNiHint)
        triggerHint?.let {
            append('\n')
            append(it)
        }
        if (followLayerDiffHint.isNotBlank()) {
            append('\n')
            append(followLayerDiffHint)
        }
    }
}

/** 增量触发且 B-NI 冻结时，落库沿用上一轮主题词（本地仍有不感兴趣记录时）。 */
fun shouldFreezeNotInterestedThemesInProfileOutput(
    trigger: AiProfileRefreshTrigger,
    previous: AiUserProfile?,
    liveNiLinkCount: Int,
): Boolean {
    if (liveNiLinkCount <= 0) return false
    if (previous == null) return false
    return isReadingFactsOnlyIncrementalProfileRefresh(trigger) ||
        isClassificationIncrementalProfileRefresh(trigger)
}

fun resolveNotInterestedThemesForProfileWrite(
    trigger: AiProfileRefreshTrigger,
    previous: AiUserProfile?,
    llmThemes: List<String>,
    fallbackThemes: List<String>,
    liveNiLinkCount: Int,
): List<String> {
    if (liveNiLinkCount <= 0) return emptyList()
    if (shouldFreezeNotInterestedThemesInProfileOutput(trigger, previous, liveNiLinkCount)) {
        return previous?.notInterestedThemes.orEmpty()
    }
    val fromLlm = llmThemes.filter { it.isNotBlank() }.distinct()
    if (fromLlm.isNotEmpty()) return fromLlm.take(10)
    return fallbackThemes.filter { it.isNotBlank() }.distinct().take(10)
}
