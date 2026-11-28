package com.xmankevin.lightspot.service

import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceNotificationLanesTest {

    private fun task(
        id: String,
        type: String,
        backend: String,
        running: Boolean,
        phase: String = if (running) "生成中 3/10" else "排队中",
        pipeline: String? = null,
    ) = InferenceTaskState(
        taskId = id,
        taskType = type,
        status = if (running) InferenceTaskState.TaskStatus.Running else InferenceTaskState.TaskStatus.Queued,
        phase = phase,
        backend = backend,
        modelPipeline = pipeline,
    )

    @Test
    fun pick_keepsOnDeviceAndCloudIndependent() {
        val insight = task("insight", "AI 速览", "端侧", running = true, pipeline = "GPU (OpenCL)")
        val cloud = task("cloud", "AI 画像", "云端", running = true)
        val queued = task("fav", "收藏一句话+标签", "端侧", running = false)
        val running = listOf(insight, cloud)
        val onDevice = InferenceNotificationLanes.pickOnDevice(running, listOf(queued))
        val cloudPicked = InferenceNotificationLanes.pickCloud(running, emptyList())
        assertEquals("insight", onDevice?.taskId)
        assertEquals("cloud", cloudPicked?.taskId)
        assertEquals("GPU (OpenCL)", InferenceNotificationLanes.backendLabel(insight.backend, insight.modelPipeline))
        assertFalse(InferenceNotificationLanes.isCloudLane(insight.backend))
        assertTrue(InferenceNotificationLanes.isCloudLane(cloud.backend))
    }

    @Test
    fun pickCloud_includesHybridPodcastRewritePhase() {
        val hybrid = task(
            id = "pod",
            type = "文章播客",
            backend = "云端+端侧",
            running = true,
            phase = "云端改写脚本⋯",
        )
        assertTrue(InferenceNotificationLanes.isCloudLane(hybrid.backend))
        assertEquals("pod", InferenceNotificationLanes.pickCloud(listOf(hybrid), emptyList())?.taskId)
        assertNull(InferenceNotificationLanes.pickOnDevice(listOf(hybrid), emptyList()))
    }

    @Test
    fun pick_fallsBackToQueuedWhenLaneHasNoRunning() {
        val queuedCloud = task("search", "AI 搜索", "云端", running = false)
        val runningOnDevice = task("tr", "翻译", "端侧", running = true)
        assertEquals(
            "search",
            InferenceNotificationLanes.pickCloud(listOf(runningOnDevice), listOf(queuedCloud))?.taskId,
        )
        assertNull(
            InferenceNotificationLanes.pickCloud(listOf(runningOnDevice), emptyList()),
        )
    }

    @Test
    fun terminalPhase_matchesTaskListStatus() {
        assertEquals("执行成功", InferenceNotificationLanes.terminalPhase(ForegroundWorkOutcome.Completed, false))
        assertEquals("部分运行成功", InferenceNotificationLanes.terminalPhase(ForegroundWorkOutcome.Completed, true))
        assertEquals("执行失败", InferenceNotificationLanes.terminalPhase(ForegroundWorkOutcome.Failed, false))
        assertEquals("已取消", InferenceNotificationLanes.terminalPhase(ForegroundWorkOutcome.CancelledWithProgress, false))
        assertEquals(
            "部分运行成功",
            InferenceNotificationLanes.terminalPhase(ForegroundWorkOutcome.FailedWithProgress, false),
        )
    }
}