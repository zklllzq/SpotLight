package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.prevec.PREVEC_NULL_BATCH_EXIT_REASON
import com.xmankevin.lightspot.data.llm.prevec.shouldPreserveDeferredEnhancementPreVectorTask
import com.xmankevin.lightspot.data.llm.prevec.transitionEnhancementPreVectorTaskToDeferredPaused
import com.xmankevin.lightspot.data.llm.prevec.transitionEnhancementPreVectorTaskToRunning
import com.xmankevin.lightspot.data.llm.prevec.transitionFailedPreVectorTaskToUserRetry
import com.xmankevin.lightspot.data.llm.prevec.transitionStandardPreVectorTaskToRunning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 覆盖「Embedding 部署状态变化后，后台预向量化进入 Running」时的状态转移，
 * 防止 Unavailable / NotStarted 等路径未写入 totalCount 而出现 0/0 Running。
 */
class BackgroundPreVectorizationRunningTransitionTest {

    private val baseStandard = BackgroundPreVectorizationState.default().standard

    /** 非 defer 的带原因暂停：批调度须保留状态与原因（不覆写为 Running）。 */
    private val DISCLOSED_PAUSE_REASON = "等待预向量化完成"

    @Test
    fun transitionStandard_afterSyncFromUnavailable_resetsTotalAndRunning() {
        val unavailable = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Unavailable,
            totalCount = 0,
            executedCount = 0,
        )
        val afterSync = syncBackgroundPreVectorizationStateWithEmbeddingDeployment(
            BackgroundPreVectorizationState.default().copy(standard = unavailable),
            embedDeployed = true,
        ).standard

