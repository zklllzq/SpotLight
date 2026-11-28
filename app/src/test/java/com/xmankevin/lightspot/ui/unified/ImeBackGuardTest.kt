package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeBackGuardTest {

    @Test
    fun consume_whenImeVisible() {
        assertTrue(shouldConsumeBackForIme(imeVisible = true, graceActive = false))
    }

    @Test
    fun consume_duringGraceAfterHide() {
        assertTrue(shouldConsumeBackForIme(imeVisible = false, graceActive = true))
    }

    @Test
    fun passThrough_whenNeitherImeNorGrace() {
        assertFalse(shouldConsumeBackForIme(imeVisible = false, graceActive = false))
    }

    @Test
    fun consume_onImeFallingEdge_sameFrameAsHide() {
        assertTrue(
            shouldConsumeBackForIme(
                imeVisible = false,
                graceActive = false,
                imeFallingEdge = true,
            ),
        )
    }

    @Test
    fun rememberImeBackConsumption_usesFallingEdgeBeforeGraceEffect() {
        val src = com.xmankevin.lightspot.test.guard.SourceGuard.readFamily("ui/unified/ImeBackGuard.kt")
        assertTrue(src.hasCode("val imeFallingEdge = lastImeVisible && !imeVisible"))
        assertTrue(src.hasCode("SideEffect { lastImeVisible = imeVisible }"))
        assertFalse(
            "ImeBackGuard 收键盘不得 clearSearch 退出搜索",
            src.hasCode("clearSearch()"),
        )
    }
}
