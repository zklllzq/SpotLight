package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.core.startup.OnDeviceBackgroundQuietGate
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot
import com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeRegistry
import com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate
import com.xmankevin.lightspot.data.llm.residency.ModelResidencyEligibility
import com.xmankevin.lightspot.data.llm.residency.OnDeviceModelResidencyController

/*
 * 端侧 LLM 域字段的成块装配：[AppContainer] 只保留 lateinit 属性与赋值行，构造参数在此按所有权集中。
 * 调用顺序与 [AppContainer.init] 原顺序一致，不改初始化时序。
 */

/** 推理任务协调器：注入历史存储，任务完成时写入历史。 */
internal fun assembleInferenceTaskCoordinator(container: AppContainer): InferenceTaskCoordinator =
    InferenceTaskCoordinator(
        historyStore = container.inferenceTaskHistoryDataStore,
        stageRecorder = container.inferenceStageRecorder,
        capabilityDisabledChecker = { cap ->
            container.isLlmTaskRouterInitialized() && container.llmTaskRouter.isCapabilityDisabledNow(cap)
        },
        dependencyReleaseNotifier = ForegroundWorkResumeRegistry::notifyDependentsReleased,
        backgroundWorkStateNotifier = DeferredBackgroundWorkResume::notifyInferenceWorkStateChanged,
        interruptedTaskStore = container.interruptedTaskDataStore,
    )

/** 口径 A：常驻/预载跟快照（禁止 Main 同步 JNI 抢 g_llm_mutex）。 */
internal fun assembleOnDeviceModelResidencyController(container: AppContainer): OnDeviceModelResidencyController {
    val mainBackendLive: () -> Pair<Boolean, String> = { MainLlmStatusSnapshot.snapshot() }
    return OnDeviceModelResidencyController(
        scope = container.appScope,
        onDeviceLlmDataStore = container.onDeviceLlmDataStore,
        resourcePressure = container.resourcePressureState,
        runPreloadSummaryForResidency = { container.llmTaskRouter.preloadSummaryForResidency() },
        unloadOnResidencyRelease = { reason ->
            container.llmTaskRouter.unloadSummaryForResidencyRelease(reason)
        },
        hasActiveOnDeviceSummaryWork = {
            container.isOnDeviceTaskQueueInitialized() && container.onDeviceTaskQueue.pendingCount.get() > 0
        },
        shouldDeferPreload = {
            OnDeviceBackgroundQuietGate.shouldDeferBackgroundWork() ||
                (!PreVecRunModeGate.appForeground.value &&
                    PreVecKeepAliveGraph.require().hasActiveBackgroundPreVectorizationWork())
        },
        isCpuResidencyEligible = {
            val (loaded, backend) = mainBackendLive()
            ModelResidencyEligibility.isCpuResidencyEligible(loaded, backend)
        },
        shouldPreloadForceCpu = {
            val (loaded, backend) = mainBackendLive()
            ModelResidencyEligibility.shouldPreloadForceCpu(loaded, backend)
        },
        mainBackendSnapshot = mainBackendLive,
    )
}

/**
 * L1 门控 → 调度器编排：模式转移（PAUSED/CONCESSION/FULL）与解锁重试统一经 Listener 转发，
 * 替代旧的 ensureBackgroundPreVectorizationHandler / onPreVectorizationUiBecameNonInteractive 可空回调。
 * 须在 `preVecScheduler` 赋值之后调用。
 */
internal fun bindPreVecRunModeGateListener(container: AppContainer) {
    PreVecRunModeGate.setListener(object : PreVecRunModeGate.Listener {
        override fun onEnterPausedInteractive(wasAppForeground: Boolean) {
            container.preVecScheduler.onEnterPausedInteractive(wasAppForeground)
            PreVecKeepAliveGraph.require().syncPreVectorizationBackgroundKeepAlive()
        }

        override fun onEnterConcession(wasAppForeground: Boolean) {
            container.preVecScheduler.onEnterConcession(wasAppForeground)
            PreVecKeepAliveGraph.require().syncPreVectorizationBackgroundKeepAlive()
        }

        override fun onEnterFull(wasInteractive: Boolean, appForegroundChanged: Boolean) {
            container.preVecScheduler.onEnterFull(wasInteractive, appForegroundChanged)
            PreVecKeepAliveGraph.require().syncPreVectorizationBackgroundKeepAlive()
        }

        override fun onScreenUnlocked() {
            container.preVecScheduler.onScreenUnlocked()
        }

        override fun onForcedPausedRefresh() {
            container.preVecScheduler.onForcedPausedRefresh()
        }
    })
}
