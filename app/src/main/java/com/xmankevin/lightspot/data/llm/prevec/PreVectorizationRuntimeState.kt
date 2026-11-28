package com.xmankevin.lightspot.data.llm.prevec
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
enum class PreVectorizationRuntimeState {
    NotStarted,
    LoadingModel,
    Encoding,
    WaitingForGate,
    BlockedByForegroundTask,
    WaitingConcession,
    PausedInteractive,
    StalledRecovering,
    Completed,
    Unavailable,
    Failed,
}

internal fun resolvePreVectorizationRuntimeState(
    lane: BackgroundPreVectorizationTaskState,
    runMode: PreVecRunMode,
    embeddingLoadActive: Boolean,
    encodeActive: Boolean,
    gateWaitActive: Boolean,
    blockedByOnDevice: Boolean,
    watchdogRecovering: Boolean,
): PreVectorizationRuntimeState {
    if (watchdogRecovering) return PreVectorizationRuntimeState.StalledRecovering
    if (lane.status == BackgroundPreVectorizationStatus.Unavailable) return PreVectorizationRuntimeState.Unavailable
    if (lane.status == BackgroundPreVectorizationStatus.Completed) return PreVectorizationRuntimeState.Completed
    if (lane.status == BackgroundPreVectorizationStatus.NotStarted) return PreVectorizationRuntimeState.NotStarted
    if (lane.status == BackgroundPreVectorizationStatus.Failed) return PreVectorizationRuntimeState.Failed
    if (lane.status == BackgroundPreVectorizationStatus.Paused) {
        return PreVectorizationRuntimeState.PausedInteractive
    }
    if (embeddingLoadActive) return PreVectorizationRuntimeState.LoadingModel
    if (encodeActive) return PreVectorizationRuntimeState.Encoding
    if (gateWaitActive) return PreVectorizationRuntimeState.WaitingForGate
    if (blockedByOnDevice) return PreVectorizationRuntimeState.BlockedByForegroundTask
    return when (runMode) {
        PreVecRunMode.RUNNING_CONCESSION -> PreVectorizationRuntimeState.WaitingConcession
        PreVecRunMode.RUNNING_FULL -> PreVectorizationRuntimeState.WaitingForGate
        PreVecRunMode.PAUSED_INTERACTIVE -> PreVectorizationRuntimeState.PausedInteractive
    }
}