        assertEquals(BackgroundPreVectorizationStatus.NotStarted, afterSync.status)
        val next = transitionStandardPreVectorTaskToRunning(
            current = afterSync,
            prevStatus = afterSync.status,
            unvectorizedCount = 4,
        )
        assertEquals(BackgroundPreVectorizationStatus.Running, next.status)
        assertEquals(4, next.totalCount)
        assertEquals(0, next.executedCount)
        assertEquals(0L, next.totalSumMs)
    }

    @Test
    fun transitionStandard_fromUnavailableWithoutSync_setsTotalCount() {
        val unavailable = baseStandard.copy(status = BackgroundPreVectorizationStatus.Unavailable)
        val next = transitionStandardPreVectorTaskToRunning(
            current = unavailable,
            prevStatus = BackgroundPreVectorizationStatus.Unavailable,
            unvectorizedCount = 3,
        )
        assertEquals(BackgroundPreVectorizationStatus.Running, next.status)
        assertEquals(3, next.totalCount)
        assertEquals(0, next.executedCount)
    }

    @Test
    fun transitionStandard_fromPausedWithDisclosedReason_preservesPausedAndReason() {
        val paused = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 10,
            executedCount = 4,
            totalSumMs = 100L,
            failureReason = DISCLOSED_PAUSE_REASON,
        )
        val next = transitionStandardPreVectorTaskToRunning(
            current = paused,
            prevStatus = BackgroundPreVectorizationStatus.Paused,
            unvectorizedCount = 99,
        )
        assertEquals(BackgroundPreVectorizationStatus.Paused, next.status)
        assertEquals(DISCLOSED_PAUSE_REASON, next.failureReason)
        assertEquals(10, next.totalCount)
        assertEquals(4, next.executedCount)
    }

    @Test
    fun transitionStandard_fromPausedWithoutReason_resumesRunning() {
        val paused = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 10,
            executedCount = 4,
            totalSumMs = 100L,
            failureReason = null,
        )
        val next = transitionStandardPreVectorTaskToRunning(
            current = paused,
            prevStatus = BackgroundPreVectorizationStatus.Paused,
            unvectorizedCount = 99,
        )
        assertEquals(BackgroundPreVectorizationStatus.Running, next.status)
        assertEquals(null, next.failureReason)
    }

    @Test
    fun transitionStandard_fromFailedWithRetryableReason_resumesRunning() {
        val failed = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Failed,
            totalCount = 10,
            executedCount = 0,
            failureReason = com.xmankevin.lightspot.data.llm.prevec.PREVEC_NULL_BATCH_EXIT_REASON,
        )
        val next = transitionStandardPreVectorTaskToRunning(
            current = failed,
            prevStatus = BackgroundPreVectorizationStatus.Failed,
            unvectorizedCount = 99,
        )
        assertEquals(BackgroundPreVectorizationStatus.Running, next.status)
        assertEquals(null, next.failureReason)
        assertEquals(99, next.totalCount)
        assertEquals(0, next.executedCount)
    }

    @Test
    fun transitionStandard_fromFailed_preservesFailedState() {
        val failed = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Failed,
            totalCount = 8,
            executedCount = 0,
            failureReason = "NPU 不可用：测试",
        )
        val next = transitionStandardPreVectorTaskToRunning(
            current = failed,
            prevStatus = BackgroundPreVectorizationStatus.Failed,
            unvectorizedCount = 8,
        )
        assertEquals(BackgroundPreVectorizationStatus.Failed, next.status)
        assertEquals("NPU 不可用：测试", next.failureReason)
    }

    @Test
    fun transitionStandard_fromRunning_preservesCounts() {
        val running = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Running,
            totalCount = 8,
            executedCount = 2,
            totalSumMs = 50L,
        )
        val next = transitionStandardPreVectorTaskToRunning(
            current = running,
            prevStatus = BackgroundPreVectorizationStatus.Running,
            unvectorizedCount = 1,
        )
        assertEquals(BackgroundPreVectorizationStatus.Running, next.status)
        assertEquals(8, next.totalCount)
        assertEquals(2, next.executedCount)
    }

    @Test
    fun transitionEnhancement_embedRemovedThenRestored_sameAsStandard() {
        val baseEnh = BackgroundPreVectorizationState.default().enhancement
        val unavailable = baseEnh.copy(status = BackgroundPreVectorizationStatus.Unavailable)
        val afterSync = syncBackgroundPreVectorizationStateWithEmbeddingDeployment(
            BackgroundPreVectorizationState.default().copy(enhancement = unavailable),
            embedDeployed = true,
        ).enhancement
        assertEquals(BackgroundPreVectorizationStatus.NotStarted, afterSync.status)

        val next = transitionEnhancementPreVectorTaskToRunning(
            current = afterSync,
            prevStatus = afterSync.status,
            needEnhanceCount = 5,
        )
        assertEquals(BackgroundPreVectorizationStatus.Running, next.status)
        assertEquals(5, next.totalCount)
        assertEquals(0, next.executedCount)
    }

    @Test
    fun transitionEnhancement_fromUnavailable_setsTotalCount() {
        val unavailable = BackgroundPreVectorizationState.default().enhancement.copy(
            status = BackgroundPreVectorizationStatus.Unavailable,
        )
        val next = transitionEnhancementPreVectorTaskToRunning(
            current = unavailable,
            prevStatus = BackgroundPreVectorizationStatus.Unavailable,
            needEnhanceCount = 2,
        )
        assertEquals(2, next.totalCount)
        assertEquals(BackgroundPreVectorizationStatus.Running, next.status)
    }

    @Test
    fun embeddingRemoved_marksUnavailable_preservesCountsUntilNextTransition() {
        val running = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 6,
                executedCount = 1,
            ),
        )
        val removed = syncBackgroundPreVectorizationStateWithEmbeddingDeployment(running, embedDeployed = false)
        assertEquals(BackgroundPreVectorizationStatus.Unavailable, removed.standard.status)
        assertEquals(6, removed.standard.totalCount)
        assertEquals(1, removed.standard.executedCount)
    }

    @Test
    fun resolveNotificationLane_prefersPausedStandardWithPendingOverEmptyEnhancement() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Paused,
                totalCount = 128,
                executedCount = 5,
            ),
            enhancement = BackgroundPreVectorizationState.default().enhancement,
        )
        val lane = state.resolvePreVectorizationNotificationLane()
        assertEquals(128, lane?.totalCount)
        assertEquals(5, lane?.executedCount)
    }

    @Test
    fun resolveNotificationLane_prefersRunningStandardOverPausedEnhancementWithReason() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 50,
                executedCount = 10,
            ),
            enhancement = BackgroundPreVectorizationState.default().enhancement.copy(
                status = BackgroundPreVectorizationStatus.Paused,
                totalCount = 20,
                executedCount = 2,
                failureReason = PREVEC_EMBEDDING_DEFER_PAUSED_REASON,
            ),
        )
        val lane = state.resolvePreVectorizationNotificationLane()
        assertEquals("预向量化", lane?.taskName)
        assertEquals(50, lane?.totalCount)
    }

    @Test
    fun applyScheduleStatus_preservesPausedWithFailureReasonInBackground() {
        val paused = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 5,
            executedCount = 0,
            failureReason = DISCLOSED_PAUSE_REASON,
        )
        val next = applyPreVectorizationScheduleStatus(paused, pauseScheduling = false)
        assertEquals(BackgroundPreVectorizationStatus.Paused, next.status)
        assertEquals(DISCLOSED_PAUSE_REASON, next.failureReason)
    }

    @Test
    fun resolveNotificationLane_ignoresNotInterestedConsolidationLane() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 100,
                executedCount = 10,
            ),
            notInterestedVectors = BackgroundPreVectorizationState.default().notInterestedVectors.copy(
                status = BackgroundPreVectorizationStatus.Paused,
                totalCount = 3,
                executedCount = 0,
                failureReason = "等待预向量化完成",
            ),
        )
        val lane = state.resolvePreVectorizationNotificationLane()
        assertEquals("预向量化", lane?.taskName)
        assertEquals(100, lane?.totalCount)
    }

    @Test
    fun resolveNotificationLane_prefersRunningNotInterestedOverPausedStandard() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Paused,
                totalCount = 100,
                executedCount = 10,
            ),
            notInterestedVectors = BackgroundPreVectorizationState.default().notInterestedVectors.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 5,
                executedCount = 1,
            ),
        )
        val lane = state.resolvePreVectorizationNotificationLane()
        assertEquals("不感兴趣向量整理", lane?.taskName)
        assertEquals(5, lane?.totalCount)
    }

    @Test
    fun resolveNotificationLane_prefersLaneWithMoreRemainingWork() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 10,
                executedCount = 9,
            ),
            enhancement = BackgroundPreVectorizationState.default().enhancement.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 20,
                executedCount = 2,
            ),
        )
        val lane = state.resolvePreVectorizationNotificationLane()
        assertEquals("增强预向量化", lane?.taskName)
    }

    @Test
    fun progressDisplay_matchesNotificationProgressText() {
        val task = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Running,
            totalCount = 10,
            executedCount = 3,
        )
        assertEquals("3/10", task.progressDisplay)
        val notification = formatPreVectorizationNotificationMessageInternal(
            lane = task,
            embeddingLoadActive = false,
            encodeActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
        assertEquals("向量化中 · 进度 3/10", notification)
    }

    @Test
    fun parseTaskCountProgress_readsKnownCountFormats() {
        assertEquals(3 to 10, parseTaskCountProgress("运行中 · 进度 3/10"))
        assertEquals(3 to 28, parseTaskCountProgress("生成中 3/28"))
        assertEquals(2 to 5, parseTaskCountProgress("TTS 合成 (2/5)"))
        assertEquals(3 to 8, parseTaskCountProgress("编译分块 3/8（size=64）"))
        assertEquals(null, parseTaskCountProgress("加载模型中"))
    }

    @Test
    fun formatNotificationMessage_notInterestedUsesDisplayName() {
        val lane = BackgroundPreVectorizationState.default().notInterestedVectors.copy(
            status = BackgroundPreVectorizationStatus.Running,
            totalCount = 5,
            executedCount = 2,
        )
        val message = formatPreVectorizationNotificationMessageInternal(
            lane = lane,
            embeddingLoadActive = false,
            encodeActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
        assertEquals("向量化中 · 进度 2/5", message)
    }

    @Test
    fun formatNotificationMessage_pausedWithReason_showsPausePrefix() {
        val lane = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 10,
            executedCount = 2,
            failureReason = PREVEC_EMBEDDING_DEFER_PAUSED_REASON,
        )
        val message = formatPreVectorizationNotificationMessageInternal(
            lane = lane,
            embeddingLoadActive = false,
            encodeActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
        assertEquals(true, message.startsWith("已暂停："))
        assertEquals(true, message.contains("进度 2/10"))
    }

    @Test
    fun formatNotificationMessage_failedWithReason_showsFailedPrefix() {
        val lane = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Failed,
            totalCount = 5,
            executedCount = 0,
            failureReason = "NPU 不可用：测试",
        )
        val message = formatPreVectorizationNotificationMessageInternal(
            lane = lane,
            embeddingLoadActive = false,
            encodeActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
        assertEquals(true, message.startsWith("失败："))
        assertEquals(true, message.contains("进度 0/5"))
    }

    @Test
    fun formatNotificationMessage_gateWait_showsWaitingSubstate() {
        val lane = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Running,
            totalCount = 8,
            executedCount = 0,
        )
        val message = formatPreVectorizationNotificationMessageInternal(
            lane = lane,
            embeddingLoadActive = false,
            encodeActive = false,
            gateWaitActive = true,
            blockedByOnDevice = false,
        )
        assertEquals("等待端侧任务 · 进度 0/8", message)
    }

    @Test
    fun formatNotificationMessage_pausedWithoutReason_showsPausedNotPreparing() {
        val lane = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 9,
            executedCount = 0,
        )
        val message = formatPreVectorizationNotificationMessageInternal(
            lane = lane,
            embeddingLoadActive = false,
            encodeActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
        assertEquals("已暂停 · 进度 0/9", message)
    }

    @Test
    fun applyScheduleStatus_nonInteractive_runsWhilePending() {
        val task = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 10,
            executedCount = 0,
        )
        val running = applyPreVectorizationScheduleStatus(task, pauseScheduling = false)
        assertEquals(BackgroundPreVectorizationStatus.Running, running.status)
    }

    @Test
    fun resolveBackendLabels_cpuMode_alwaysCpu() {
        val (backend, pipeline) = resolvePreVectorizationBackendLabelsForDisplay(
            configuredMode = "cpu",
            loadedBackend = "mnn_opencl",
        )
        assertEquals("CPU", backend)
        assertEquals("CPU", pipeline)
    }

    @Test
    fun resolveBackendLabels_autoOrOpenCl_followsLoadedBackend() {
        assertEquals(
            "GPU (OpenCL)" to "GPU (OpenCL)",
            resolvePreVectorizationBackendLabelsForDisplay(configuredMode = "opencl", loadedBackend = "mnn_opencl"),
        )
        assertEquals(
            "CPU" to "CPU",
            resolvePreVectorizationBackendLabelsForDisplay(configuredMode = "auto", loadedBackend = "mnn_cpu"),
        )
        assertEquals(
            "端侧" to "端侧",
            resolvePreVectorizationBackendLabelsForDisplay(configuredMode = "opencl", loadedBackend = ""),
        )
    }

    @Test
    fun pipelineLabelFromEmbeddingBackend_neverProducesNpuLabel() {
        listOf("mnn_qnn", "mnn_npu", "mnn_neuropilot", "qnn").forEach { raw ->
            assertEquals(raw, "端侧", pipelineLabelFromEmbeddingBackend(raw))
        }
        assertEquals("GPU (OpenCL)", pipelineLabelFromEmbeddingBackend("mnn_opencl"))
        assertEquals("CPU", pipelineLabelFromEmbeddingBackend("mnn_cpu"))
        assertEquals("NPU（Hexagon）", pipelineLabelFromEmbeddingBackend("mnn_hexagon"))
    }

    @Test
    fun formatNotificationMessage_pausedWhileEmbeddingLoad_showsPausedNotLoading() {
        val lane = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 12,
            executedCount = 0,
        )
        val message = formatPreVectorizationNotificationMessageInternal(
            lane = lane,
            embeddingLoadActive = true,
            encodeActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
        assertEquals("已暂停 · 进度 0/12", message)
    }

    @Test
    fun formatNotificationMessage_embeddingLoad_showsLoadingSubstate() {
        val lane = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Running,
            totalCount = 12,
            executedCount = 0,
        )
        val message = formatPreVectorizationNotificationMessageInternal(
            lane = lane,
            embeddingLoadActive = true,
            encodeActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
        assertEquals("加载模型中 · 进度 0/12", message)
    }

    @Test
    fun formatNotificationMessage_encodeActive_showsVectorizingSubstate() {
        val lane = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Running,
            totalCount = 12,
            executedCount = 0,
        )
        val message = formatPreVectorizationNotificationMessageInternal(
            lane = lane,
            embeddingLoadActive = false,
            encodeActive = true,
            gateWaitActive = false,
            blockedByOnDevice = false,
        )
        assertEquals("向量化中 · 进度 0/12", message)
    }

    @Test
    fun shouldSkipPreVectorizationWatchdogDuringNativeWork_encodeOrLoad() {
        assertTrue(
            shouldSkipPreVectorizationWatchdogDuringNativeWork(
                batchJobActive = false,
                encodeActive = true,
                embeddingLoadActive = false,
            ),
        )
        assertTrue(
            shouldSkipPreVectorizationWatchdogDuringNativeWork(
                batchJobActive = false,
                encodeActive = false,
                embeddingLoadActive = true,
            ),
        )
        assertFalse(
            shouldSkipPreVectorizationWatchdogDuringNativeWork(
                batchJobActive = false,
                encodeActive = false,
                embeddingLoadActive = false,
            ),
        )
    }

    @Test
    fun shouldFirePreVectorizationWatchdog_runningFullStalled() {
        val now = 200_000L
        assertEquals(
            true,
            shouldFirePreVectorizationWatchdog(
                paused = false,
                hasActiveWork = true,
                lastEncodeProgressMs = now - com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_FULL_MS,
                nowMs = now,
                stallThresholdMs = com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_FULL_MS,
            ),
        )
    }

    @Test
    fun shouldFirePreVectorizationWatchdog_pausedIgnored() {
        val now = 200_000L
        assertEquals(
            false,
            shouldFirePreVectorizationWatchdog(
                paused = true,
                hasActiveWork = true,
                lastEncodeProgressMs = now - com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_FULL_MS,
                nowMs = now,
                stallThresholdMs = com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_FULL_MS,
            ),
        )
    }

    @Test
    fun shouldFirePreVectorizationWatchdog_recentProgressIgnored() {
        val now = 200_000L
        assertEquals(
            false,
            shouldFirePreVectorizationWatchdog(
                paused = false,
                hasActiveWork = true,
                lastEncodeProgressMs = now - 30_000L,
                nowMs = now,
                stallThresholdMs = com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_FULL_MS,
            ),
        )
    }

    @Test
    fun shouldFirePreVectorizationWatchdog_concessionThresholdScaled() {
        // CONCESSION 档阈值 ×3：FULL 档已超时的进展间隔，在 CONCESSION 档不应误杀。
        val now = 400_000L
        val sinceProgress = com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_FULL_MS + 10_000L
        assertEquals(
            false,
            shouldFirePreVectorizationWatchdog(
                paused = false,
                hasActiveWork = true,
                lastEncodeProgressMs = now - sinceProgress,
                nowMs = now,
                stallThresholdMs = com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_CONCESSION_MS,
            ),
        )
        assertEquals(
            true,
            shouldFirePreVectorizationWatchdog(
                paused = false,
                hasActiveWork = true,
                lastEncodeProgressMs = now - com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_CONCESSION_MS,
                nowMs = now,
                stallThresholdMs = com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.WATCHDOG_STALL_CONCESSION_MS,
            ),
        )
    }

    @Test
    fun withOptionalPipelineLabels_null_keepsExistingBackend() {
        val task = baseStandard.copy(backend = "端侧", modelPipeline = "GPU (OpenCL)")
        val next = task.withOptionalPreVectorizationPipelineLabels(null)
        assertEquals("端侧", next.backend)
        assertEquals("GPU (OpenCL)", next.modelPipeline)
        assertEquals("Embedding", next.pipelineDescription)
    }

    @Test
    fun applyScheduleStatus_appForeground_pausedWhilePending() {
        val running = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Running,
            totalCount = 10,
            executedCount = 3,
        )
        val paused = applyPreVectorizationScheduleStatus(running, pauseScheduling = true)
        assertEquals(BackgroundPreVectorizationStatus.Paused, paused.status)
    }

    @Test
    fun applyScheduleStatus_background_runningWhilePending() {
        val task = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 10,
            executedCount = 3,
        )
        val running = applyPreVectorizationScheduleStatus(task, pauseScheduling = false)
        assertEquals(BackgroundPreVectorizationStatus.Running, running.status)
    }

    @Test
    fun preVectorizationCardLabelsFromConfiguredMode_cpu_alwaysCpu() {
        val (backend, pipeline) = preVectorizationCardLabelsFromConfiguredMode(
            configuredMode = "cpu",
            loadedBackend = "",
        )!!
        assertEquals("CPU", backend)
        assertEquals("CPU", pipeline)
    }

    @Test
    fun preVectorizationCardLabelsFromConfiguredMode_openClUnloaded_keepsCardLabel() {
        assertEquals(null, preVectorizationCardLabelsFromConfiguredMode(configuredMode = "opencl", loadedBackend = ""))
        assertEquals(
            "GPU (OpenCL)" to "GPU (OpenCL)",
            preVectorizationCardLabelsFromConfiguredMode(configuredMode = "opencl", loadedBackend = "mnn_opencl"),
        )
    }

    @Test
    fun notInterestedConsolidationTask_defaultsToCpuRunMode() {
        val ni = BackgroundPreVectorizationState.default().notInterestedVectors
        assertEquals(NOT_INTERESTED_CONSOLIDATION_TASK, ni.taskName)
        assertEquals("CPU", InferenceBackendLabels.cardBackendLabel(ni.backend, ni.modelPipeline))
    }

    @Test
    fun relabelLegacyNpuHistoryRecord_notInterestedBecomesCpu_otherTasksBecomeOnDevice() {
        val ni = InferenceTaskRecord(
            taskId = "ni-1",
            taskType = NOT_INTERESTED_CONSOLIDATION_TASK,
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 10L,
            success = true,
            modelPipeline = "QNN NPU",
            hardwareBackend = "NeuroPilot",
        )
        val fixed = relabelLegacyNpuHistoryRecord(ni)
        assertEquals("端侧", fixed?.backend)
        assertEquals("CPU", fixed?.modelPipeline)
        assertEquals("CPU", fixed?.hardwareBackend)

        val other = relabelLegacyNpuHistoryRecord(ni.copy(taskType = "后台预向量化", backend = "mnn_qnn"))
        assertEquals("端侧", other?.backend)
        assertEquals("端侧", other?.modelPipeline)
        assertEquals("端侧", other?.hardwareBackend)

        assertEquals(
            null,
            relabelLegacyNpuHistoryRecord(ni.copy(modelPipeline = "CPU", hardwareBackend = "CPU")),
        )
        assertEquals(
            null,
            relabelLegacyNpuHistoryRecord(ni.copy(modelPipeline = "input · GPU (OpenCL)", hardwareBackend = null)),
        )
    }

    @Test
    fun defaultStandardTask_doesNotHardcodeNpuPipeline() {
        val standard = BackgroundPreVectorizationState.default().standard
        assertEquals(null, standard.modelPipeline)
    }

    @Test
    fun transitionEnhancement_deferredPaused_whenStandardStillPending() {
        val baseEnh = BackgroundPreVectorizationState.default().enhancement
        val next = transitionEnhancementPreVectorTaskToDeferredPaused(
            current = baseEnh,
            prevStatus = baseEnh.status,
            needEnhanceCount = 4,
        )
        assertEquals(BackgroundPreVectorizationStatus.Paused, next.status)
        assertEquals(4, next.totalCount)
        assertEquals(0, next.executedCount)
    }

    @Test
    fun shouldPreserveDeferredEnhancementPreVectorTask_whenPausedAndIncomplete() {
        val task = BackgroundPreVectorizationState.default().enhancement.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 4,
            executedCount = 1,
        )
        assertTrue(shouldPreserveDeferredEnhancementPreVectorTask(task))
        assertFalse(shouldPreserveDeferredEnhancementPreVectorTask(task.copy(executedCount = 4)))
        assertFalse(shouldPreserveDeferredEnhancementPreVectorTask(task.copy(status = BackgroundPreVectorizationStatus.Running)))
    }

    @Test
    fun applyEnhancementSchedule_keepsPausedWhileStandardRunning() {
        val full = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 8,
                executedCount = 2,
            ),
            enhancement = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 5,
                executedCount = 0,
            ),
        )
        assertTrue(shouldDeferEnhancementPreVectorUiRunning(full))
        val scheduled = applyEnhancementPreVectorScheduleForCurrentUi(
            task = full.enhancement,
            fullState = full,
            pauseScheduling = false,
        )
        assertEquals(BackgroundPreVectorizationStatus.Paused, scheduled.status)
    }

    @Test
    fun applyEnhancementSchedule_runningAfterStandardComplete() {
        val full = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Completed,
                totalCount = 8,
                executedCount = 8,
            ),
            enhancement = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Paused,
                totalCount = 5,
                executedCount = 0,
            ),
        )
        assertFalse(shouldDeferEnhancementPreVectorUiRunning(full))
        val scheduled = applyEnhancementPreVectorScheduleForCurrentUi(
            task = full.enhancement,
            fullState = full,
            pauseScheduling = false,
        )
        assertEquals(BackgroundPreVectorizationStatus.Running, scheduled.status)
    }

    @Test
    fun reconcileAtMostOneBackgroundRunningLane_defersEnhancementWhileStandardRunning() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 5,
                executedCount = 1,
            ),
            enhancement = baseStandard.copy(
                taskName = "增强预向量化",
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 3,
                executedCount = 0,
            ),
        )
        val reconciled = reconcileAtMostOneBackgroundRunningLane(state)
        assertEquals(BackgroundPreVectorizationStatus.Running, reconciled.standard.status)
        assertEquals(BackgroundPreVectorizationStatus.Paused, reconciled.enhancement.status)
    }

    @Test
    fun reconcileAtMostOneBackgroundRunningLane_pausesNiWhenStandardRunning() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 2,
                executedCount = 0,
            ),
            notInterestedVectors = BackgroundPreVectorizationState.default().notInterestedVectors.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 4,
                executedCount = 0,
            ),
        )
        val reconciled = reconcileAtMostOneBackgroundRunningLane(state)
        assertEquals(BackgroundPreVectorizationStatus.Running, reconciled.standard.status)
        assertEquals(BackgroundPreVectorizationStatus.Paused, reconciled.notInterestedVectors.status)
    }

    @Test
    fun reconcileAtMostOneBackgroundRunningLane_keepsSingleRunningLane() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = baseStandard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 2,
                executedCount = 0,
            ),
            enhancement = baseStandard.copy(
                taskName = "增强预向量化",
                status = BackgroundPreVectorizationStatus.Paused,
                totalCount = 3,
                executedCount = 0,
            ),
        )
        val reconciled = reconcileAtMostOneBackgroundRunningLane(state)
        assertEquals(BackgroundPreVectorizationStatus.Running, reconciled.standard.status)
        assertEquals(BackgroundPreVectorizationStatus.Paused, reconciled.enhancement.status)
    }

    @Test
    fun transitionFailedPreVectorTaskToUserRetry_preservesBatchProgress() {
        val failed = baseStandard.copy(
            status = BackgroundPreVectorizationStatus.Failed,
            totalCount = 10,
            executedCount = 6,
            totalSumMs = 12_000L,
            failureReason = PREVEC_NULL_BATCH_EXIT_REASON,
        )
        val retried = transitionFailedPreVectorTaskToUserRetry(failed)
        requireNotNull(retried)
        assertEquals(BackgroundPreVectorizationStatus.Running, retried.status)
        assertEquals(10, retried.totalCount)
        assertEquals(6, retried.executedCount)
        assertEquals(12_000L, retried.totalSumMs)
        assertEquals(null, retried.failureReason)
    }

    @Test
    fun transitionFailedPreVectorTaskToUserRetry_ignoresNonFailed() {
        val running = baseStandard.copy(status = BackgroundPreVectorizationStatus.Running)
        assertEquals(null, transitionFailedPreVectorTaskToUserRetry(running))
    }
}
