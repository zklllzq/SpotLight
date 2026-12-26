package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskForceDependencyWait
import com.xmankevin.lightspot.data.llm.inference.taskStarted
/**
 * 回归：仅 worker [taskStarted] 的任务进「运行中」；缓冲 phase 须同步到 queued/running 两处。
 */
class InferenceTaskCoordinatorGhostRunningTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun taskEnqueued_loneTaskStaysQueuedUntilTaskStarted() {
        coordinator.taskEnqueued("device-1", "每日摘要", "端侧", queuePosition = 0)
        assertTrue(coordinator.queueState.value.runningTasks.isEmpty())
        val task = coordinator.queueState.value.queuedTasks.single { it.taskId == "device-1" }
        assertEquals("排队中", task.phase)
        assertFalse(coordinator.queueState.value.queuedTasks.isEmpty())
    }

    @Test
    fun taskEnqueued_secondTaskWaitsInQueueWhenFirstIsActive() {
        coordinator.taskEnqueued("daily-1", "7天简报", "端侧", queuePosition = 0)
        coordinator.taskStarted("daily-1", "生成中")
        coordinator.taskEnqueued("fav-1", "收藏一句话+标签", "端侧", queuePosition = 0)
        val state = coordinator.queueState.value
        assertEquals("daily-1", state.runningTasks.single { !InferenceBackendLabels.isCloudLikeBackend(it.backend) }.taskId)
        assertTrue(state.queuedTasks.any { it.taskId == "fav-1" })
    }

    @Test
    fun taskStarted_cloudQueuedAiProfileCannotBypassActiveCloudTask() {
        coordinator.taskEnqueued("daily-1", "每日简报", "云端", queuePosition = 0)
        coordinator.taskStarted("daily-1", "请求中")
        coordinator.taskEnqueued(
            taskId = "profile-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            backend = "云端",
            queuePosition = 1,
        )

        coordinator.taskStarted("profile-1", "收集特征⋯")

        val blockedState = coordinator.queueState.value
        assertTrue(blockedState.runningTasks.any { it.taskId == "daily-1" })
        assertFalse(blockedState.runningTasks.any { it.taskId == "profile-1" })
        assertTrue(blockedState.queuedTasks.any { it.taskId == "profile-1" })
    }

    @Test
    fun updatePhase_updatesTaskWhetherInRunningOrQueued() {
        coordinator.taskEnqueued("device-1", "收藏一句话+标签", "端侧", queuePosition = 0)
        coordinator.taskStarted("device-1", "缓冲中⋯3 秒")
        coordinator.updatePhase("device-1", "缓冲中⋯2 秒")
        val task = coordinator.queueState.value.runningTasks.first { it.taskId == "device-1" }
        assertEquals("缓冲中⋯2 秒", task.phase)
    }

    @Test
    fun taskStarted_dependencyWaitingAiInsightStaysQueuedUntilDependencyClears() {
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("triage-1", "生成中")

        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 0,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        )
        coordinator.taskStarted("insight-1", "生成中 0/3")

        val state = coordinator.queueState.value
        assertFalse(state.runningTasks.any { it.taskId == "insight-1" })
        val queuedInsight = state.queuedTasks.single { it.taskId == "insight-1" }
        assertEquals(InferenceTaskState.TaskStatus.Queued, queuedInsight.status)
        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, queuedInsight.phase)
        assertTrue(state.runningTasks.any { it.taskId == "triage-1" })
    }

    @Test
    fun taskDependencyCleared_dependencyWaitingTaskStaysQueuedUntilTaskStarted() {
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 0,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        )

        coordinator.taskDependencyCleared("insight-1", "准备中")

        val state = coordinator.queueState.value
        assertFalse(state.runningTasks.any { it.taskId == "insight-1" })
        assertTrue(state.queuedTasks.any { it.taskId == "insight-1" })
    }

    @Test
    fun taskCancelled_dependencyWaitingAiInsightDoesNotCancelTriage() {
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("triage-1", "生成中")
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 0,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        )

        coordinator.taskCancelledNow("insight-1")

        val state = coordinator.queueState.value
        assertTrue(state.runningTasks.any { it.taskId == "triage-1" })
        assertFalse((state.runningTasks + state.queuedTasks).any { it.taskId == "insight-1" })
    }

    @Test
    fun pickNextTaskToPromote_skipsDependencyWaitingTasks() {
        val triageWaiting = InferenceTaskState(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "待 AI 画像任务生成后决定",
            backend = "云端",
            queuePosition = 1,
            dependencyPhase = "待 AI 画像任务生成后决定",
        )
        val insightWaiting = InferenceTaskState(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            backend = "端侧",
            queuePosition = 2,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        )
        val ready = InferenceTaskState(
            taskId = "fav-1",
            taskType = "收藏一句话+标签",
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            backend = "端侧",
            queuePosition = 3,
        )
        val completedCloud = InferenceTaskState(
            taskId = "profile-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            status = InferenceTaskState.TaskStatus.Running,
            phase = "生成中",
            backend = "云端",
            queuePosition = 0,
        )
        val queued = listOf(triageWaiting, insightWaiting, ready)

        assertEquals(null, InferenceTaskCoordinator.pickNextTaskToPromote(queued, completedCloud))
        assertEquals(
            "fav-1",
            InferenceTaskCoordinator.pickNextTaskToPromote(queued, completedCloud.copy(backend = "端侧"))?.taskId,
        )
    }

    @Test
    fun taskForceDependencyWait_movesRunningInsightBackToQueuedGroup() {
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 0,
        )
        coordinator.taskStarted("insight-1", "生成中 0/3")

        coordinator.taskForceDependencyWait("insight-1", AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE)

        val state = coordinator.queueState.value
        assertFalse(state.runningTasks.any { it.taskId == "insight-1" })
        val queuedInsight = state.queuedTasks.single { it.taskId == "insight-1" }
        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, queuedInsight.phase)
        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, queuedInsight.dependencyPhase)
    }
}
