package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceTaskListItemAnimationsTest {

    @Test
    fun inferenceTaskListLazyKeys_foregroundUnifiesRunningAndQueued() {
        assertEquals(
            InferenceTaskListLazyKeys.foreground("task-1"),
            InferenceTaskListLazyKeys.running("task-1"),
        )
        assertEquals(
            InferenceTaskListLazyKeys.foreground("task-1"),
            InferenceTaskListLazyKeys.queued("task-1"),
        )
    }

    @Test
    fun inferenceTaskListLazyKeys_areSectionScoped() {
        assertEquals("inf_fg_task-1", InferenceTaskListLazyKeys.foreground("task-1"))
        assertEquals("inf_fg_task-1", InferenceTaskListLazyKeys.running("task-1"))
        assertTrue(InferenceTaskListLazyKeys.foreground("task-1") != InferenceTaskListLazyKeys.history("task-1_1"))
    }

    @Test
    fun completedTaskKeepsTheRunningCardKey() {
        val record = InferenceTaskRecord(
            taskId = "task-1",
            taskType = "AI 分流",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 1L,
        )
        val running = buildInferenceTaskListRows(
            backgroundLaneKeys = emptyList(),
            filteredRunningIds = listOf("task-1"),
            filteredQueuedIds = emptyList(),
            interruptedIds = emptyList(),
            filteredHistoryRecords = emptyList(),
            recordKeyOf = { "${it.taskId}_${it.completedAt}" },
        )
        val done = buildInferenceTaskListRows(
            backgroundLaneKeys = emptyList(),
            filteredRunningIds = emptyList(),
            filteredQueuedIds = emptyList(),
            interruptedIds = emptyList(),
            filteredHistoryRecords = listOf(record),
            recordKeyOf = { "${it.taskId}_${it.completedAt}" },
        )
        assertEquals("inf_fg_task-1", running.filterIsInstance<InferenceTaskListRow.RunningTask>().single().lazyKey)
        assertEquals("inf_fg_task-1", done.filterIsInstance<InferenceTaskListRow.HistoryRecord>().single().lazyKey)
        assertEquals("task_card", done.filterIsInstance<InferenceTaskListRow.HistoryRecord>().single().contentType)
    }
}
