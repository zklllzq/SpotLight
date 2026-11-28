package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.prevec.transitionStandardPreVectorTaskToRunning
import com.xmankevin.lightspot.data.llm.orchestration.toListStructure
class BackgroundPreVectorizationStateTest {

    @Test
    fun syncBackgroundPreVectorizationStateWithEmbeddingDeployment_resetsUnavailableTasksAfterImport() {
        val unavailable = BackgroundPreVectorizationState(
            standard = BackgroundPreVectorizationState.default().standard.copy(
                status = BackgroundPreVectorizationStatus.Unavailable,
                totalCount = 7,
                executedCount = 3
            ),
            enhancement = BackgroundPreVectorizationState.default().enhancement.copy(
                status = BackgroundPreVectorizationStatus.Unavailable,
                totalCount = 2,
                executedCount = 1
            ),
            notInterestedVectors = BackgroundPreVectorizationState.default().notInterestedVectors.copy(
                status = BackgroundPreVectorizationStatus.Unavailable,
                totalCount = 1,
                executedCount = 0,
            ),
        )

        val synced = syncBackgroundPreVectorizationStateWithEmbeddingDeployment(
            state = unavailable,
            embedDeployed = true
        )

        assertEquals(BackgroundPreVectorizationStatus.NotStarted, synced.standard.status)
        assertEquals(0, synced.standard.totalCount)
        assertEquals(0, synced.standard.executedCount)
        assertEquals(BackgroundPreVectorizationStatus.NotStarted, synced.enhancement.status)
        assertEquals(0, synced.enhancement.totalCount)
        assertEquals(0, synced.enhancement.executedCount)
        assertEquals(BackgroundPreVectorizationStatus.NotStarted, synced.notInterestedVectors.status)
        assertEquals(0, synced.notInterestedVectors.totalCount)
    }

    @Test
    fun syncBackgroundPreVectorizationStateWithEmbeddingDeployment_marksTasksUnavailableWhenEmbeddingRemoved() {
        val running = BackgroundPreVectorizationState.default().copy(
            standard = BackgroundPreVectorizationState.default().standard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 5,
                executedCount = 2
            ),
            enhancement = BackgroundPreVectorizationState.default().enhancement.copy(
                status = BackgroundPreVectorizationStatus.Completed,
                totalCount = 3,
                executedCount = 3
            )
        )

        val synced = syncBackgroundPreVectorizationStateWithEmbeddingDeployment(
            state = running,
            embedDeployed = false
        )

