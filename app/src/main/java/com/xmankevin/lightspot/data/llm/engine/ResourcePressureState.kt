package com.xmankevin.lightspot.data.llm.engine
/**
 * 端侧模型驻留与后台预热的统一资源压力视图（热状态、低内存、UI 关键帧保护）。
 */
data class ResourcePressureState(
    val thermalThrottled: Boolean = false,
    val lowMemory: Boolean = false,
    val uiPerformanceProtected: Boolean = false,
) {
    val anyPressure: Boolean
        get() = thermalThrottled || lowMemory || uiPerformanceProtected
}
