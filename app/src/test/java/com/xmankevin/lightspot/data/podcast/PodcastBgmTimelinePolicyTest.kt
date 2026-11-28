package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastBgmTimelinePolicyTest {

    @Test
    fun endFadeGain_isFullUntilWindowThenEqualPowerOut() {
        assertEquals(1f, PodcastBgmTimelinePolicy.endFadeGain(1_000L), 0.0001f)
        assertEquals(1f, PodcastBgmTimelinePolicy.endFadeGain(2_000L), 0.0001f)
        assertEquals(0f, PodcastBgmTimelinePolicy.endFadeGain(0L), 0.0001f)
        assertEquals(
            PodcastIntroNarrationCrossfade.fadeOutGain(500L, 1_000L),
            PodcastBgmTimelinePolicy.endFadeGain(500L),
            0.0001f,
        )
    }

    @Test
    fun bgmStartsOneSecondBeforeNarration() {
        assertEquals(3_000L, PodcastBgmTimelinePolicy.bgmStartMs(4_000L))
        assertEquals(0L, PodcastBgmTimelinePolicy.bgmStartMs(400L))
    }

    @Test
    fun intro_hasNoBgm() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 1_000L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 0L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
        )
        assertFalse(snap.playBgm)
    }

    @Test
    fun windowStart_fadesBgmInFromSilence() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 3_000L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 0L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
        )
        assertTrue(snap.playBgm)
        assertEquals(0f, snap.volume, 0.001f)
    }

    @Test
    fun narrationStart_fadeInComplete() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 4_000L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 1_000L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
        )
        assertTrue(snap.playBgm)
        assertEquals(0.15f, snap.volume, 0.001f)
    }

    @Test
    fun narration_usesWallClockModulo() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 12_000L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 10_000L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
        )
        assertTrue(snap.playBgm)
        assertEquals(2_000L, snap.bgmPositionMs)
        assertFalse(snap.snapPosition)
        assertEquals(0.15f, snap.volume, 0.001f)
    }

    @Test
    fun seek_snapsToMainPositionModulo() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 20_000L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 99_000L,
            seekSnap = true,
            mainVolume = 1f,
            ratioPercent = 30,
            bgmResourceAvailable = true,
        )
        assertTrue(snap.snapPosition)
        assertEquals(1_000L, snap.bgmPositionMs)
        assertEquals(0.30f, snap.volume, 0.001f)
    }

    @Test
    fun seekBackToIntro_stopsBgm() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 500L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 8_000L,
            seekSnap = true,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
        )
        assertFalse(snap.playBgm)
        assertTrue(snap.snapPosition)
    }

    @Test
    fun pause_doesNotPlay() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = false,
            mainPositionMs = 10_000L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 6_000L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
        )
        assertFalse(snap.playBgm)
    }

    @Test
    fun volumeFollowsMainTimesRatio_noLimiter() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 8_000L,
            narrationStartMs = 0L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 2_500L,
            seekSnap = false,
            mainVolume = 0.5f,
            ratioPercent = 20,
            bgmResourceAvailable = true,
        )
        assertEquals(0.10f, snap.volume, 0.001f)
    }

    @Test
    fun midFadeIn_usesEqualPower() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 3_500L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 500L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
        )
        val expected = 0.15f * PodcastIntroNarrationCrossfade.fadeInGain(500L, 1_000L)
        assertTrue(snap.playBgm)
        assertEquals(expected, snap.volume, 0.001f)
    }

    @Test
    fun nearEnd_fadesBgmOut() {
        val remaining = 500L
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 9_500L,
            narrationStartMs = 0L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 9_500L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
            mainDurationMs = 10_000L,
        )
        val expected = 0.15f * PodcastBgmTimelinePolicy.endFadeGain(remaining)
        assertTrue(snap.playBgm)
        assertEquals(expected, snap.volume, 0.001f)
    }

    @Test
    fun unknownBgmDuration_stillPlaysWithoutModulo() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 5_000L,
            narrationStartMs = 0L,
            bgmDurationMs = 0L,
            wallElapsedInNarrationMs = 5_000L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
        )
        assertTrue(snap.playBgm)
        assertEquals(0L, snap.bgmPositionMs)
        assertEquals(0.15f, snap.volume, 0.001f)
    }

    @Test
    fun ended_stopsBgm() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 10_000L,
            narrationStartMs = 0L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 10_000L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = true,
            mainDurationMs = 10_000L,
        )
        assertFalse(snap.playBgm)
        assertEquals(0f, snap.volume, 0.0f)
    }
}
