package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.test.guard.SourceGuard

import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
@RunWith(RobolectricTestRunner::class)
class InferenceTaskCoordinatorPodcastHistoryTest {

    private lateinit var historyStore: InferenceTaskHistoryDataStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        historyStore = InferenceTaskHistoryDataStore(context, ListSqlStore(context))
        runBlocking { historyStore.clearAllRecords() }
    }

    @Test
    fun secondTaskCompletedWithoutActiveTask_doesNotCrash() {
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        val taskId = "podcast-test-1"
        coordinator.taskEnqueued(taskId, "每日播客", "云端", 0, "资讯来源 2025年5月31日", null)
        coordinator.taskStarted(taskId, "生成中")
        coordinator.setPodcastInfoForTask(taskId, "DAILY", "SINGLE_NARRATE")
        coordinator.taskCompletedNow(taskId)
        coordinator.taskCompletedNow(taskId)
        assertEquals(0, coordinator.queueState.value.runningTasks.size)
    }

    @Test
    fun singleTaskCompleted_persistsOneHistoryRecord() = runBlocking {
        val coordinator = InferenceTaskCoordinator(historyStore = historyStore)
        val taskId = "podcast-history-${System.nanoTime()}"
        val title = "资讯来源 2025年5月31日"
        coordinator.taskEnqueued(taskId, "每日播客", "云端", 0, title, null)
        coordinator.taskStarted(taskId, "生成中")
        coordinator.setPodcastInfoForTask(taskId, "DAILY", "SINGLE_NARRATE")
        coordinator.taskCompletedNow(taskId)
        delay(300)
        val records = historyStore.getRecords()
        assertEquals(1, records.size)
        assertEquals(taskId, records.single().taskId)
        assertEquals(title, records.single().articleTitle)
    }

    @Test
    fun duplicateTaskCompleted_onlyFirstWritesHistory() = runBlocking {
        val coordinator = InferenceTaskCoordinator(historyStore = historyStore)
        val taskId = "podcast-dup-${System.nanoTime()}"
        coordinator.taskEnqueued(taskId, "文章播客", "云端", 0, "文章标题", "https://example.com/a")
        coordinator.taskStarted(taskId, "生成中")
        coordinator.setPodcastInfoForTask(taskId, "ARTICLE", "DIALOGUE")
        coordinator.taskCompletedNow(taskId)
        coordinator.taskCompletedNow(taskId)
        delay(300)
        assertEquals(1, historyStore.getRecords().size)
        assertEquals("文章播客", historyStore.getRecords().single().taskType)
    }

    @Test
    fun onDevicePodcast_usesExternalCoordinatorLifecycle_singleCompletion() {
        val service = File(
            "../app/src/main/java/com/xmankevin/lightspot/data/podcast/generation/PodcastService.kt",
        ).takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/podcast/generation/PodcastService.kt")
        val src = service.readCode()
        assertTrue(src.hasCode("externalCoordinatorLifecycle = true"))
        assertTrue(src.hasCode("runPodcast("))
        val queue = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/OnDeviceTaskQueue.kt").readCode()
        val externalBranch = queue.substringAfter("if (task.externalCoordinatorLifecycle) {")
            .substringBefore("} else if (!task.isBackgroundBatch)")
        assertTrue(
            "外部生命周期的工人不得再开工，否则文章播客卡片会被二次 taskStarted 打出运行组",
            !externalBranch.hasCode("ensureTurnOrHeld") && !externalBranch.hasCode("taskStarted"),
        )
    }

    @Test
    fun pruneWhileQueued_stillWritesArticlePodcastHistory() = runBlocking {
        val coordinator = InferenceTaskCoordinator(historyStore = historyStore)
        val taskId = "podcast-prune-${System.nanoTime()}"
        coordinator.taskEnqueued(taskId, "文章播客", "端侧", 0, "文章标题", "https://example.com/a")
        coordinator.taskStarted(taskId, "收集素材⋯")
        coordinator.setPodcastInfoForTask(taskId, "ARTICLE", "SINGLE_NARRATE")
        coordinator.pruneRuntimeCachesExcept(emptySet())
        assertTrue(coordinator.queueState.value.runningTasks.any { it.taskId == taskId })
        coordinator.taskCompletedNow(taskId)
        delay(300)
        val records = historyStore.getRecords()
        assertEquals(1, records.size)
        assertEquals(taskId, records.single().taskId)
        assertEquals("文章播客", records.single().taskType)
    }

    @Test
    fun queueStructure_includesPodcastEnqueuedWhileListUnsubscribed() = runBlocking {
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        val taskId = "podcast-structure-${System.nanoTime()}"
        coordinator.taskEnqueued(taskId, "文章播客", "端侧", 0, "文章标题", "https://example.com/a")
        withTimeout(2_000) {
            while (
                taskId !in coordinator.foregroundQueueStructure.value.runningTaskIds &&
                taskId !in coordinator.foregroundQueueStructure.value.queuedTaskIds
            ) {
                delay(20)
            }
        }
        assertTrue(
            taskId in coordinator.foregroundQueueStructure.value.queuedTaskIds ||
                taskId in coordinator.foregroundQueueStructure.value.runningTaskIds,
        )
    }

    @Test
    fun onDevicePodcastCompletion_persistsHistoryAfterSave() = runBlocking {
        val coordinator = InferenceTaskCoordinator(historyStore = historyStore)
        val taskId = "podcast-ondevice-${System.nanoTime()}"
        coordinator.taskEnqueued(taskId, "文章播客", "端侧", 0, "文章标题", "https://example.com/a")
        coordinator.taskStarted(taskId, "收集素材⋯")
        coordinator.setPodcastInfoForTask(taskId, "ARTICLE", "SINGLE_NARRATE")
        coordinator.taskCompletedNow(taskId)
        delay(300)
        val records = historyStore.getRecords()
        assertEquals(1, records.size)
        assertEquals("文章播客", records.single().taskType)
    }
}
