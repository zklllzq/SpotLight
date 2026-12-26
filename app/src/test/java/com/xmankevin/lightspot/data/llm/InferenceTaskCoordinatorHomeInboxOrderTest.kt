package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.ui.screens.INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
@RunWith(RobolectricTestRunner::class)
class InferenceTaskCoordinatorHomeInboxOrderTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    private fun profileState(id: String = "profile-1") = InferenceTaskState(
        taskId = id,
        taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
        status = InferenceTaskState.TaskStatus.Queued,
        phase = "排队中",
        backend = "云端",
    )

    private fun triageState(
        id: String = "triage-1",
        waitingForProfile: Boolean = true,
        profileTaskId: String? = if (waitingForProfile) "profile-1" else null,
    ) = InferenceTaskState(
        taskId = id,
        taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
        status = InferenceTaskState.TaskStatus.Queued,
        phase = if (waitingForProfile) INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE else "排队中",
        backend = "云端",
        dependencyPhase = if (waitingForProfile) INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE else null,
        dependencyPredecessorTaskId = profileTaskId,
    )

    private fun insightState(
        id: String = "insight-1",
        triageTaskId: String = "triage-1",
    ) = InferenceTaskState(
        taskId = id,
        taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
        status = InferenceTaskState.TaskStatus.Queued,
        phase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        backend = "端侧",
        dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        dependencyPredecessorTaskId = triageTaskId,
    )

    @Test
    fun enqueueHomeInboxDependencyChain_ordersProfileTriageInsight() {
        val ok = coordinator.enqueueHomeInboxDependencyChain(
            profileTask = profileState(),
            triageTask = triageState(),
            insightTask = insightState(),
        )
        assertEquals(true, ok)
        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("profile-1", "triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun enqueueHomeInboxDependencyChain_withoutProfile_ordersTriageInsight() {
        val ok = coordinator.enqueueHomeInboxDependencyChain(
            profileTask = null,
            triageTask = triageState(waitingForProfile = false, profileTaskId = null),
            insightTask = insightState(),
        )
        assertEquals(true, ok)
        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun enqueueHomeInboxDependencyChain_reusesProfileAlreadyInQueue() {
        coordinator.taskEnqueued(
            taskId = "profile-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            backend = "云端",
            queuePosition = 1,
        )

        coordinator.enqueueHomeInboxDependencyChain(
            profileTask = profileState(),
            triageTask = triageState(id = "triage-1"),
            insightTask = insightState(id = "insight-1"),
        )

        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("profile-1", "triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun taskEnqueued_insertAfterRunningProfile_putsTriageFirstInQueuedGroup() {
        coordinator.taskEnqueued(
            taskId = "profile-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("profile-1", "收集特征⋯")

        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 0,
            dependencyPhase = INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE,
            insertAfterTaskId = "profile-1",
            dependencyPredecessorTaskId = "profile-1",
        )
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 0,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            insertAfterTaskId = "triage-1",
            dependencyPredecessorTaskId = "triage-1",
        )

        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun enforceQueuedDependencyOrder_fixesWrongEnqueueOrderViaPredecessorIds() {
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 0,
            dependencyPhase = INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE,
            dependencyPredecessorTaskId = "profile-1",
        )
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 0,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            dependencyPredecessorTaskId = "triage-1",
        )
        coordinator.taskEnqueued(
            taskId = "profile-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            backend = "云端",
            queuePosition = 2,
        )

        coordinator.enforceQueuedDependencyOrder()

        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("profile-1", "triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun taskDependencyCleared_withBlockingLane_keepsTriageBeforeInsight() {
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 1,
            dependencyPhase = INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE,
            dependencyPredecessorTaskId = "profile-1",
        )
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 2,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            dependencyPredecessorTaskId = "triage-1",
        )
        coordinator.taskEnqueued(
            taskId = "daily-1",
            taskType = "每日简报",
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("daily-1", "生成中")

        coordinator.taskDependencyCleared("triage-1", "准备中")

        val queuedTypes = coordinator.queueState.value.queuedTasks.map { it.taskType }
        assertEquals(listOf("AI 分流", "AI 速览"), queuedTypes)
    }

    @Test
    fun taskEnqueued_withPredecessorIds_reordersBeforeTriageAndInsight() {
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 1,
            dependencyPhase = INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE,
            dependencyPredecessorTaskId = "profile-1",
        )
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 2,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            dependencyPredecessorTaskId = "triage-1",
        )
        coordinator.taskEnqueued(
            taskId = "profile-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            backend = "云端",
            queuePosition = 3,
        )

        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("profile-1", "triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun taskStarted_laneBlocked_keepsProfileBeforeTriageAndInsight() {
        coordinator.taskEnqueued(
            taskId = "daily-1",
            taskType = "每日简报",
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("daily-1", "生成中")

        coordinator.enqueueHomeInboxDependencyChain(
            profileTask = profileState(),
            triageTask = triageState(),
            insightTask = insightState(),
        )

        coordinator.taskStarted("profile-1", "收集特征⋯")

        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("profile-1", "triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun taskCompleted_keepsNextTasksQueuedUntilTaskStarted() {
        coordinator.taskEnqueued(
            taskId = "daily-1",
            taskType = "每日简报",
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.enqueueHomeInboxDependencyChain(
            profileTask = profileState(),
            triageTask = triageState(),
            insightTask = insightState(),
        )

        coordinator.taskCompletedNow("daily-1")

        val runningIds = coordinator.queueState.value.runningTasks.map { it.taskId }
        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertTrue(runningIds.isEmpty())
        assertEquals(listOf("profile-1", "triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun taskCompleted_reordersDriftedQueuedGroupWithoutPromotingToRunning() {
        coordinator.taskEnqueued(
            taskId = "daily-1",
            taskType = "每日简报",
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 1,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            dependencyPredecessorTaskId = "triage-1",
        )
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 2,
            dependencyPhase = INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE,
            dependencyPredecessorTaskId = "profile-1",
        )
        coordinator.taskEnqueued(
            taskId = "profile-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            backend = "云端",
            queuePosition = 3,
        )

        coordinator.taskCompletedNow("daily-1")

        val runningIds = coordinator.queueState.value.runningTasks.map { it.taskId }
        val queuedIds = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertTrue(runningIds.isEmpty())
        assertEquals(listOf("profile-1", "triage-1", "insight-1"), queuedIds)
    }

    @Test
    fun taskCompleted_releasesDependentsWaitingOnRemovedPredecessor() {
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("triage-1", "生成中")
        coordinator.tryGrantForegroundLease("triage-1")

        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "云端",
            queuePosition = 1,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            dependencyPredecessorTaskId = "triage-1",
        )

        coordinator.taskCompletedNow("triage-1")

        val insight = coordinator.queueState.value.queuedTasks.single { it.taskId == "insight-1" }
        assertEquals(null, insight.dependencyPhase)
        assertEquals(null, insight.dependencyPredecessorTaskId)
        assertEquals("排队中", insight.phase)
    }

    @Test
    fun taskCompleted_profileRemovalReleasesTriage_insightStillWaitsForTriage() {
        coordinator.enqueueHomeInboxDependencyChain(
            profileTask = profileState(),
            triageTask = triageState(),
            insightTask = insightState(),
        )

        coordinator.taskCompletedNow("profile-1")

        val triage = coordinator.queueState.value.queuedTasks.single { it.taskId == "triage-1" }
        assertEquals(null, triage.dependencyPhase)
        assertEquals("排队中", triage.phase)

        val insight = coordinator.queueState.value.queuedTasks.single { it.taskId == "insight-1" }
        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, insight.dependencyPhase)
        assertEquals("triage-1", insight.dependencyPredecessorTaskId)
    }

    @Test
    fun enqueueHomeInboxDependencyChain_preemptsActiveRunningInsightForTriageWait() {
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("insight-1", "生成中 2/10")
        coordinator.tryGrantForegroundLease("insight-1")
        assertTrue(coordinator.holdsForegroundLease("insight-1"))

        val ok = coordinator.enqueueHomeInboxDependencyChain(
            profileTask = null,
            triageTask = triageState(id = "triage-2", waitingForProfile = false, profileTaskId = null),
            insightTask = insightState(id = "insight-1", triageTaskId = "triage-2"),
        )
        assertTrue(ok)

        val state = coordinator.queueState.value
        assertFalse(state.runningTasks.any { it.taskId == "insight-1" })
        assertFalse(coordinator.holdsForegroundLease("insight-1"))
        val insight = state.queuedTasks.single { it.taskId == "insight-1" }
        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, insight.phase)
        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, insight.dependencyPhase)
        assertEquals("triage-2", insight.dependencyPredecessorTaskId)
        val queuedIds = state.queuedTasks.map { it.taskId }
        assertEquals(listOf("triage-2", "insight-1"), queuedIds)
    }
}
