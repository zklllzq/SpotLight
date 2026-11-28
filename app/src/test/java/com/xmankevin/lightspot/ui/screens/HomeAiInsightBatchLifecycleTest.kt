package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.orchestration.aiInsightBatchProgressPhase
import com.xmankevin.lightspot.data.llm.orchestration.resolveAiInsightDependencyPhase
import com.xmankevin.lightspot.data.llm.orchestration.resolveAiInsightStartPhase
import com.xmankevin.lightspot.data.llm.orchestration.shouldWriteAiInsightBatchHistory
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeAiInsightBatchLifecycleTest {

    @Test
    fun resolveAiInsightDependencyPhase_waitsOnlyWhileTriageIsActiveOrPending() {
        assertEquals(
            AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            resolveAiInsightDependencyPhase(mustWaitForTriage = true),
        )
        assertNull(resolveAiInsightDependencyPhase(mustWaitForTriage = false))
    }

    @Test
    fun resolveAiInsightStartPhase_usesDependencyTextBeforeGenerationProgress() {
        assertEquals(
            AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            resolveAiInsightStartPhase(
                mustWaitForTriage = true,
                executed = 0,
                total = 3,
            ),
        )
        assertEquals(
            "生成中 0/3",
            resolveAiInsightStartPhase(
                mustWaitForTriage = false,
                executed = 0,
                total = 3,
            ),
        )
    }

    @Test
    fun inferenceTaskCardPhaseLine_showsDependencyReasonInQueuedGroup() {
        val task = InferenceTaskState(
            taskId = "insight-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            backend = "端侧",
            queuePosition = 2,
            dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        )
        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, task.cardPhaseLine(isCurrent = false))
    }

    @Test
    fun shouldWriteAiInsightBatchHistory_requiresTerminalBatchWithProcessedLinks() {
        assertEquals(
            false,
            shouldWriteAiInsightBatchHistory(
                batchStarted = true,
                successLinkCount = 0,
            ),
        )
        assertEquals(
            true,
            shouldWriteAiInsightBatchHistory(
                batchStarted = true,
                successLinkCount = 2,
            ),
        )
        assertEquals(
            false,
            shouldWriteAiInsightBatchHistory(
                batchStarted = false,
                successLinkCount = 2,
            ),
        )
    }

    @Test
    fun shouldWriteAiInsightBatchHistory_onCancel_countsProcessedAttempts() {
        assertEquals(
            true,
            shouldWriteAiInsightBatchHistory(
                batchStarted = true,
                successLinkCount = 0,
                processedLinkCount = 8,
                includeProcessedAttempts = true,
            ),
        )
        assertEquals(
            false,
            shouldWriteAiInsightBatchHistory(
                batchStarted = true,
                successLinkCount = 0,
                processedLinkCount = 0,
                includeProcessedAttempts = true,
            ),
        )
    }

    @Test
    fun shouldDeferAiInsightWorkerForActiveTriage_onlyWhenTriageStillActive() {
        assertEquals(
            true,
            shouldDeferAiInsightWorkerForActiveTriage(
                triageRunning = true,
                triageInForegroundQueue = false,
                triageRunPending = false,
            ),
        )
        assertEquals(
            true,
            shouldDeferAiInsightWorkerForActiveTriage(
                triageRunning = false,
                triageInForegroundQueue = true,
                triageRunPending = false,
            ),
        )
        assertEquals(
            true,
            shouldDeferAiInsightWorkerForActiveTriage(
                triageRunning = false,
                triageInForegroundQueue = false,
                triageRunPending = true,
            ),
        )
        assertEquals(
            false,
            shouldDeferAiInsightWorkerForActiveTriage(
                triageRunning = false,
                triageInForegroundQueue = false,
                triageRunPending = false,
            ),
        )
    }
}
