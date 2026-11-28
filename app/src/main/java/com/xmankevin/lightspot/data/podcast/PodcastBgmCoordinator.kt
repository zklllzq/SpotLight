package com.xmankevin.lightspot.data.podcast

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.podcast.PodcastIntroBed
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable

/**
 * 动态 BGM：无独立焦点、无通知；失败隔离，不打断主音轨。
 */
@UnstableApi
class PodcastBgmCoordinator(
    context: Context,
) {
    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus */ false,
        )
        .build()
        .apply {
            repeatMode = Player.REPEAT_MODE_ALL
            pauseAtEndOfMediaItems = false
            skipSilenceEnabled = false
            volume = 0f
            playWhenReady = false
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setAudioOffloadPreferences(
                    AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                        .build(),
                )
                .build()
        }
    private val packageName = context.packageName
    private val resourcesAvailable = AtomicReference(true)
    private val committedPercent = AtomicInteger(15)
    private val previewPercent = AtomicInteger(-1)
    private val previewOwner = AtomicReference<String?>(null)
    private val previewRevision = AtomicLong(0L)
    private val clock = AtomicReference(PodcastBgmClockPolicy.idle())
    private val loadedType = AtomicReference<PodcastType?>(null)
    private val boundEntryId = AtomicReference<String?>(null)
    private val sessionActive = AtomicBoolean(false)

    fun setCommittedPercent(percent: Int) {
        committedPercent.set(percent.coerceIn(0, 30))
    }

    fun applyPreview(owner: String, revision: Long, percent: Int): Boolean = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastBgmCoordinator.applyPreview") {
        val currentRev = previewRevision.get()
        if (!PodcastBgmPreviewGate.shouldAccept(previewOwner.get(), currentRev, owner, revision)) {
            return false
        }
        if (previewOwner.get() != owner) {
            previewOwner.set(owner)
        }
        previewRevision.set(revision)
        previewPercent.set(percent.coerceIn(0, 30))
        return true
    }

    fun invalidatePreviewOwner(owner: String) {
        if (previewOwner.compareAndSet(owner, null)) {
            previewPercent.set(-1)
        }
    }

    fun effectivePercent(): Int {
        val preview = previewPercent.get()
        return if (preview >= 0) preview else committedPercent.get()
    }

    fun onMainUpdate(
        entry: PodcastEntry?,
        mainPlaying: Boolean,
        mainPositionMs: Long,
        mainVolume: Float,
        seekSnap: Boolean,
        nowElapsedMs: Long,
        mainDurationMs: Long = 0L,
    ) {
        val eligible = entry != null && PodcastAudioOriginPolicy.isDynamicBgmEligible(entry)
        val type = entry?.type
        val entryId = entry?.id
        val narration = entry?.narrationStartMs ?: 0L
        if (!eligible || type == null || entryId == null) {
            silence()
            clock.set(PodcastBgmClockPolicy.idle())
            boundEntryId.set(null)
            sessionActive.set(false)
            return
        }
        if (boundEntryId.getAndSet(entryId) != entryId) {
            sessionActive.set(false)
        }
        ensureMedia(type)
        if (!resourcesAvailable.get()) {
            silence()
            clock.set(PodcastBgmClockPolicy.idle())
            sessionActive.set(false)
            return
        }
        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val startMs = PodcastBgmTimelinePolicy.bgmStartMs(narration)
        val inIntro = mainPositionMs < startMs
        val (nextClock, wallElapsed) = PodcastBgmClockPolicy.step(
            clock = clock.get(),
            mainPlaying = mainPlaying,
            inNarration = !inIntro,
            seekSnap = seekSnap,
            nowElapsedMs = nowElapsedMs,
            mainNarrationElapsedMs = (mainPositionMs - startMs).coerceAtLeast(0L),
        )
        clock.set(nextClock)
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = mainPlaying,
            mainPositionMs = mainPositionMs,
            narrationStartMs = narration,
            bgmDurationMs = duration,
            wallElapsedInNarrationMs = wallElapsed,
            seekSnap = seekSnap,
            mainVolume = mainVolume,
            ratioPercent = effectivePercent(),
            bgmResourceAvailable = resourcesAvailable.get(),
            mainDurationMs = mainDurationMs,
        )
        runCatchingCancellable {
            player.volume = snap.volume
            val seek = PodcastBgmTransportPolicy.shouldSeekToLoopPosition(
                playBgm = snap.playBgm,
                snapPosition = snap.snapPosition,
                sessionActive = sessionActive.get(),
            )
            if (seek) {
                player.seekTo(0, snap.bgmPositionMs)
            }
            if (snap.playBgm) {
                sessionActive.set(true)
                player.play()
            } else {
                if (PodcastBgmTransportPolicy.shouldReleaseSession(snap.playBgm, inIntro)) {
                    sessionActive.set(false)
                    player.seekTo(0, 0L)
                }
                player.pause()
            }
        }.onFailure {
            resourcesAvailable.set(false)
            sessionActive.set(false)
            silence()
        }
    }

    fun stop(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastBgmCoordinator.stop") {
        silence()
        clock.set(PodcastBgmClockPolicy.idle())
        boundEntryId.set(null)
        sessionActive.set(false)
        loadedType.set(null)
    }

    fun release() {
        stop()
        player.release()
    }

    private fun ensureMedia(type: PodcastType) {
        if (loadedType.get() == type && player.mediaItemCount > 0) return
        val uri = Uri.parse("android.resource://$packageName/${PodcastIntroBed.bgmRawResIdFor(type)}")
        val item = MediaItem.fromUri(uri)
        runCatchingCancellable {
            player.setMediaItems(listOf(item, item))
            player.prepare()
            loadedType.set(type)
            sessionActive.set(false)
            resourcesAvailable.set(true)
        }.onFailure {
            resourcesAvailable.set(false)
        }
    }

    private fun silence() {
        runCatching {
            player.pause()
            player.volume = 0f
        }
    }
}
