package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.fade.HorizontalScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.fade.pressOverflowHorizontalScroll
/**
 * 顶栏下拉筛选行（资讯 / 推理任务列表）须能横滑查看全部胶囊。
 * 父级 [fillMaxWidth] 约束下若按 maxWidth 测宽，contentWidth==viewport → maxValue=0，表现为「不支持横滑」。
 * 须与 [VerticalScrollWithFadeEdge] 的 wrapContentHeight(unbounded) 对称使用 wrapContentWidth(unbounded)。
 */
class UnifiedFilterDropdownBarScrollRegressionTest {

    @Test
    fun sourceLock_filterDropdownBar_mustMeasureContentWidthUnbounded() {
        val src = locateSource("UnifiedFilterDropdownBar.kt").readCode()
        assertTrue("须 HorizontalScrollWithFadeEdge", src.hasCode("HorizontalScrollWithFadeEdge("))
        assertTrue("须 pressOverflowHorizontalScroll", src.hasCode("pressOverflowHorizontalScroll("))
        assertTrue(
            "须 wrapContentWidth(align = Start, unbounded = true)，否则筛选项超出屏宽时无法横滑或左侧 16dp 被居中吃掉",
            src.hasCode("wrapContentWidth(align = Alignment.Start, unbounded = true)"),
        )
        assertTrue("须写入 contentWidthPx", src.hasCode("contentWidthPx"))
    }

    private fun locateSource(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")

}
