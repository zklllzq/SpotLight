package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.inference.InferenceTaskCoordinatorMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceTaskCoordinatorCancellationPromotionTest {

    @Test
    fun blocksSameForegroundLane_anyForegroundBlocksOtherForeground() {
        val runningCloud = task(taskId = "cloud-running", backend = "云端", queuePosition = 0)
        assertTrue(InferenceTaskCoordinator.blocksSameForegroundLane(runningCloud, "云端"))
        assertTrue(InferenceTaskCoordinator.blocksSameForegroundLane(runningCloud, "云端+端侧"))
        // 双 lane：跨 lane（cloud-like vs 端侧）不互斥。
        assertFalse(InferenceTaskCoordinator.blocksSameForegroundLane(runningCloud, "端侧"))
    }

    @Test
    fun blocksSameForegroundLane_backgroundBatchNeverBlocks() {
        val runningBgCloud = task(taskId = "bg-cloud", backend = "云端", queuePosition = 0).copy(isBackgroundBatch = true)
        assertFalse(InferenceTaskCoordinator.blocksSameForegroundLane(runningBgCloud, "云端"))
    }

    @Test
    fun pickNextTaskToPromote_whenCancelledCloudTask_prefersCloudQueuedTask() {
        val queued = listOf(
            task(taskId = "device-queued", backend = "端侧", queuePosition = 1),
            task(taskId = "cloud-queued", backend = "云端", queuePosition = 2),
        )
        val failedOrCancelled = task(taskId = "cloud-running", backend = "云端", queuePosition = 0)

        val picked = InferenceTaskCoordinator.pickNextTaskToPromote(
            queuedTasks = queued,
            completedTask = failedOrCancelled,
        )

        assertEquals("cloud-queued", picked?.taskId)
    }

    @Test
    fun pickNextTaskToPromote_whenCancelledOnDeviceTask_prefersOnDeviceQueuedTask() {
        val queued = listOf(
            task(taskId = "cloud-queued", backend = "云端", queuePosition = 1),
            task(taskId = "device-queued", backend = "端侧", queuePosition = 2),
        )
        val failedOrCancelled = task(taskId = "device-running", backend = "端侧", queuePosition = 0)

        val picked = InferenceTaskCoordinator.pickNextTaskToPromote(
            queuedTasks = queued,
            completedTask = failedOrCancelled,
        )

        assertEquals("device-queued", picked?.taskId)
    }

    @Test
    fun pickNextTaskToPromote_whenNoSameBackendTask_returnsNull() {
        val queued = listOf(task(taskId = "device-queued", backend = "端侧", queuePosition = 1))
        val failedOrCancelled = task(taskId = "cloud-running", backend = "云端", queuePosition = 0)

        val picked = InferenceTaskCoordinator.pickNextTaskToPromote(
            queuedTasks = queued,
            completedTask = failedOrCancelled,
        )

        assertNull(picked)
    }

    @Test
    fun sameExecutionLaneAheadOf_onDeviceSummaryBeforeTriage_isAhead() {
        val summary = task(taskId = "summary", backend = "端侧", queuePosition = 0).copy(
            taskType = "每日简报",
            status = InferenceTaskState.TaskStatus.Running,
        )
        val triage = task(taskId = "triage", backend = "端侧", queuePosition = 1).copy(
            taskType = "AI 分流",
        )
        val state = InferenceTaskQueueState(
            runningTasks = listOf(summary),
            queuedTasks = listOf(triage),
        )
        assertTrue(
            InferenceTaskCoordinatorMetrics.sameExecutionLaneAheadOf(state, "triage", "端侧"),
        )
    }

    @Test
    fun sameExecutionLaneAheadOf_cloudSummaryDoesNotBlockOnDeviceTriage() {
        val summary = task(taskId = "summary", backend = "云端", queuePosition = 0).copy(
            status = InferenceTaskState.TaskStatus.Running,
        )
        val triage = task(taskId = "triage", backend = "端侧", queuePosition = 1)
        val state = InferenceTaskQueueState(
            runningTasks = listOf(summary),
            queuedTasks = listOf(triage),
        )
        assertFalse(
            InferenceTaskCoordinatorMetrics.sameExecutionLaneAheadOf(state, "triage", "端侧"),
        )
    }

    @Test
    fun sameExecutionLaneAheadOf_triageAlreadyRunning_isNotAhead() {
        val triage = task(taskId = "triage", backend = "端侧", queuePosition = 0).copy(
            status = InferenceTaskState.TaskStatus.Running,
        )
        val state = InferenceTaskQueueState(runningTasks = listOf(triage))
        assertFalse(
            InferenceTaskCoordinatorMetrics.sameExecutionLaneAheadOf(state, "triage", "端侧"),
        )
    }

    private fun task(taskId: String, backend: String, queuePosition: Int): InferenceTaskState =
        InferenceTaskState(
            taskId = taskId,
            taskType = "test",
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            backend = backend,
            queuePosition = queuePosition,
        )
}
