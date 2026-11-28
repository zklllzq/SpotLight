package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode
import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationRuntimeState
import com.xmankevin.lightspot.data.llm.prevec.resolvePreVectorizationRuntimeState
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
class AiTaskRuntimeIntegrationTest {

    @Test
    fun triageInsightAndPreVectorization_useDistinctVisibleRuntimeStates() {
        val coordinator = InferenceTaskCoordinator(historyStore = null)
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
        coordinator.taskStarted("insight-1", "生成中 0/2")

        val queue = coordinator.queueState.value
        assertTrue(queue.runningTasks.any { it.taskId == "triage-1" })
        assertTrue(queue.queuedTasks.any { it.taskId == "insight-1" && it.phase == AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE })
        assertFalse(queue.runningTasks.any { it.taskId == "insight-1" })

        val preVec = resolvePreVectorizationRuntimeState(
            lane = BackgroundPreVectorizationState.default().standard.copy(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 8,
                executedCount = 0,
            ),
            runMode = PreVecRunMode.RUNNING_CONCESSION,
            embeddingLoadActive = false,
            encodeActive = false,
            gateWaitActive = true,
            blockedByOnDevice = true,
            watchdogRecovering = false,
        )
        assertEquals(PreVectorizationRuntimeState.WaitingForGate, preVec)
    }
}
