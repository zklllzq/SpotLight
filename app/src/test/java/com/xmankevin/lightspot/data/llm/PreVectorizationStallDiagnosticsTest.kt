package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationPreparingStallContext
import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationRuntimeState
import com.xmankevin.lightspot.data.llm.prevec.formatPreVectorizationPreparingStallLog
import com.xmankevin.lightspot.data.llm.prevec.isCloudSummaryQueuedForDiagnostics
import com.xmankevin.lightspot.data.llm.prevec.isPreVectorizationPreparingNotificationSubstate
import com.xmankevin.lightspot.data.llm.prevec.resolvePreVectorizationRuntimeState
import com.xmankevin.lightspot.data.llm.prevec.shouldLogPreVectorizationPreparingStall
class PreVectorizationStallDiagnosticsTest {

    private val baseLane = BackgroundPreVectorizationState.default().standard.copy(
        status = BackgroundPreVectorizationStatus.Running,
        totalCount = 10,
        executedCount = 0,
    )

    @Test
    fun isPreparingSubstate_trueWhenRunningWithZeroProgressAndNoFlags() {
        assertTrue(
            isPreVectorizationPreparingNotificationSubstate(
                lane = baseLane,
                embeddingLoadActive = false,
                encodeActive = false,
                gateWaitActive = false,
                blockedByOnDevice = false,
            ),
        )
    }

    @Test
    fun isPreparingSubstate_falseWhenEncoding() {
        assertFalse(
            isPreVectorizationPreparingNotificationSubstate(
                lane = baseLane,
                embeddingLoadActive = false,
                encodeActive = true,
                gateWaitActive = false,
                blockedByOnDevice = false,
            ),
        )
    }

    @Test
    fun isPreparingSubstate_falseWhenEmbeddingLoading() {
        assertFalse(
            isPreVectorizationPreparingNotificationSubstate(
                lane = baseLane,
                embeddingLoadActive = true,
                encodeActive = false,
                gateWaitActive = false,
                blockedByOnDevice = false,
            ),
        )
    }

    @Test
    fun isPreparingSubstate_falseWhenGateWait() {
        assertFalse(
            isPreVectorizationPreparingNotificationSubstate(
                lane = baseLane,
                embeddingLoadActive = false,
                encodeActive = false,
                gateWaitActive = true,
                blockedByOnDevice = false,
            ),
        )
    }

    @Test
    fun isPreparingSubstate_falseWhenPaused() {
        assertFalse(
            isPreVectorizationPreparingNotificationSubstate(
                lane = baseLane.copy(status = BackgroundPreVectorizationStatus.Paused),
                embeddingLoadActive = false,
                encodeActive = false,
                gateWaitActive = false,
                blockedByOnDevice = false,
            ),
        )
    }

