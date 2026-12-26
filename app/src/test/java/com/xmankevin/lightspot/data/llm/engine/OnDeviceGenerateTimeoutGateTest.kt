package com.xmankevin.lightspot.data.llm.engine

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnDeviceGenerateTimeoutGateTest {

    @Test
    fun finishBeforeTimeout_isNotTimedOut_evenAfterCancelSettles() = runTest {
        var fired = 0
        val gate = OnDeviceGenerateTimeoutGate(timeoutMs = 1_000L) { fired++ }
        gate.start(this)
        advanceTimeBy(100)
        runCurrent()
        assertFalse(gate.finishAndWasTimedOut())
        runCurrent()
        assertFalse(gate.finishAndWasTimedOut())
        assertEquals(0, fired)
    }

    @Test
    fun timerElapsed_reportsTimedOutAndInvokesCancel() = runTest {
        var fired = 0
        val gate = OnDeviceGenerateTimeoutGate(timeoutMs = 50L) { fired++ }
        gate.start(this)
        advanceTimeBy(50)
        runCurrent()
        assertEquals(1, fired)
        assertTrue(gate.finishAndWasTimedOut())
    }

    @Test
    fun cancelWithoutFinish_doesNotFireTimeout() = runTest {
        var fired = 0
        val gate = OnDeviceGenerateTimeoutGate(timeoutMs = 1_000L) { fired++ }
        gate.start(this)
        gate.cancel()
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(0, fired)
        assertFalse(gate.finishAndWasTimedOut())
    }
}
