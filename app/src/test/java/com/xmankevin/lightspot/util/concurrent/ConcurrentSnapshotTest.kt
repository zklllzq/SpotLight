package com.xmankevin.lightspot.util.concurrent

import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskStateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ConcurrentSnapshotTest {

    @Test
    fun snapshotConcurrentSet_sizeOneRace_doesNotThrow() {
        val set = ConcurrentHashMap.newKeySet<String>()
        val errors = raceOnFourThreads { toggle ->
            if (toggle) {
                set.add("only")
                set.remove("only")
            } else {
                snapshotConcurrentSet(set)
            }
        }
        assertEquals(0, errors)
    }

    @Test
    fun snapshotActiveTaskIds_sizeOneRace_doesNotThrow() {
        val manager = InferenceTaskStateManager()
        val errors = raceOnFourThreads { toggle ->
            if (toggle) {
                manager.addActiveTaskId("only")
                manager.removeActiveTaskId("only")
            } else {
                manager.snapshotActiveTaskIds()
            }
        }
        assertEquals(0, errors)
    }

    @Test
    fun snapshotConcurrentMap_sizeOneRace_doesNotThrow() {
        val map = ConcurrentHashMap<String, Int>()
        val errors = raceOnFourThreads { toggle ->
            if (toggle) {
                map["only"] = 1
                map.remove("only")
            } else {
                snapshotConcurrentMap(map)
                snapshotConcurrentKeys(map)
                snapshotConcurrentValues(map)
            }
        }
        assertEquals(0, errors)
    }

    private fun raceOnFourThreads(body: (toggle: Boolean) -> Unit): Int {
        val errors = AtomicInteger(0)
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(4)
        repeat(4) { worker ->
            pool.execute {
                start.await()
                repeat(12_000) {
                    try {
                        body(worker % 2 == 0)
                    } catch (_: NoSuchElementException) {
                        errors.incrementAndGet()
                    }
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        return errors.get()
    }
}
