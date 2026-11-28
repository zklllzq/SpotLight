package com.xmankevin.lightspot.ui.article

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.xmankevin.lightspot.ui.business.display.computeTooltipOverlayOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class RichSpanTooltipOverlayPositionTest {

    @Test
    fun `锚点在中部时提示应优先显示在上方`() {
        val offset = computeTooltipOverlayOffset(
            anchor = Offset(540f, 900f),
            containerSize = IntSize(1080, 1920),
            bubbleSize = IntSize(240, 100),
            marginPx = 16,
            verticalGapPx = 12
        )

        assertEquals(420, offset.x)
        assertEquals(788, offset.y)
    }

    @Test
    fun `上方空间不足时提示应回退到下方`() {
        val offset = computeTooltipOverlayOffset(
            anchor = Offset(540f, 20f),
            containerSize = IntSize(1080, 1920),
            bubbleSize = IntSize(240, 100),
            marginPx = 16,
            verticalGapPx = 12
        )

        assertEquals(420, offset.x)
        assertEquals(32, offset.y)
    }

    @Test
    fun `靠右侧长按时提示应夹紧在容器边界内`() {
        val offset = computeTooltipOverlayOffset(
            anchor = Offset(1060f, 900f),
            containerSize = IntSize(1080, 1920),
            bubbleSize = IntSize(240, 100),
            marginPx = 16,
            verticalGapPx = 12
        )

        assertEquals(824, offset.x)
        assertEquals(788, offset.y)
    }
}

