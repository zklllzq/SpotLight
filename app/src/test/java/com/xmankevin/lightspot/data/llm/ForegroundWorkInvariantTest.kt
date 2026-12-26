package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.inference.enqueueDependencyChain
import com.xmankevin.lightspot.data.llm.inference.finishForegroundWork
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
@RunWith(RobolectricTestRunner::class)
class ForegroundWorkInvariantTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun activeTaskIds_subsetOfQueueState_afterTaskStarted() {
        coordinator.taskEnqueued("triage-1", InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE, "云端", queuePosition = 0)
        coordinator.taskStarted("triage-1", "请求中")
        val active = coordinator.snapshotActiveTaskIds()
        val state = coordinator.queueState.value
        val allIds = (state.runningTasks + state.queuedTasks).map { it.taskId }.toSet()
        assertTrue(active.all { it in allIds })
    }

    @Test
    fun enqueueDependencyChain_doesNotEvictActiveTriage() {
        val triage1 = InferenceTaskState(
            taskId = "triage-active",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            backend = "云端",
        )
        val insight1 = InferenceTaskState(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            backend = "云端",
            dependencyPredecessorTaskId = triage1.taskId,
        )
        assertTrue(coordinator.enqueueHomeInboxDependencyChain(null, triage1, insight1))
        coordinator.taskStarted(triage1.taskId, "请求中")

        val triage2 = triage1.copy(taskId = "triage-new")
        val insight2 = insight1.copy(taskId = "insight-2", dependencyPredecessorTaskId = triage2.taskId)
        assertFalse(coordinator.enqueueHomeInboxDependencyChain(null, triage2, insight2))

        assertTrue(coordinator.snapshotActiveTaskIds().contains("triage-active"))
        assertTrue(coordinator.queueState.value.runningTasks.any { it.taskId == "triage-active" })
    }

    @Test
    fun finishForegroundWork_usesSnapshotWhenTaskEvictedFromState() {
        coordinator.taskEnqueued(
            taskId = "daily-1",
            taskType = "每日简报",
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("daily-1", "生成中")
        coordinator.enqueueDependencyChain(
            ForegroundDependencyChainRequest(
                chain = listOf(
                    InferenceTaskState(
                        taskId = "triage-new",
                        taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
                        status = InferenceTaskState.TaskStatus.Queued,
                        phase = "排队中",
                        backend = "云端",
                    ),
                ),
                replaceSlots = setOf(ForegroundWorkSlot.HomeInboxTriage),
            ),
        )
        coordinator.finishForegroundWorkNow("daily-1", ForegroundWorkOutcome.Completed)
        assertFalse(coordinator.snapshotActiveTaskIds().contains("daily-1"))
    }
}
