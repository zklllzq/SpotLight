package com.xmankevin.lightspot.data.llm.policy

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
/**
 * 应用回前台时的「当前任务卡死」判定。
 *
 * OpenCL 分块冷编译单档 JNI（[MnnNative.warmupOpenClChunkSizes]）会同步阻塞数分钟且
 * 档内无 Kotlin 回调；现场 size=2 曾达 ~315s。不得把「无 phase 更新」当成卡死去
 * [OnDeviceTaskQueue.cancelCurrent] + 卸引擎，否则会把已落盘的 Main 导入打成失败。
 *
 * 生成类任务仍走 [APP_RESUMED_STUCK_THRESHOLD_MS]（120s）。
 */
object OnDeviceResumeStuckPolicy {

    const val APP_RESUMED_STUCK_THRESHOLD_MS = 120_000L

    /** 单档编译期间刷新 phase / 进度钟，须明显短于回前台卡死阈值。 */
    const val OPENCL_CHUNK_COMPILE_HEARTBEAT_MS = 15_000L

    enum class Decision {
        SKIP_RESIDENCY,
        SKIP_NO_TASK,
        SKIP_NO_PROGRESS_CLOCK,
        SKIP_LONG_NATIVE_COMPILE,
        SKIP_WITHIN_THRESHOLD,
        CANCEL_STUCK,
    }

    fun decide(
        residencyEnabled: Boolean,
        taskType: String?,
        lastProgressUpdateMs: Long,
        nowMs: Long,
    ): Decision {
        if (residencyEnabled) return Decision.SKIP_RESIDENCY
        if (taskType.isNullOrBlank()) return Decision.SKIP_NO_TASK
        if (isLongNativeCompileTask(taskType)) return Decision.SKIP_LONG_NATIVE_COMPILE
        if (lastProgressUpdateMs == 0L) return Decision.SKIP_NO_PROGRESS_CLOCK
        val ageMs = nowMs - lastProgressUpdateMs
        if (ageMs < APP_RESUMED_STUCK_THRESHOLD_MS) return Decision.SKIP_WITHIN_THRESHOLD
        return Decision.CANCEL_STUCK
    }

    fun shouldCancelCurrent(decision: Decision): Boolean =
        decision == Decision.CANCEL_STUCK

    fun isLongNativeCompileTask(taskType: String): Boolean =
        InferenceTaskCoordinator.isOpenClChunkCompileTask(taskType)
}
