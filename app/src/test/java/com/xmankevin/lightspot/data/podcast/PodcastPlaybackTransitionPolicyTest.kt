package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastPlaybackTransitionPolicyTest {

    @Test
    fun memoryOn_savesOutgoingAndResumesWithLeadIn() {
        val saved = PodcastPlaybackTransitionPolicy.outgoingPositionToPersist(
            memoryEnabled = true,
            positionMs = 20_000L,
            completed = false,
        )
        assertEquals(20_000L, saved)
        val start = PodcastPlaybackTransitionPolicy.incomingStartPositionMs(
            memoryEnabled = true,
            storedPositionMs = 20_000L,
        )
        assertEquals(17_000L, start)
    }

    @Test
    fun memoryOn_completed_writesZero() {
        assertEquals(
            0L,
            PodcastPlaybackTransitionPolicy.outgoingPositionToPersist(
                memoryEnabled = true,
                positionMs = 90_000L,
                completed = true,
            ),
        )
    }

    @Test
    fun memoryOff_zeroWrites_andIncomingStartsAtZero() {
        assertNull(
            PodcastPlaybackTransitionPolicy.outgoingPositionToPersist(
                memoryEnabled = false,
                positionMs = 12_000L,
                completed = false,
            ),
        )
        assertNull(
            PodcastPlaybackTransitionPolicy.outgoingPositionToPersist(
                memoryEnabled = false,
                positionMs = 12_000L,
                completed = true,
            ),
        )
        assertEquals(
            0L,
            PodcastPlaybackTransitionPolicy.incomingStartPositionMs(
                memoryEnabled = false,
                storedPositionMs = 40_000L,
            ),
        )
    }

    @Test
    fun staleCallback_isRejected() {
        assertTrue(PodcastPlaybackTransitionPolicy.shouldApplyCallback(3L, 3L))
        assertEquals(false, PodcastPlaybackTransitionPolicy.shouldApplyCallback(2L, 3L))
        val engine = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/podcast/PodcastPlaybackEngine.kt")
            .let { if (it.isFile) it else java.io.File("../app/src/main/java/com/xmankevin/lightspot/data/podcast/PodcastPlaybackEngine.kt") }
            .readCode()
        assertTrue(engine.hasText("late_transition_rejected"))
        assertTrue(engine.hasCode("emitLateTransitionRejected"))
        assertFalse(engine.hasCode("translatedBody"))
        assertFalse(engine.hasCode("subtitle"))
    }

    @Test
    fun systemNext_publishesResumeNotZero() {
        val progress = PodcastPlaybackTransitionPolicy.publicProgressForIncoming(
            toPodcastId = "next",
            resumePositionMs = 8_000L,
            durationMs = 60_000L,
            durationUnknown = false,
            revision = 9L,
        )
        assertEquals("next", progress.podcastId)
        assertEquals(8_000L, progress.positionMs)
    }

    @Test
    fun listenerSnapshot_suppressedUntilIncomingSwitchCommits() {
        assertFalse(PodcastPlaybackTransitionPolicy.shouldPublishPlayerSnapshot(incomingSwitchUncommitted = true))
        assertTrue(PodcastPlaybackTransitionPolicy.shouldPublishPlayerSnapshot(incomingSwitchUncommitted = false))
    }
}
