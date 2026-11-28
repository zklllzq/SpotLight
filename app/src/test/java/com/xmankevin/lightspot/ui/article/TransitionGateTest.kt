package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.TransitionGate

import com.xmankevin.lightspot.ui.navigation.NavTransitions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionGateTest {

    @Test
    fun heavyContentDelayMs_includesTransitionAndTailStagger() {
        val expected =
            NavTransitions.DETAIL_TRANSITION_DURATION_MS.toLong() +
                NavTransitions.DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS.toLong()
        assertEquals(expected, TransitionGate.heavyContentDelayMs)
    }

    @Test
    fun fastHeavyContentDelayMs_isShorterThanStandardPath() {
        assertTrue(TransitionGate.fastHeavyContentDelayMs < TransitionGate.heavyContentDelayMs)
        assertEquals(
            NavTransitions.DETAIL_FAST_HEAVY_CONTENT_DELAY_MS.toLong(),
            TransitionGate.fastHeavyContentDelayMs,
        )
    }

    @Test
    fun tailStagger_fastPathIsShorterThanStandard() {
        assertTrue(TransitionGate.fastTailStaggerMs < TransitionGate.standardTailStaggerMs)
    }

    @Test
    fun enterIdleCommitDelayMs_fastPathOnlyShortensTail() {
        val standard = TransitionGate.enterIdleCommitDelayMs(fastPath = false)
        val fast = TransitionGate.enterIdleCommitDelayMs(fastPath = true)
        assertTrue(fast < standard)
        assertEquals(
            TransitionGate.heavyContentDelayMs + TransitionGate.fastTailStaggerMs,
            fast,
        )
        assertEquals(
            TransitionGate.heavyContentDelayMs + TransitionGate.standardTailStaggerMs,
            standard,
        )
    }

    @Test
    fun heavyUiMountDeferFrames_isPositive() {
        assertTrue(TransitionGate.heavyUiMountDeferFrames >= 1)
    }

    @Test
    fun firstMediaDecodeDeferMs_inFiftyToHundredRange() {
        assertTrue(TransitionGate.firstMediaDecodeDeferMs in 50L..100L)
    }
}
