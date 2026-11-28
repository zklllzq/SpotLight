package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.isFullCloudRebuild
import com.xmankevin.lightspot.data.prefs.AiCapability

/**
 * DeepSeek 云端模型常量与「AI 能力 → 模型」中央映射。
 *
 * - V4 Pro：质量优先（多约束生成、结论性输出、信息压缩需较强抽象与归纳能力）。
 * - V4 Flash：性价比与时延优先（短结构化输出、重排/召回、模板化逐行补全）。
 *
 * 本对象是项目内**唯一**的 DeepSeek 模型 ID 与能力映射来源；新增/调整能力时**必须**在此处补齐，
 * 避免 [com.xmankevin.lightspot.data.llm.DeepSeekCloudEngine] 等调用方与
 * [com.xmankevin.lightspot.data.llm.LlmTaskRouter] 等路由方各自硬编码不同的 model id。
 */
object DeepSeekModel {
    /** DeepSeek-V4-Pro：参数 1.6T / 激活 49B；适合摘要、AI 速览、播客、研究简报等高质量场景。 */
    const val V4_PRO: String = "deepseek-v4-pro"

    /** DeepSeek-V4.1-Flash。接口名用文档推荐的 `deepseek-flash`。 */
    const val V4_FLASH: String = "deepseek-flash"

    /** 升级前写入能力档位的 Flash 接口名。读取时认成 [V4_FLASH]，不改已写入的推理历史文案。 */
    const val LEGACY_V4_FLASH_ID: String = "deepseek-v4-flash"

    /** 用户可见展示名（新任务 / 设置当前档位）。推理历史里已经存下的旧名字不经过这里替换。 */
    const val DISPLAY_V4_PRO: String = "DeepSeek V4 Pro"
    const val DISPLAY_V4_FLASH: String = "DeepSeek V4.1 Flash"

    /**
     * 「AI 能力 → 云端模型 ID」映射；与计划文档 `AI 能力管理逐项映射（云端推理）` 保持一致。
     * 修改前请同步评审 `质量↑ / 负载↓ / 耗时↓` 三项约束。
     */
    private val capabilityToModelId: Map<AiCapability, String> = mapOf(
        AiCapability.MULTI_SUMMARY to V4_PRO,
        AiCapability.FAVORITE_SUMMARY to V4_PRO,
        AiCapability.ARTICLE_QUICK_READ to V4_FLASH,
        AiCapability.PODCAST to V4_PRO,
        AiCapability.TOPIC_DISAGREEMENT to V4_PRO,
        AiCapability.TOPIC_MISSING_PERSPECTIVE to V4_PRO,
        AiCapability.TOPIC_WATCHLIST_ANALYSIS to V4_PRO,
        AiCapability.BRIEF_BUILDER to V4_PRO,
        AiCapability.COGNITIVE_MAP to V4_PRO,
        AiCapability.INTEREST_DRIFT to V4_PRO,

        AiCapability.TRANSLATION to V4_FLASH,
        AiCapability.AI_TOPIC_CLASSIFY to V4_FLASH,
        AiCapability.SEMANTIC_SEARCH to V4_FLASH,
        AiCapability.HOME_INBOX_TRIAGE to V4_FLASH,
        AiCapability.HOME_AI_REVIEW to V4_FLASH,
        AiCapability.AI_USER_PROFILE to V4_FLASH,
        AiCapability.TOPIC_TIMELINE to V4_FLASH,
        AiCapability.QUESTION_BOX to V4_PRO,
    )

    /** 解析能力对应模型 ID；[cloudModelOverride] 为用户在 AI 能力管理中设置的云端档位。 */
    fun modelIdForCapability(capability: AiCapability, cloudModelOverride: String? = null): String {
        canonicalModelId(cloudModelOverride)
            ?.takeIf { it == V4_PRO || it == V4_FLASH }
            ?.let { return it }
        return capabilityToModelId[capability] ?: V4_FLASH
    }

    /** 模型 ID → 用户可见展示名；未知 ID 原样返回，便于排查。 */
    fun canonicalModelId(stored: String?): String? = when (stored) {
        null -> null
        LEGACY_V4_FLASH_ID, V4_FLASH -> V4_FLASH
        else -> stored
    }

    /** 推理历史展示：按记录原文返回，不把旧名字改成新展示名。 */
    fun historicalPipelineLabel(stored: String): String = stored

    fun displayNameForModelId(modelId: String): String = when (canonicalModelId(modelId)) {
        V4_PRO -> DISPLAY_V4_PRO
        V4_FLASH -> DISPLAY_V4_FLASH
        else -> modelId
    }

    /**
     * 能力对应的展示名（推理任务列表「使用模型」、SummaryCard 底栏等）。
     * 运行中任务须经 [CloudModelResolver] 传入用户 override；无 override 时仅返回默认映射。
     */
    fun displayNameForCapability(
        capability: AiCapability,
        cloudModelOverride: String? = null,
    ): String = displayNameForModelId(modelIdForCapability(capability, cloudModelOverride))

    /** AI 画像云端读者总结：统一 follow [AI_USER_PROFILE] 能力云端档位（移除 trigger 默认分派）。 */
    fun modelIdForAiProfileCloudRefresh(trigger: AiProfileRefreshTrigger): String =
        modelIdForCapability(AiCapability.AI_USER_PROFILE)

    fun displayNameForAiProfileCloudRefresh(trigger: AiProfileRefreshTrigger): String =
        displayNameForModelId(modelIdForAiProfileCloudRefresh(trigger))
}
