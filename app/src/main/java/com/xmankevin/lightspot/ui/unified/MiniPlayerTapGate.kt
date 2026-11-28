package com.xmankevin.lightspot.ui.unified

internal const val MiniPlayerDoubleTapWindowMs = 300L

internal enum class MiniPlayerTapOutcome {
    Pending,
    TogglePlayback,
    Stop,
}

/**
 * 单击要等双击窗口结束才切换播放。窗口内的第二下是停止，并取消那次单击。
 * 长按或拖拽调用 [cancel]，避免松手后再补一次单击。
 */
internal class MiniPlayerTapGate(
    private val windowMs: Long = MiniPlayerDoubleTapWindowMs,
) {
    private var firstAtMs: Long? = null

    fun onTap(nowMs: Long): MiniPlayerTapOutcome {
        val first = firstAtMs
        if (first != null && nowMs - first in 0..windowMs) {
            firstAtMs = null
            return MiniPlayerTapOutcome.Stop
        }
        firstAtMs = nowMs
        return MiniPlayerTapOutcome.Pending
    }

    fun onWindowElapsed(nowMs: Long): MiniPlayerTapOutcome {
        val first = firstAtMs ?: return MiniPlayerTapOutcome.Pending
        if (nowMs - first >= windowMs) {
            firstAtMs = null
            return MiniPlayerTapOutcome.TogglePlayback
        }
        return MiniPlayerTapOutcome.Pending
    }

    fun cancel() {
        firstAtMs = null
    }
}
