package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
/**
 * 运行组不变量：仅 [InferenceTaskCoordinator.taskStarted] 可将任务移入 runningTasks。
 */
class InferenceTaskCoordinatorRunningGroupInvariantTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun taskEnqueued_neverPlacesTaskInRunningGroup() {
        coordinator.taskEnqueued("daily-1", "每日简报", "云端", queuePosition = 0)
        coordinator.taskEnqueued("triage-1", InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE, "云端", queuePosition = 0)
        coordinator.taskEnqueued("insight-1", InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT, "端侧", queuePosition = 0)

        val state = coordinator.queueState.value
        assertTrue(state.runningTasks.isEmpty())
        assertEquals(3, state.queuedTasks.size)
    }

    @Test
    fun taskDependencyCleared_staysInQueuedUntilTaskStarted() {
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 0,
            dependencyPhase = "等待 AI 分流",
        )

        coordinator.taskDependencyCleared("insight-1", "准备中")

        val state = coordinator.queueState.value
        assertFalse(state.runningTasks.any { it.taskId == "insight-1" })
        assertTrue(state.queuedTasks.any { it.taskId == "insight-1" })
    }

    @Test
    fun taskCompleted_doesNotPromoteNextIntoRunningGroup() {
        coordinator.taskEnqueued("daily-1", "每日简报", "云端", queuePosition = 0)
        coordinator.taskEnqueued("triage-1", InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE, "云端", queuePosition = 1)

        coordinator.taskCompletedNow("daily-1")

        val state = coordinator.queueState.value
        assertTrue(state.runningTasks.isEmpty())
        assertTrue(state.queuedTasks.any { it.taskId == "triage-1" })
    }

    @Test
    fun onlyTaskStarted_putsTaskInRunningGroup() {
        coordinator.taskEnqueued("daily-1", "每日简报", "云端", queuePosition = 0)
        assertTrue(coordinator.queueState.value.runningTasks.isEmpty())

        coordinator.taskStarted("daily-1", "准备中")

        val running = coordinator.queueState.value.runningTasks.single()
        assertEquals("daily-1", running.taskId)
        assertEquals("准备中", running.phase)
    }

    @Test
    fun sameLane_secondTaskStarted_staysQueuedWhileFirstActive() {
        coordinator.taskEnqueued("daily-1", "每日简报", "云端", queuePosition = 0)
        coordinator.taskStarted("daily-1", "生成中")
        coordinator.taskEnqueued("triage-1", InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE, "云端", queuePosition = 0)

        coordinator.taskStarted("triage-1", "准备中")

        val state = coordinator.queueState.value
        assertEquals(listOf("daily-1"), state.runningTasks.map { it.taskId })
        assertTrue(state.queuedTasks.any { it.taskId == "triage-1" })
    }
}
