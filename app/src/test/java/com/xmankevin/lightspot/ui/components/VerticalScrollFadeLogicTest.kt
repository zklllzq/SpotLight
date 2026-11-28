package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.unified.fade.VerticalScrollFadeLogic
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalScrollFadeLogicTest {

    @Test
    fun scrollState_noOverflow_neitherFade() {
        assertFalse(VerticalScrollFadeLogic.scrollStateCanShowTopFade(0))
        assertFalse(VerticalScrollFadeLogic.scrollStateCanShowBottomFade(0, 0))
    }

    @Test
    fun scrollState_atTop_onlyBottomFade() {
        assertFalse(VerticalScrollFadeLogic.scrollStateCanShowTopFade(0))
        assertTrue(VerticalScrollFadeLogic.scrollStateCanShowBottomFade(0, 100))
    }

    @Test
    fun scrollState_atBottom_onlyTopFade() {
        assertTrue(VerticalScrollFadeLogic.scrollStateCanShowTopFade(100))
        assertFalse(VerticalScrollFadeLogic.scrollStateCanShowBottomFade(100, 100))
    }

    @Test
    fun scrollState_midScroll_bothFades() {
        assertTrue(VerticalScrollFadeLogic.scrollStateCanShowTopFade(50))
        assertTrue(VerticalScrollFadeLogic.scrollStateCanShowBottomFade(50, 100))
    }

    @Test
    fun lazyList_atStart_onlyBottomWhenForward() {
        assertFalse(VerticalScrollFadeLogic.lazyListCanShowTopFade(0, 0))
        assertTrue(VerticalScrollFadeLogic.lazyListCanShowBottomFade(canScrollForward = true))
        assertFalse(VerticalScrollFadeLogic.lazyListCanShowBottomFade(canScrollForward = false))
    }

    @Test
    fun scrollState_contentOverflows_beforeMaxValueReady_showsBottom() {
        assertTrue(
            VerticalScrollFadeLogic.scrollStateCanShowBottomFade(
                scrollValue = 0,
                maxScroll = 0,
                contentOverflows = true,
            ),
        )
        assertFalse(
            VerticalScrollFadeLogic.scrollStateCanShowBottomFade(
                scrollValue = 0,
                maxScroll = 0,
                contentOverflows = false,
            ),
        )
    }

    @Test
    fun scrollState_contentOverflows_withMaxValue_hidesAtBottom() {
        assertTrue(
            VerticalScrollFadeLogic.scrollStateCanShowBottomFade(
                scrollValue = 0,
                maxScroll = 100,
                contentOverflows = true,
            ),
        )
        assertFalse(
            VerticalScrollFadeLogic.scrollStateCanShowBottomFade(
                scrollValue = 100,
                maxScroll = 100,
                contentOverflows = true,
            ),
        )
    }
}
