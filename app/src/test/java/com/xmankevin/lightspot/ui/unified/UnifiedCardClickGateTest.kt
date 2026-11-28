package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.glass.UnifiedCardChildClickSuppressMs
import com.xmankevin.lightspot.ui.unified.glass.UnifiedCardChildLongPressSuppressPaddingMs
import com.xmankevin.lightspot.ui.unified.glass.UnifiedCardClickGate
class UnifiedCardClickGateTest {

    @Test
    fun suppressBlocksThenAllowsAfterWindow() {
        var now = 1_000L
        val gate = UnifiedCardClickGate(nowMs = { now })
        assertTrue(gate.shouldAllowClick())
        gate.suppress(durationMs = 50L)
        assertFalse(gate.shouldAllowClick())
        now = 1_049L
        assertFalse(gate.shouldAllowClick())
        now = 1_050L
        assertTrue(gate.shouldAllowClick())
    }

    @Test
    fun defaultSuppressWindowIsPositive() {
        assertTrue(UnifiedCardChildClickSuppressMs > 0L)
    }

    @Test
    fun longPressSuppressWindowCoversTypicalTimeout() {
        // 系统长按多在 400–500ms；门闩须明显长于仅点击用的 80ms
        assertTrue(
            UnifiedCardChildClickSuppressMs + UnifiedCardChildLongPressSuppressPaddingMs < 400L,
        )
        var now = 1_000L
        val gate = UnifiedCardClickGate(nowMs = { now })
        val longPressTimeout = 400L
        gate.suppress(durationMs = longPressTimeout + UnifiedCardChildLongPressSuppressPaddingMs)
        now = 1_000L + longPressTimeout
        assertFalse(gate.shouldAllowClick())
        now = 1_000L + longPressTimeout + UnifiedCardChildLongPressSuppressPaddingMs
        assertTrue(gate.shouldAllowClick())
    }
}
