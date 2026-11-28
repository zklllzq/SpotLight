package com.xmankevin.lightspot.data.podcast

data class PodcastBgmTimelineSnapshot(
    val playBgm: Boolean,
    val bgmPositionMs: Long,
    val snapPosition: Boolean,
    val volume: Float,
)

object PodcastBgmTimelinePolicy {
    const val FADE_MS = 1_000L

    fun bgmStartMs(narrationStartMs: Long, fadeMs: Long = FADE_MS): Long =
        (narrationStartMs - fadeMs).coerceAtLeast(0L)

    fun endFadeGain(remainingMs: Long, fadeMs: Long = FADE_MS): Float {
        if (fadeMs <= 0L) return 1f
        if (remainingMs >= fadeMs) return 1f
        if (remainingMs <= 0L) return 0f
        return PodcastIntroNarrationCrossfade.fadeOutGain(fadeMs - remainingMs, fadeMs)
    }

    fun resolve(
        eligible: Boolean,
        mainPlaying: Boolean,
        mainPositionMs: Long,
        narrationStartMs: Long,
        bgmDurationMs: Long,
        wallElapsedInNarrationMs: Long,
        seekSnap: Boolean,
        mainVolume: Float,
        ratioPercent: Int,
        bgmResourceAvailable: Boolean,
        mainDurationMs: Long = 0L,
        fadeMs: Long = FADE_MS,
    ): PodcastBgmTimelineSnapshot {
        if (!eligible || !bgmResourceAvailable) {
            return PodcastBgmTimelineSnapshot(playBgm = false, bgmPositionMs = 0L, snapPosition = false, volume = 0f)
        }
        val startMs = bgmStartMs(narrationStartMs, fadeMs)
        val inIntro = mainPositionMs < startMs
        if (inIntro || !mainPlaying) {
            return PodcastBgmTimelineSnapshot(
                playBgm = false,
                bgmPositionMs = 0L,
                snapPosition = seekSnap,
                volume = 0f,
            )
        }
        val remainingMs = if (mainDurationMs > 0L) {
            (mainDurationMs - mainPositionMs).coerceAtLeast(0L)
        } else {
            Long.MAX_VALUE
        }
        if (remainingMs <= 0L) {
            return PodcastBgmTimelineSnapshot(
                playBgm = false,
                bgmPositionMs = 0L,
                snapPosition = seekSnap,
                volume = 0f,
            )
        }
        val elapsed = if (seekSnap) {
            (mainPositionMs - startMs).coerceAtLeast(0L)
        } else {
            wallElapsedInNarrationMs.coerceAtLeast(0L)
        }
        val pos = if (bgmDurationMs > 0L) elapsed % bgmDurationMs else 0L
        val target = mainVolume.coerceIn(0f, 1f) * (ratioPercent.coerceIn(0, 30) / 100f)
        val volume = target *
            PodcastIntroNarrationCrossfade.fadeInGain(elapsed, fadeMs) *
            endFadeGain(remainingMs, fadeMs)
        return PodcastBgmTimelineSnapshot(
            playBgm = target > 0f,
            bgmPositionMs = pos,
            snapPosition = seekSnap,
            volume = volume,
        )
    }
}
