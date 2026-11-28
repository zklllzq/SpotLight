package com.xmankevin.lightspot.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class VolcPodcastVoicesTest {

    @Test
    fun voiceIdForGender_mapsFemaleAndMale() {
        assertEquals(VolcPodcastVoices.FEMALE_HOST, VolcPodcastVoices.voiceIdForGender("female"))
        assertEquals(VolcPodcastVoices.MALE_HOST, VolcPodcastVoices.voiceIdForGender("male"))
    }

    @Test
    fun dualSpeakerIds_respectsHostAndGuestGender() {
        val (host, guest) = VolcPodcastVoices.dualSpeakerIds("female", "male")
        assertEquals(VolcPodcastVoices.FEMALE_HOST, host)
        assertEquals(VolcPodcastVoices.MALE_HOST, guest)
    }
}
