package com.xmankevin.lightspot.data.podcast

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastPlaybackPositionStoreTest {

    @Test
    fun checkpointConstant_isFifteenSeconds() {
        assertEquals(15_000L, PodcastPlaybackTiming.PlaybackPositionCheckpointIntervalMs)
        assertEquals(400L, PodcastPlaybackTiming.POSITION_TICK_INTERVAL_MS)
    }

    @Test
    fun upsertAndDelete_arePerIdSerial() = runBlocking {
        val store = PodcastPlaybackPositionStore(InMemoryPodcastPlaybackPositionBackend())
        store.upsert("a", 1_000L, completed = false)
        store.upsert("b", 2_000L, completed = false)
        val jobs = listOf(
            async { store.upsert("a", 3_000L, completed = false) },
            async { store.delete("a") },
            async { store.upsert("a", 4_000L, completed = false) },
        )
        jobs.awaitAll()
        val remaining = store.get("a")
        if (remaining != null) {
            assertTrue(remaining.positionMs == 3_000L || remaining.positionMs == 4_000L)
        }
        assertEquals(2_000L, store.get("b")?.positionMs)
    }

    @Test
    fun completed_clearsPosition() = runBlocking {
        val store = PodcastPlaybackPositionStore(InMemoryPodcastPlaybackPositionBackend())
        store.upsert("a", 9_000L, completed = true)
        assertEquals(0L, store.get("a")?.positionMs)
        assertTrue(store.get("a")?.completed == true)
        assertEquals(0L, store.positionMsOrZero("a"))
    }

    @Test
    fun deleteMissing_isNoOp() = runBlocking {
        val store = PodcastPlaybackPositionStore(InMemoryPodcastPlaybackPositionBackend())
        store.delete("missing")
        assertNull(store.get("missing"))
    }
}
