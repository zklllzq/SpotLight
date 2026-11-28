package com.xmankevin.lightspot.data.article

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleCloseAnimationGateTest {

    @Test
    fun finishedRound_releasesAsFinished() = runTest {
        val gate = ArticleCloseAnimationGate()
        val round = gate.arm()
        gate.finish()
        assertTrue(gate.await(round, maxMs = 6_000L))
    }

    @Test
    fun unfinishedRound_givesUpAtTimeout() = runTest {
        val gate = ArticleCloseAnimationGate()
        val round = gate.arm()
        assertFalse(gate.await(round, maxMs = 6_000L))
        assertFalse(round.isCompleted)
    }

    @Test
    fun newRound_cancelsPreviousOne() {
        val gate = ArticleCloseAnimationGate()
        val first = gate.arm()
        val second = gate.arm()
        gate.finish()
        assertTrue(first.isCancelled)
        assertTrue(second.isCompleted && !second.isCancelled)
    }
}
