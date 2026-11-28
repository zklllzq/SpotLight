package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.AiCapability

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
/**
 * 前台推理任务类型 ↔ AI 能力映射与「不运行」入队门禁。
 * 能力设为 [com.xmankevin.lightspot.data.prefs.ModelChoice.DISABLED] 时，对应任务不得进入协调器排队系统。
 */
object ForegroundTaskCapabilityGate {

    private const val INBOX_TRIAGE_WAITING_FOR_PROFILE = "待 AI 画像任务生成后决定"

    private fun normalizeTaskTypeKey(taskType: String?): String =
        taskType
            ?.trim()
            ?.replace(" ", "")
            ?.replace("　", "")
            ?.lowercase()
            .orEmpty()

    private val taskTypeToCapabilityMap: Map<String, AiCapability> = mapOf(
        "ai速览" to AiCapability.ARTICLE_QUICK_READ,
        "ai分流" to AiCapability.HOME_INBOX_TRIAGE,
        "ai搜索" to AiCapability.SEMANTIC_SEARCH,
        "翻译" to AiCapability.TRANSLATION,
        InferenceTaskCoordinator.TASK_TYPE_TOPIC_CLASSIFY to AiCapability.AI_TOPIC_CLASSIFY,
        "每日简报" to AiCapability.MULTI_SUMMARY,
        "7天档案" to AiCapability.MULTI_SUMMARY,
        "收藏摘要" to AiCapability.MULTI_SUMMARY,
        "收藏一句话+标签" to AiCapability.FAVORITE_SUMMARY,
        "收藏标签（速览复用）" to AiCapability.FAVORITE_SUMMARY,
        "收藏标签" to AiCapability.FAVORITE_SUMMARY,
        "ai画像" to AiCapability.AI_USER_PROFILE,
        "问题盒子" to AiCapability.QUESTION_BOX,
        "问题盒子回捞" to AiCapability.QUESTION_BOX,
        "读后回顾" to AiCapability.HOME_AI_REVIEW,
        "主题时间线" to AiCapability.TOPIC_TIMELINE,
        "观点分歧对照" to AiCapability.TOPIC_DISAGREEMENT,
        "缺失视角提示" to AiCapability.TOPIC_MISSING_PERSPECTIVE,
        "研究简报" to AiCapability.BRIEF_BUILDER,
        "认知地图" to AiCapability.COGNITIVE_MAP,
        "兴趣漂移" to AiCapability.INTEREST_DRIFT,
        "播客（单人云端）" to AiCapability.PODCAST,
        "播客（双人对话）" to AiCapability.PODCAST,
        "文章播客" to AiCapability.PODCAST,
        "每日播客" to AiCapability.PODCAST,
        "话题播客" to AiCapability.PODCAST,
    )

    /** 将推理任务类型映射为 [AiCapability]；无对应能力（如后台预向量化）时返回 null。 */
    fun capabilityForTaskType(taskType: String): AiCapability? {
        val key = normalizeTaskTypeKey(taskType)
        if (key.isEmpty()) return null
        taskTypeToCapabilityMap[key]?.let { return it }
        if (key.contains("播客")) return AiCapability.PODCAST
        return null
    }

    fun isTaskBlockedByDisabledCapability(
        taskType: String,
        isCapabilityDisabled: (AiCapability) -> Boolean,
    ): Boolean {
        val capability = capabilityForTaskType(taskType) ?: return false
        return isCapabilityDisabled(capability)
    }

    fun filterEnabledChainTasks(
        chain: List<InferenceTaskState>,
        isCapabilityDisabled: (AiCapability) -> Boolean,
    ): List<InferenceTaskState> =
        chain.filter { task ->
            !isTaskBlockedByDisabledCapability(task.taskType, isCapabilityDisabled)
        }

    /**
     * 依赖链剔除 disabled 任务后，按剩余顺序重连 [InferenceTaskState.dependencyPredecessorTaskId] 与等待 phase。
     */
    fun rewireDependencyPredecessors(chain: List<InferenceTaskState>): List<InferenceTaskState> {
        if (chain.isEmpty()) return chain
        return chain.mapIndexed { index, task ->
            val prev = chain.getOrNull(index - 1)
            val prevId = prev?.taskId
            val dependencyPhase = when {
                prevId == null -> null
                task.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE &&
                    prev.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE ->
                    INBOX_TRIAGE_WAITING_FOR_PROFILE
                task.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT &&
                    prev.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE ->
                    AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
                else -> null
            }
            val phase = dependencyPhase ?: "排队中"
            task.copy(
                dependencyPredecessorTaskId = prevId,
                dependencyPhase = dependencyPhase,
                phase = phase,
            )
        }
    }
}
