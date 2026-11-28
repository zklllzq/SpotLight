package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
class InferenceTaskCoordinatorFavoriteDedupTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)
    private val link = "https://example.com/article-a"

    @Test
    fun taskEnqueued_rejectsSecondFavoriteSummaryForSameLink_onDevice() {
        val first = coordinator.taskEnqueued(
            taskId = "fav-1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL,
            backend = "端侧",
            queuePosition = 0,
            articleLink = link,
        )
        assertTrue(first)
        coordinator.taskStarted("fav-1", "生成中")

        val second = coordinator.taskEnqueued(
            taskId = "fav-2",
            taskType = InferenceTaskCoordinator.TASK_TYPE_FAVORITE_TAGS_REUSE,
            backend = "云端",
            queuePosition = 0,
            articleLink = link,
        )
        assertFalse(second)
    }

    @Test
    fun taskEnqueued_allowsFavoriteSummaryForDifferentLinks() {
        assertTrue(
            coordinator.taskEnqueued(
                taskId = "fav-a",
                taskType = InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL,
                backend = "云端",
                queuePosition = 0,
                articleLink = link,
            ),
        )
        coordinator.taskStarted("fav-a", "请求中")
        assertTrue(
            coordinator.taskEnqueued(
                taskId = "fav-b",
                taskType = InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL,
                backend = "云端",
                queuePosition = 0,
                articleLink = "https://example.com/article-b",
            ),
        )
    }
}
