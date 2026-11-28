package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.ModelSlot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.InterruptedTaskIdentity
class InterruptedTaskIdentityTest {

    private fun desc(
        taskId: String,
        taskType: String,
        articleLink: String? = "https://example.com/a",
    ) = InterruptedTaskDescriptor(
        taskId = taskId,
        slot = ModelSlot.SUMMARY,
        taskType = taskType,
        articleTitle = "标题",
        articleLink = articleLink,
    )

    @Test
    fun sameLinkAndFavoriteFamily_isSameSlot() {
        val first = desc("t1", InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL)
        val second = desc("t2", InferenceTaskCoordinator.TASK_TYPE_FAVORITE_TAGS_REUSE)
        assertTrue(InterruptedTaskIdentity.sameRetrySlot(first, second))
    }

    @Test
    fun differentLinks_areDistinctSlots() {
        val first = desc("t1", InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL, "https://a")
        val second = desc("t2", InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL, "https://b")
        assertFalse(InterruptedTaskIdentity.sameRetrySlot(first, second))
    }

    @Test
    fun sameLinkDifferentTaskType_areDistinctSlots() {
        val first = desc("t1", InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL)
        val second = desc("t2", "翻译")
        assertFalse(InterruptedTaskIdentity.sameRetrySlot(first, second))
    }

    @Test
    fun noLinkSameTaskType_collapsesToOneSlot() {
        val first = desc("t1", "每日简报", articleLink = null)
        val second = desc("t2", "每日简报", articleLink = null)
        assertTrue(InterruptedTaskIdentity.sameRetrySlot(first, second))
    }

    @Test
    fun openClChunkCompile_mainAndLiteAreDistinctSlots() {
        val main = InterruptedTaskDescriptor(
            taskId = "o1",
            slot = ModelSlot.SUMMARY,
            taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
            articleTitle = "Main OpenCL 分块编译",
            articleLink = null,
        )
        val lite = InterruptedTaskDescriptor(
            taskId = "o2",
            slot = ModelSlot.SUMMARY,
            taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
            articleTitle = "Main Lite OpenCL 分块编译",
            articleLink = null,
        )
        assertFalse(InterruptedTaskIdentity.sameRetrySlot(main, lite))
        assertTrue(InterruptedTaskIdentity.sameRetrySlot(main, main.copy(taskId = "o3")))
    }
}
