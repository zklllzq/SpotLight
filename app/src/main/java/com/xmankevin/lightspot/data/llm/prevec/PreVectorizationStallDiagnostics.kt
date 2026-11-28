package com.xmankevin.lightspot.data.llm.prevec
import com.xmankevin.lightspot.data.prefs.AiCapability

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundTaskCapabilityGate
/** 「准备中」子状态持续超过该时长后打出 Release 级 stall 日志。 */
const val PREVEC_PREPARING_STALL_LOG_MS = 30_000L

/** stall 日志最小间隔，避免刷屏。 */
const val PREVEC_PREPARING_STALL_LOG_INTERVAL_MS = 30_000L

/**
 * 通知是否处于「准备中 x/N」子状态（与 [formatPreVectorizationNotificationMessageInternal] 对齐）。
 */
internal fun isPreVectorizationPreparingNotificationSubstate(
    lane: BackgroundPreVectorizationTaskState,
    embeddingLoadActive: Boolean,
    encodeActive: Boolean,
    gateWaitActive: Boolean,
    blockedByOnDevice: Boolean,
): Boolean {
    if (lane.totalCount <= 0) return false
    if (!lane.failureReason.isNullOrBlank()) return false
    val done = lane.executedCount.coerceIn(0, lane.totalCount)
    if (done > 0) return false
    if (lane.status != BackgroundPreVectorizationStatus.Running) return false
    if (embeddingLoadActive || encodeActive || gateWaitActive || blockedByOnDevice) return false
    return true
}

internal fun shouldLogPreVectorizationPreparingStall(
    isPreparing: Boolean,
    preparingSinceMs: Long,
    lastLogMs: Long,
    nowMs: Long,
    thresholdMs: Long = PREVEC_PREPARING_STALL_LOG_MS,
    intervalMs: Long = PREVEC_PREPARING_STALL_LOG_INTERVAL_MS,
): Boolean {
    if (!isPreparing || preparingSinceMs <= 0L) return false
    if (nowMs - preparingSinceMs < thresholdMs) return false
    if (lastLogMs > 0L && nowMs - lastLogMs < intervalMs) return false
    return true
}

internal data class PreVectorizationPreparingStallContext(
    val phase: String,
    val uiInteractive: Boolean,
    val appForeground: Boolean,
    val screenInteractive: Boolean,
    val embeddingLoadActive: Boolean,
    val gateWaitActive: Boolean,
    val blockedByOnDevice: Boolean,
    val backgroundTasksPaused: Boolean,
    val pendingQueueCount: Int,
    val runningForegroundOnDeviceCount: Int,
    /** 端侧摘要 Map-Reduce 正在占 JNI（会让路预向量化）。 */
    val aiSummaryRunning: Boolean,
    /** 云端摘要在协调器排队或跑 HTTP（不让路；仅诊断，避免再和 JNI 占用混成一个 aiSummary）。 */
    val cloudSummaryQueued: Boolean,
    val embeddingState: Int,
    val preVectorizationMutexLocked: Boolean,
    val mainLoopActive: Boolean,
    val activeBatchJobActive: Boolean,
    val gateFailStreak: Int,
    val lastEncodeProgressAgeMs: Long,
    val lastSchedulerHeartbeatAgeMs: Long,
    val laneStatus: BackgroundPreVectorizationStatus,
    val executedCount: Int,
    val totalCount: Int,
)

internal fun embeddingStateLabel(state: Int): String = when (state) {
    0 -> "NOT_LOADED"
    1 -> "LOADED_CPU"
    2 -> "LOADED_OTHER"
    3 -> "BUSY_MUTEX"
    else -> "UNKNOWN($state)"
}

