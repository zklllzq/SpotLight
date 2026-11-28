package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
class InferenceTaskCoordinatorLaneCapTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun taskEnqueued_secondOnDeviceGoesToQueueWhenFirstRunning() {
        coordinator.taskEnqueued(
            taskId = "device-1",
            taskType = "主题分类",
            backend = "端侧",
            queuePosition = 0,
        )
        coordinator.taskStarted("device-1", "生成中")
        coordinator.taskEnqueued(
            taskId = "device-2",
            taskType = "收藏标签",
            backend = "QNN NPU",
            queuePosition = 0,
        )
        val state = coordinator.queueState.value
        val onDeviceRunning = state.runningTasks.count {
            !InferenceBackendLabels.isCloudLikeBackend(it.backend) && !it.isBackgroundBatch
        }
        assertEquals(1, onDeviceRunning)
        assertTrue(state.queuedTasks.any { it.taskId == "device-2" })
    }

    @Test
    fun taskStarted_secondOnDeviceStaysQueuedWhenLaneOccupied() {
        coordinator.taskEnqueued("cloud-1", "文章播客", "云端+端侧", queuePosition = 0)
        coordinator.taskStarted("cloud-1", "生成中")
        coordinator.taskEnqueued("device-1", "主题分类", "端侧", queuePosition = 0)
        coordinator.taskStarted("device-1", "生成中")
        coordinator.taskEnqueued("device-2", "收藏标签", "端侧", queuePosition = 0)
        coordinator.taskStarted("device-2", "生成中")
        val state = coordinator.queueState.value
        assertEquals(setOf("cloud-1", "device-1"), state.runningTasks.map { it.taskId }.toSet())
        assertTrue(state.queuedTasks.any { it.taskId == "device-2" })
        assertFalse(state.queuedTasks.any { it.taskId == "device-1" })
    }

    @Test
    fun insertAtFront_emptyQueue_respectsLaneCap() {
        coordinator.taskEnqueued("device-1", "主题分类", "端侧", queuePosition = 0)
        coordinator.taskStarted("device-1", "生成中")
        coordinator.taskEnqueued(
            taskId = "device-2",
            taskType = "收藏标签",
            backend = "端侧",
            queuePosition = 0,
            insertAtFront = true,
        )
        val state = coordinator.queueState.value
        assertEquals(1, state.runningTasks.count { !InferenceBackendLabels.isCloudLikeBackend(it.backend) })
        assertTrue(state.queuedTasks.any { it.taskId == "device-2" })
    }
}
