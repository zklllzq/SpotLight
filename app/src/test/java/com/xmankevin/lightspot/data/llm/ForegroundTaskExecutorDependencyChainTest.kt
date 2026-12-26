package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
/**
 * P6：依赖链 + 双云端前台互斥——速览 batch 持租约时，每日简报须等待。
 */
@RunWith(RobolectricTestRunner::class)
class ForegroundTaskExecutorDependencyChainTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun cloudInsightBatchBlocksCloudDailySummaryUntilLeaseReleased() {
        coordinator.taskEnqueued(
            taskId = "insight-batch",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskEnqueued(
            taskId = "daily-1",
            taskType = "每日简报",
            backend = "云端",
            queuePosition = 1,
        )

        assertTrue(coordinator.tryGrantForegroundLease("insight-batch"))
        coordinator.taskStarted("insight-batch", "生成中 1/3")
        assertTrue(coordinator.holdsForegroundLease("insight-batch"))
        assertFalse(coordinator.tryGrantForegroundLease("daily-1"))

        coordinator.releaseForegroundLease("insight-batch")
        coordinator.taskCompletedNow("insight-batch")

        assertTrue(coordinator.tryGrantForegroundLease("daily-1"))
        coordinator.taskStarted("daily-1", "选材中")
        assertTrue(coordinator.holdsForegroundLease("daily-1"))
        coordinator.releaseForegroundLease("daily-1")
    }

    @Test
    fun insightWaitingForTriageStaysQueuedUntilDependencyClears() {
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

        assertFalse(coordinator.tryGrantForegroundLease("insight-1"))

        coordinator.taskCompletedNow("triage-1")
        coordinator.releaseForegroundLease("triage-1")
        coordinator.taskDependencyCleared("insight-1", "生成中 0/1")

        assertTrue(coordinator.tryGrantForegroundLease("insight-1"))
    }

    @Test
    fun insightGrantsLeaseAfterPredecessorCompletedAndDependencyAutoReleased() {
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

        assertFalse(coordinator.tryGrantForegroundLease("insight-1"))

        coordinator.taskCompletedNow("triage-1")
        coordinator.releaseForegroundLease("triage-1")

        assertTrue(
            "前序出队后协调器自动解除 dependencyPhase，[ForegroundTaskExecutor.acquireTurn] 可取得租约",
            coordinator.tryGrantForegroundLease("insight-1"),
        )
    }
}
