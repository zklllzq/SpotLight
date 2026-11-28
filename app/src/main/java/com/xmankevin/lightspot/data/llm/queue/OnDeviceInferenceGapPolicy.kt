package com.xmankevin.lightspot.data.llm.queue

import android.os.SystemClock
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.inference.InferenceThermalGovernor
import com.xmankevin.lightspot.data.llm.inference.taskStarted
import kotlinx.coroutines.delay

/** 连续端侧推理之间的最小间隔（毫秒），与 [com.xmankevin.lightspot.data.llm.LlmTaskRouter] 云端任务间隔一致；若自然空闲已超过该时长则不再额外等待。 */
internal const val INTER_DEVICE_INFERENCE_GAP_MS = 3000L

/**
 * 若距离 [lastEndedElapsed] 已超过间隔（含首任务 last=0），不等待；否则仅补足剩余间隔，
 * 并经 [coordinator] 展示倒计时（与原先固定 3 秒相比，避免「已空闲 3 秒以上仍再等 3 秒」）。
 *
 * 间隔基线为 [INTER_DEVICE_INFERENCE_GAP_MS]，热控压制时由 [InferenceThermalGovernor] 放大；
 * [backgroundTask] 为 true 的批量任务退让幅度更大，用户正在等待的前台任务基本不额外拉长。
 */
internal suspend fun waitInterInferenceGapIfNeeded(
    coordinator: InferenceTaskCoordinator?,
    nextTaskId: String,
    lastEndedElapsed: Long,
    backgroundTask: Boolean,
) {
    val now = SystemClock.elapsedRealtime()
    val elapsed = if (lastEndedElapsed <= 0L) Long.MAX_VALUE else (now - lastEndedElapsed)
    val gapMs = InferenceThermalGovernor.interInferenceGapMs(
        INTER_DEVICE_INFERENCE_GAP_MS,
        backgroundTask,
    )
    val remaining = (gapMs - elapsed).coerceAtLeast(0L)
    if (remaining <= 0L) return
    var left = remaining
    var gapPhaseReported = false
    while (left > 0L) {
        val secs = ((left + 999L) / 1000L).toInt().coerceAtLeast(1)
        if (!gapPhaseReported) {
            coordinator?.taskStarted(nextTaskId, "缓冲中⋯$secs 秒")
            gapPhaseReported = true
        } else {
            coordinator?.updatePhase(nextTaskId, "缓冲中⋯$secs 秒")
        }
        val step = left.coerceAtMost(1000L)
        delay(step)
        left -= step
    }
}
