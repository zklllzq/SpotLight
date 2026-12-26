package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import com.xmankevin.lightspot.data.llm.inference.InferenceThermalGovernor
import com.xmankevin.lightspot.data.llm.prevec.hasCloudSummaryQueuedForDiagnostics
import com.xmankevin.lightspot.data.llm.resolvePreVectorizationNotificationLane
import com.xmankevin.lightspot.data.llm.shouldCancelPreVectorizationNativeFirstProgressStall
import com.xmankevin.lightspot.data.llm.shouldFirePreVectorizationWatchdog
import com.xmankevin.lightspot.data.llm.shouldSkipPreVectorizationWatchdogDuringNativeWork
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull



internal suspend fun PreVecScheduler.requestPreVectorizationExecution(reason: String) {
    val embeddingPlan = EmbeddingBackendPolicy.resolve(
        stores.onDeviceLlmDataStore.getEmbeddingBackendMode(),
        openClSupported = stores.onDeviceLlmDataStore.getOpenClSupported(),
        hexagonSupported = stores.onDeviceLlmDataStore.getHexagonSupported(),
    )
    cachedEmbeddingPlanFront = embeddingPlan.order.firstOrNull()
    if (runtime.isOnDeviceTaskQueueInitialized()) {
        val queue = runtime.onDeviceTaskQueue
        if (queue.hasForegroundOnDeviceWork() &&
            PreVecWorkBlockers.shouldYieldPreVectorizationToOnDeviceLlmQueue()
        ) {
            Log.i(
                PREVEC_TAG,
                "requestPreVectorizationExecution: defer ($reason, on-device queue busy " +
                    "pending=${queue.pendingCount.get()})",
            )
            incrementalWorkWake.trySend(Unit)
            return
        }
    }
    if (NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding(embeddingPlan) &&
        !com.xmankevin.lightspot.native.MnnNative.waitForGenerationIdle(
            timeoutMs = PreVecTimeouts.GENERATION_IDLE_WAIT_MS,
        )
    ) {
        Log.i(PREVEC_TAG, "requestPreVectorizationExecution: defer ($reason, LLM generation active same tier)")
        incrementalWorkWake.trySend(Unit)
        return
    }
    val total = requestPreVectorizationExecutionCount.incrementAndGet()
    incrementalWorkWake.trySend(Unit)
    if (PreVecRunModeGate.isPaused()) {
        Log.i(
            PREVEC_TAG,
            "requestPreVectorizationExecution: reason=$reason deferred until runnable total=$total",
        )
        return
    }
    Log.i(PREVEC_TAG, "requestPreVectorizationExecution: reason=$reason proceeding total=$total")
    ensureRunning(reason)
}

/**
 * Embedding 是否按 Hexagon 主机档处理。
 * 已加载以后端为准；尚未加载时看配置计划的第一档，避免冷却把即将上 Hexagon 的任务当成后台 CPU。
 */
internal fun PreVecScheduler.embeddingOnHexagonForHostProfile(): Boolean =
    embeddingUsesHexagonHostProfile(
        MnnEmbeddingNative.getEmbeddingBackend(),
        cachedEmbeddingPlanFront,
    )

internal suspend fun PreVecScheduler.refreshCachedEmbeddingPlanFront() {
    val plan = EmbeddingBackendPolicy.resolve(
        stores.onDeviceLlmDataStore.getEmbeddingBackendMode(),
        openClSupported = stores.onDeviceLlmDataStore.getOpenClSupported(),
        hexagonSupported = stores.onDeviceLlmDataStore.getHexagonSupported(),
    )
    cachedEmbeddingPlanFront = plan.order.firstOrNull()
}

/**
 * 批间冷却。CPU/OpenCL 仍按后台任务吃热控倍数（HOT 时 5 秒变 25 秒）。
 * Hexagon 的基础间隔与全速档相同，热控按前台倍数放大（HOT 为 1.5 倍），不按后台 CPU 乘 5。
 *
 * 与 [NativeInferenceContentionPolicy] 管的争用让路是两回事：那条看的是「谁在抢同一档 native」，
 * 这里看的是「机器烫到什么程度」，两者独立叠加。给前台端侧任务让路仍走运行模式，不在这里放开。
 */
internal suspend fun PreVecScheduler.currentPreVectorizationCooldownMs(): Long {
    if (cachedEmbeddingPlanFront == null) refreshCachedEmbeddingPlanFront()
    val onHexagon = embeddingOnHexagonForHostProfile()
    val base = PreVecTimeouts.cooldownBaseMs(PreVecRunModeGate.mode.value, onHexagon)
    return InferenceThermalGovernor.interInferenceGapMs(base, backgroundTask = !onHexagon)
}

