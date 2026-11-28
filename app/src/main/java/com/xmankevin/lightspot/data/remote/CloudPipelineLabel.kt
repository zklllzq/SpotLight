package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.prefs.AiCapability

/**
 * 云端推理在 UI / 协调器侧使用的「模型链路」展示文案与历史记录清洗。
 *
 * 与 [DeepSeekModel] 分工：[DeepSeekModel] 管 API `model` id 与能力映射；本对象管**人类可读**的 pipeline 拼接、
 * 推理任务列表「使用模型」行的兜底与旧版本字符串归一化，避免在 [LlmTaskRouter]、播客、搜索等多处复制相同拼接规则。
 */
object CloudPipelineLabel {
    /** 火山侧能力在 pipeline 中的统一展示名（豆包语音等）。 */
    const val VOLCENGINE_DISPLAY: String = "火山引擎"

    /** 端云协同播客等：系统 TTS 在 pipeline 中的统一展示名。 */
    const val SYSTEM_TTS_DISPLAY: String = "系统 TTS"

    /** 协调器 / 历史记录里表示「尚未解析具体模型」的占位 pipeline。 */
    const val LEGACY_CLOUD_PLACEHOLDER: String = "云端"

    /**
     * 仅知「走云端」、无具体 DeepSeek 变体时的兜底（旧任务、旧客户端写入）。
     * 与升级前任务列表将「云端」映射为 `DeepSeek` 的行为一致。
     */
    const val LEGACY_DEEPSEEK_GENERIC: String = "DeepSeek"

    /** 升级前播客云端链路文案；历史记录展示时归一为当前 V4 Pro + 火山 格式。 */
    private const val LEGACY_PODCAST_DEEPSEEK_ARROW: String = "DeepSeek → 火山引擎"

    /** 旧客户端或占位写入的「DeepSeek → 系统 TTS」；归一为当前 V4 Pro + 系统 TTS 格式。 */
    private const val LEGACY_PODCAST_DEEPSEEK_ARROW_SYSTEM_TTS: String = "DeepSeek → 系统 TTS"

    /** 纯云端播客任务卡展示：与 [volcengineOnly] 一致（正文截断直送火山，不前置 DeepSeek 链路文案）。历史代码名保留。 */
    fun podcastCloudDeepSeekAndVolcengine(
        @Suppress("UNUSED_PARAMETER") deepSeekDisplayName: String,
    ): String = VOLCENGINE_DISPLAY

    /** 端云协同播客：DeepSeek 展示名 + 箭头 + [SYSTEM_TTS_DISPLAY]；展示名须由 [CloudModelResolver] 解析后传入。 */
    fun podcastCloudDeepSeekAndSystemTts(deepSeekDisplayName: String): String =
        "$deepSeekDisplayName → $SYSTEM_TTS_DISPLAY"

    /** 仅系统 TTS（无云端文本链路前缀时）。 */
    fun systemTtsOnly(): String = SYSTEM_TTS_DISPLAY

    /** pipeline / modelPipeline 是否包含端云协同播客的系统 TTS 链路。 */
    fun containsSystemTtsPipeline(text: String?): Boolean =
        !text.isNullOrBlank() && text.contains(SYSTEM_TTS_DISPLAY)

    /** 是否为端云协同播客模型链路（DeepSeek/云端文本 + 系统 TTS）。 */
    fun isHybridPodcastPipeline(pipelineDescription: String?, modelPipeline: String?): Boolean {
        val combined = listOfNotNull(pipelineDescription, modelPipeline).joinToString(" ")
        if (containsSystemTtsPipeline(combined)) return true
        return combined.contains("→") && combined.contains(SYSTEM_TTS_DISPLAY)
    }

    /** 播客个性化 Debug 菜单：「V4 Pro + 火山引擎」选项展示文案；[deepSeekDisplayName] 须由 [CloudModelResolver] 解析。 */
    fun podcastDebugMenuPlusVolcengine(deepSeekDisplayName: String): String =
        plusVolcengine(deepSeekDisplayName)

    /** 仅火山（Debug 跳过 DeepSeek、或双人 TTS 纯火山路径等）。 */
    fun volcengineOnly(): String = VOLCENGINE_DISPLAY

    /** `A → 火山引擎`，用于任务列表 pipeline、协调器 [updateModelPipeline]。 */
    fun arrowToVolcengine(deepSeekDisplayName: String): String =
        "$deepSeekDisplayName → $VOLCENGINE_DISPLAY"

