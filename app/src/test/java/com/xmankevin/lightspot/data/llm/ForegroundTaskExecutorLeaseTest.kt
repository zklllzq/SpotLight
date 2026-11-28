package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
@RunWith(RobolectricTestRunner::class)
class ForegroundTaskExecutorLeaseTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    /**
     * 云端 lane 同一时刻仅一个前台租约：用协调器同步 API 断言，避免 [ForegroundTaskExecutor.awaitTurn]
     * 在单测里真实 sleep + IO 轮询占满 CPU。
     */
    @Test
    fun onlyOneForegroundLeaseAtATime() {
        coordinator.taskEnqueued("insight-batch", InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT, "云端", 0)
        coordinator.taskEnqueued("daily-1", "每日简报", "云端", 1)

        assertTrue(coordinator.tryGrantForegroundLease("insight-batch"))
        coordinator.taskStarted("insight-batch", "生成中 1/3")
        assertTrue(coordinator.holdsForegroundLease("insight-batch"))
        assertFalse(coordinator.holdsForegroundLease("daily-1"))
        assertFalse(coordinator.tryGrantForegroundLease("daily-1"))

        coordinator.releaseForegroundLease("insight-batch")
        coordinator.taskCompleted("insight-batch")

        assertTrue(coordinator.tryGrantForegroundLease("daily-1"))
        coordinator.taskStarted("daily-1", "选材中")
        assertTrue(coordinator.holdsForegroundLease("daily-1"))
        coordinator.releaseForegroundLease("daily-1")
    }

    @Test
    fun cloudAndOnDeviceForegroundTasksCanRunInParallel() {
        coordinator.taskEnqueued("cloud-1", "AI 分流", "云端", 0)
        coordinator.taskStarted("cloud-1", "生成中")
        coordinator.tryGrantForegroundLease("cloud-1")

        coordinator.taskEnqueued("device-1", "每日简报", "端侧", 1)
        coordinator.taskStarted("device-1", "准备中")
        assertTrue(coordinator.tryGrantForegroundLease("device-1"))

        assertTrue(coordinator.holdsForegroundLease("cloud-1"))
        assertTrue(coordinator.holdsForegroundLease("device-1"))
    }
}