/** 车道一条都没做完时，主循环再判之前的间隔。机器再热也不超过 5 秒，手动重试不用干等。 */
internal suspend fun PreVecScheduler.noProgressRecheckMs(): Long =
    currentPreVectorizationCooldownMs().coerceIn(1_000L, 5_000L)

/** 暂停态启动时轮询等待变为可运行（退后台/锁屏/开关开启），避免固定 delay 卡住。 */
internal suspend fun PreVecScheduler.awaitPreVectorizationSchedulerStartWindow() {
    if (!PreVecRunModeGate.isPaused()) {
        delay(500)
        return
    }
    while (PreVecRunModeGate.isPaused()) {
        runCatching {
            com.xmankevin.lightspot.data.llm.orchestration.ScreenStateMonitor.refresh(
                runtime.appContext,
                force = false,
            )
        }
        PreVecRunModeGate.syncAppForegroundFromProcessLifecycle()
        kotlinx.coroutines.yield()
        delay(250)
    }
    delay(500)
}

internal fun PreVecScheduler.logPreVecGateState(phase: String) {
    val cloudSummaryQueued = if (runtime.isInferenceTaskCoordinatorInitialized()) {
        val q = runtime.inferenceTaskCoordinator.queueState.value
        hasCloudSummaryQueuedForDiagnostics(q.runningTasks + q.queuedTasks)
    } else {
        false
    }
    Log.i(
        PREVEC_TAG,
        "gateState[$phase]: mode=${PreVecRunModeGate.mode.value} " +
            "appForeground=${PreVecRunModeGate.appForeground.value} " +
            "screenInteractive=${PreVecRunModeGate.screenInteractive.value} " +
            "backgroundPaused=${runtime.onDeviceTaskQueue.backgroundTasksPaused.value} " +
            "pendingCount=${runtime.onDeviceTaskQueue.pendingCount.get()} " +
            "aiSummary={jni=${stores.llmTaskRouter.isAiSummaryTaskRunning()} " +
            "queuedCloud=$cloudSummaryQueued}",
    )
    notifier.refreshPreVectorizationNotificationIfKeepAlive()
}

/** @return true 表示看门狗触发，调用方应中止当前批迭代。 */
internal suspend fun PreVecScheduler.awaitBackgroundTasksUnpausedForPreVectorization(phase: String): Boolean {
    notifier.setPreVectorizationGateWaitActive(true)
    try {
        val deadline = System.currentTimeMillis() + PreVecTimeouts.GATE_WAIT_TIMEOUT_MS
        while (runtime.onDeviceTaskQueue.backgroundTasksPaused.value) {
            // 前台端侧 LLM 主动暂停后台时属正常让路，勿用 native 首批进度看门狗误标 Failed。
            runtime.onDeviceTaskQueue.reconcileBackgroundTasksPausedIfStuck()
            if (!runtime.onDeviceTaskQueue.backgroundTasksPaused.value) break
            if (System.currentTimeMillis() >= deadline) {
                logPreVecGateState(phase)
                Log.w(
                    PREVEC_TAG,
                    "watchdog: backgroundTasksPaused wait timeout ${PreVecTimeouts.GATE_WAIT_TIMEOUT_MS}ms in $phase",
                )
                runtime.onDeviceTaskQueue.reconcileBackgroundTasksPausedIfStuck()
                break
            }
            withTimeoutOrNull(5_000L) {
                runtime.onDeviceTaskQueue.backgroundTasksPaused.first { !it }
            } ?: logPreVecGateState(phase)
        }
    } finally {
        notifier.setPreVectorizationGateWaitActive(false)
    }
    return false
}

/** @return true 表示看门狗触发，调用方应中止当前批迭代。 */
internal suspend fun PreVecScheduler.awaitOnDeviceTasksClearForPreVectorization(phase: String): Boolean {
    notifier.setPreVectorizationGateWaitActive(true)
    try {
        val deadline = System.currentTimeMillis() + PreVecTimeouts.GATE_WAIT_TIMEOUT_MS
        while (true) {
            if (checkPreVectorizationWatchdogStall(phase)) return true
            if (!isBlockedByOnDeviceWorkForCurrentMode()) break
            if (System.currentTimeMillis() >= deadline) {
                logPreVecGateState(phase)
                Log.w(
                    PREVEC_TAG,
                    "watchdog: on-device gate wait timeout ${PreVecTimeouts.GATE_WAIT_TIMEOUT_MS}ms in $phase",
                )
                break
            }
            delay(500)
        }
    } finally {
        notifier.setPreVectorizationGateWaitActive(false)
    }
    return false
}

/**
 * 当前模式下的「被端侧工作阻塞」判定（统一入口）：
 * - CONCESSION：让位给应用内**端侧**操作（含端侧 AI 摘要 Map-Reduce / 端侧速览）——产品目标 2；
 *   云端摘要/速览排队或 HTTP 不算端侧工作，不得挡住预向量化。
 * - FULL：仅阻塞于正在跑的端侧推理/队列暂停，以及端侧摘要 JNI 窗口。
 */
