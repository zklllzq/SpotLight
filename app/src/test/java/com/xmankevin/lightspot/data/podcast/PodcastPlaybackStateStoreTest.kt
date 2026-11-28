package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastPlaybackStateStoreTest {

    @Test
    fun startsIdle_beforeServiceBinds() {
        val store = PodcastPlaybackStateStore()
        assertTrue(store.isIdle)
        assertEquals(null, store.transport.value.currentPodcastId)
        assertEquals(null, store.currentProgress.value.podcastId)
    }

    @Test
    fun singleWriter_rejectsSecondEngine() {
        val store = PodcastPlaybackStateStore()
        store.bindEngine("engine-a")
        var failed = false
        try {
            store.bindEngine("engine-b")
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun restore_replacesIdleWithPlayerSnapshot() {
        val store = PodcastPlaybackStateStore()
        val writer = store.bindEngine("engine")
        writer.restoreFromPlayer(
            transport = PodcastPlaybackTransportState(currentPodcastId = "p1", isPlaying = true, durationMs = 10_000L),
            progress = PodcastCurrentProgressState(podcastId = "p1", positionMs = 1_200L, durationMs = 10_000L, revision = 1L),
        )
        assertFalse(store.isIdle)
        assertEquals("p1", store.transport.value.currentPodcastId)
        assertEquals(1_200L, store.currentProgress.value.positionMs)
    }

    @Test
    fun unbind_doesNotClearLastConfirmedState() {
        val store = PodcastPlaybackStateStore()
        val owner = "engine"
        val writer = store.bindEngine(owner)
        writer.publishTransport(PodcastPlaybackTransportState(currentPodcastId = "p1", isPlaying = false))
        writer.publishProgress(PodcastCurrentProgressState(podcastId = "p1", positionMs = 4_000L, revision = 2L))
        store.unbindEngine(owner)
        assertEquals("p1", store.transport.value.currentPodcastId)
        assertEquals(4_000L, store.currentProgress.value.positionMs)
    }

    @Test
    fun unbind_allowsTheNextEngineToBind() {
        val store = PodcastPlaybackStateStore()
        store.bindEngine("service-a")
        store.unbindEngine("service-a")
        store.bindEngine("service-b")
    }

    @Test
    fun tickProgress_onlyChangesCurrentProgress() {
        val store = PodcastPlaybackStateStore()
        val writer = store.bindEngine("engine")
        writer.publishTransport(PodcastPlaybackTransportState(currentPodcastId = "p1", isPlaying = true))
        writer.publishProgress(PodcastCurrentProgressState(podcastId = "p1", positionMs = 0L, revision = 1L))
        val transportBefore = store.transport.value
        writer.tickProgressIfChanged(400L, 10_000L, false)
        assertEquals(transportBefore, store.transport.value)
        assertEquals(400L, store.currentProgress.value.positionMs)
    }
}
