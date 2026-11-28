package com.xmankevin.lightspot.data.llm.prevec

import android.content.Context
import android.os.SystemClock
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecListStructure
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationWakeLock
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.applyEnhancementPreVectorScheduleForCurrentUi
import com.xmankevin.lightspot.data.llm.applyPreVectorizationScheduleStatus
import com.xmankevin.lightspot.data.llm.formatPreVectorizationNotificationMessageInternal
import com.xmankevin.lightspot.data.llm.hasPreVectorizationKeepAliveWork
import com.xmankevin.lightspot.data.llm.preVectorizationCardLabelsFromConfiguredMode
import com.xmankevin.lightspot.data.llm.preVectorizationCardPhaseLine
import com.xmankevin.lightspot.data.llm.reconcileAtMostOneBackgroundRunningLane
import com.xmankevin.lightspot.data.llm.resolvePreVectorizationNotificationLane
import com.xmankevin.lightspot.data.llm.shouldHoldKeepAliveOverlay
import com.xmankevin.lightspot.data.llm.shouldHoldSharedInferenceForegroundService
import com.xmankevin.lightspot.data.llm.orchestration.toListStructure
import com.xmankevin.lightspot.data.llm.withOptionalPreVectorizationPipelineLabels
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import com.xmankevin.lightspot.service.InferenceService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

object PreVecKeepAliveGraph {
    @Volatile
    var host: PreVecKeepAliveCoordinator? = null

    fun require(): PreVecKeepAliveCoordinator =
        checkNotNull(host) { "PreVecKeepAliveGraph 尚未装配" }
}

