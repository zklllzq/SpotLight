package com.xmankevin.lightspot.data.podcast

import androidx.media3.common.C

object PodcastPlaybackProgressPolicy {
    const val PlayerTimeUnset: Long = C.TIME_UNSET

    fun isPlayerTimeUnset(valueMs: Long): Boolean =
        valueMs == PlayerTimeUnset || valueMs < 0L

    /**
     * 当前条目的展示位置：暂停保留 lastKnown；player TIME_UNSET 不归零；非当前条目恒为 0。
     * seek 完成前 player 常报 0：若 lastKnown>0 则保留记忆位置，禁止把刚切上的曲闪成 0。
     */
    fun resolvePositionMs(
        playerPositionMs: Long,
        lastKnownPositionMs: Long,
        isEnded: Boolean,
        isCurrentItem: Boolean,
    ): Long {
        if (!isCurrentItem) return 0L
        if (isEnded) return 0L
        if (isPlayerTimeUnset(playerPositionMs)) {
            return lastKnownPositionMs.coerceAtLeast(0L)
        }
        if (playerPositionMs == 0L && lastKnownPositionMs > 0L) {
            return lastKnownPositionMs
        }
        return playerPositionMs.coerceAtLeast(0L)
    }

    /**
     * player 时长 TIME_UNSET 时回退条目已知时长，并标记 unknown。
     */
    fun resolveDurationMs(
        playerDurationMs: Long,
        fallbackDurationMs: Long,
    ): Pair<Long, Boolean> {
        if (isPlayerTimeUnset(playerDurationMs) || playerDurationMs <= 0L) {
            return fallbackDurationMs.coerceAtLeast(0L) to true
        }
        return playerDurationMs to false
    }

    /**
     * 切到新条目时旧 progress 不得短暂以 0 公开；调用方应一次提交新 id + 新 position。
     */
    fun nextProgressAfterSwitch(
        newPodcastId: String,
        startPositionMs: Long,
        durationMs: Long,
        durationUnknown: Boolean,
        nextRevision: Long,
    ): PodcastCurrentProgressState =
        PodcastCurrentProgressState(
            podcastId = newPodcastId,
            positionMs = startPositionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            durationUnknown = durationUnknown,
            revision = nextRevision,
        )
}
