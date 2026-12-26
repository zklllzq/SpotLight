package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
/**
 * D6 双 lane 取消时序验证（Phase 3.4）：
 * - taskCancelled 路径：releaseForegroundLease → stateAfterRemoval；
 * - 取消其一 lane 时，另一 lane 的 lease 与 running 保留（demoteNonActiveRunningTasks 不影响另一 lane）。
 */
@RunWith(RobolectricTestRunner::class)
class InferenceTaskCoordinatorDualLaneCancellationTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun taskCancelled_cloudLane_keepsOnDeviceLeaseAndRunning() {
        coordinator.taskEnqueued(taskId = "cloud-1", taskType = "每日简报", backend = "云端", queuePosition = 0)
        coordinator.taskEnqueued(taskId = "device-1", taskType = "每日简报", backend = "端侧", queuePosition = 1)
        coordinator.taskStarted("cloud-1", "生成中")
        coordinator.tryGrantForegroundLease("cloud-1")
        coordinator.taskStarted("device-1", "生成中")
        coordinator.tryGrantForegroundLease("device-1")

        coordinator.taskCancelledNow("cloud-1")

        assertFalse(coordinator.holdsForegroundLease("cloud-1"))
        assertTrue(coordinator.holdsForegroundLease("device-1"))
        val running = coordinator.queueState.value.runningTasks
        assertTrue(running.any { it.taskId == "device-1" })
        assertFalse(running.any { it.taskId == "cloud-1" })
    }

    @Test
    fun taskCancelled_onDeviceLane_keepsCloudLeaseAndRunning() {
        coordinator.taskEnqueued(taskId = "cloud-1", taskType = "每日简报", backend = "云端", queuePosition = 0)
        coordinator.taskEnqueued(taskId = "device-1", taskType = "每日简报", backend = "端侧", queuePosition = 1)
        coordinator.taskStarted("cloud-1", "生成中")
        coordinator.tryGrantForegroundLease("cloud-1")
        coordinator.taskStarted("device-1", "生成中")
        coordinator.tryGrantForegroundLease("device-1")

        coordinator.taskCancelledNow("device-1")

        assertTrue(coordinator.holdsForegroundLease("cloud-1"))
        assertFalse(coordinator.holdsForegroundLease("device-1"))
        val running = coordinator.queueState.value.runningTasks
        assertTrue(running.any { it.taskId == "cloud-1" })
        assertFalse(running.any { it.taskId == "device-1" })
    }
}
