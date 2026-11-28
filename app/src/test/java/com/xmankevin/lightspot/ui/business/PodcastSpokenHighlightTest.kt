package com.xmankevin.lightspot.ui.business

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PodcastSpokenHighlightTest {
    @Test
    fun withoutCharTimesKeepsWholeLine() {
        assertNull(podcastSpokenCharCount(null, 1_200L))
        assertNull(podcastSpokenCharCount(emptyList(), 1_200L))
    }

    @Test
    fun spokenCharsFollowAudioPosition() {
        val ends = listOf(400L, 800L, 1_200L)
        assertEquals(1, podcastSpokenCharCount(ends, 400L))
        assertEquals(2, podcastSpokenCharCount(ends, 900L))
        assertEquals(3, podcastSpokenCharCount(ends, 1_200L))
    }
}
