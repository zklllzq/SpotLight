package com.xmankevin.lightspot.core.startup

import android.os.SystemClock
import java.util.concurrent.atomic.AtomicLong

/**
 * 端侧后台安静窗：冷启动首屏与连续端侧推理后，推迟 Embedding/预向量化/驻留预载。
 * 用户主动触发的 LLM 推理不受此门控。
 * （原名 OnDeviceNpuBackgroundGate；1.4.7.17 去 NPU 误导命名。）
 */
object OnDeviceBackgroundQuietGate {

    /** 冷启动：首屏稳定前不做 Embedding/预向量化/驻留预载。 */
    const val STARTUP_QUIET_MS: Long = 20_000L

    /** 任一端侧任务结束后：预向量化/Embedding 重载静默窗，避免「越跑越慢」。 */
    const val POST_INFERENCE_QUIET_MS: Long = 45_000L

    private val processStartedElapsedMs = SystemClock.elapsedRealtime()
    private val lastOnDeviceInferenceEndedMs = AtomicLong(0L)

    fun markOnDeviceInferenceEnded() {
        lastOnDeviceInferenceEndedMs.set(SystemClock.elapsedRealtime())
    }

    fun isWithinStartupQuietWindow(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        nowMs - processStartedElapsedMs < STARTUP_QUIET_MS

    fun isWithinPostInferenceQuietWindow(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val last = lastOnDeviceInferenceEndedMs.get()
        if (last <= 0L) return false
        return nowMs - last < POST_INFERENCE_QUIET_MS
    }

    fun shouldDeferBackgroundWork(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        isWithinStartupQuietWindow(nowMs) || isWithinPostInferenceQuietWindow(nowMs)
}

