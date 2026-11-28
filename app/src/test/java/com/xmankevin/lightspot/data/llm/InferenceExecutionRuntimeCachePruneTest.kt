package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.cloud.CloudHttpTiming
import com.xmankevin.lightspot.data.llm.cloud.CloudHttpTimingRecorder
import com.xmankevin.lightspot.data.llm.inference.InferenceStageRecorder
/**
 * 覆盖 [InferenceExecutionRuntimeCache.pruneOrphans] 所委托的协调器/阶段记录清理逻辑，
 * 防止仅保留历史 taskId 时误删仍在队列中的活跃任务缓存。
 */
class InferenceExecutionRuntimeCachePruneTest {

    @Test
    fun pruneRuntimeCachesExcept_keepsActiveQueueTask_coordinatorMapsAndStageEvents() {
        val coordinator = InferenceTaskCoordinator(stageRecorder = InferenceStageRecorder())
        coordinator.setCloudMetricsForTask("active_queue", httpStatus = 200, firstTokenMs = 50L)
        coordinator.setCloudMetricsForTask("stale_orphan", httpStatus = 500, firstTokenMs = 99L)
        coordinator.cacheMnnContextJson("active_queue", """{"prefill_us":100,"gen_seq_len":8}""")
        coordinator.cacheMnnContextJson("stale_orphan", """{"prefill_us":200,"gen_seq_len":16}""")
        coordinator.setSearchResultLinksForTask("active_queue", listOf("https://example.com/a"))
        coordinator.setSearchResultLinksForTask("stale_orphan", listOf("https://example.com/b"))
        coordinator.updateModelPipeline("active_queue", "NPU", "Main")
        coordinator.updateModelPipeline("stale_orphan", "CPU", "Draft")

        coordinator.pruneRuntimeCachesExcept(setOf("active_queue"))

        assertNotNull(coordinator.snapshotCloudMetricsForTask("active_queue"))
        assertEquals(200, coordinator.snapshotCloudMetricsForTask("active_queue")?.httpStatus)
        assertNull(coordinator.snapshotCloudMetricsForTask("stale_orphan"))
    }

    @Test
    fun pruneOrphansExcept_stageRecorderAndHttpTiming_alignWithCoordinatorPrune() {
        val recorder = InferenceStageRecorder()
        CloudHttpTimingRecorder.record("keep", CloudHttpTiming(ttfbMs = 10L, bodyMs = 5L))
        CloudHttpTimingRecorder.record("drop", CloudHttpTiming(ttfbMs = 20L, bodyMs = 6L))
        recorder.record("keep", "auth", "鉴权", 1L)
        recorder.record("drop", "auth", "鉴权", 1L)

        val retained = setOf("keep")
        recorder.pruneOrphansExcept(retained)
        CloudHttpTimingRecorder.pruneOrphansExcept(retained)

        assertEquals(listOf("keep"), recorder.snapshotTaskIds().sorted())
        assertNotNull(CloudHttpTimingRecorder.take("keep"))
        assertNull(CloudHttpTimingRecorder.take("drop"))
    }
}
