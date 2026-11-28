package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.business.resolvePodcastPrimaryTransportVisual
import com.xmankevin.lightspot.ui.business.shouldAdvanceAutoContinueOnPrimaryTap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PodcastAutoContinueStopTest {

    @Test
    fun resolvePodcastPrimaryTransportVisual_countdownUsesStopAndErrorContainer() {
        val visual = resolvePodcastPrimaryTransportVisual(
            com.xmankevin.lightspot.data.podcast.PlaybackState(
                currentPodcastId = "p1",
                isPlaying = false,
                autoContinueCountdownSec = 3,
            ),
        )
        assertEquals("停止自动续播", visual.contentDescription)
        assertEquals(true, visual.useErrorContainer)
        assertFalse(visual.pulseWhileCountdown)
    }

    @Test
    fun shouldAdvanceAutoContinueOnPrimaryTap_isFalseDuringCountdown() {
        assertFalse(
            shouldAdvanceAutoContinueOnPrimaryTap(
                currentPodcastId = "p1",
                entryId = "p1",
                autoContinueCountdownSec = 2,
            ),
        )
    }
}
