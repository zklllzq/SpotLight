package com.xmankevin.lightspot.data.llm

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.llm.inference.enqueueDependencyChain
import com.xmankevin.lightspot.data.llm.inference.finishForegroundWork
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 调用方协程已被取消时收尾、非挂起入口取消、依赖链顶替：卡片都要出队，中断快照都要撤掉。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class InferenceTaskCoordinatorCancelledCallerTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val db = ListSqlStore(app)
    private val interrupted = InterruptedTaskDataStore(app, db)
    private val coordinator = InferenceTaskCoordinator(
        historyStore = InferenceTaskHistoryDataStore(app, db),
        interruptedTaskStore = interrupted,
    )

    private fun tracked(taskId: String): Boolean =
        coordinator.queueState.value.let { it.runningTasks + it.queuedTasks }.any { it.taskId == taskId }

    private suspend fun awaitSnapshot(taskId: String, present: Boolean) = withTimeout(5_000L) {
        while (interrupted.getList().any { it.taskId == taskId } != present) delay(10L)
    }

    private fun settleFromCancelledCoroutine(settle: suspend () -> Unit) = runBlocking {
        val started = CompletableDeferred<Unit>()
        val job = launch {
            try {
                started.complete(Unit)
                awaitCancellation()
            } catch (e: CancellationException) {
                settle()
                throw e
            }
        }
        started.await()
        job.cancelAndJoin()
    }

    @Test
    fun taskCancelled_fromCancelledCoroutine_removesCardAndSnapshot() = runBlocking {
        coordinator.taskEnqueued("search-1", "AI 搜索", "云端", 0, "搜索词", null)
        awaitSnapshot("search-1", present = true)
        settleFromCancelledCoroutine { coordinator.taskCancelled("search-1") }
        assertFalse(tracked("search-1"))
        assertTrue(interrupted.getList().none { it.taskId == "search-1" })
    }

    @Test
    fun finish_fromCancelledCoroutine_stillDequeues() = runBlocking {
        coordinator.taskEnqueued("translate-1", "翻译", "端侧", 0, "标题", "https://example.com/a")
        coordinator.taskStarted("translate-1", "生成中")
        delay(5L)
        settleFromCancelledCoroutine {
            coordinator.finishForegroundWork("translate-1", ForegroundWorkOutcome.Completed)
        }
        assertFalse(tracked("translate-1"))
        assertTrue(interrupted.getList().none { it.taskId == "translate-1" })
    }

    @Test
    fun requestTaskCancelled_dequeuesImmediately_andSparesReenqueuedRound() = runBlocking {
        coordinator.taskEnqueued("pod-1", "文章播客", "云端", 0, "标题", "https://example.com/p")
        coordinator.requestTaskCancelled("pod-1")
        assertFalse("取消须当场出队，紧接着的重新入队才不会被当重复挡掉", tracked("pod-1"))
        assertTrue(coordinator.taskEnqueued("pod-1", "文章播客", "云端", 0, "标题", "https://example.com/p"))
        awaitSnapshot("pod-1", present = true)
        delay(200L)
        assertEquals(1, interrupted.getList().count { it.taskId == "pod-1" })
    }

    @Test
    fun dependencyChainReplacement_dropsSnapshotOfReplacedCard() = runBlocking {
        coordinator.taskEnqueued("triage-old", InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE, "云端", 1)
        awaitSnapshot("triage-old", present = true)
        val added = coordinator.enqueueDependencyChain(
            ForegroundDependencyChainRequest(
                chain = listOf(
                    InferenceTaskState(
                        taskId = "triage-new",
                        taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
                        status = InferenceTaskState.TaskStatus.Queued,
                        phase = "排队中",
                        backend = "云端",
                        queuePosition = 1,
                    ),
                ),
                replaceSlots = setOf(ForegroundWorkSlot.HomeInboxTriage),
            ),
        )
        assertTrue(added)
        assertFalse(tracked("triage-old"))
        awaitSnapshot("triage-old", present = false)
        awaitSnapshot("triage-new", present = true)
    }
}
