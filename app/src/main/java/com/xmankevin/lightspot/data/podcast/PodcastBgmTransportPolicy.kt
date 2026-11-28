package com.xmankevin.lightspot.data.podcast

/**
 * BGM 独立播放器只在切歌/进窗时 seek；循环交接禁止因 position==0 再 seek（会概率性卡 1–2 秒）。
 */
object PodcastBgmTransportPolicy {
    fun shouldSeekToLoopPosition(
        playBgm: Boolean,
        snapPosition: Boolean,
        sessionActive: Boolean,
    ): Boolean {
        if (!playBgm) return false
        if (snapPosition) return true
        return !sessionActive
    }

    fun shouldReleaseSession(
        playBgm: Boolean,
        inIntro: Boolean,
    ): Boolean = !playBgm && inIntro
}
