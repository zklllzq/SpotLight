package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class PodcastBgmSettingsTest {

    @Test
    fun clamp_missingUsesDefaultFifteen() {
        assertEquals(15, PodcastSettingsDataStore.clampBgmVolumePercent(null))
    }

    @Test
    fun clamp_bounds() {
        assertEquals(0, PodcastSettingsDataStore.clampBgmVolumePercent(-4))
        assertEquals(30, PodcastSettingsDataStore.clampBgmVolumePercent(99))
        assertEquals(15, PodcastSettingsDataStore.clampBgmVolumePercent(15))
    }
}
