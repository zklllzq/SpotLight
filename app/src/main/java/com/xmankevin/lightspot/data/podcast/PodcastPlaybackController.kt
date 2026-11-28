package com.xmankevin.lightspot.data.podcast

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.service.PodcastPlaybackService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

data class PlaybackState(
    val isPlaying: Boolean = false,
    val currentPodcastId: String? = null,
    val currentPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isBuffering: Boolean = false,
    /** 自动续播倒计时秒数（3→1）；null 表示未在倒计时。 */
    val autoContinueCountdownSec: Int? = null,
)

data class PodcastQueueItem(
    val podcastId: String,
    val audioFile: File,
    val title: String? = null,
    val artworkUri: Uri? = null
)

/**
 * UI 命令客户端：只向 [PodcastPlaybackCommandHub] 发命令，并从 [PodcastPlaybackStateStore] 读状态。
 * 不得轮询位置、不得自建 transport/progress 事实源。
 */
class PodcastPlaybackController(
    private val context: Context,
    private val stateStore: PodcastPlaybackStateStore,
    private val hub: PodcastPlaybackCommandHub,
    private val ids: PodcastPlaybackCommandIds,
    private val podcastSettingsDataStore: PodcastSettingsDataStore,
) {
    private var mediaController: MediaController? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val connectRequested = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    val transport: StateFlow<PodcastPlaybackTransportState> = stateStore.transport
    val currentProgress: StateFlow<PodcastCurrentProgressState> = stateStore.currentProgress

    /**
     * 合并视图，供点击处理读 `.value`。根级 Composable **禁止** collect 本 Flow（会随 400ms tick 重组）。
     */
    val playbackState: StateFlow<PlaybackState> = combine(
        stateStore.transport,
        stateStore.currentProgress,
    ) { t, p ->
        val pos = if (p.podcastId != null && p.podcastId == t.currentPodcastId) p.positionMs else 0L
        t.toPlaybackState(pos)
    }.stateIn(scope, SharingStarted.Eagerly, PlaybackState())

    fun connect() {
        if (mediaController != null) return
        if (!connectRequested.compareAndSet(false, true)) return
        val sessionToken = SessionToken(context, ComponentName(context, PodcastPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener({
            mainHandler.post {
                mediaController = runCatching { future.get() }.getOrNull()
                if (mediaController == null) {
                    connectRequested.set(false)
                }
            }
        }, MoreExecutors.directExecutor())
    }

    fun play(
        podcastId: String,
        audioFile: File,
        startPositionMs: Long = 0L,
        title: String? = null,
        artworkUri: Uri? = null,
        playbackSpeed: Float = 1f
    ) {
        connect()
        hub.submit(
            PodcastPlaybackCommand.Play(
                PodcastPlayCommand(
                    commandId = ids.next(),
                    podcastId = podcastId,
                    audioFile = audioFile,
                    startPositionMs = startPositionMs,
                    title = title,
                    artworkUri = artworkUri,
                    playbackSpeed = playbackSpeed,
                    queue = emptyList(),
                    applyMemory = false,
                )
            )
        )
    }

    fun playInQueue(
        queue: List<PodcastQueueItem>,
        currentPodcastId: String,
        startPositionMs: Long = 0L,
        playbackSpeed: Float = 1f
    ) {
        connect()
        val current = queue.firstOrNull { it.podcastId == currentPodcastId } ?: return
        hub.submit(
            PodcastPlaybackCommand.Play(
                PodcastPlayCommand(
                    commandId = ids.next(),
                    podcastId = currentPodcastId,
                    audioFile = current.audioFile,
                    startPositionMs = startPositionMs,
                    title = current.title,
                    artworkUri = current.artworkUri,
                    playbackSpeed = playbackSpeed,
                    queue = queue,
                    applyMemory = false,
                )
            )
        )
    }

    fun playWithMemory(
        podcastId: String,
        audioFile: File,
        title: String?,
        artworkUri: Uri?,
        playbackSpeed: Float,
        queue: List<PodcastQueueItem>,
    ) {
        connect()
        hub.submit(
            PodcastPlaybackCommand.Play(
                PodcastPlayCommand(
                    commandId = ids.next(),
                    podcastId = podcastId,
                    audioFile = audioFile,
                    startPositionMs = null,
                    title = title,
                    artworkUri = artworkUri,
                    playbackSpeed = playbackSpeed,
                    queue = queue,
                    applyMemory = true,
                )
            )
        )
    }

    fun pause() {
        hub.submit(PodcastPlaybackCommand.Pause(ids.next()))
    }

    fun resume() {
        hub.submit(PodcastPlaybackCommand.Resume(ids.next()))
    }

    suspend fun fadeVolumeTo(target: Float, durationMs: Int) {
        val done = CompletableDeferred<Unit>()
        hub.submit(PodcastPlaybackCommand.FadeVolume(ids.next(), target, durationMs, done))
        if (hub.engine == null) {
            done.complete(Unit)
            return
        }
        done.await()
    }

    suspend fun crossfadeAroundWithSettings(
        switchWithoutWaitingFadeOut: Boolean = false,
        mid: suspend () -> Unit,
    ) {
        val engine = hub.engine
        if (engine == null) {
            mid()
            return
        }
        val totalMs = podcastSettingsDataStore.trackCrossfadeDurationMs.first()
        engine.crossfadeAround(
            totalMs = totalMs,
            switchWithoutWaitingFadeOut = switchWithoutWaitingFadeOut,
            mid = mid,
        )
    }

    suspend fun crossfadeAround(
        totalMs: Int = PodcastSettingsDataStore.DEFAULT_TRACK_CROSSFADE_DURATION_MS,
        switchWithoutWaitingFadeOut: Boolean = false,
        mid: suspend () -> Unit,
    ) {
        val engine = hub.engine
        if (engine == null) {
            mid()
            return
        }
        engine.crossfadeAround(
            totalMs = totalMs,
            switchWithoutWaitingFadeOut = switchWithoutWaitingFadeOut,
            mid = mid,
        )
    }

    fun hasNextMediaItem(): Boolean = hub.engine?.hasNextMediaItem() == true

    fun handleEntryPrimaryTransport(
        entryId: String,
        scope: CoroutineScope,
        playDifferentEntry: () -> Unit,
    ) {
        val t = stateStore.transport.value
        when {
            t.currentPodcastId == entryId && t.isPlaying -> pause()
            t.currentPodcastId == entryId && t.autoContinueCountdownSec != null -> {
                scope.launch {
                    hub.submit(PodcastPlaybackCommand.CancelAutoContinue(ids.next(), resetToStart = true))
                }
            }
            t.currentPodcastId == entryId -> resume()
            else -> playDifferentEntry()
        }
    }

    fun cancelAutoContinueCountdown() {
        hub.submit(PodcastPlaybackCommand.CancelAutoContinue(ids.next(), resetToStart = false))
    }

    fun cancelAutoContinueAndResetCurrent() {
        hub.submit(PodcastPlaybackCommand.CancelAutoContinue(ids.next(), resetToStart = true))
    }

    fun startAutoContinueCountdown(seconds: Int = 3, onAdvance: suspend () -> Unit) {
        hub.submit(PodcastPlaybackCommand.StartAutoContinue(ids.next()))
    }

    fun seekToNextMediaItemIfAvailable(): Boolean {
        if (hub.engine?.hasNextMediaItem() != true) return false
        hub.submit(PodcastPlaybackCommand.SkipNext(ids.next()))
        return true
    }

    fun seekToPreviousMediaItemIfAvailable(): Boolean {
        if (hub.engine?.hasPreviousMediaItem() != true) return false
        hub.submit(PodcastPlaybackCommand.SkipPrevious(ids.next()))
        return true
    }

    fun seekTo(positionMs: Long) {
        val id = stateStore.transport.value.currentPodcastId ?: return
        seekAndMaybePlay(
            podcastId = id,
            audioFile = null,
            positionMs = positionMs,
            title = null,
            artworkUri = null,
            playbackSpeed = stateStore.transport.value.playbackSpeed,
            wantPlaying = stateStore.transport.value.isPlaying,
        )
    }

    fun seekToOrLoad(
        podcastId: String,
        audioFile: File,
        positionMs: Long,
        title: String? = null,
        artworkUri: Uri? = null,
        playbackSpeed: Float = 1f
    ) {
        seekAndMaybePlay(
            podcastId = podcastId,
            audioFile = audioFile,
            positionMs = positionMs,
            title = title,
            artworkUri = artworkUri,
            playbackSpeed = playbackSpeed,
            wantPlaying = stateStore.transport.value.isPlaying,
        )
    }

    fun seekAndMaybePlay(
        podcastId: String,
        audioFile: File?,
        positionMs: Long,
        title: String?,
        artworkUri: Uri?,
        playbackSpeed: Float,
        wantPlaying: Boolean,
    ) {
        connect()
        hub.submit(
            PodcastPlaybackCommand.Seek(
                request = SeekAndMaybePlayRequest(
                    commandId = ids.next(),
                    podcastId = podcastId,
                    positionMs = positionMs,
                    wantPlaying = wantPlaying,
                ),
                audioFile = audioFile,
                title = title,
                artworkUri = artworkUri,
                playbackSpeed = playbackSpeed,
            )
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        hub.submit(PodcastPlaybackCommand.SetSpeed(ids.next(), speed))
    }

    fun stop() {
        hub.submit(PodcastPlaybackCommand.Stop(ids.next(), clearItems = false))
    }

    fun stopAndClear() {
        hub.submit(PodcastPlaybackCommand.Stop(ids.next(), clearItems = true))
    }

    fun handlePodcastDeleted(id: String) {
        hub.submit(PodcastPlaybackCommand.HandleDeleted(ids.next(), id))
    }

    fun disconnect() {
        mediaController?.release()
        mediaController = null
        connectRequested.set(false)
        // 断连不清 Store
    }

    fun releaseScope() {
        scope.cancel()
    }

    fun previewBgmVolume(owner: String, revision: Long, percent: Int) {
        hub.submit(PodcastPlaybackCommand.BgmPreview(ids.next(), owner, revision, percent))
    }

    fun invalidateBgmPreview(owner: String) {
        hub.submit(PodcastPlaybackCommand.BgmPreviewInvalidate(ids.next(), owner))
    }
}
