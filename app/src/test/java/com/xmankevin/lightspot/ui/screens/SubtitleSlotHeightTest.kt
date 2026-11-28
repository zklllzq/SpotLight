package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleSlotHeightTest {

    @Test
    fun `槽位高度取正文与放大后标题的较大值`() {
        assertEquals(84, computeSubtitleSlotMinHeightPx(bodyHeightPx = 40, titleHeightPx = 80, highlightScale = 1.04f))
        assertEquals(100, computeSubtitleSlotMinHeightPx(bodyHeightPx = 100, titleHeightPx = 80, highlightScale = 1.04f))
    }
}
