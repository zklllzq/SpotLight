package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastBgmTransportPolicyTest {

    @Test
    fun loopWrap_doesNotSeekWhenSessionActive() {
        assertFalse(
            PodcastBgmTransportPolicy.shouldSeekToLoopPosition(
                playBgm = true,
                snapPosition = false,
                sessionActive = true,
            ),
        )
    }

    @Test
    fun enteringWindow_seeksOnce() {
        assertTrue(
            PodcastBgmTransportPolicy.shouldSeekToLoopPosition(
                playBgm = true,
                snapPosition = false,
                sessionActive = false,
            ),
        )
    }

    @Test
    fun userSeek_snaps() {
        assertTrue(
            PodcastBgmTransportPolicy.shouldSeekToLoopPosition(
                playBgm = true,
                snapPosition = true,
                sessionActive = true,
            ),
        )
    }

    @Test
    fun intro_releasesSession_pauseInNarrationDoesNot() {
        assertTrue(PodcastBgmTransportPolicy.shouldReleaseSession(playBgm = false, inIntro = true))
        assertFalse(PodcastBgmTransportPolicy.shouldReleaseSession(playBgm = false, inIntro = false))
        assertFalse(PodcastBgmTransportPolicy.shouldReleaseSession(playBgm = true, inIntro = true))
    }
}