    @Test
    fun resolveRuntimeState_separatesActualProgressFromWaitingAndRecovery() {
        assertEquals(
            PreVectorizationRuntimeState.Encoding,
            resolvePreVectorizationRuntimeState(
                lane = baseLane,
                runMode = PreVecRunMode.RUNNING_FULL,
                embeddingLoadActive = false,
                encodeActive = true,
                gateWaitActive = false,
                blockedByOnDevice = false,
                watchdogRecovering = false,
            ),
        )
        assertEquals(
            PreVectorizationRuntimeState.WaitingForGate,
            resolvePreVectorizationRuntimeState(
                lane = baseLane,
                runMode = PreVecRunMode.RUNNING_CONCESSION,
                embeddingLoadActive = false,
                encodeActive = false,
                gateWaitActive = true,
                blockedByOnDevice = false,
                watchdogRecovering = false,
            ),
        )
        assertEquals(
            PreVectorizationRuntimeState.BlockedByForegroundTask,
            resolvePreVectorizationRuntimeState(
                lane = baseLane,
                runMode = PreVecRunMode.RUNNING_FULL,
                embeddingLoadActive = false,
                encodeActive = false,
                gateWaitActive = false,
                blockedByOnDevice = true,
                watchdogRecovering = false,
            ),
        )
        assertEquals(
            PreVectorizationRuntimeState.PausedInteractive,
            resolvePreVectorizationRuntimeState(
                lane = baseLane.copy(
                    status = BackgroundPreVectorizationStatus.Paused,
                    failureReason = PREVEC_EMBEDDING_DEFER_PAUSED_REASON,
                ),
                runMode = PreVecRunMode.RUNNING_FULL,
                embeddingLoadActive = false,
                encodeActive = false,
                gateWaitActive = false,
                blockedByOnDevice = false,
                watchdogRecovering = false,
            ),
        )
        assertEquals(
            PreVectorizationRuntimeState.StalledRecovering,
            resolvePreVectorizationRuntimeState(
                lane = baseLane,
                runMode = PreVecRunMode.RUNNING_FULL,
                embeddingLoadActive = false,
                encodeActive = false,
                gateWaitActive = false,
                blockedByOnDevice = false,
                watchdogRecovering = true,
            ),
        )
    }

    @Test
    fun shouldLogPreparingStall_respectsThresholdAndInterval() {
        val since = 1_000L
        assertFalse(
            shouldLogPreVectorizationPreparingStall(
                isPreparing = true,
                preparingSinceMs = since,
                lastLogMs = 0L,
                nowMs = since + 29_999L,
            ),
        )
        assertTrue(
            shouldLogPreVectorizationPreparingStall(
                isPreparing = true,
                preparingSinceMs = since,
                lastLogMs = 0L,
                nowMs = since + 30_000L,
            ),
        )
        assertFalse(
            shouldLogPreVectorizationPreparingStall(
                isPreparing = true,
                preparingSinceMs = since,
                lastLogMs = since + 30_000L,
                nowMs = since + 45_000L,
            ),
        )
        assertTrue(
            shouldLogPreVectorizationPreparingStall(
                isPreparing = true,
                preparingSinceMs = since,
                lastLogMs = since + 30_000L,
                nowMs = since + 60_000L,
            ),
        )
    }

    @Test
    fun shouldCancelNativeFirstProgressStall_onlyBeforeFirstProgress() {
        assertTrue(
            shouldCancelPreVectorizationNativeFirstProgressStall(
                nativeWorkActive = true,
                executedCount = 0,
                firstProgressAnchorMs = 1_000L,
                nowMs = 61_000L,
                timeoutMs = 60_000L,
            ),
        )
        assertFalse(
            shouldCancelPreVectorizationNativeFirstProgressStall(
                nativeWorkActive = true,
                executedCount = 1,
                firstProgressAnchorMs = 1_000L,
                nowMs = 61_000L,
                timeoutMs = 60_000L,
            ),
        )
        assertFalse(
            shouldCancelPreVectorizationNativeFirstProgressStall(
                nativeWorkActive = false,
                executedCount = 0,
                firstProgressAnchorMs = 1_000L,
                nowMs = 61_000L,
                timeoutMs = 60_000L,
            ),
        )
        assertFalse(
            "本轮刚开跑时，上一轮留下的旧进度不得立刻判超时",
            shouldCancelPreVectorizationNativeFirstProgressStall(
                nativeWorkActive = true,
                executedCount = 0,
                firstProgressAnchorMs = 100_000L,
                nowMs = 100_030L,
                timeoutMs = 60_000L,
            ),
        )
    }

