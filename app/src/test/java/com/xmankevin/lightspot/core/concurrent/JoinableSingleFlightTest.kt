package com.xmankevin.lightspot.core.concurrent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinableSingleFlightTest {

    @Test
    fun duplicateCall_joinsSameRun() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val executions = intArrayOf(0)
        val joins = intArrayOf(0)
        val flight = JoinableSingleFlight<Int>()
        val first = async {
            flight.joinOrRun(
                onJoin = { joins[0]++ },
            ) {
                executions[0]++
                gate.await()
                430
            }
        }
        yieldUntil { executions[0] == 1 }
        val second = async {
            flight.joinOrRun(
                onJoin = { joins[0]++ },
            ) {
                executions[0]++
                357
            }
        }
        yieldUntil { joins[0] == 1 }
        gate.complete(Unit)
        assertEquals(430, first.await())
        assertEquals(430, second.await())
        assertEquals(1, executions[0])
        assertEquals(1, joins[0])
    }

    @Test
    fun joiningCancel_doesNotCancelOwner() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val started = intArrayOf(0)
        val finished = intArrayOf(0)
        val flight = JoinableSingleFlight<Int>()
        val owner = async {
            flight.joinOrRun {
                started[0]++
                gate.await()
                finished[0]++
                1
            }
        }
        yieldUntil { started[0] == 1 }
        val joiner = launch {
            flight.joinOrRun { 2 }
        }
        yield()
        joiner.cancel()
        gate.complete(Unit)
        assertEquals(1, owner.await())
        assertEquals(1, finished[0])
    }

    @Test
    fun sequentialCalls_eachRunOnce() = runBlocking {
        val flight = JoinableSingleFlight<Int>()
        val first = flight.joinOrRun { 1 }
        val second = flight.joinOrRun { 2 }
        assertEquals(1, first)
        assertEquals(2, second)
    }

    private suspend fun yieldUntil(predicate: () -> Boolean) {
        repeat(50) {
            if (predicate()) return
            yield()
        }
        assertTrue("yieldUntil timed out", predicate())
    }
}
