package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.core.diagnostics.DiagnosticDomain
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticEvent
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticSink
import com.xmankevin.lightspot.data.podcast.InMemoryPodcastPlaybackPositionBackend
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackPositionStore
import com.xmankevin.lightspot.data.podcast.PodcastPositionMigration
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastPositionMigrationStepTest {

    @Test
    fun noEntryOrZeroProgress_copiesNothing() = runBlocking {
        val store = PodcastPlaybackPositionStore(InMemoryPodcastPlaybackPositionBackend())
        val sink = RecordingSink()
        val step = PodcastPositionMigrationStep.fromStores(
            loadLegacyById = { mapOf("a" to 0L, "" to 9_000L) },
            positionStore = store,
            diagnostics = sink,
        )
        val ctx = ctx()
        assertFalse(step.inspect(ctx).requiresWork)
        step.execute(ctx, checkpoint = null, reporter = { })
        assertEquals(0L, store.positionMsOrZero("a"))
        assertTrue(sink.events.any { it.event == PodcastPositionMigration.EVENT_NOOP })
    }

    @Test
    fun legacyOnly_copiesIntoStore() = runBlocking {
        val store = PodcastPlaybackPositionStore(InMemoryPodcastPlaybackPositionBackend())
        val sink = RecordingSink()
        val step = PodcastPositionMigrationStep.fromStores(
            loadLegacyById = { mapOf("p1" to 12_000L) },
            positionStore = store,
            diagnostics = sink,
        )
        val ctx = ctx()
        assertTrue(step.inspect(ctx).requiresWork)
        assertEquals(1, step.inspect(ctx).estimatedUnits)
        step.execute(ctx, checkpoint = null, reporter = { })
        assertEquals(12_000L, store.positionMsOrZero("p1"))
        assertTrue(sink.events.any { it.event == PodcastPositionMigration.EVENT_COPIED })
        assertTrue(sink.events.any { it.domain == DiagnosticDomain.MIGRATION })
    }

    @Test
    fun bothHaveValues_keepsPositionStore() = runBlocking {
        val store = PodcastPlaybackPositionStore(InMemoryPodcastPlaybackPositionBackend())
        store.upsert("p1", 3_000L, completed = false)
        val sink = RecordingSink()
        val step = PodcastPositionMigrationStep.fromStores(
            loadLegacyById = { mapOf("p1" to 99_000L) },
            positionStore = store,
            diagnostics = sink,
        )
        val ctx = ctx()
        assertFalse(step.inspect(ctx).requiresWork)
        step.execute(ctx, checkpoint = null, reporter = { })
        assertEquals(3_000L, store.positionMsOrZero("p1"))
        assertTrue(
            sink.events.isEmpty() ||
                sink.events.any { it.event == PodcastPositionMigration.EVENT_NOOP },
        )
    }

    @Test
    fun engineAndService_noLegacyFallback() {
        val engine = readMain("data/podcast/PodcastPlaybackEngine.kt")
        val service = readMain("service/PodcastPlaybackService.kt")
        assertFalse(engine.hasCode("legacyPositionMs"))
        assertFalse(service.hasCode("legacyPositionMs"))
        assertFalse(engine.hasCode("lastPlaybackPositionMs"))
        assertTrue(engine.hasCode("positionStore.positionMsOrZero"))
    }

    private fun ctx() = object : MigrationStepContext {
        override val originVersion = 14901
        override val targetVersion = 14902
        override val runId = "run-podcast-position"
        override fun hasWriterLease(runId: String) = true
    }

    private class RecordingSink : StructuredDiagnosticSink {
        val events = mutableListOf<StructuredDiagnosticEvent>()
        override fun emit(event: StructuredDiagnosticEvent) {
            events += event
        }
        override fun snapshot() = events.toList()
        override fun clear() {
            events.clear()
        }
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
