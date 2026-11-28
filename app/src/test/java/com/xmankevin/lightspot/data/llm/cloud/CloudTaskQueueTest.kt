package com.xmankevin.lightspot.data.llm.cloud

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CloudTaskQueueTest {

    private fun queue(
        scope: kotlinx.coroutines.CoroutineScope,
        coordinator: InferenceTaskCoordinator,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        nowElapsed: () -> Long = { 10_000L },
    ) = CloudTaskQueue(
        cloudTaskScope = scope,
        foregroundTaskExecutor = null,
        coordinatorProvider = { coordinator },
        onKeepAlive = {},
        onCancelPendingIdleUnload = {},
        nowElapsed = nowElapsed,
        workerDispatcher = dispatcher,
    )

    @Test
    fun mainRunsBeforeTail() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        val order = mutableListOf<String>()
        val q = queue(backgroundScope, coordinator, dispatcher)
        val aJob = async {
            q.reportCloudTask("翻译", taskIdOverride = "a") {
                delay(1_000)
                order += "a"
                Result.success(1)
            }
        }
        advanceTimeBy(1)
        val tJob = async {
            q.reportCloudTask("主题分类", taskIdOverride = "t") {
                order += "t"
                Result.success(1)
            }
        }
        val bJob = async {
            q.reportCloudTask("翻译", taskIdOverride = "b") {
                order += "b"
                Result.success(1)
            }
        }
        advanceUntilIdle()
        aJob.await()
        bJob.await()
        tJob.await()
        assertEquals(listOf("a", "b", "t"), order)
    }

    @Test
    fun cancelQueuedTaskSkipsRun() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        val gate = CompletableDeferred<Unit>()
        val q = queue(backgroundScope, coordinator, dispatcher)
        launch {
            q.reportCloudTask("翻译", taskIdOverride = "hold") {
                gate.await()
                Result.success(1)
            }
        }
        advanceUntilIdle()
        val deferred = async {
            q.reportCloudTask("翻译", taskIdOverride = "c") {
                Result.success(2)
            }
        }
        advanceUntilIdle()
        q.cancelCloudTask("c")
        gate.complete(Unit)
        val result = deferred.await()
        assertTrue(result.exceptionOrNull() is CancellationException)
        advanceUntilIdle()
    }

    @Test
    fun cooldownDelaysSecondTaskThreeSeconds() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        var now = 10_000L
        val runAt = mutableListOf<Long>()
        val q = queue(backgroundScope, coordinator, dispatcher, nowElapsed = { now })
        q.reportCloudTask("翻译", taskIdOverride = "first") {
            runAt += testScheduler.currentTime
            Result.success(1)
        }
        q.reportCloudTask("翻译", taskIdOverride = "second") {
            runAt += testScheduler.currentTime
            Result.success(1)
        }
        assertEquals(listOf(0L, 3_000L), runAt)
    }

    @Test
    fun completedCloudTaskLeavesCoordinator() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        val q = queue(backgroundScope, coordinator, dispatcher)
        val result = q.reportCloudTask("翻译", taskIdOverride = "done") {
            Result.success(7)
        }
        assertEquals(7, result.getOrThrow())
        assertTrue(coordinator.queueState.value.runningTasks.none { it.taskId == "done" })
        assertTrue(coordinator.queueState.value.queuedTasks.none { it.taskId == "done" })
    }
}
