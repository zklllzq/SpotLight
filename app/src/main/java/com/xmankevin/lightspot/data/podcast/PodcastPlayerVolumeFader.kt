package com.xmankevin.lightspot.data.podcast

import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 主播放器音量渐变：smoothstep 分步淡入/淡出，以及换曲两侧的交叉淡化
 * （手动切曲时不等淡出、先 duck 再切；淡出 / 淡入时长由 [trackFadeOutDurationMs] / [trackFadeInDurationMs] 决定）。
 */
internal class PodcastPlayerVolumeFader(
    private val player: Player,
    private val scope: CoroutineScope,
) {
    private val suppressVolumeFade = AtomicBoolean(false)

    suspend fun fadeVolumeTo(target: Float, durationMs: Int) {
        val to = target.coerceIn(0f, 1f)
        if (durationMs <= 0) {
            player.volume = to
            return
        }
        val from = player.volume
        val steps = (durationMs / 16).coerceIn(6, 48)
        repeat(steps) { i ->
            val linear = (i + 1) / steps.toFloat()
            val eased = linear * linear * (3f - 2f * linear)
            player.volume = (from + (to - from) * eased).coerceIn(0f, 1f)
            delay(16)
        }
        player.volume = to
    }

    suspend fun crossfadeAround(
        totalMs: Int,
        switchWithoutWaitingFadeOut: Boolean,
        mid: suspend () -> Unit,
    ) {
        suppressVolumeFade.set(true)
        try {
            val restore = player.volume.coerceIn(0.01f, 1f)
            val fadeOutMs = trackFadeOutDurationMs(totalMs)
            val fadeInMs = trackFadeInDurationMs(totalMs)
            if (switchWithoutWaitingFadeOut) {
                val duckMs = fadeOutMs.coerceAtMost(ManualSkipDuckMs)
                val duckJob = scope.launch { runCatching { fadeVolumeTo(0f, duckMs) } }
                mid()
                duckJob.cancel()
                player.volume = 0f
                delay(36)
                fadeVolumeTo(restore, fadeInMs)
            } else {
                fadeVolumeTo(0f, fadeOutMs)
                mid()
                player.volume = 0f
                delay(36)
                fadeVolumeTo(restore, fadeInMs)
            }
        } finally {
            withContext(NonCancellable) {
                // 淡出做到一半被取消时，音量会停在 0，界面仍显示在播。
                if (player.volume < 0.2f && player.playWhenReady) player.volume = 1f
                delay(120)
                suppressVolumeFade.set(false)
            }
        }
    }

    private companion object {
        const val ManualSkipDuckMs = 140
    }
}
