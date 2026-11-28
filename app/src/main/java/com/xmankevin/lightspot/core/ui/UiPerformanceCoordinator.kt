package com.xmankevin.lightspot.core.ui

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * UI 关键交互保护窗口：滚动/快滑/转场阶段置 true，后台重任务（预向量化、Embedding 加载、feed 全量替换等）让路。
 */
class UiPerformanceCoordinator {

    private val _protected = MutableStateFlow(false)
    val protected: StateFlow<Boolean> = _protected.asStateFlow()

    fun setProtected(value: Boolean) {
        _protected.value = value
    }

    val isProtected: Boolean get() = _protected.value

    /**
     * 等待交互保护窗结束；[timeoutMs] 内未结束返回 false。
     */
    suspend fun awaitInteractiveWindow(
        timeoutMs: Long = 3500L,
        pollMs: Long = 220L,
        extraBlocked: () -> Boolean = { false },
    ): Boolean = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("UiPerformanceCoordinator.awaitInteractiveWindow") {
        val start = android.os.SystemClock.elapsedRealtime()
        while (android.os.SystemClock.elapsedRealtime() - start < timeoutMs) {
            if (!_protected.value && !extraBlocked()) return true
            delay(pollMs)
        }
        return !_protected.value && !extraBlocked()
    }

    companion object {
        /** 保护窗 tail 时长（浮层 dismiss / fling 结束后额外保护）。 */
        const val PROTECTION_WINDOW_TAIL_MS = com.xmankevin.lightspot.core.motion.UiProtectionWindowPolicy.TAIL_MS
    }
}

/**
 * S4 / D6 — 保护窗有界性纯函数。
 *
 * 保护窗时长 = overlay 可见期 + fling 活跃期 + [UiPerformanceCoordinator.PROTECTION_WINDOW_TAIL_MS]。
 * PreVec 缩批/gap 让路，不暂停主 LLM 推理。
 */
internal fun protectionWindowDurationMs(overlayVisibleMs: Long, flingActiveMs: Long): Long =
    overlayVisibleMs + flingActiveMs + UiPerformanceCoordinator.PROTECTION_WINDOW_TAIL_MS

/** 保护窗激活时是否暂停主 LLM 推理 — 永不（只让 PreVec 让路）。 */
internal fun shouldPauseMainLlm(protectionWindowActive: Boolean): Boolean = false

/** PreVec 让路策略：保护窗激活时缩批/gap，否则继续全批。 */
internal fun preVecYieldStrategy(protectionWindowActive: Boolean): String =
    if (protectionWindowActive) "shrink_batch_gap" else "continue"