    /** `A + 火山引擎`，用于 Debug 设置等简短选项文案（与箭头形式区分）。 */
    fun plusVolcengine(deepSeekDisplayName: String): String =
        "$deepSeekDisplayName + $VOLCENGINE_DISPLAY"

    /**
     * 某 AI 能力在云端 DeepSeek 侧对应的展示名。
     * 运行中任务须经 [CloudModelResolver.resolvePipelineLabel]；此处仅作薄封装。
     */
    fun forCapability(capability: AiCapability, cloudModelOverride: String? = null): String =
        CloudModelResolver.pipelineLabelForCapability(capability, cloudModelOverride)

    private val taskTypeToCapability: Map<String, AiCapability> = mapOf(
        "ai速览" to AiCapability.ARTICLE_QUICK_READ,
        "ai分流" to AiCapability.HOME_INBOX_TRIAGE,
        "ai搜索" to AiCapability.SEMANTIC_SEARCH,
        "翻译" to AiCapability.TRANSLATION,
        "主题分类" to AiCapability.AI_TOPIC_CLASSIFY,
        "每日简报" to AiCapability.MULTI_SUMMARY,
        "7天档案" to AiCapability.MULTI_SUMMARY,
        "收藏摘要" to AiCapability.MULTI_SUMMARY,
        "收藏一句话+标签" to AiCapability.FAVORITE_SUMMARY,
        "收藏标签（速览复用）" to AiCapability.FAVORITE_SUMMARY,
        "ai画像" to AiCapability.AI_USER_PROFILE,
        "问题盒子" to AiCapability.QUESTION_BOX,
        "播客（单人云端）" to AiCapability.PODCAST,
        "播客（双人对话）" to AiCapability.PODCAST,
    )

    private fun normalizeTaskTypeKey(taskType: String?): String =
        taskType
            ?.trim()
            ?.replace(" ", "")
            ?.replace("　", "")
            ?.lowercase()
            .orEmpty()

    /**
     * 仅当任务链路缺失为占位「云端」时，按显式 taskType -> capability 映射推断展示名。
     */
    fun inferDeepSeekDisplayByTaskType(taskType: String?): String? {
        val key = normalizeTaskTypeKey(taskType)
        val capability = taskTypeToCapability[key] ?: return null
        return CloudModelResolver.displayNameForCapability(capability)
    }

    /** 占位云端链路的最终兜底展示。 */
    fun fallbackPipelineForTaskType(taskType: String?): String =
        inferDeepSeekDisplayByTaskType(taskType) ?: LEGACY_DEEPSEEK_GENERIC

    /**
     * 推理任务列表 / 历史卡片「使用模型」行：从 pipeline / modelPipeline / backend 解析最终展示字符串。
     *
     * - 占位「云端」→ [LEGACY_DEEPSEEK_GENERIC]
     * - 旧版播客「DeepSeek → 火山引擎」→ 当前 [DeepSeekModel.DISPLAY_V4_PRO] 箭头形式，避免历史记录永远停留在旧文案
     * - 其余原样返回（已是 V4 Pro/Flash、Embedding 链路、端侧标签等）
     */
    fun resolveForTaskListDisplay(
        pipelineDescription: String?,
        modelPipeline: String?,
        backend: String?,
        taskType: String? = null,
    ): String {
        val raw = (pipelineDescription ?: modelPipeline ?: backend)
            ?.trim()
            .orEmpty()
        if (raw.isEmpty()) return ""
        if (raw == LEGACY_CLOUD_PLACEHOLDER) return fallbackPipelineForTaskType(taskType)
        if (raw == LEGACY_PODCAST_DEEPSEEK_ARROW) {
            return VOLCENGINE_DISPLAY
        }
        if (raw == LEGACY_PODCAST_DEEPSEEK_ARROW_SYSTEM_TTS) {
            return podcastCloudDeepSeekAndSystemTts(DeepSeekModel.DISPLAY_V4_PRO)
        }
        val volcArrowSuffix = " → ${VOLCENGINE_DISPLAY}"
        if (raw.endsWith(volcArrowSuffix) && raw.startsWith("DeepSeek")) {
            return VOLCENGINE_DISPLAY
        }
        return raw.replace("Main Lite", "Main")
    }

    /**
     * [LlmTaskRouter.reportCloudTask] 等：已有任务是否已带**具体** pipeline（非占位），若为 true 则不再用本次上报覆盖。
     */
    fun isPlaceholderOrUnset(pipelineDescription: String?): Boolean =
        pipelineDescription.isNullOrBlank() || pipelineDescription == LEGACY_CLOUD_PLACEHOLDER
}
