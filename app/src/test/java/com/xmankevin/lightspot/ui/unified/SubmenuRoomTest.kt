package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Test

/** 二级菜单按触发项到窗口底的剩余空间限高；太靠下时至少给半屏，由上翻摆位接住。 */
class SubmenuRoomTest {

    @Test
    fun room_isSpaceBelowTrigger() {
        assertEquals(1000 - 20 - 300, submenuRoomBelowTrigger(triggerTop = 300, windowHeight = 1000, marginPx = 20, bottomMarginPx = 0))
    }

    @Test
    fun room_usesLargerBottomMargin() {
        assertEquals(1000 - 80 - 300, submenuRoomBelowTrigger(triggerTop = 300, windowHeight = 1000, marginPx = 20, bottomMarginPx = 80))
    }

    @Test
    fun nearBottom_fallsBackToHalfUsable() {
        assertEquals((980 - 20) / 2, submenuRoomBelowTrigger(triggerTop = 900, windowHeight = 1000, marginPx = 20, bottomMarginPx = 0))
    }

    @Test
    fun room_neverNegative() {
        assertEquals(0, submenuRoomBelowTrigger(triggerTop = 10, windowHeight = 30, marginPx = 20, bottomMarginPx = 20))
    }
}
