package com.xmankevin.lightspot.data.podcast

/**
 * BGM 循环用墙钟：播放时前进，暂停时冻结，避免暂停期间墙钟继续走导致恢复后跳拍。
 */
data class PodcastBgmClock(
    val wallStartElapsedMs: Long = -1L,
    val pausedElapsedMs: Long = -1L,
)

object PodcastBgmClockPolicy {
    fun idle(): PodcastBgmClock = PodcastBgmClock()

    fun step(
        clock: PodcastBgmClock,
        mainPlaying: Boolean,
        inNarration: Boolean,
        seekSnap: Boolean,
        nowElapsedMs: Long,
        mainNarrationElapsedMs: Long,
    ): Pair<PodcastBgmClock, Long> {
        if (!inNarration) {
            return idle() to 0L
        }
        if (!mainPlaying) {
            val frozen = when {
                seekSnap -> mainNarrationElapsedMs.coerceAtLeast(0L)
                clock.pausedElapsedMs >= 0L -> clock.pausedElapsedMs
                clock.wallStartElapsedMs >= 0L -> (nowElapsedMs - clock.wallStartElapsedMs).coerceAtLeast(0L)
                else -> 0L
            }
            return PodcastBgmClock(wallStartElapsedMs = -1L, pausedElapsedMs = frozen) to frozen
        }
        val resumeFrom = when {
            seekSnap -> mainNarrationElapsedMs.coerceAtLeast(0L)
            clock.pausedElapsedMs >= 0L -> clock.pausedElapsedMs
            clock.wallStartElapsedMs >= 0L -> (nowElapsedMs - clock.wallStartElapsedMs).coerceAtLeast(0L)
            else -> 0L
        }
        val next = PodcastBgmClock(
            wallStartElapsedMs = nowElapsedMs - resumeFrom,
            pausedElapsedMs = -1L,
        )
        return next to resumeFrom
    }
}
