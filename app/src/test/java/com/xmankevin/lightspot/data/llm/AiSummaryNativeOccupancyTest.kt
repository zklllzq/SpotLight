package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

import com.xmankevin.lightspot.data.llm.summary.MultiSummaryRunner
class AiSummaryNativeOccupancyTest {

    @Test
    fun occupancy_decrementsOnEarlyReturn() = runBlocking {
        val count = AtomicInteger(0)
        val result = withAiSummaryNativeOccupancy(count) {
            if (true) return@withAiSummaryNativeOccupancy 1
            2
        }
        assertEquals(1, result)
        assertEquals(0, count.get())
    }

    @Test
    fun occupancy_decrementsOnException() = runBlocking {
        val count = AtomicInteger(0)
        try {
            withAiSummaryNativeOccupancy(count) {
                error("boom")
            }
        } catch (_: IllegalStateException) {
        }
        assertEquals(0, count.get())
    }

    @Test
    fun chunkedSummary_usesOccupancyWrapper_andCloudEntryDoesNotIncrement() {
        val runner = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/summary/MultiSummaryRunner.kt").readCode()
        val chunked = runner.let { KotlinAst.functionTail(it, "generateChunkedSummary") }
        // B4：Runner 经 AiRunnerGraph.engineAccess 拿计数器，不再直读 Router internal 字段
        assertTrue(chunked.hasCode("withAiSummaryNativeOccupancy(rt.engineAccess.activeAiSummaryTaskCount)"))
        assertFalse("Runner 不得再直读 llm.activeAiSummaryTaskCount", runner.hasCode("llm.activeAiSummaryTaskCount"))
        assertTrue(chunked.hasCode("return@withAiSummaryNativeOccupancy"))
        assertFalse(
            "单 chunk 提前 return 不得写在 occupancy 之外",
            chunked.substringBefore("withAiSummaryNativeOccupancy").hasCode("incrementAndGet()"),
        )
        val within = runner.let { KotlinAst.functionTail(it, "runWithinAiSummaryTask") }
        assertFalse(
            "云端每日摘要入口不得再 +1，否则等租约会卡住预向量化",
            within.hasCode("activeAiSummaryTaskCount"),
        )
    }

    private fun locate(relative: String): File {
        val candidates = listOf(File(relative), File("../$relative"))
        return candidates.firstOrNull { it.isFile } ?: error("找不到 $relative")
    }
}
