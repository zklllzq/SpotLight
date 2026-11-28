package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.insight.triage.OnDeviceTriageRunOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundWorkLifecycleTest {

    @Test
    fun shouldEvictForDependencyChainReplace_neverEvictsActiveForeground() {
        val active = setOf("running-triage")
        val task = InferenceTaskState(
            taskId = "running-triage",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            status = InferenceTaskState.TaskStatus.Running,
            phase = "请求中",
            backend = "云端",
        )
        assertFalse(
            shouldEvictForDependencyChainReplace(
                task = task,
                chainIds = setOf("new-triage"),
                replaceSlots = setOf(ForegroundWorkSlot.HomeInboxTriage),
                activeTaskIds = active,
            ),
        )
    }

    @Test
    fun shouldEvictForDependencyChainReplace_replacesQueuedSlot() {
        val task = InferenceTaskState(
            taskId = "queued-triage",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            backend = "云端",
            queuePosition = 1,
        )
        assertTrue(
            shouldEvictForDependencyChainReplace(
                task = task,
                chainIds = emptySet(),
                replaceSlots = setOf(ForegroundWorkSlot.HomeInboxTriage),
                activeTaskIds = emptySet(),
            ),
        )
    }

    @Test
    fun isBatchGenerationStale_detectsBump() {
        assertFalse(isBatchGenerationStale(workerGeneration = 1L, currentGeneration = 1L))
        assertTrue(isBatchGenerationStale(workerGeneration = 1L, currentGeneration = 2L))
    }

    @Test
    fun resolveInboxTriageForegroundOutcome_mapsCancellation() {
        assertEquals(
            ForegroundWorkOutcome.CancelledWithProgress,
            resolveInboxTriageForegroundOutcome(
                success = false,
                processedCount = 12,
                onDeviceRunOutcome = null,
                error = kotlinx.coroutines.CancellationException("stop"),
            ),
        )
    }
}
