package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageBlockingAiInsightInQueue
class ForegroundBatchWorkGateTest {

    @Test
    fun isInboxTriageBlockingAiInsightInQueue_onlyWhenTriageCardPresent() {
        val empty = InferenceTaskQueueState()
        assertFalse(isInboxTriageBlockingAiInsightInQueue(empty))

        val withQueuedTriage = InferenceTaskQueueState(
            queuedTasks = listOf(
                InferenceTaskState(
                    taskId = "triage-1",
                    taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
                    status = InferenceTaskState.TaskStatus.Queued,
                    phase = "排队中",
                    backend = "云端",
                    queuePosition = 1,
                ),
            ),
        )
        assertTrue(isInboxTriageBlockingAiInsightInQueue(withQueuedTriage))

        val withRunningInsightOnly = InferenceTaskQueueState(
            runningTasks = listOf(
                InferenceTaskState(
                    taskId = "insight-1",
                    taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
                    status = InferenceTaskState.TaskStatus.Running,
                    phase = "生成中 1/3",
                    backend = "云端",
                    queuePosition = 0,
                ),
            ),
        )
        assertFalse(isInboxTriageBlockingAiInsightInQueue(withRunningInsightOnly))
    }
}
