package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus

/**
 * 播客「生成中」是否应收成失败：只认推理协调器队列和同一套待重试快照。
 * 宽限期只覆盖「刚写下生成中、卡片还没进队列、快照也还没落盘」的窗口。
 */
object PodcastGeneratingReconcilePolicy {
    const val GRACE_MS = 20_000L
    const val FALLBACK_REASON = "任务已中断，可点击重试"

    data class Decision(
        val markFailed: Boolean,
        val failureReason: String? = null,
    )

    fun decide(
        entry: PodcastEntry,
        activeTaskIds: Set<String>,
        interruptedByTaskId: Map<String, InterruptedTaskDescriptor>,
        nowMs: Long,
        graceMs: Long = GRACE_MS,
    ): Decision {
        if (entry.status != PodcastStatus.GENERATING) return Decision(markFailed = false)
        if (entry.id in activeTaskIds) return Decision(markFailed = false)
        val interrupted = interruptedByTaskId[entry.id]
        if (interrupted != null) {
            return Decision(
                markFailed = true,
                failureReason = interrupted.failureReason?.takeIf { it.isNotBlank() } ?: FALLBACK_REASON,
            )
        }
        val ref = if (entry.generationStartedAt > 0L) entry.generationStartedAt else entry.createdAt
        if (nowMs - ref >= graceMs) {
            return Decision(markFailed = true, failureReason = FALLBACK_REASON)
        }
        return Decision(markFailed = false)
    }
}
