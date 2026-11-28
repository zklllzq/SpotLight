package com.xmankevin.lightspot.data.prefs

/**
 * AI 能力标识：用于“逐能力模型选择”与自动化测试覆盖矩阵。
 */
enum class AiCapability(
    val key: String,
    val displayName: String,
    val group: String,
    val defaultChoice: String,
    /** 实验能力：设置页「AI 能力管理」不订阅 / 不展示其运行方式；仅 Runner 与调用方门控引用。 */
    val experimental: Boolean = false,
) {
    /**
     * 列表多文摘要能力（与 [OnDeviceLlmDataStore.modelChoiceMultiSummary] 同源键）：
     * **每日简报**、**7 天档案**、首页统一摘要区第三张 **「收藏摘要」聚合卡片**（基于多篇收藏资讯的综合分析）。
     */
    MULTI_SUMMARY("multi_summary", "AI 摘要", "摘要与标签", ModelChoice.CLOUD_ONLY),
    /** **单篇收藏**的一句话总结与标签（与「收藏摘要」聚合卡区分，见 [MULTI_SUMMARY]）。 */
    FAVORITE_SUMMARY("favorite_summary", "AI 收藏", "摘要与标签", ModelChoice.CLOUD_ONLY),
    /** 全文翻译 */
    TRANSLATION("translation", "AI 翻译", "摘要与标签", ModelChoice.CLOUD_ONLY),
    /** 主题自动归类 / 流转 */
    AI_TOPIC_CLASSIFY("topic_classify", "AI 分类", "摘要与标签", ModelChoice.CLOUD_ONLY),
    /** 首页语义搜索与重排 */
    SEMANTIC_SEARCH("semantic_search", "AI 搜索", "搜索与发现", ModelChoice.CLOUD_ONLY),
    /** 播客文案与合成 */
    PODCAST("podcast", "AI 播客", "播客", ModelChoice.ON_DEVICE_WHEN_OFFLINE),

    ARTICLE_QUICK_READ("article_quick_read", "AI 速览", "单篇阅读", ModelChoice.ON_DEVICE_WHEN_OFFLINE),

    HOME_INBOX_TRIAGE("home_inbox_triage", "AI 分流", "信息流整理", ModelChoice.ON_DEVICE_WHEN_OFFLINE),
    HOME_AI_REVIEW("home_ai_review", "AI 读后回顾", "信息流整理", ModelChoice.ON_DEVICE_WHEN_OFFLINE),
    AI_USER_PROFILE("ai_user_profile", "AI 画像", "信息流整理", ModelChoice.CLOUD_ONLY),

    TOPIC_TIMELINE("topic_timeline", "AI 主题时间线", "主题分析", ModelChoice.CLOUD_ONLY),
    TOPIC_DISAGREEMENT("topic_disagreement", "AI 观点分歧对照", "主题分析", ModelChoice.CLOUD_ONLY),
    TOPIC_MISSING_PERSPECTIVE("topic_missing_perspective", "AI 缺失视角提示", "主题分析", ModelChoice.CLOUD_ONLY),
    TOPIC_WATCHLIST_ANALYSIS(
        "topic_watchlist_analysis",
        "AI 关注对象分析",
        "主题分析",
        ModelChoice.CLOUD_ONLY,
        experimental = true,
    ),

    QUESTION_BOX("question_box", "问题盒子", "研究工具", ModelChoice.ON_DEVICE_WHEN_OFFLINE),
    BRIEF_BUILDER("brief_builder", "研究简报", "研究工具", ModelChoice.CLOUD_ONLY),
    COGNITIVE_MAP("cognitive_map", "AI 个人认知地图", "研究工具", ModelChoice.CLOUD_ONLY),
    INTEREST_DRIFT("interest_drift", "AI 兴趣漂移与盲点发现", "研究工具", ModelChoice.CLOUD_ONLY);

    companion object {
        fun fromKey(key: String): AiCapability? = entries.firstOrNull { it.key == key }
        fun grouped(): Map<String, List<AiCapability>> = entries.groupBy { it.group }
    }
}

/** 用户手动触发推理但本能力在「AI 能力管理」中已设为「不运行」时的 Toast 文案。 */
fun AiCapability.disabledActionToast(): String {
    val raw = "「$displayName」已在设置中关闭，请打开「设置 › 大模型与推理 › AI 能力管理」开启后再试"
    return com.xmankevin.lightspot.util.display.DisplayCopyCache.getOrCompute(
        com.xmankevin.lightspot.util.display.DisplayTextKind.Toast,
        raw,
    )
}

