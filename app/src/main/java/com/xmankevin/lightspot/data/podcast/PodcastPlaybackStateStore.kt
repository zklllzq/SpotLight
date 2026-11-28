package com.xmankevin.lightspot.data.podcast

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * 进程级播放状态。写接口只交给 [PodcastPlaybackEngine]。
 */
class PodcastPlaybackStateStore {
    private val _transport = MutableStateFlow(PodcastPlaybackTransportState())
    private val _progress = MutableStateFlow(PodcastCurrentProgressState())
    private val writerBound = AtomicBoolean(false)
    private val boundEngine = AtomicReference<Any?>(null)
    private val progressRevision = AtomicLong(0L)

    val transport: StateFlow<PodcastPlaybackTransportState> = _transport.asStateFlow()
    val currentProgress: StateFlow<PodcastCurrentProgressState> = _progress.asStateFlow()

    val isIdle: Boolean
        get() = _transport.value.currentPodcastId == null &&
            !_transport.value.isPlaying &&
            _progress.value.podcastId == null

    inner class Writer internal constructor(private val owner: Any) {
        fun publishTransport(state: PodcastPlaybackTransportState) {
            checkBound()
            _transport.value = state
        }

        fun publishProgress(state: PodcastCurrentProgressState) {
            checkBound()
            _progress.value = state
        }

        fun publishAtomicSwitch(
            transport: PodcastPlaybackTransportState,
            progress: PodcastCurrentProgressState,
        ) {
            checkBound()
            _progress.value = progress
            _transport.value = transport
        }

        fun restoreFromPlayer(
            transport: PodcastPlaybackTransportState,
            progress: PodcastCurrentProgressState,
        ) = publishAtomicSwitch(transport, progress)

        fun nextProgressRevision(): Long = progressRevision.incrementAndGet()

        fun tickProgressIfChanged(positionMs: Long, durationMs: Long, durationUnknown: Boolean) {
            checkBound()
            val current = _progress.value
            val id = _transport.value.currentPodcastId ?: current.podcastId ?: return
            val nextPos = positionMs.coerceAtLeast(0L)
            if (
                current.podcastId == id &&
                current.positionMs == nextPos &&
                current.durationMs == durationMs &&
                current.durationUnknown == durationUnknown
            ) {
                return
            }
            _progress.value = current.copy(
                podcastId = id,
                positionMs = nextPos,
                durationMs = durationMs,
                durationUnknown = durationUnknown,
                revision = progressRevision.incrementAndGet(),
            )
        }

        fun clearToIdle() {
            checkBound()
            _transport.value = PodcastPlaybackTransportState()
            _progress.value = PodcastCurrentProgressState()
        }

        private fun checkBound() {
            check(boundEngine.get() === owner) {
                "PodcastPlaybackStateStore.Writer 已失效或未绑定引擎"
            }
        }
    }

    fun bindEngine(owner: Any): Writer {
        check(writerBound.compareAndSet(false, true) || boundEngine.get() === owner) {
            "PodcastPlaybackStateStore 只允许一个引擎写者"
        }
        boundEngine.set(owner)
        writerBound.set(true)
        return Writer(owner)
    }

    fun unbindEngine(owner: Any) {
        if (boundEngine.compareAndSet(owner, null)) {
            writerBound.set(false)
        }
    }
}
