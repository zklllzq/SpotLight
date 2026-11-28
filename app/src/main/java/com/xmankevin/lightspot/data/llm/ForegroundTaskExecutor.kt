package com.xmankevin.lightspot.data.llm

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

import com.xmankevin.lightspot.data.llm.inference.taskStarted
/**
 * 前台 AI 任务唯一执行门禁：可见队列顺序与真实推理/HTTP 开工顺序一致。
 * 所有前台任务（云端 HTTP、端侧 JNI、多摘要选材等）须经 [awaitTurn] 或 [run] 取得租约后再执行。
 */
class ForegroundTaskExecutor(
    private val coordinator: InferenceTaskCoordinator,
) {
    companion object {
        private const val TAG = "ForegroundTaskExecutor"
        private const val POLL_MS = 300L
        /** [awaitTurn] 阻塞超过该间隔时打 WARN 诊断（依赖未释放 / 租约被占等）。 */
        private const val DIAGNOSTIC_LOG_INTERVAL_MS = 5_000L
        /** 任务已从协调器出队仍 awaitTurn 时 fail-fast，避免假「运行中」空转。 */
        private const val TASK_NOT_IN_QUEUE_ABORT_MS = 10_000L
    }

    /**
     * 租约已持有（如 batch 整段）且任务独占运行组时，只同步 [InferenceTaskCoordinator.taskStarted]。
     * 持有租约但没进运行组（同车道被占、被打回排队）时必须放开租约并继续等，不能假装已经开工。
     */
    suspend fun ensureTurnOrHeld(taskId: String, initialPhase: String) {
        if (coordinator.holdsForegroundLease(taskId)) {
            coordinator.taskStarted(taskId, initialPhase)
            if (verifyRunningExclusive(taskId)) return
            coordinator.releaseForegroundLease(taskId)
        }
        awaitTurn(taskId, initialPhase)
    }

    /**
     * 阻塞直到 [taskId] 取得前台租约且协调器将其置于运行组（非排队重复）。
     * 轮询在 [Dispatchers.IO] 执行，避免在调用方主线程协程里与 UI 帧竞争调度。
     */
    suspend fun awaitTurn(taskId: String, initialPhase: String) = withContext(Dispatchers.IO) {
        val waitStartedAt = SystemClock.elapsedRealtime()
        var lastDiagnosticAt = waitStartedAt
        while (currentCoroutineContext().isActive) {
            if (coordinator.tryGrantForegroundLease(taskId)) {
                coordinator.taskStarted(taskId, initialPhase)
                if (verifyRunningExclusive(taskId)) {
                    val waitedMs = SystemClock.elapsedRealtime() - waitStartedAt
                    if (waitedMs >= DIAGNOSTIC_LOG_INTERVAL_MS) {
                        Log.i(TAG, "awaitTurn granted after ${waitedMs}ms taskId=$taskId")
                    }
                    return@withContext
                }
                coordinator.releaseForegroundLease(taskId)
            }
            val now = SystemClock.elapsedRealtime()
            if (now - lastDiagnosticAt >= DIAGNOSTIC_LOG_INTERVAL_MS) {
                val reason = coordinator.diagnoseForegroundLeaseBlockReason(taskId)
                if (reason != null) {
                    Log.w(
                        TAG,
                        "awaitTurn blocked ${now - waitStartedAt}ms taskId=$taskId reason=$reason",
                    )
                    if (reason == "task_not_in_queue" &&
                        now - waitStartedAt >= TASK_NOT_IN_QUEUE_ABORT_MS
                    ) {
                        throw CancellationException(
                            "awaitTurn aborted: taskId=$taskId not in coordinator queue",
                        )
                    }
                }
                lastDiagnosticAt = now
            }
            delay(POLL_MS)
        }
        throw CancellationException("awaitTurn cancelled: taskId=$taskId")
    }

    /** Batch 级任务：取得租约后不自动释放，须 [releaseTurn] 或协调器终态回调。 */
    suspend fun acquireTurn(taskId: String, initialPhase: String) {
        awaitTurn(taskId, initialPhase)
    }

    fun releaseTurn(taskId: String) {
        coordinator.releaseForegroundLease(taskId)
    }

    suspend fun <T> runWithLease(taskId: String, initialPhase: String, block: suspend () -> T): T {
        awaitTurn(taskId, initialPhase)
        try {
            return block()
        } finally {
            releaseTurn(taskId)
        }
    }

    private fun verifyRunningExclusive(taskId: String): Boolean {
        val state = coordinator.queueState.value
        val isRunning = state.runningTasks.any { it.taskId == taskId }
        val isQueued = state.queuedTasks.any { it.taskId == taskId }
        return isRunning && !isQueued
    }
}
