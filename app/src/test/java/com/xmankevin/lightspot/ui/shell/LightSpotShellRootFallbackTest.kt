package com.xmankevin.lightspot.ui.shell

import com.xmankevin.lightspot.core.diagnostics.DiagnosticDomain
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticEvent
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticSink
import com.xmankevin.lightspot.ui.unified.UiPerformanceGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSpotShellRootFallbackTest {

    @Test
    fun liveSnapshot_isNotFallback() {
        val live = LightSpotShellSnapshot(
            articleMedia = LightSpotShellDependencies.fallbackSnapshot().articleMedia,
            hdrCapable = true,
            hdrDisplayEnabled = kotlinx.coroutines.flow.flowOf(true),
            setSecondaryUiVisible = {},
            uiPerformanceGate = UiPerformanceGate { },
            podcastPlayback = com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator.fallback(),
            fallback = false,
        )
        val resolved = LightSpotShellDependencies.resolveLocals(
            debug = true,
            diagnostics = RecordingSink(),
            live = { live },
        )
        assertFalse(resolved.fallback)
        assertTrue(resolved.hdrCapable)
    }

    @Test(expected = IllegalStateException::class)
    fun debug_rethrowsLiveFailure() {
        LightSpotShellDependencies.resolveLocals(
            debug = true,
            diagnostics = RecordingSink(),
            live = { error("boom") },
        )
    }

    @Test
    fun release_fallsBackAndEmitsDiLocalFallbackOnce() {
        val sink = RecordingSink()
        val resolved = LightSpotShellDependencies.resolveLocals(
            debug = false,
            diagnostics = sink,
            live = { error("boom") },
        )
        assertTrue(resolved.fallback)
        assertFalse(resolved.hdrCapable)
        assertFalse(resolved.articleMedia.existsSync("https://a/b.jpg"))
        assertEquals(1, sink.events.count { it.event == DiLocalFallbackEvent })
        assertEquals(DiagnosticDomain.DI, sink.events.single().domain)
    }

    private class RecordingSink : StructuredDiagnosticSink {
        val events = mutableListOf<StructuredDiagnosticEvent>()
        override fun emit(event: StructuredDiagnosticEvent) {
            events += event
        }
        override fun snapshot() = events.toList()
        override fun clear() = events.clear()
    }
}
