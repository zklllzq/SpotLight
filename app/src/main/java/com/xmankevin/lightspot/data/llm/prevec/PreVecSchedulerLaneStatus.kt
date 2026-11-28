package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.PREVEC_EMBEDDING_DEFER_PAUSED_REASON
import com.xmankevin.lightspot.data.llm.isPreVectorizationEmbeddingDeferPausedReason

/*
 * [PreVecScheduler] 车道状态写入：失败 / 暂停标记（产品目标 4：失败原因贯通通知、任务列表、设置页），
 * 以及 defer 恢复、可运行态恢复、可重试失败重置、无资格工作时收尾与占位卡写入/清除。
 * 所有写入都经 [PreVecNotifierHost.updateBackgroundPreVectorizationState]，不碰主循环与批执行。
 */

/** 互斥/端侧 defer 暂停或空批误 Failed：阻塞解除后恢复 Running 并重试（不依赖静默窗）。 */
internal fun PreVecScheduler.maybeRetryDeferPausedLanes() {
    if (isBlockedByOnDeviceWorkForCurrentMode()) return
    var resumed = false
    notifier.updateBackgroundPreVectorizationState { state ->
        fun retry(
            task: BackgroundPreVectorizationTaskState,
        ): BackgroundPreVectorizationTaskState {
            if (task.totalCount <= task.executedCount) return task
            when {
                task.status == BackgroundPreVectorizationStatus.Paused &&
                    isPreVectorizationEmbeddingDeferPausedReason(task.failureReason) -> {
                    resumed = true
                    return task.copy(
                        status = BackgroundPreVectorizationStatus.Running,
                        failureReason = null,
                    )
                }
                task.status == BackgroundPreVectorizationStatus.Failed &&
                    task.failureReason == PREVEC_NULL_BATCH_EXIT_REASON -> {
                    resumed = true
                    return task.copy(
                        status = BackgroundPreVectorizationStatus.Running,
                        failureReason = null,
                    )
                }
            }
            return task
        }
        state.copy(
            standard = retry(state.standard),
            enhancement = retry(state.enhancement),
        )
    }
    if (resumed) {
        Log.i(PREVEC_TAG, "maybeRetryDeferPausedLanes: 阻塞已解除，恢复 Running 并重试")
        wakeIncrementalPreVectorization()
    }
}

/** 退后台/开关开启等可运行态：将仍有待处理条目的普通 Paused 车道恢复为 Running（带 failureReason 的不动）。 */
internal fun PreVecScheduler.resumePausedLanesForRunnableMode() {
    notifier.updateBackgroundPreVectorizationState { state ->
        fun resumeIfPaused(
            task: BackgroundPreVectorizationTaskState,
            isEnhancementLane: Boolean,
        ): BackgroundPreVectorizationTaskState {
            val resumed = if (task.status == BackgroundPreVectorizationStatus.Paused &&
                (task.failureReason.isNullOrBlank() ||
                    isPreVectorizationEmbeddingDeferPausedReason(task.failureReason)) &&
                task.totalCount > task.executedCount
            ) {
                task.copy(status = BackgroundPreVectorizationStatus.Running)
            } else {
                task
            }
            return notifier.scheduleTask(
                resumed,
                isEnhancementLane = isEnhancementLane,
            )
        }
        state.copy(
            standard = resumeIfPaused(state.standard, isEnhancementLane = false),
            enhancement = resumeIfPaused(state.enhancement, isEnhancementLane = true),
        )
    }
}

internal fun PreVecScheduler.resetRetryableFailedPreVectorizationLanes() {
    notifier.updateBackgroundPreVectorizationState { state ->
        fun retry(
            task: BackgroundPreVectorizationTaskState,
            defaultTask: BackgroundPreVectorizationTaskState,
        ): BackgroundPreVectorizationTaskState {
            if (task.status != BackgroundPreVectorizationStatus.Failed) return task
            if (task.failureReason != PREVEC_NULL_BATCH_EXIT_REASON) return task
            return defaultTask.copy(
                taskName = task.taskName,
                pipelineDescription = task.pipelineDescription,
            )
        }
        val defaults = BackgroundPreVectorizationState.default()
        state.copy(
            standard = retry(state.standard, defaults.standard),
            enhancement = retry(state.enhancement, defaults.enhancement),
        )
    }
}