    @Test
    fun formatPreparingStallLog_includesGateMutexAndHansHints() {
        val ctx = PreVectorizationPreparingStallContext(
            phase = "standard-gate",
            uiInteractive = false,
            appForeground = false,
            screenInteractive = false,
            embeddingLoadActive = false,
            gateWaitActive = false,
            blockedByOnDevice = false,
            backgroundTasksPaused = true,
            pendingQueueCount = 2,
            runningForegroundOnDeviceCount = 0,
            aiSummaryRunning = false,
            cloudSummaryQueued = false,
            embeddingState = 3,
            preVectorizationMutexLocked = true,
            mainLoopActive = true,
            activeBatchJobActive = false,
            gateFailStreak = 5,
            lastEncodeProgressAgeMs = 35_000L,
            lastSchedulerHeartbeatAgeMs = 40_000L,
            laneStatus = BackgroundPreVectorizationStatus.Running,
            executedCount = 0,
            totalCount = 10,
        )
        val log = formatPreVectorizationPreparingStallLog(35_000L, ctx)
        assertTrue(log.contains("preparingStall:"))
        assertTrue(log.contains("phase=standard-gate"))
        assertTrue(log.contains("gateFailStreak=5"))
        assertTrue(log.contains("BUSY_MUTEX"))
        assertTrue(log.contains("preVectorizationMutexLocked=true"))
        assertTrue(log.contains("suspect_oem_hans_freeze"))
        assertTrue(log.contains("aiSummary={jni=false queuedCloud=false}"))
    }

    @Test
    fun cloudSummaryQueued_isDiagnosticOnly_notOnDeviceYield() {
        assertTrue(isCloudSummaryQueuedForDiagnostics("每日简报", "云端"))
        assertTrue(isCloudSummaryQueuedForDiagnostics("7 天档案", "云端"))
        assertTrue(isCloudSummaryQueuedForDiagnostics("收藏摘要", "云端"))
        assertTrue(isCloudSummaryQueuedForDiagnostics("单篇摘要", "云端"))
        assertFalse(isCloudSummaryQueuedForDiagnostics("每日简报", "端侧"))
        assertFalse(isCloudSummaryQueuedForDiagnostics("AI 分流", "云端"))
        assertFalse(isCloudSummaryQueuedForDiagnostics("翻译", "云端"))
    }

    @Test
    fun formatPreparingStallLog_splitsOnDeviceJniFromCloudQueued() {
        val onDevice = PreVectorizationPreparingStallContext(
            phase = "standard-gate",
            uiInteractive = false,
            appForeground = false,
            screenInteractive = false,
            embeddingLoadActive = false,
            gateWaitActive = false,
            blockedByOnDevice = true,
            backgroundTasksPaused = false,
            pendingQueueCount = 0,
            runningForegroundOnDeviceCount = 0,
            aiSummaryRunning = true,
            cloudSummaryQueued = false,
            embeddingState = 1,
            preVectorizationMutexLocked = false,
            mainLoopActive = true,
            activeBatchJobActive = false,
            gateFailStreak = 0,
            lastEncodeProgressAgeMs = 1_000L,
            lastSchedulerHeartbeatAgeMs = 1_000L,
            laneStatus = BackgroundPreVectorizationStatus.Running,
            executedCount = 0,
            totalCount = 10,
        )
        val onDeviceLog = formatPreVectorizationPreparingStallLog(31_000L, onDevice)
        assertTrue(onDeviceLog.contains("aiSummary={jni=true queuedCloud=false}"))
        assertTrue(onDeviceLog.contains("onDeviceAiSummary=true"))
        assertFalse(onDeviceLog.contains("cloudSummaryQueued=true(not_a_yield)"))

        val cloudQueued = onDevice.copy(
            blockedByOnDevice = false,
            aiSummaryRunning = false,
            cloudSummaryQueued = true,
        )
        val cloudLog = formatPreVectorizationPreparingStallLog(31_000L, cloudQueued)
        assertTrue(cloudLog.contains("aiSummary={jni=false queuedCloud=true}"))
        assertTrue(cloudLog.contains("cloudSummaryQueued=true(not_a_yield)"))
        assertFalse(cloudLog.contains("onDeviceAiSummary=true"))
    }
}
