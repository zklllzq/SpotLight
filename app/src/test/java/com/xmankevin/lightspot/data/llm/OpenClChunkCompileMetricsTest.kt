package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
class OpenClChunkCompileMetricsTest {

    @Test
    fun parseChunkWallMs_readsSizeAndDoesNotMatchLongerSize() {
        val part = "ok backend=mnn_opencl memStartMb=2048 s1=400ms s16=1200ms cache_flushed=1 ok=2 fail=0 totalMs=1600 memEndMb=1980"
        assertEquals(400L, OpenClChunkCompileMetrics.parseChunkWallMs(part, 1))
        assertEquals(1200L, OpenClChunkCompileMetrics.parseChunkWallMs(part, 16))
    }

    @Test
    fun isMainLiteTitle_distinguishesSlots() {
        assertTrue(OpenClChunkCompileMetrics.isMainLiteTitle("Main Lite OpenCL 分块编译"))
        assertFalse(OpenClChunkCompileMetrics.isMainLiteTitle("Main OpenCL 分块编译"))
        assertFalse(OpenClChunkCompileMetrics.isMainLiteTitle("OpenCL 分块冷编译"))
    }

    @Test
    fun fromRecord_readsSlowestCacheAndMem() {
        val snap = OpenClChunkCompileMetrics.fromRecord(
            InferenceTaskRecord(
                taskId = "ocl",
                taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
                backend = "mnn_opencl",
                articleTitle = "Main OpenCL 分块编译",
                articleLink = null,
                completedAt = 1L,
                durationMs = 180_000L,
                stageEvents = listOf(
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.chunkStageId(1),
                        "编译 size=1",
                        durationMs = 400L,
                        detail = "size=1 wall_ms=400 memStartMb=2048 memEndMb=2040",
                    ),
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.chunkStageId(2),
                        "编译 size=2",
                        durationMs = 173_000L,
                        detail = "size=2 wall_ms=173000 memStartMb=2040 memEndMb=1980",
                    ),
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.STAGE_FLUSH,
                        "写盘缓存",
                        durationMs = 200L,
                        detail = "cacheBytes=4823449 memStartMb=2048 memEndMb=1980 ok=2 fail=0",
                    ),
                ),
            ),
        )
        assertEquals(2, snap.chunkCount)
        assertEquals(2, snap.okCount)
        assertEquals(0, snap.failCount)
        assertEquals(2, snap.slowestSize)
        assertEquals(173_000L, snap.slowestMs)
        assertEquals(4_823_449L, snap.cacheBytes)
        assertEquals(2048L, snap.memStartMb)
        assertEquals(1980L, snap.memEndMb)
        assertEquals("4.6 MB", OpenClChunkCompileMetrics.formatCacheBytes(snap.cacheBytes!!))
        assertEquals("2048 → 1980 MB（Δ -68）", OpenClChunkCompileMetrics.formatMemDelta(snap.memStartMb, snap.memEndMb))
        assertTrue(snap.failedSizes.isEmpty())
    }

    @Test
    fun fromRecord_listsFailedChunkSizesAndTimelineLabel() {
        val failed = InferenceStageEvent(
            OpenClChunkCompileMetrics.chunkStageId(64),
            "编译 size=64",
            durationMs = 1200L,
            status = "fail",
            detail = "size=64 wall_ms=1200",
        )
        val snap = OpenClChunkCompileMetrics.fromRecord(
            InferenceTaskRecord(
                taskId = "ocl-fail",
                taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
                backend = "mnn_opencl",
                articleTitle = "Main OpenCL 分块编译",
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                stageEvents = listOf(
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.chunkStageId(1),
                        "编译 size=1",
                        durationMs = 400L,
                        detail = "size=1 wall_ms=400",
                    ),
                    failed,
                ),
            ),
        )
        assertEquals(listOf(64), snap.failedSizes)
        assertEquals(1, snap.okCount)
        assertEquals(1, snap.failCount)
        assertEquals("size=64 失败", OpenClChunkCompileMetrics.timelineLabel(failed))
        assertEquals("size=64", OpenClChunkCompileMetrics.formatFailedSizes(snap.failedSizes))
        val rows = OpenClChunkCompileMetrics.formatPanelRows(
            InferenceTaskRecord(
                taskId = "ocl-fail",
                taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
                backend = "mnn_opencl",
                articleTitle = "Main OpenCL 分块编译",
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                stageEvents = listOf(failed),
            ),
        )
        assertTrue(rows.any { it.first == "失败档" && it.second == "size=64" })
    }
}
