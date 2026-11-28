package com.xmankevin.lightspot.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedDiagnosticLogTest {

    @Test
    fun eventsRetainRunIdAndScrollOldest() {
        val log = BoundedDiagnosticLog(capacity = 3, clock = { 1L })
        log.emit(StructuredDiagnosticEvent(0L, DiagnosticDomain.MIGRATION, "a", runId = "r1"))
        log.emit(StructuredDiagnosticEvent(0L, DiagnosticDomain.MIGRATION, "b", runId = "r1", stepId = "s1"))
        log.emit(StructuredDiagnosticEvent(0L, DiagnosticDomain.PLAYBACK, "c", transitionId = "t1", mediaIdDigest = DiagnosticRedaction.mediaIdDigest("https://secret/id")))
        log.emit(StructuredDiagnosticEvent(0L, DiagnosticDomain.MIGRATION, "d", runId = "r1"))
        val snap = log.snapshot()
        assertEquals(3, snap.size)
        assertEquals("b", snap.first().event)
        assertEquals("r1", snap.first().runId)
        assertEquals("d", snap.last().event)
        snap.forEach { DiagnosticRedaction.assertNoUserContent(it) }
        assertTrue(snap[1].mediaIdDigest != "https://secret/id")
    }

    @Test
    fun emitFailureDoesNotThrow() {
        val log = BoundedDiagnosticLog(capacity = 2)
        repeat(8) { index ->
            log.emit(
                StructuredDiagnosticEvent(
                    timestampMs = 0L,
                    domain = DiagnosticDomain.PLAYBACK,
                    event = "command_enqueued",
                    commandId = "c$index",
                    transitionId = "t$index",
                    mediaIdDigest = DiagnosticRedaction.mediaIdDigest("media-$index"),
                ),
            )
        }
        assertEquals(2, log.snapshot().size)
    }
}
