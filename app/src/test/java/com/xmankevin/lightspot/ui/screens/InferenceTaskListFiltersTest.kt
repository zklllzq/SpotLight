package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xmankevin.lightspot.data.prefs.InferenceTaskListStatusFilter

class InferenceTaskListFiltersTest {

    @Test
    fun inferenceTaskTypeToCapability_mapsFavoriteAndInsight() {
        assertEquals(AiCapability.FAVORITE_SUMMARY, inferenceTaskTypeToCapability("收藏一句话+标签"))
        assertEquals(AiCapability.ARTICLE_QUICK_READ, inferenceTaskTypeToCapability("AI 速览"))
        assertEquals(AiCapability.PODCAST, inferenceTaskTypeToCapability("每日播客"))
    }

    @Test
    fun filterHistory_openClCompileRemainsWhenCapabilitySelected() {
        val records = listOf(
            record(taskType = "翻译", completedAt = todayEpoch()),
            record(taskType = "OpenCL 分块编译", completedAt = todayEpoch()),
        )
        val filtered = filterInferenceHistoryRecords(
            records = records,
            selectedDateLabels = emptySet(),
            selectedCapabilities = setOf(AiCapability.TRANSLATION),
        )
        assertEquals(2, filtered.size)
        assertTrue(filtered.any { it.taskType == "OpenCL 分块编译" })
        assertTrue(filtered.any { it.taskType == "翻译" })
    }

    @Test
    fun filterHistory_byDateAndCapability() {
        val records = listOf(
            record(taskType = "AI 速览", completedAt = todayEpoch()),
            record(taskType = "翻译", completedAt = yesterdayEpoch()),
        )
        val filtered = filterInferenceHistoryRecords(
            records = records,
            selectedDateLabels = setOf("今天"),
            selectedCapabilities = setOf(AiCapability.ARTICLE_QUICK_READ),
        )
        assertEquals(1, filtered.size)
        assertEquals("AI 速览", filtered.single().taskType)
    }

    @Test
    fun filterForegroundTaskIds_respectsCapabilityAndDate() {
        val task = foregroundTask(taskId = "t1", taskType = "AI 搜索")
        val filtered = filterInferenceForegroundTaskIds(
            taskIds = listOf("t1"),
            tasksById = mapOf("t1" to task),
            selectedDateLabels = setOf("今天"),
            selectedCapabilities = setOf(AiCapability.SEMANTIC_SEARCH),
            activeEpochMs = todayEpoch(),
        )
        assertEquals(listOf("t1"), filtered)
    }

    @Test
    fun filterBackgroundLanes_hiddenWhenCapabilitySelected() {
        val lanes = filterInferenceBackgroundLanes(
            lanes = listOf(BackgroundPreVecLane.Standard),
            selectedDateLabels = emptySet(),
            selectedCapabilities = setOf(AiCapability.TRANSLATION),
            activeEpochMs = todayEpoch(),
        )
        assertTrue(lanes.isEmpty())
    }

    @Test
    fun shouldShowStatusSection_onlySelectedWhenNotAll() {
        assertTrue(shouldShowInferenceTaskStatusSection(InferenceTaskListStatusFilter.HISTORY, InferenceTaskListStatusFilter.ALL))
        assertTrue(shouldShowInferenceTaskStatusSection(InferenceTaskListStatusFilter.HISTORY, InferenceTaskListStatusFilter.HISTORY))
        assertFalse(shouldShowInferenceTaskStatusSection(InferenceTaskListStatusFilter.HISTORY, InferenceTaskListStatusFilter.RUNNING))
    }

    @Test
    fun collectCapabilityOptions_fromMixedTasks() {
        val options = collectInferenceTaskCapabilityOptions(
            historyRecords = listOf(record(taskType = "AI 速览", completedAt = 1L)),
            interruptedTasks = listOf(interrupted(taskType = "翻译")),
            runningTasks = listOf(foregroundTask("r1", "收藏一句话+标签")),
            queuedTasks = emptyList(),
        )
        assertEquals(
            setOf(AiCapability.ARTICLE_QUICK_READ, AiCapability.TRANSLATION, AiCapability.FAVORITE_SUMMARY),
            options.toSet(),
        )
    }

    private fun record(taskType: String, completedAt: Long) = InferenceTaskRecord(
        taskId = "id-$taskType",
        taskType = taskType,
        backend = "云端",
        articleTitle = null,
        articleLink = null,
        completedAt = completedAt,
        durationMs = 1L,
    )

    private fun foregroundTask(taskId: String, taskType: String) = InferenceTaskState(
        taskId = taskId,
        taskType = taskType,
        status = InferenceTaskState.TaskStatus.Running,
        phase = "生成中",
        backend = "云端",
    )

    private fun interrupted(taskType: String) = InterruptedTaskDescriptor(
        taskId = "int-$taskType",
        slot = ModelSlot.SUMMARY,
        taskType = taskType,
        articleTitle = null,
        articleLink = null,
        failedAt = todayEpoch(),
    )

    private fun todayEpoch(): Long = System.currentTimeMillis()

    private fun yesterdayEpoch(): Long = System.currentTimeMillis() - 86_400_000L
}