internal fun PreVecScheduler.isBlockedByOnDeviceWorkForCurrentMode(): Boolean {
    if (!PreVecRunModeGate.isRunningFull() || PreVecRunModeGate.screenInteractive.value) {
        return PreVecWorkBlockers.isBlockedByOnDeviceWork(includeAiSummary = true)
    }
    if (PreVecWorkBlockers.isBlockedForBackgroundGate()) return true
    // FULL 模式亦在 AI 摘要 Map-Reduce 窗口内让位，避免 Embedding 与 Main 争用导致 decode 骤降。
    if (stores.llmTaskRouter.isAiSummaryTaskRunning()) {
        return true
    }
    return false
}

internal suspend fun PreVecScheduler.preVectorizationGatesPassed(phase: String): Boolean {
    if (awaitBackgroundTasksUnpausedForPreVectorization(phase)) return false
    if (awaitOnDeviceTasksClearForPreVectorization(phase)) return false
    return true
}

internal fun PreVecScheduler.touchLastPreVecEncodeProgress() {
    lastPreVecEncodeProgressMs = System.currentTimeMillis()
    val mode = PreVecRunModeGate.mode.value
    if (runtime.hasActiveBackgroundPreVectorizationWork()) {
        PreVecAlarmWatchdog.scheduleWatchdog(
            context = runtime.appContext,
            phase = "encode-progress-$mode",
            delayMs = PreVecTimeouts.watchdogStallMs(mode, embeddingOnHexagonForHostProfile()),
        ) {
            checkPreVectorizationWatchdogStall("alarm-$mode")
        }
    } else {
        PreVecAlarmWatchdog.cancelWatchdog(runtime.appContext)
    }
}

internal fun PreVecScheduler.checkPreVectorizationWatchdogStall(phase: String): Boolean {
    if (runtime.isOnDeviceTaskQueueInitialized() &&
        (runtime.onDeviceTaskQueue.backgroundTasksPaused.value ||
            runtime.onDeviceTaskQueue.pendingCount.get() > 0 ||
            isBlockedByOnDeviceWorkForCurrentMode())
    ) {
        touchLastPreVecEncodeProgress()
        return false
    }
    val now = System.currentTimeMillis()
    val mode = PreVecRunModeGate.mode.value
    val activeLane = runtime.backgroundPreVectorizationState.value.resolvePreVectorizationNotificationLane()
    val nativeWorkActive = activePreVectorizationBatchJob?.isActive == true ||
        runtime.isPreVectorizationEncodeActive() ||
        runtime.isPreVectorizationEmbeddingLoadActive()
    if (shouldCancelPreVectorizationNativeFirstProgressStall(
            nativeWorkActive = nativeWorkActive,
            executedCount = activeLane?.executedCount ?: 0,
            firstProgressAnchorMs = nativeFirstProgressAnchorMs,
            nowMs = now,
            timeoutMs = PreVecTimeouts.NATIVE_FIRST_PROGRESS_TIMEOUT_MS,
        )
    ) {
        val stalledMs = now - nativeFirstProgressAnchorMs
        recoverFromPreVectorizationWatchdogStall(
            phase = phase,
            logMessage = "watchdog: native first progress timeout ${stalledMs}ms in $phase, " +
                "cancel active batch job + releaseAndReacquireWakeLock",
            wakeReason = "watchdog_native_first_progress_$phase",
        )
        return true
    }
    // 批 Job / native encode / 加载中：OEM Hans 冻结时协程心跳会停，但工作仍在 native 内（log：chunkMs=82549）。
    if (shouldSkipPreVectorizationWatchdogDuringNativeWork(
            batchJobActive = activePreVectorizationBatchJob?.isActive == true,
            encodeActive = runtime.isPreVectorizationEncodeActive(),
            embeddingLoadActive = runtime.isPreVectorizationEmbeddingLoadActive(),
        )
    ) {
        return false
    }
    if (!shouldFirePreVectorizationWatchdog(
            paused = mode == PreVecRunMode.PAUSED_INTERACTIVE,
            hasActiveWork = runtime.hasActiveBackgroundPreVectorizationWork(),
            lastEncodeProgressMs = lastPreVecEncodeProgressMs,
            nowMs = now,
            stallThresholdMs = PreVecTimeouts.watchdogStallMs(mode, embeddingOnHexagonForHostProfile()),
        )
    ) {
        return false
    }
    val stalledMs = now - lastPreVecEncodeProgressMs
    recoverFromPreVectorizationWatchdogStall(
        phase = phase,
        logMessage = "watchdog: no encode progress for ${stalledMs}ms in $phase (mode=$mode), " +
            "cancel active batch job + releaseAndReacquireWakeLock",
        wakeReason = "watchdog_no_encode_progress_$phase",
    )
    return true
}