        assertEquals(BackgroundPreVectorizationStatus.Unavailable, synced.standard.status)
        assertEquals(BackgroundPreVectorizationStatus.Unavailable, synced.enhancement.status)
        assertEquals(BackgroundPreVectorizationStatus.Unavailable, synced.notInterestedVectors.status)
    }

    @Test
    fun transitionStandardPreVectorTaskToRunning_refinesPendingTotalBeforeProgress() {
        val estimated = BackgroundPreVectorizationState.default().standard.copy(
            status = BackgroundPreVectorizationStatus.Paused,
            totalCount = 200,
            executedCount = 0,
        )

        val refined = transitionStandardPreVectorTaskToRunning(
            current = estimated,
            prevStatus = estimated.status,
            unvectorizedCount = 30,
        )

        assertEquals(BackgroundPreVectorizationStatus.Running, refined.status)
        assertEquals(30, refined.totalCount)
        assertEquals(0, refined.executedCount)
    }

    @Test
    fun transitionStandardPreVectorTaskToRunning_keepsTotalAfterProgressStarted() {
        val running = BackgroundPreVectorizationState.default().standard.copy(
            status = BackgroundPreVectorizationStatus.Running,
            totalCount = 200,
            executedCount = 5,
        )

        val refined = transitionStandardPreVectorTaskToRunning(
            current = running,
            prevStatus = running.status,
            unvectorizedCount = 30,
        )

        assertEquals(BackgroundPreVectorizationStatus.Running, refined.status)
        assertEquals(200, refined.totalCount)
        assertEquals(5, refined.executedCount)
    }

    @Test
    fun backgroundPreVecListStructure_showsRunningPlaceholderBeforeTotalKnown() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = BackgroundPreVectorizationState.default().standard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 0,
                executedCount = 0,
            ),
        )

        val structure = state.toListStructure()

        assertEquals(listOf(BackgroundPreVecLane.Standard), structure.visibleLanes)
    }

    @Test
    fun keepAliveWork_excludesNotStartedToAvoidColdStartFgs() {
        val notStarted = BackgroundPreVectorizationState.default()
        assertFalse(hasPreVectorizationKeepAliveWork(notStarted))
    }

    @Test
    fun keepAliveWork_includesPausedWithRemainingItems() {
        val paused = BackgroundPreVectorizationState.default().copy(
            standard = BackgroundPreVectorizationState.default().standard.copy(
                status = BackgroundPreVectorizationStatus.Paused,
                totalCount = 12,
                executedCount = 3,
            ),
        )
        assertTrue(hasPreVectorizationKeepAliveWork(paused))
    }

    @Test
    fun keepAliveWork_includesRunningNotInterestedConsolidation() {
        val runningNi = BackgroundPreVectorizationState.default().copy(
            notInterestedVectors = BackgroundPreVectorizationState.default().notInterestedVectors.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 4,
                executedCount = 1,
            ),
        )
        assertTrue(hasPreVectorizationKeepAliveWork(runningNi))
    }

    @Test
    fun keepAliveOverlay_holdsWhileEncodeOrArmedOrRemaining() {
        assertTrue(
            shouldHoldKeepAliveOverlay(
                hasInferenceTasks = false,
                encodeActive = true,
                prevecArmed = false,
                hasPrevecKeepAliveWork = false,
            ),
        )
        assertFalse(
            shouldHoldKeepAliveOverlay(
                hasInferenceTasks = false,
                encodeActive = false,
                prevecArmed = true,
                hasPrevecKeepAliveWork = false,
            ),
        )
        assertTrue(
            shouldHoldKeepAliveOverlay(
                hasInferenceTasks = false,
                encodeActive = false,
                prevecArmed = false,
                hasPrevecKeepAliveWork = false,
                waitingForFeedCache = true,
            ),
        )
        assertFalse(
            shouldHoldKeepAliveOverlay(
                hasInferenceTasks = false,
                encodeActive = false,
                prevecArmed = true,
                hasPrevecKeepAliveWork = false,
                prevecWillNotRun = true,
            ),
        )
        assertTrue(
            shouldHoldKeepAliveOverlay(
                hasInferenceTasks = true,
                encodeActive = false,
                prevecArmed = false,
                hasPrevecKeepAliveWork = false,
            ),
        )
    }

    @Test
    fun foregroundService_staysDownWhenNoQueuedRunningOrPausedWork() {
        assertFalse(
            shouldHoldSharedInferenceForegroundService(
                runMode = com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode.RUNNING_FULL,
                hasInferenceWork = false,
                hasPrevecKeepAliveWork = false,
                encodeActive = false,
            ),
        )
    }

    @Test
    fun foregroundService_holdsOnBackgroundOrLockForQueuedRunningPaused() {
        assertTrue(
            shouldHoldSharedInferenceForegroundService(
                runMode = com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode.RUNNING_FULL,
                hasInferenceWork = true,
                hasPrevecKeepAliveWork = false,
                encodeActive = false,
            ),
        )
        assertTrue(
            shouldHoldSharedInferenceForegroundService(
                runMode = com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode.RUNNING_FULL,
                hasInferenceWork = false,
                hasPrevecKeepAliveWork = true,
                encodeActive = false,
            ),
        )
        assertFalse(
            shouldHoldSharedInferenceForegroundService(
                runMode = com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode.PAUSED_INTERACTIVE,
                hasInferenceWork = true,
                hasPrevecKeepAliveWork = true,
                encodeActive = true,
            ),
        )
    }

    @Test
    fun foregroundService_holdsCloudOrHybridOnSameRunningFullGate() {
        assertTrue(
            shouldHoldSharedInferenceForegroundService(
                runMode = com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode.RUNNING_FULL,
                hasInferenceWork = true,
                hasPrevecKeepAliveWork = false,
                encodeActive = false,
            ),
        )
        assertFalse(
            shouldHoldSharedInferenceForegroundService(
                runMode = com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode.RUNNING_CONCESSION,
                hasInferenceWork = true,
                hasPrevecKeepAliveWork = false,
                encodeActive = false,
            ),
        )
    }

    @Test
    fun keepAliveOverlay_releasesOnlyWhenEverythingIdle() {
        assertFalse(
            shouldHoldKeepAliveOverlay(
                hasInferenceTasks = false,
                encodeActive = false,
                prevecArmed = false,
                hasPrevecKeepAliveWork = false,
            ),
        )
    }

    @Test
    fun keepAliveWork_excludesCompletedAndUnavailable() {
        val done = BackgroundPreVectorizationState.default().copy(
            standard = BackgroundPreVectorizationState.default().standard.copy(
                status = BackgroundPreVectorizationStatus.Completed,
                totalCount = 4,
                executedCount = 4,
            ),
            enhancement = BackgroundPreVectorizationState.default().enhancement.copy(
                status = BackgroundPreVectorizationStatus.Unavailable,
            ),
        )
        assertFalse(hasPreVectorizationKeepAliveWork(done))
    }

    @Test
    fun backgroundPreVecListStructure_hidesCompletedPlaceholder() {
        val state = BackgroundPreVectorizationState.default().copy(
            standard = BackgroundPreVectorizationState.default().standard.copy(
                status = BackgroundPreVectorizationStatus.Completed,
                totalCount = 0,
                executedCount = 0,
            ),
        )

        val structure = state.toListStructure()

        assertEquals(emptyList<BackgroundPreVecLane>(), structure.visibleLanes)
    }
}
