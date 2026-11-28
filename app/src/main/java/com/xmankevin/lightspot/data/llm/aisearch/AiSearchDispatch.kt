package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.prefs.ModelChoice

enum class AiSearchSetting {
    CLOUD,
    EMBEDDING,
    EMBEDDING_PLUS_MAIN,
}

enum class AiSearchDispatch {
    RUN_NOW_FULL,
    RUN_NOW_EMBED,
    RUN_NOW_CLOUD,
}

fun resolveAiSearchDispatch(
    runningLlmGeneration: Boolean,
    setting: AiSearchSetting,
): AiSearchDispatch {
    if (setting == AiSearchSetting.CLOUD) return AiSearchDispatch.RUN_NOW_CLOUD
    if (runningLlmGeneration) return AiSearchDispatch.RUN_NOW_EMBED
    return AiSearchDispatch.RUN_NOW_FULL
}

fun allowsQueryExpansion(dispatch: AiSearchDispatch, setting: AiSearchSetting): Boolean =
    dispatch == AiSearchDispatch.RUN_NOW_FULL && setting == AiSearchSetting.EMBEDDING_PLUS_MAIN

/** 交互 AI 搜索禁止等到整段主模型生成结束（mem-034 书面例外）。 */
fun interactiveSearchMayWaitForGenerationIdle(): Boolean = false

const val AI_SEARCH_TASK_TYPE = "AI 搜索"

/**
 * 端侧同时 running 仅允许 1 个生成 + 1 个 AI 搜索（mem-138 书面例外）。
 * [runningTaskTypes] 为同档非后台、已在 running 的 taskType。
 */
fun allowsConcurrentOnDeviceRunning(
    incomingTaskType: String,
    runningTaskTypes: List<String>,
): Boolean {
    val searchCount = runningTaskTypes.count { it == AI_SEARCH_TASK_TYPE }
    val generationCount = runningTaskTypes.count { it != AI_SEARCH_TASK_TYPE }
    return if (incomingTaskType == AI_SEARCH_TASK_TYPE) {
        searchCount == 0 && generationCount <= 1
    } else {
        generationCount == 0 && searchCount <= 1
    }
}

fun resolveAiSearchSetting(
    modelChoice: String,
    onDeviceVariant: AiSearchSetting,
    networkAvailable: Boolean,
): AiSearchSetting {
    val onDevice = modelChoice == ModelChoice.ALWAYS_ON_DEVICE ||
        (modelChoice == ModelChoice.ON_DEVICE_WHEN_OFFLINE && !networkAvailable)
    if (!onDevice) return AiSearchSetting.CLOUD
    return if (onDeviceVariant == AiSearchSetting.EMBEDDING_PLUS_MAIN) {
        AiSearchSetting.EMBEDDING_PLUS_MAIN
    } else {
        AiSearchSetting.EMBEDDING
    }
}
