package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.orchestration.toForegroundStructure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSearchForegroundDedupTest {

    private fun task(id: String, type: String, running: Boolean) = InferenceTaskState(
        taskId = id,
        taskType = type,
        status = if (running) InferenceTaskState.TaskStatus.Running else InferenceTaskState.TaskStatus.Queued,
        phase = if (running) "生成中" else "排队中",
        backend = "端侧",
    )

    @Test
    fun generation_plus_search_running_keys_stay_unique() {
        val state = InferenceTaskQueueState(
            runningTasks = listOf(
                task("gen-1", "翻译", running = true),
                task("search-1", AI_SEARCH_TASK_TYPE, running = true),
            ),
            queuedTasks = emptyList(),
        )
        val structure = state.toForegroundStructure()
        assertEquals(listOf("gen-1", "search-1"), structure.runningTaskIds)
        assertEquals(structure.runningTaskIds.size, structure.runningTaskIds.distinct().size)
        assertTrue(structure.queuedTaskIds.none { it in structure.runningTaskIds })
    }

    @Test
    fun refresh_same_search_id_does_not_appear_in_both_groups() {
        val state = InferenceTaskQueueState(
            runningTasks = listOf(task("search-1", AI_SEARCH_TASK_TYPE, running = true)),
            queuedTasks = listOf(task("search-1", AI_SEARCH_TASK_TYPE, running = false)),
        )
        val structure = state.toForegroundStructure()
        assertEquals(listOf("search-1"), structure.runningTaskIds)
        assertTrue(structure.queuedTaskIds.isEmpty())
    }
}
