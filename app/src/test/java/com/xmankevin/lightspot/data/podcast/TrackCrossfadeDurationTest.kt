package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackCrossfadeDurationTest {

    @Test
    fun readTrackCrossfadeDurationMs_afterMigrationUsesStoredWholeSeconds() {
        assertEquals(3000, PodcastSettingsDataStore.readTrackCrossfadeDurationMs(3000))
        assertEquals(12000, PodcastSettingsDataStore.readTrackCrossfadeDurationMs(12000))
        assertEquals(3000, PodcastSettingsDataStore.readTrackCrossfadeDurationMs(null))
    }

    @Test
    fun normalizeTrackCrossfadeDurationMs_clampsToWholeSecondsInAppleMusicRange() {
        assertEquals(1000, PodcastSettingsDataStore.normalizeTrackCrossfadeDurationMs(750))
        assertEquals(3000, PodcastSettingsDataStore.normalizeTrackCrossfadeDurationMs(2800))
        assertEquals(12000, PodcastSettingsDataStore.normalizeTrackCrossfadeDurationMs(15000))
        assertEquals(1000, PodcastSettingsDataStore.normalizeTrackCrossfadeDurationMs(400))
    }

    @Test
    fun trackFadeInDurationMs_defaultThreeSecondCrossfade() {
        val fadeIn = trackFadeInDurationMs(PodcastSettingsDataStore.DEFAULT_TRACK_CROSSFADE_DURATION_MS)
        assertEquals(2040, fadeIn)
    }

    @Test
    fun trackFadeInDurationMs_scalesWithSetting() {
        assertEquals(680, trackFadeInDurationMs(1000))
        assertEquals(8160, trackFadeInDurationMs(12000))
    }
}
