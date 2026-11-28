package com.xmankevin.lightspot.ui.screens

/**
 * 推理详情页：历史 Flow 首帧空值时，是否应立刻 [onBack]。
 *
 * 冷启动首次点历史卡时存在两类竞态：
 * 1. [collectAsStateWithBootstrap] 首帧 `loaded=null`；
 * 2. 子栈新 ViewModel 立刻发射 `emptyList()`，若直接采用会盖掉列表侧已 seed 的 holder。
 *
 * 须等「已有非空历史快照」仍找不到该 task 再 pop；空发射且无缓存时继续等待 DataStore。
 */
internal object InferenceTaskDetailOpenPolicy {
    fun shouldPopMissingRecord(
        presentedOnEnter: Boolean,
        historyEmissionReceived: Boolean,
        recordFound: Boolean,
        hasNonEmptyHistorySnapshot: Boolean,
    ): Boolean {
        if (recordFound) return false
        if (presentedOnEnter) return false
        if (!historyEmissionReceived) return false
        return hasNonEmptyHistorySnapshot
    }

    /**
     * 合并 Flow 最新值与 bootstrap holder：非空 Flow 优先；Flow 空/未发射时用 holder，
     * 避免新 ViewModel 空初值冲掉列表预热的缓存。
     */
    fun resolveHistoryRecords(
        flowValue: List<com.xmankevin.lightspot.data.llm.InferenceTaskRecord>?,
        holderValue: List<com.xmankevin.lightspot.data.llm.InferenceTaskRecord>,
    ): List<com.xmankevin.lightspot.data.llm.InferenceTaskRecord> = when {
        flowValue != null && flowValue.isNotEmpty() -> flowValue
        holderValue.isNotEmpty() -> holderValue
        flowValue != null -> flowValue
        else -> holderValue
    }
}
