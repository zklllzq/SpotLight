package com.xmankevin.lightspot.data.podcast

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@OptIn(UnstableApi::class)
class PodcastPlaybackEngine(
    private val player: Player,
    private val store: PodcastPlaybackStateStore,
    private val writer: PodcastPlaybackStateStore.Writer,
    private val positionStore: PodcastPlaybackPositionStore,
    private val mediaFactory: PodcastMediaItemFactory,
    private val memoryEnabled: suspend () -> Boolean,
    private val autoContinueEnabled: suspend () -> Boolean,
    private val crossfadeDurationMs: suspend () -> Int,
    private val entryById: suspend (String) -> com.xmankevin.lightspot.data.prefs.PodcastEntry?,
    private val bgm: PodcastBgmCoordinator?,
    private val scope: CoroutineScope,
) {
    private val commands = Channel<PodcastPlaybackCommand>(Channel.UNLIMITED)
    private val transitionId = AtomicLong(0L)
    private val lastKnownPositionMs = AtomicLong(0L)
    private val fallbackDurationMs = AtomicLong(0L)
    @Volatile
    private var lastCheckpointAtElapsedMs: Long = 0L
    private var tickJob: Job? = null
    private var autoContinueJob: Job? = null
    private var lastAutoContinueHandledMediaIndex: Int = Int.MIN_VALUE
    private val autoContinueAdvancing = AtomicBoolean(false)
    private val volumeFader = PodcastPlayerVolumeFader(player, scope)
    /** Player 切曲尚未 publishAtomic：listener/tick 不得把 0ms 公开。 */
    private val incomingSwitchUncommitted = AtomicBoolean(false)
    private val actorStarted = AtomicBoolean(false)
    @Volatile
    private var currentEntry: com.xmankevin.lightspot.data.prefs.PodcastEntry? = null

    val listener: Player.Listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val callbackTransition = transitionId.get()
            if (rejectStaleListener(callbackTransition, "late_is_playing_changed")) return
            val wasPlaying = writerTransport().isPlaying
            publishFromPlayer()
            if (isPlaying) {
                startTicks()
            } else {
                stopTicks()
                syncBgm(seekSnap = false)
                scope.launch {
                    if (rejectStaleListener(callbackTransition, "late_is_playing_persist")) return@launch
                    persistImmediate(completed = false)
                }
                maybeHandlePlaybackEnded(wasPlaying)
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val callbackTransition = transitionId.get()
            if (rejectStaleListener(callbackTransition, "late_play_when_ready")) return
            val wasPlaying = writerTransport().isPlaying
            publishFromPlayer()
            if (!playWhenReady) {
                stopTicks()
                syncBgm(seekSnap = false)
                maybeHandlePlaybackEnded(
                    wasPlaying = wasPlaying,
                    playWhenReadyChangeReason = reason,
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val callbackTransition = transitionId.get()
            if (playbackState == Player.STATE_ENDED && !autoContinueAdvancing.get()) {
                scope.launch {
                    if (rejectStaleListener(callbackTransition, "late_player_ended")) return@launch
                    persistImmediate(completed = true)
                    lastKnownPositionMs.set(0L)
                }
            }
            if (rejectStaleListener(callbackTransition, "late_playback_state")) return
            publishFromPlayer(ended = playbackState == Player.STATE_ENDED)
            if (playbackState == Player.STATE_ENDED) {
                syncBgm(seekSnap = false)
                maybeHandlePlaybackEnded(wasPlaying = true)
            }
        }

        override fun onMediaItemTransition(
            mediaItem: androidx.media3.common.MediaItem?,
            reason: Int,
        ) {
            val callbackTransition = transitionId.get()
            if (rejectStaleListener(callbackTransition, "late_media_item_transition")) return
            publishFromPlayer()
        }
    }

    fun start(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastPlaybackEngine.start") {
        if (!actorStarted.compareAndSet(false, true)) return
        com.xmankevin.lightspot.core.diagnostics.AppStructuredDiagnostics.shared.emit(
            com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticEvent(
                timestampMs = 0L,
                domain = com.xmankevin.lightspot.core.diagnostics.DiagnosticDomain.PLAYBACK,
                event = "engine_started",
                transitionId = transitionId.incrementAndGet().toString(),
            ),
        )
        player.addListener(listener)
        if (player.mediaItemCount > 0) {
            publishFromPlayer()
            if (player.isPlaying) startTicks()
        }
        scope.launchPlaybackCommandLoop(commands) { handle(it) }
    }

    fun submit(command: PodcastPlaybackCommand) {
        commands.trySend(command)
    }

    /** Service 销毁：主线程只读出当前曲目并停计时，进度写入交给进程级 [processScope]，不阻塞主线程。 */
    fun persistOnDestroy(processScope: CoroutineScope): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastPlaybackEngine.persistOnDestroy") {
        val podcastId = player.currentMediaItem?.mediaId
        stopTicks()
        autoContinueJob?.cancel()
        processScope.launch { persistOutgoing(podcastId, completed = false) }
    }

    fun release(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastPlaybackEngine.release") {
        player.removeListener(listener)
        commands.close()
        stopTicks()
        autoContinueJob?.cancel()
    }

    private suspend fun handle(command: PodcastPlaybackCommand) {
        val currentTransition = transitionId.get()
        when (command) {
            is PodcastPlaybackCommand.Play -> play(command.payload)
            is PodcastPlaybackCommand.Pause -> {
                cancelAutoContinueCountdown()
                player.pause()
                persistImmediate(completed = false)
                publishFromPlayer()
                syncBgm(seekSnap = false)
            }
            is PodcastPlaybackCommand.Resume -> {
                cancelAutoContinueCountdown()
                player.play()
                publishFromPlayer()
                syncBgm(seekSnap = false)
            }
            is PodcastPlaybackCommand.Stop -> stop(command.clearItems)
            is PodcastPlaybackCommand.Seek -> seek(command)
            is PodcastPlaybackCommand.SkipNext -> skip(next = true)
            is PodcastPlaybackCommand.SkipPrevious -> skip(next = false)
            is PodcastPlaybackCommand.SetSpeed -> {
                player.setPlaybackSpeed(command.speed.coerceIn(0.5f, 2f))
                publishFromPlayer()
            }
            is PodcastPlaybackCommand.HandleDeleted -> handleDeleted(command.podcastId)
            is PodcastPlaybackCommand.StartAutoContinue -> startAutoContinueIfEnabled()
            is PodcastPlaybackCommand.CancelAutoContinue -> {
                if (command.resetToStart) cancelAutoContinueAndResetCurrent()
                else cancelAutoContinueCountdown()
            }
            is PodcastPlaybackCommand.FadeVolume -> {
                volumeFader.fadeVolumeTo(command.target, command.durationMs)
                command.done.complete(Unit)
            }
            is PodcastPlaybackCommand.BgmPreview -> {
                val accepted = bgm?.applyPreview(command.owner, command.revision, command.percent) ?: true
                if (!accepted) {
                    emitLateTransitionRejected(
                        command.revision,
                        transitionId.get(),
                        "stale_bgm_preview",
                    )
                }
                syncBgm(seekSnap = false)
            }
            is PodcastPlaybackCommand.BgmPreviewInvalidate -> {
                bgm?.invalidatePreviewOwner(command.owner)
                syncBgm(seekSnap = false)
            }
        }
        if (transitionId.get() != currentTransition) {
            lastCheckpointAtElapsedMs = 0L
        }
    }

    private fun rejectStaleListener(callbackTransition: Long, reason: String): Boolean {
        val current = transitionId.get()
        if (PodcastPlaybackTransitionPolicy.shouldApplyCallback(callbackTransition, current)) return false
        emitLateTransitionRejected(callbackTransition, current, reason)
        return true
    }

    private fun emitLateTransitionRejected(oldTransition: Long, currentTransition: Long, reason: String) {
        com.xmankevin.lightspot.core.diagnostics.AppStructuredDiagnostics.shared.emit(
            com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticEvent(
                timestampMs = 0L,
                domain = com.xmankevin.lightspot.core.diagnostics.DiagnosticDomain.PLAYBACK,
                event = "late_transition_rejected",
                commandId = oldTransition.toString(),
                transitionId = currentTransition.toString(),
                errorClass = reason,
            ),
        )
    }

    private suspend fun play(payload: PodcastPlayCommand) {
        cancelAutoContinueCountdown()
        val fromId = player.currentMediaItem?.mediaId
        if (fromId != null && fromId != payload.podcastId) {
            persistOutgoing(fromId, completed = false)
        }
        val startMs = resolveIncomingStart(payload)
        val newTransition = transitionId.incrementAndGet()
        val items = buildIncomingQueueItems(mediaFactory, payload)
        val index = items.indexOfFirst { it.mediaId == payload.podcastId }.coerceAtLeast(0)
        runIncomingSwitch {
            player.setMediaItems(items, index, startMs)
            player.prepare()
            player.volume = 1f
            player.setPlaybackSpeed(payload.playbackSpeed.coerceIn(0.5f, 2f))
            player.play()
            lastKnownPositionMs.set(startMs)
            currentEntry = entryById(payload.podcastId)
            applyIncomingFallbackDuration(currentEntry)
            publishAtomic(payload.podcastId, startMs, newTransition)
        }
        startTicks()
        syncBgm(seekSnap = true)
    }

    private suspend fun resolveIncomingStart(payload: PodcastPlayCommand): Long {
        if (payload.startPositionMs != null && !payload.applyMemory) {
            return payload.startPositionMs.coerceAtLeast(0L)
        }
        val enabled = memoryEnabled()
        if (payload.startPositionMs != null && payload.applyMemory) {
            return payload.startPositionMs.coerceAtLeast(0L)
        }
        val stored = positionStore.positionMsOrZero(payload.podcastId)
        return PodcastPlaybackTransitionPolicy.incomingStartPositionMs(enabled, stored)
    }

    private suspend fun seek(command: PodcastPlaybackCommand.Seek) {
        val connected = true
        val plan = PodcastSubtitleSeekPolicy.plan(
            connected = connected,
            currentPodcastId = player.currentMediaItem?.mediaId,
            hasMedia = player.mediaItemCount > 0,
            request = command.request,
        )
        val pos = plan.seekPositionMs
        if (plan.loadMedia) {
            val file = command.audioFile ?: return
            persistOutgoing(player.currentMediaItem?.mediaId, completed = false)
            val item = mediaFactory.buildMediaItem(
                command.request.podcastId,
                file,
                command.title,
                command.artworkUri,
            )
            val newTransition = transitionId.incrementAndGet()
            runIncomingSwitch {
                player.setMediaItem(item)
                player.prepare()
                player.seekTo(pos)
                player.volume = 1f
                player.setPlaybackSpeed(command.playbackSpeed.coerceIn(0.5f, 2f))
                if (plan.wantPlaying) player.play() else player.pause()
                lastKnownPositionMs.set(pos)
                currentEntry = entryById(command.request.podcastId)
                applyIncomingFallbackDuration(currentEntry)
                publishAtomic(command.request.podcastId, pos, newTransition)
            }
            if (plan.wantPlaying) startTicks()
            syncBgm(seekSnap = true)
        } else {
            player.seekTo(pos)
            player.setPlaybackSpeed(command.playbackSpeed.coerceIn(0.5f, 2f))
            if (plan.wantPlaying) {
                player.playWhenReady = true
                player.play()
            } else {
                player.pause()
            }
            lastKnownPositionMs.set(pos)
            persistImmediate(completed = false)
            publishFromPlayer()
            syncBgm(seekSnap = true)
        }
    }

    private suspend fun skip(next: Boolean) {
        val fromId = player.currentMediaItem?.mediaId
        persistOutgoing(fromId, completed = false)
        val enabled = memoryEnabled()
        val targetIndex = if (next) {
            if (!hasNextInPlayerQueue(player.mediaItemCount, player.currentMediaItemIndex)) return
            player.currentMediaItemIndex + 1
        } else {
            if (!player.hasPreviousMediaItem()) return
            player.currentMediaItemIndex - 1
        }
        val target = player.getMediaItemAt(targetIndex)
        val toId = target.mediaId
        val stored = positionStore.positionMsOrZero(toId)
        val startMs = PodcastPlaybackTransitionPolicy.incomingStartPositionMs(enabled, stored)
        val newTransition = transitionId.incrementAndGet()
        runIncomingSwitch {
            player.seekTo(targetIndex, startMs)
            player.prepare()
            player.play()
            lastKnownPositionMs.set(startMs)
            currentEntry = entryById(toId)
            applyIncomingFallbackDuration(currentEntry)
            publishAtomic(toId, startMs, newTransition)
        }
        startTicks()
        syncBgm(seekSnap = true)
    }

    private suspend fun stop(clearItems: Boolean) {
        cancelAutoContinueCountdown()
        persistImmediate(completed = false)
        player.stop()
        if (clearItems) player.clearMediaItems()
        writer.clearToIdle()
        lastKnownPositionMs.set(0L)
        currentEntry = null
        bgm?.stop()
        stopTicks()
    }

    private suspend fun handleDeleted(podcastId: String) {
        positionStore.delete(podcastId)
        val currentId = player.currentMediaItem?.mediaId
        if (currentId == podcastId) {
            stop(clearItems = true)
            return
        }
        val count = player.mediaItemCount
        for (i in (count - 1) downTo 0) {
            if (player.getMediaItemAt(i).mediaId == podcastId) {
                player.removeMediaItem(i)
            }
        }
    }

    private suspend fun persistOutgoing(podcastId: String?, completed: Boolean) {
        val id = podcastId ?: return
        val enabled = memoryEnabled()
        val pos = PodcastPlaybackTransitionPolicy.outgoingPositionToPersist(
            memoryEnabled = enabled,
            positionMs = lastKnownPositionMs.get(),
            completed = completed,
        ) ?: return
        positionStore.upsert(id, pos, completed)
    }

    private suspend fun persistImmediate(completed: Boolean) {
        persistOutgoing(player.currentMediaItem?.mediaId, completed)
        lastCheckpointAtElapsedMs = SystemClock.elapsedRealtime()
    }

    private fun maybeHandlePlaybackEnded(
        wasPlaying: Boolean,
        playWhenReadyChangeReason: Int? = null,
    ) {
        if (!shouldStartAutoContinueCountdown(
                wasPlaying = wasPlaying,
                isPlaying = player.isPlaying,
                playbackState = player.playbackState,
                currentPositionMs = lastKnownPositionMs.get(),
                durationMs = resolvedDuration().first,
                mediaItemCount = player.mediaItemCount,
                currentMediaItemIndex = player.currentMediaItemIndex,
                playWhenReadyChangeReason = playWhenReadyChangeReason,
            )
        ) {
            return
        }
        val mediaIndex = player.currentMediaItemIndex
        if (mediaIndex == lastAutoContinueHandledMediaIndex) return
        lastAutoContinueHandledMediaIndex = mediaIndex
        scope.launch { startAutoContinueIfEnabled() }
    }

    private suspend fun startAutoContinueIfEnabled() {
        if (!autoContinueEnabled()) return
        if (!hasNextInPlayerQueue(player.mediaItemCount, player.currentMediaItemIndex)) return
        startAutoContinueCountdown {
            autoContinueAdvanceToNext()
        }
    }

    private fun startAutoContinueCountdown(seconds: Int = 3, onAdvance: suspend () -> Unit) {
        cancelAutoContinueCountdown()
        if (!hasNextInPlayerQueue(player.mediaItemCount, player.currentMediaItemIndex)) return
        autoContinueJob = scope.launch {
            for (remaining in seconds downTo 1) {
                writer.publishTransport(writerTransport().copy(autoContinueCountdownSec = remaining))
                delay(1_000)
            }
            writer.publishTransport(writerTransport().copy(autoContinueCountdownSec = null))
            autoContinueJob = null
            onAdvance()
        }
    }

    private fun cancelAutoContinueCountdown() {
        autoContinueJob?.cancel()
        autoContinueJob = null
        val t = writerTransport()
        if (t.autoContinueCountdownSec != null) {
            writer.publishTransport(t.copy(autoContinueCountdownSec = null))
        }
    }

    private suspend fun cancelAutoContinueAndResetCurrent() {
        cancelAutoContinueCountdown()
        lastAutoContinueHandledMediaIndex = Int.MIN_VALUE
        player.seekTo(0)
        player.pause()
        lastKnownPositionMs.set(0L)
        player.currentMediaItem?.mediaId?.let { positionStore.upsert(it, 0L, completed = true) }
        publishFromPlayer()
    }

    private suspend fun autoContinueAdvanceToNext(): Boolean {
        cancelAutoContinueCountdown()
        if (!hasNextInPlayerQueue(player.mediaItemCount, player.currentMediaItemIndex)) return false
        autoContinueAdvancing.set(true)
        return try {
            persistOutgoing(player.currentMediaItem?.mediaId, completed = true)
            skip(next = true)
            true
        } finally {
            autoContinueAdvancing.set(false)
        }
    }

    private fun publishAtomic(podcastId: String, positionMs: Long, newTransition: Long) {
        val (duration, unknown) = resolvedDuration()
        writer.publishAtomicSwitch(
            transport = PodcastPlaybackTransportState(
                currentPodcastId = podcastId,
                isPlaying = player.isPlaying || player.playWhenReady,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                playbackSpeed = player.playbackParameters.speed,
                durationMs = duration,
                durationUnknown = unknown,
                autoContinueCountdownSec = null,
                mediaTransitionRevision = newTransition,
            ),
            progress = PodcastPlaybackTransitionPolicy.publicProgressForIncoming(
                toPodcastId = podcastId,
                resumePositionMs = positionMs,
                durationMs = duration,
                durationUnknown = unknown,
                revision = writer.nextProgressRevision(),
            ),
        )
    }

    private fun publishFromPlayer(ended: Boolean = player.playbackState == Player.STATE_ENDED) {
        if (!PodcastPlaybackTransitionPolicy.shouldPublishPlayerSnapshot(incomingSwitchUncommitted.get())) {
            return
        }
        val mediaId = player.currentMediaItem?.mediaId
        val (duration, unknown) = resolvedDuration()
        val pos = PodcastPlaybackProgressPolicy.resolvePositionMs(
            playerPositionMs = player.currentPosition,
            lastKnownPositionMs = lastKnownPositionMs.get(),
            isEnded = ended && !autoContinueAdvancing.get(),
            isCurrentItem = true,
        )
        if (!ended) lastKnownPositionMs.set(pos)
        if (duration > 0L && !unknown) fallbackDurationMs.set(duration)
        writer.publishAtomicSwitch(
            transport = PodcastPlaybackTransportState(
                currentPodcastId = mediaId,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                playbackSpeed = player.playbackParameters.speed,
                durationMs = duration,
                durationUnknown = unknown,
                autoContinueCountdownSec = writerTransport().autoContinueCountdownSec,
                mediaTransitionRevision = transitionId.get(),
            ),
            progress = PodcastCurrentProgressState(
                podcastId = mediaId,
                positionMs = pos,
                durationMs = duration,
                durationUnknown = unknown,
                revision = writer.nextProgressRevision(),
            ),
        )
    }

    private fun resolvedDuration(): Pair<Long, Boolean> =
        PodcastPlaybackProgressPolicy.resolveDurationMs(
            playerDurationMs = player.duration,
            fallbackDurationMs = fallbackDurationMs.get(),
        )

    fun hasNextMediaItem(): Boolean =
        hasNextInPlayerQueue(player.mediaItemCount, player.currentMediaItemIndex)

    fun hasPreviousMediaItem(): Boolean = player.hasPreviousMediaItem()

    private fun writerTransport(): PodcastPlaybackTransportState = store.transport.value

    private fun applyIncomingFallbackDuration(entry: com.xmankevin.lightspot.data.prefs.PodcastEntry?) {
        val durationMs = entry?.audioDurationMs?.takeIf { it > 0L } ?: return
        fallbackDurationMs.set(durationMs)
    }

    /**
     * 挡住 seekTo/setMediaItems 同步 listener 与旧 tick，直到 [publishAtomic] 写出新曲 id+记忆位置。
     */
    private suspend fun runIncomingSwitch(block: suspend () -> Unit) {
        incomingSwitchUncommitted.set(true)
        stopTicks()
        try {
            block()
        } finally {
            incomingSwitchUncommitted.set(false)
        }
    }

    private fun startTicks() {
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            while (isActive) {
                if (!PodcastPlaybackTransitionPolicy.shouldPublishPlayerSnapshot(incomingSwitchUncommitted.get())) {
                    delay(PodcastPlaybackTiming.POSITION_TICK_INTERVAL_MS)
                    continue
                }
                val (duration, unknown) = resolvedDuration()
                val pos = PodcastPlaybackProgressPolicy.resolvePositionMs(
                    playerPositionMs = player.currentPosition,
                    lastKnownPositionMs = lastKnownPositionMs.get(),
                    isEnded = player.playbackState == Player.STATE_ENDED,
                    isCurrentItem = true,
                )
                lastKnownPositionMs.set(pos)
                writer.tickProgressIfChanged(pos, duration, unknown)
                syncBgm(seekSnap = false)
                val now = SystemClock.elapsedRealtime()
                if (now - lastCheckpointAtElapsedMs >= PodcastPlaybackTiming.PlaybackPositionCheckpointIntervalMs) {
                    persistImmediate(completed = false)
                }
                delay(PodcastPlaybackTiming.POSITION_TICK_INTERVAL_MS)
            }
        }
    }

    private fun stopTicks() {
        tickJob?.cancel()
        tickJob = null
    }

    private fun syncBgm(seekSnap: Boolean) {
        val state = player.playbackState
        val mainPlaying = player.playWhenReady &&
            state != Player.STATE_IDLE &&
            state != Player.STATE_ENDED
        val (duration, unknown) = resolvedDuration()
        bgm?.onMainUpdate(
            entry = currentEntry,
            mainPlaying = mainPlaying,
            mainPositionMs = lastKnownPositionMs.get(),
            mainVolume = player.volume,
            seekSnap = seekSnap,
            nowElapsedMs = SystemClock.elapsedRealtime(),
            mainDurationMs = if (unknown) 0L else duration,
        )
    }

    suspend fun crossfadeAround(
        totalMs: Int = PodcastSettingsDataStore.DEFAULT_TRACK_CROSSFADE_DURATION_MS,
        switchWithoutWaitingFadeOut: Boolean = false,
        mid: suspend () -> Unit,
    ) {
        cancelAutoContinueCountdown()
        volumeFader.crossfadeAround(totalMs, switchWithoutWaitingFadeOut, mid)
    }
}