class PreVecKeepAliveCoordinator(
    private val appScope: CoroutineScope,
    private val appContext: () -> Context?,
    private val startupReady: () -> Boolean,
    private val taskQueue: () -> OnDeviceTaskQueue?,
    private val inferenceCoordinator: () -> InferenceTaskCoordinator?,
    private val preVecScheduler: () -> PreVecScheduler?,
    private val embeddingBackendMode: suspend () -> String?,
    private val ensureKeepAliveOverlay: (Boolean) -> Unit,
    private val dismissKeepAliveOverlay: () -> Unit,
) {
    @Volatile
    private var articleOpenForPreVectorization: Boolean = false
    @Volatile
    private var preVectorizationBackgroundKeepAlive = false
    @Volatile
    private var preVectorizationBackgroundArmed = false
    private var lastPreVecNotifyElapsedMs: Long = 0L
    private var lastPreVecNotifyMessage: String? = null
    @Volatile
    private var preVectorizationGateWaitActive = false
    @Volatile
    private var mainLlmModelLoadActive = false
    @Volatile
    private var preVectorizationEncodeActive = false
    @Volatile
    private var preVectorizationEmbeddingLoadActive = false
    @Volatile
    private var secondaryUiVisible = false
    @Volatile
    private var waitingForFeedCache = false
    @Volatile
    private var prevecWillNotRun = false

    fun setKeepAliveWaitFlags(waitingForFeedCache: Boolean, prevecWillNotRun: Boolean) {
        this.waitingForFeedCache = waitingForFeedCache
        this.prevecWillNotRun = prevecWillNotRun
        syncKeepAliveOverlay()
    }

    private val _backgroundPreVectorizationState = MutableStateFlow(BackgroundPreVectorizationState.default())
    val backgroundPreVectorizationState: StateFlow<BackgroundPreVectorizationState> =
        _backgroundPreVectorizationState.asStateFlow()

    val backgroundPreVectorizationListStructure: StateFlow<BackgroundPreVecListStructure> =
        _backgroundPreVectorizationState
            .map { it.toListStructure() }
            .distinctUntilChanged()
            .stateIn(
                appScope,
                SharingStarted.WhileSubscribed(5_000),
                BackgroundPreVectorizationState.default().toListStructure(),
            )

    private val _preVectorizationForegroundResume = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val preVectorizationForegroundResume: SharedFlow<Unit> = _preVectorizationForegroundResume.asSharedFlow()

    fun isArticleOpenForPreVectorization(): Boolean = articleOpenForPreVectorization
    fun setArticleOpenForPreVectorization(open: Boolean) { articleOpenForPreVectorization = open }
    suspend fun awaitArticleClosedForPreVectorizationWork() {
        while (isArticleOpenForPreVectorization()) delay(500)
    }

    fun setPreVectorizationGateWaitActive(active: Boolean) {
        preVectorizationGateWaitActive = active
        if (preVectorizationBackgroundKeepAlive) refreshPreVectorizationServiceNotification()
    }
    fun isPreVectorizationGateWaitActive(): Boolean = preVectorizationGateWaitActive
    fun isPreVectorizationEmbeddingLoadActive(): Boolean = preVectorizationEmbeddingLoadActive
    fun isMainLlmModelLoadActive(): Boolean = mainLlmModelLoadActive
    fun isPreVectorizationEncodeActive(): Boolean = preVectorizationEncodeActive

    fun setMainLlmModelLoadActive(active: Boolean) {
        mainLlmModelLoadActive = active
        val scheduler = preVecScheduler()
        if (active && scheduler != null && PreVecWorkBlockers.isBlockedByMainLlmModelLoad()) {
            scheduler.cancelActiveBatch()
        }
        if (!active) {
            DeferredBackgroundWorkResume.notifyInferenceWorkStateChanged("main-llm-load-end")
        }
    }

    fun setPreVectorizationEncodeActive(active: Boolean) {
        preVectorizationEncodeActive = active
        if (preVectorizationBackgroundKeepAlive) refreshPreVectorizationServiceNotification()
    }

    fun touchPreVectorizationNativeEncodeStarted() {
        preVecScheduler()?.let {
            it.touchLastPreVecEncodeProgress()
            it.touchSchedulerHeartbeat("native-encode-chunk")
        }
    }

    fun setPreVectorizationEmbeddingLoadActive(active: Boolean) {
        preVectorizationEmbeddingLoadActive = active
        syncPreVectorizationBackgroundKeepAlive()
    }

    fun applyPreVectorizationScheduleForCurrentUi(
        task: BackgroundPreVectorizationTaskState,
        isEnhancementLane: Boolean = false,
    ): BackgroundPreVectorizationTaskState = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PreVecKeepAliveCoordinator.applyPreVectorizationScheduleForCurrentUi") {
        val pauseScheduling = PreVecRunModeGate.isPaused() ||
            (inferenceCoordinator() != null && PreVecWorkBlockers.isBlockedForBackgroundGate())
        if (isEnhancementLane) {
            return applyEnhancementPreVectorScheduleForCurrentUi(
                task = task,
                fullState = _backgroundPreVectorizationState.value,
                pauseScheduling = pauseScheduling,
            )
        }
        return applyPreVectorizationScheduleStatus(task, pauseScheduling = pauseScheduling)
    }

    fun syncPreVectorizationLaneStatusesForCurrentUi(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PreVecKeepAliveCoordinator.syncPreVectorizationLaneStatusesForCurrentUi") {
        updateBackgroundPreVectorizationState { state ->
            state.copy(
                standard = applyPreVectorizationScheduleForCurrentUi(state.standard),
                enhancement = applyPreVectorizationScheduleForCurrentUi(state.enhancement, isEnhancementLane = true),
            )
        }
    }

    fun hasActiveBackgroundPreVectorizationWork(): Boolean =
        hasPreVectorizationKeepAliveWork(_backgroundPreVectorizationState.value)

    fun shouldRetainInferenceServiceForPreVectorization(): Boolean {
        val ctx = appContext() ?: return false
        return PreVecRunModeGate.mode.value == PreVecRunMode.RUNNING_FULL &&
            hasActiveBackgroundPreVectorizationWork() &&
            ctx.packageName.isNotBlank()
    }

    fun dismissSharedInferenceNotificationWhenInteractive() {
        val ctx = appContext() ?: return
        if (hasActiveBackgroundPreVectorizationWork() || preVectorizationEncodeActive) return
        preVectorizationBackgroundKeepAlive = false
        InferenceService.stopWhenIdle(ctx)
    }

    fun releaseInferenceServiceIfIdle(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PreVecKeepAliveCoordinator.releaseInferenceServiceIfIdle") {
        val ctx = appContext() ?: return
        val queue = taskQueue() ?: return
        if (queue.pendingCount.get() > 0) return
        val coordinator = inferenceCoordinator()
        if (coordinator != null && coordinator.queueState.value.hasAnyTask) return
        if (preVectorizationEncodeActive) return
        if (shouldRetainInferenceServiceForPreVectorization()) return
        InferenceService.stopWhenIdle(ctx)
    }

    fun setSecondaryUiVisible(visible: Boolean) {
        secondaryUiVisible = visible
    }

    fun prepareBackgroundKeepAlive(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PreVecKeepAliveCoordinator.prepareBackgroundKeepAlive") {
        if (secondaryUiVisible) return
        PreVecRunModeGate.setActivityResumed(false)
        PreVecRunModeGate.setAppForeground(false)
        armPreVectorizationBackgroundKeepAlive()
        syncKeepAliveOverlay()
    }

    fun armPreVectorizationBackgroundKeepAlive() {
        preVectorizationBackgroundArmed = true
        syncPreVectorizationBackgroundKeepAlive()
    }

    fun shouldHoldKeepAliveOverlayNow(): Boolean {
        val coordinator = inferenceCoordinator()
            ?: return preVectorizationBackgroundArmed || preVectorizationEncodeActive
        return shouldHoldKeepAliveOverlay(
            hasInferenceTasks = coordinator.queueState.value.hasAnyTask,
            encodeActive = preVectorizationEncodeActive,
            prevecArmed = preVectorizationBackgroundArmed,
            hasPrevecKeepAliveWork = hasActiveBackgroundPreVectorizationWork(),
            waitingForFeedCache = waitingForFeedCache,
            prevecWillNotRun = prevecWillNotRun,
        )
    }

    fun disarmPreVectorizationBackgroundKeepAlive() {
        preVectorizationBackgroundArmed = false
        syncPreVectorizationBackgroundKeepAlive()
    }

    fun syncKeepAliveOverlay() {
        if (appContext() == null) return
        appScope.launch(Dispatchers.Main.immediate) {
            if (shouldHoldKeepAliveOverlayNow()) {
                if (!PreVecRunModeGate.activityResumed.value) ensureKeepAliveOverlay(false)
            } else {
                dismissKeepAliveOverlay()
            }
        }
    }

    fun refreshPreVectorizationNotificationIfKeepAlive() {
        if (!preVectorizationBackgroundKeepAlive) return
        preVecScheduler()?.maybeLogPreVectorizationPreparingStall()
        refreshPreVectorizationServiceNotification()
    }

    fun syncPreVectorizationBackgroundKeepAlive(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PreVecKeepAliveCoordinator.syncPreVectorizationBackgroundKeepAlive") {
        val ctx = appContext() ?: return
        val queue = taskQueue() ?: return
        val coordinator = inferenceCoordinator() ?: return
        val state = _backgroundPreVectorizationState.value
        val queueState = coordinator.queueState.value
        val hasInferenceWork = queue.pendingCount.get() > 0 || queueState.hasAnyTask
        val hasPrevecWork = hasPreVectorizationKeepAliveWork(state)
        val shouldKeepAlive = shouldHoldSharedInferenceForegroundService(
            runMode = PreVecRunModeGate.mode.value,
            hasInferenceWork = hasInferenceWork,
            hasPrevecKeepAliveWork = hasPrevecWork,
            encodeActive = preVectorizationEncodeActive,
        )
        if (shouldKeepAlive) {
            PreVectorizationWakeLock.acquire(ctx)
            PreVecScreenOffKeepAwake.sync(ctx)
        } else {
            PreVecScreenOffKeepAwake.stop(ctx)
            PreVectorizationWakeLock.release()
        }
        if (shouldKeepAlive && !startupReady()) {
            syncKeepAliveOverlay()
            return
        }
        if (shouldKeepAlive) {
            preVectorizationBackgroundKeepAlive = true
            if (hasPrevecWork || preVectorizationEncodeActive) {
                refreshPreVectorizationServiceNotification()
            }
            InferenceService.start(ctx)
            InferenceService.syncForegroundLanes(ctx)
        } else {
            if (preVectorizationBackgroundKeepAlive) {
                val finalMessage = buildFinalNotificationMessage(state)
                preVectorizationBackgroundKeepAlive = false
                PreVectorizationWakeLock.release()
                if (finalMessage != null) {
                    val failed = listOf(state.standard, state.enhancement, state.notInterestedVectors)
                        .firstOrNull { it.status == BackgroundPreVectorizationStatus.Failed }
                    InferenceService.updateBackground(
                        context = ctx,
                        message = finalMessage,
                        indeterminateProgress = true,
                        taskType = failed?.taskName ?: "预向量化",
                        phase = "执行失败",
                        backend = failed?.let {
                            InferenceBackendLabels.cardBackendLabel(it.backend, it.modelPipeline)
                        },
                    )
                } else {
                    InferenceService.clearBackground(ctx)
                }
            }
            dismissSharedInferenceNotificationWhenInteractive()
            if (PreVecRunModeGate.mode.value == PreVecRunMode.RUNNING_FULL) {
                releaseInferenceServiceIfIdle()
            }
        }
        syncKeepAliveOverlay()
    }

    fun onPreVectorizationItemsEncoded(phase: SemanticSearchHelper.PreVecPhase, count: Int) {
        if (count <= 0) return
        if (PreVecRunModeGate.isPaused()) {
            preVecScheduler()?.stopEncodeForInteractiveUi("items-encoded-while-paused")
            return
        }
        updateBackgroundPreVectorizationState { state ->
            when (phase) {
                SemanticSearchHelper.PreVecPhase.STANDARD -> state.copy(
                    standard = applyPreVectorizationScheduleForCurrentUi(
                        state.standard.copy(executedCount = state.standard.executedCount + count),
                    ),
                )
                SemanticSearchHelper.PreVecPhase.ENHANCEMENT -> state.copy(
                    enhancement = applyPreVectorizationScheduleForCurrentUi(
                        state.enhancement.copy(executedCount = state.enhancement.executedCount + count),
                        isEnhancementLane = true,
                    ),
                )
            }
        }
        preVecScheduler()?.noteEncodeProgressFromItemsEncoded()
        if (preVectorizationBackgroundKeepAlive) refreshPreVectorizationServiceNotification()
    }

    fun updateBackgroundPreVectorizationState(
        update: (BackgroundPreVectorizationState) -> BackgroundPreVectorizationState,
    ) {
        _backgroundPreVectorizationState.value = reconcileAtMostOneBackgroundRunningLane(
            update(_backgroundPreVectorizationState.value),
        )
        syncPreVectorizationBackgroundKeepAlive()
    }

    suspend fun refreshPreVectorizationPipelineLabelsForConfiguredMode() {
        val mode = embeddingBackendMode() ?: return
        val loaded = MnnEmbeddingNative.getEmbeddingBackend()
        val labels = preVectorizationCardLabelsFromConfiguredMode(mode, loaded) ?: return
        updateBackgroundPreVectorizationState { state ->
            fun relabel(task: BackgroundPreVectorizationTaskState): BackgroundPreVectorizationTaskState {
                if (task.status != BackgroundPreVectorizationStatus.Running &&
                    task.status != BackgroundPreVectorizationStatus.Paused
                ) {
                    return task
                }
                return task.withOptionalPreVectorizationPipelineLabels(labels)
            }
            state.copy(
                standard = relabel(state.standard),
                enhancement = relabel(state.enhancement),
            )
        }
    }

    fun emitPreVectorizationForegroundResume() {
        _preVectorizationForegroundResume.tryEmit(Unit)
    }

    private fun buildFinalNotificationMessage(state: BackgroundPreVectorizationState): String? {
        val failedLane = listOf(state.standard, state.enhancement)
            .firstOrNull { it.status == BackgroundPreVectorizationStatus.Failed && !it.failureReason.isNullOrBlank() }
            ?: return null
        return formatPreVectorizationNotificationMessageInternal(
            lane = failedLane,
            embeddingLoadActive = false,
            encodeActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
    }

    private fun refreshPreVectorizationServiceNotification() {
        val ctx = appContext() ?: return
        if (!preVectorizationBackgroundKeepAlive) return
        val state = _backgroundPreVectorizationState.value
        if (!hasPreVectorizationKeepAliveWork(state) && !preVectorizationEncodeActive) return
        val lane = state.resolvePreVectorizationNotificationLane()
        val message: String
        val progressMax: Int
        val progressValue: Int
        if (lane == null || lane.totalCount <= 0) {
            message = "后台预向量化中⋯"
            progressMax = 0
            progressValue = 0
        } else {
            message = formatPreVectorizationNotificationMessageInternal(
                lane = lane,
                embeddingLoadActive = preVectorizationEmbeddingLoadActive,
                encodeActive = preVectorizationEncodeActive,
                gateWaitActive = preVectorizationGateWaitActive,
                blockedByOnDevice = PreVecWorkBlockers.isBlockedByOnDeviceWork(includeAiSummary = true),
            )
            progressMax = lane.totalCount
            progressValue = lane.executedCount.coerceIn(0, lane.totalCount)
        }
        val now = SystemClock.elapsedRealtime()
        if (message == lastPreVecNotifyMessage && now - lastPreVecNotifyElapsedMs < 1_500L) return
        lastPreVecNotifyMessage = message
        lastPreVecNotifyElapsedMs = now
        val phase = if (lane != null) {
            preVectorizationCardPhaseLine(
                lane = lane,
                embeddingLoadActive = preVectorizationEmbeddingLoadActive,
                encodeActive = preVectorizationEncodeActive,
                gateWaitActive = preVectorizationGateWaitActive,
                blockedByOnDevice = PreVecWorkBlockers.isBlockedByOnDeviceWork(includeAiSummary = true),
            )
        } else {
            "向量化中"
        }
        InferenceService.updateBackground(
            context = ctx,
            message = message,
            indeterminateProgress = progressMax <= 0,
            progressMax = progressMax,
            progressValue = progressValue,
            taskType = lane?.taskName ?: "预向量化",
            phase = phase,
            backend = lane?.let { InferenceBackendLabels.cardBackendLabel(it.backend, it.modelPipeline) },
        )
    }
}
