package com.xmankevin.lightspot.data.llm

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.orchestration.ForegroundBatchWorkSession
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
@RunWith(RobolectricTestRunner::class)
class ForegroundBatchWorkSessionTest {

    @Test
    fun progressAccumulator_sharedBetweenWorkerAndCancelSnapshot() {
        val acc = ForegroundBatchWorkSession.ProgressAccumulator()
        acc.recordItemSuccess("https://a.example", 120L)
        acc.recordItemSuccess("https://b.example", 80L)
        val stats = acc.toStats()
        assertEquals(2, stats.processedItemCount)
        assertEquals(2, stats.executedSuccessCount)
        assertEquals(listOf("https://a.example", "https://b.example"), stats.aiInsightArticleLinks)
        assertTrue(stats.durationMs >= 200L)
    }

    @Test
    fun buildCancelProgressSnapshot_matchesProcessedLinks() {
        val acc = ForegroundBatchWorkSession.ProgressAccumulator()
        listOf("https://x", "https://y").forEach { acc.recordItemSuccess(it, 0L) }
        assertEquals(2, acc.toStats().processedItemCount)
    }

    @Test
    fun cancelWithProgress_finishesBatchAfterEnsureSnapshot() = runTest {
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        val executor = ForegroundTaskExecutor(coordinator)
        val session = ForegroundBatchWorkSession(coordinator, executor)
        coordinator.taskEnqueued(
            taskId = "batch-insight",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 1,
        )
        coordinator.ensureWorkTerminalSnapshot("batch-insight")
        coordinator.taskStarted("batch-insight", "生成中")
        val progress = ForegroundBatchWorkSession.ProgressAccumulator()
        progress.recordItemSuccess("https://example.com/a", 50L)
        session.cancelWithProgress("batch-insight", progress) { }
        assertTrue(session.hasCompletedTerminal("batch-insight"))
        assertTrue(
            coordinator.queueState.value.runningTasks.isEmpty() &&
                coordinator.queueState.value.queuedTasks.isEmpty(),
        )
    }
}
