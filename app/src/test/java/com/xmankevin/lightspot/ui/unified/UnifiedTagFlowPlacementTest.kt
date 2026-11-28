package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.unit.IntOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class UnifiedTagFlowPlacementTest {

    @Test
    fun thirdTagWrapsWhenRowIsFull() {
        val flow = tagFlowPlacement(
            widths = intArrayOf(40, 40, 40),
            heights = intArrayOf(10, 10, 10),
            maxWidth = 100,
            gap = 8,
        )
        assertEquals(IntOffset(0, 0), flow.offsets[0])
        assertEquals(IntOffset(48, 0), flow.offsets[1])
        assertEquals(IntOffset(0, 18), flow.offsets[2])
        assertEquals(28, flow.height)
    }

    @Test
    fun zeroWidthSlotDoesNotTakeSpace() {
        val flow = tagFlowPlacement(
            widths = intArrayOf(40, 0, 40),
            heights = intArrayOf(10, 10, 10),
            maxWidth = 100,
            gap = 8,
        )
        assertEquals(IntOffset(48, 0), flow.offsets[2])
        assertEquals(10, flow.height)
    }
}
