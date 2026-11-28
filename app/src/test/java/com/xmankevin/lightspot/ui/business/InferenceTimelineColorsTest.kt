package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 优化2/3：时间轴图例动态分段 + 12 色调色板稳定映射。
 */
class InferenceTimelineColorsTest {

    @Test
    fun `eight distinct stages get eight distinct colors`() {
        val labels = listOf("加载模型", "预填充", "解码", "采样", "选材", "向量编码", "合并摘要", "写画像")
        val colors = assignTimelineStageColors(labels)
        assertEquals(labels.size, colors.size)
        assertEquals(labels.size, colors.distinct().size)
    }

    @Test
    fun `same label keeps same color`() {
        val a = assignTimelineStageColors(listOf("解码", "采样", "解码"))
        assertEquals(a[0], a[2])
    }

    @Test
    fun `more stages than palette wraps without crash`() {
        val labels = (1..15).map { "阶段$it" }
        val colors = assignTimelineStageColors(labels)
        assertEquals(15, colors.size)
    }

    @Test
    fun `legend splits into multiple rows when narrow`() {
        val maxPerRow = timelineLegendMaxItemsPerRow(availableWidthDp = 180f)
        assertTrue(maxPerRow >= 1)
        val rows = chunkTimelineLegend(count = 5, maxPerRow = maxPerRow)
        assertTrue(rows.size > 1)
        assertEquals(5, rows.sum())
        assertTrue(rows.all { it <= maxPerRow })
    }

    @Test
    fun `legend single row when wide`() {
        val maxPerRow = timelineLegendMaxItemsPerRow(availableWidthDp = 720f)
        val rows = chunkTimelineLegend(count = 5, maxPerRow = maxPerRow)
        assertEquals(1, rows.size)
    }

    @Test
    fun `chunks are balanced`() {
        val rows = chunkTimelineLegend(count = 7, maxPerRow = 3)
        assertEquals(7, rows.sum())
        assertTrue(rows.max() - rows.min() <= 1)
    }

    @Test
    fun `timeline call sites use palette assignment and drop uniform gray`() {
        val src = SourceGuard.readFamily("ui/screens/InferenceTaskDetailPane.kt")
        assertTrue(
            "时间轴须走 assignTimelineStageColors",
            src.hasCode("assignTimelineStageColors"),
        )
        assertFalse(
            "不得再统一回落灰色 0xFF9E9E9E",
            src.hasCode("0xFF9E9E9E"),
        )
    }

    @Test
    fun `legend renders multiple rows`() {
        val src = SourceGuard.readFamily("ui/screens/InferenceTaskDetailPane.kt")
        val barFn = src.substringAfter("fun SegmentedTimelineBar")
        assertTrue(
            "图例须按可用宽度分行（chunkTimelineLegend）",
            barFn.hasCode("chunkTimelineLegend"),
        )
    }
}
