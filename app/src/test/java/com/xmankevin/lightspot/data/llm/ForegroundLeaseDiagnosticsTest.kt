package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
@RunWith(RobolectricTestRunner::class)
class ForegroundLeaseDiagnosticsTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun diagnoseForegroundLeaseBlockReason_reportsDependencyPhase() {
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "云端",
            queuePosition = 1,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            dependencyPredecessorTaskId = "triage-1",
        )

        val reason = coordinator.diagnoseForegroundLeaseBlockReason("insight-1")
        assertNotNull(reason)
        assertTrue(reason!!.contains("dependency_phase"))
        assertTrue(reason.contains("pred=triage-1"))
        assertTrue(reason.contains("present=true"))
    }

    @Test
    fun diagnoseForegroundLeaseBlockReason_reportsLeaseHolder() {
        coordinator.taskEnqueued(
            taskId = "daily-1",
            taskType = "每日简报",
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("daily-1", "生成中")
        coordinator.tryGrantForegroundLease("daily-1")

        coordinator.taskEnqueued(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "云端",
            queuePosition = 1,
        )

        val reason = coordinator.diagnoseForegroundLeaseBlockReason("insight-1")
        assertEquals("lease_held_by=daily-1 type=每日简报 lane=cloud", reason)
    }

    @Test
    fun taskCancelled_profilePlaceholderReleasesTriageDependency() {
        coordinator.taskEnqueued(
            taskId = "profile-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskEnqueued(
            taskId = "triage-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 1,
            dependencyPhase = "待 AI 画像任务生成后决定",
            dependencyPredecessorTaskId = "profile-1",
        )

        coordinator.taskCancelledNow("profile-1")

        val triage = coordinator.queueState.value.queuedTasks.single { it.taskId == "triage-1" }
        assertEquals(null, triage.dependencyPhase)
        assertEquals(null, triage.dependencyPredecessorTaskId)
        assertEquals("排队中", triage.phase)
    }
}