// ── 车道失败/暂停标记（产品目标 4：失败原因贯通通知/任务列表/设置页） ──

internal fun PreVecScheduler.markPreVecLaneFailed(lane: PreVecLane, reason: String) {
    notifier.updateBackgroundPreVectorizationState { s ->
        when (lane) {
            PreVecLane.STANDARD -> s.copy(
                standard = s.standard.copy(
                    status = BackgroundPreVectorizationStatus.Failed,
                    failureReason = reason,
                ),
            )
            PreVecLane.ENHANCEMENT -> s.copy(
                enhancement = s.enhancement.copy(
                    status = BackgroundPreVectorizationStatus.Failed,
                    failureReason = reason,
                ),
            )
        }
    }
    notifier.refreshPreVectorizationNotificationIfKeepAlive()
}

internal fun PreVecScheduler.markPreVecLaneDeferPaused(lane: PreVecLane) {
    notifier.updateBackgroundPreVectorizationState { s ->
        when (lane) {
            PreVecLane.STANDARD -> s.copy(
                standard = s.standard.copy(
                    status = BackgroundPreVectorizationStatus.Paused,
                    failureReason = PREVEC_EMBEDDING_DEFER_PAUSED_REASON,
                ),
            )
            PreVecLane.ENHANCEMENT -> s.copy(
                enhancement = s.enhancement.copy(
                    status = BackgroundPreVectorizationStatus.Paused,
                    failureReason = PREVEC_EMBEDDING_DEFER_PAUSED_REASON,
                ),
            )
        }
    }
    notifier.refreshPreVectorizationNotificationIfKeepAlive()
}

internal fun PreVecScheduler.publishPreVectorizationPendingPlaceholderUi() {
    notifier.updateBackgroundPreVectorizationState { s ->
        val current = s.standard
        if (current.executedCount > 0 || current.totalCount > 0) {
            return@updateBackgroundPreVectorizationState s
        }
        s.copy(
            standard = notifier.scheduleTask(
                current.copy(
                    totalCount = 0,
                    executedCount = 0,
                    totalSumMs = 0L,
                    status = BackgroundPreVectorizationStatus.Running,
                    failureReason = null,
                ),
            ),
        )
    }
}

/** 资格内已无待编：Running/Paused 不得假挂着；进度对齐已完成条数。 */
internal fun PreVecScheduler.completeLanesWhenNoEligibleWork() {
    notifier.updateBackgroundPreVectorizationState { state ->
        fun complete(task: BackgroundPreVectorizationTaskState) =
            when (task.status) {
                BackgroundPreVectorizationStatus.Running,
                BackgroundPreVectorizationStatus.Paused,
                -> {
                    if (task.executedCount <= 0 && task.totalCount <= 0) {
                        task.copy(status = BackgroundPreVectorizationStatus.NotStarted)
                    } else {
                        task.copy(
                            status = BackgroundPreVectorizationStatus.Completed,
                            totalCount = task.executedCount,
                            executedCount = task.executedCount,
                        )
                    }
                }
                else -> task
            }
        state.copy(
            standard = complete(state.standard),
            enhancement = complete(state.enhancement),
        )
    }
    clearPreVectorizationPendingPlaceholderUi()
    notifier.syncPreVectorizationBackgroundKeepAlive()
}

internal fun PreVecScheduler.clearPreVectorizationPendingPlaceholderUi() {
    notifier.updateBackgroundPreVectorizationState { state ->
        val standard = state.standard
        if (standard.executedCount == 0 &&
            standard.totalCount == 0 &&
            (standard.status == BackgroundPreVectorizationStatus.Running ||
                standard.status == BackgroundPreVectorizationStatus.Paused)
        ) {
            state.copy(standard = BackgroundPreVectorizationState.default().standard)
        } else {
            state
        }
    }
}