internal fun buildPreVectorizationPreparingStallReasons(
    ctx: PreVectorizationPreparingStallContext,
): List<String> {
    val reasons = mutableListOf<String>()
    if (ctx.uiInteractive) {
        reasons += "uiInteractive=true(blocked_until_non_interactive)"
    }
    if (ctx.gateWaitActive) reasons += "gateWaitActive=true"
    if (ctx.blockedByOnDevice) reasons += "blockedByOnDevice=true"
    if (ctx.backgroundTasksPaused) {
        reasons += "backgroundTasksPaused=true(pending=${ctx.pendingQueueCount})"
    }
    if (ctx.runningForegroundOnDeviceCount > 0) {
        reasons += "runningForegroundOnDevice=${ctx.runningForegroundOnDeviceCount}"
    }
    if (ctx.aiSummaryRunning) reasons += "onDeviceAiSummary=true"
    if (ctx.cloudSummaryQueued) reasons += "cloudSummaryQueued=true(not_a_yield)"
    if (ctx.gateFailStreak > 0) reasons += "gateFailStreak=${ctx.gateFailStreak}"
    when (ctx.embeddingState) {
        3 -> reasons += "embeddingState=BUSY_MUTEX"
        0 -> reasons += "embeddingState=NOT_LOADED"
        2 -> reasons += "embeddingState=LOADED_OTHER(mismatch?)"
    }
    if (ctx.preVectorizationMutexLocked) reasons += "preVectorizationMutexLocked=true"
    if (!ctx.mainLoopActive) reasons += "mainLoopInactive=true"
    if (ctx.lastSchedulerHeartbeatAgeMs >= PREVEC_PREPARING_STALL_LOG_MS) {
        reasons += "schedulerHeartbeatStale=${ctx.lastSchedulerHeartbeatAgeMs}ms(suspect_oem_hans_freeze)"
    }
    if (ctx.activeBatchJobActive && ctx.lastEncodeProgressAgeMs >= PREVEC_PREPARING_STALL_LOG_MS) {
        reasons += "batchAliveNoEncode=${ctx.lastEncodeProgressAgeMs}ms(suspect_oem_hans_or_encode_blocked)"
    }
    if (reasons.isEmpty()) reasons += "no_obvious_blocker(check_phase=${ctx.phase})"
    return reasons
}

internal fun formatPreVectorizationPreparingStallLog(
    stalledMs: Long,
    ctx: PreVectorizationPreparingStallContext,
): String {
    val reasons = buildPreVectorizationPreparingStallReasons(ctx)
    return buildString {
        append("preparingStall: stalled=${stalledMs}ms phase=${ctx.phase}")
        append(" progress=${ctx.executedCount}/${ctx.totalCount}")
        append(" uiGate={interactive=${ctx.uiInteractive}")
        append(" appFg=${ctx.appForeground} screen=${ctx.screenInteractive}}")
        append(" embedState=${embeddingStateLabel(ctx.embeddingState)}")
        append(" mutexLocked=${ctx.preVectorizationMutexLocked}")
        append(" mainLoop=${ctx.mainLoopActive} batchJob=${ctx.activeBatchJobActive}")
        append(" heartbeatAge=${ctx.lastSchedulerHeartbeatAgeMs}ms")
        append(" encodeProgressAge=${ctx.lastEncodeProgressAgeMs}ms")
        append(" aiSummary={jni=${ctx.aiSummaryRunning} queuedCloud=${ctx.cloudSummaryQueued}}")
        append(" reasons=[")
        append(reasons.joinToString(", "))
        append(']')
    }
}

/**
 * 诊断用：协调器里是否有云端摘要任务（排队等租约或 HTTP）。
 * **不**参与预向量化让路；让路只看端侧 JNI 占用。
 */
internal fun isCloudSummaryQueuedForDiagnostics(taskType: String, backend: String): Boolean {
    if (!InferenceBackendLabels.isCloudLikeBackend(backend)) return false
    if (ForegroundTaskCapabilityGate.capabilityForTaskType(taskType) == AiCapability.MULTI_SUMMARY) {
        return true
    }
    val key = taskType.trim().replace(" ", "").replace("　", "")
    return key == "单篇摘要"
}

internal fun hasCloudSummaryQueuedForDiagnostics(tasks: Iterable<InferenceTaskState>): Boolean =
    tasks.any { isCloudSummaryQueuedForDiagnostics(it.taskType, it.backend) }
