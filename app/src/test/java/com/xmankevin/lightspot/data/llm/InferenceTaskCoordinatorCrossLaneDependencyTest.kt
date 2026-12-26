package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
/**
 * S4 依赖链跨 lane 入队验证（Phase 3.5）：
 * - 前序（cloud）取消后，跨 lane 后继（on_device）dependencyPhase/predecessor 解除；
 * - 后继按排队顺序入 queued（不跳队），不立即 grant 租约（未进 running、不 holdsForegroundLease）。
 */
@RunWith(RobolectricTestRunner::class)
class InferenceTaskCoordinatorCrossLaneDependencyTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun taskCancelled_cloudPredecessor_releasesOnDeviceSuccessorInQueuedOrder() {
        coordinator.taskEnqueued(
            taskId = "cloud-profile",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskEnqueued(
            taskId = "device-triage",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "端侧",
            queuePosition = 1,
            dependencyPhase = "待 AI 画像任务生成后决定",
            dependencyPredecessorTaskId = "cloud-profile",
        )

        coordinator.taskCancelledNow("cloud-profile")

        val device = coordinator.queueState.value.queuedTasks.single { it.taskId == "device-triage" }
        assertEquals(null, device.dependencyPhase)
        assertEquals(null, device.dependencyPredecessorTaskId)
        assertEquals("排队中", device.phase)
        // S4：不立即 grant —— 后继仍在 queued，未进 running，不 holdsForegroundLease
        assertFalse(coordinator.queueState.value.runningTasks.any { it.taskId == "device-triage" })
        assertFalse(coordinator.holdsForegroundLease("device-triage"))
    }
}
