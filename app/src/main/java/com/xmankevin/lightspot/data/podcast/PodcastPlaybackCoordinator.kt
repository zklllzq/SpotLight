package com.xmankevin.lightspot.data.podcast

import android.net.Uri
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.data.prefs.PodcastType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * 播控单写门面：UI / Activity 只订本类，不得再直读播客 DataStore / Controller。
 * 进度真相仍是 [PodcastPlaybackStateStore]；本类不另造进度源。
 */
class PodcastPlaybackCoordinator(
    private val controller: PodcastPlaybackController?,
    private val settings: PodcastSettingsDataStore?,
    private val podcasts: PodcastDataStore?,
) {
    val transport: StateFlow<PodcastPlaybackTransportState> =
        controller?.transport ?: IdleTransport
    val currentProgress: StateFlow<PodcastCurrentProgressState> =
        controller?.currentProgress ?: IdleProgress

    fun connect() {
        controller?.connect()
    }

    suspend fun currentPlaybackSpeed(): Float =
        settings?.playbackSpeed?.first() ?: 1f

    suspend fun autoContinuePlayback(): Boolean =
        settings?.autoContinuePlayback?.first() ?: true

    suspend fun setPlaybackSpeed(speed: Float) {
        settings?.setPlaybackSpeed(speed)
        controller?.setPlaybackSpeed(speed)
    }

    fun previewBgmVolume(owner: String, revision: Long, percent: Int) {
        controller?.previewBgmVolume(owner, revision, percent)
    }

    fun invalidateBgmPreview(owner: String) {
        controller?.invalidateBgmPreview(owner)
    }

    suspend fun toggleFavorite(podcastId: String): Boolean =
        podcasts?.toggleFavorite(podcastId) ?: false

    fun allPodcasts(): Flow<List<PodcastEntry>> =
        podcasts?.getAll() ?: emptyFlow()

    fun entryById(id: String): Flow<PodcastEntry?> = podcasts?.getEntryById(id) ?: emptyFlow()

    suspend fun saveEntry(entry: PodcastEntry) {
        podcasts?.save(entry)
    }

    /** 先停掉播放器对该播客的播放/队列引用（停声 + 清系统通知），再删数据与音频文件。 */
    suspend fun deletePodcast(id: String) {
        controller?.handlePodcastDeleted(id)
        podcasts?.remove(id)
    }

    /** 清理数据：停声并清空全部播客条目。 */
    suspend fun clearAllPodcasts() {
        controller?.stopAndClear()
        podcasts?.clearAll()
    }

    fun handleEntryPrimaryTransport(
        entryId: String,
        scope: CoroutineScope,
        playDifferentEntry: () -> Unit,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastPlaybackCoordinator.handleEntryPrimaryTransport") {
        val live = controller
        if (live == null) {
            playDifferentEntry()
            return
        }
        live.handleEntryPrimaryTransport(entryId, scope, playDifferentEntry)
    }

    fun seekToOrLoad(
        podcastId: String,
        audioFile: File,
        positionMs: Long,
        title: String? = null,
        artworkUri: Uri? = null,
        playbackSpeed: Float = 1f,
    ) {
        controller?.seekToOrLoad(podcastId, audioFile, positionMs, title, artworkUri, playbackSpeed)
    }

    fun playWithMemory(
        podcastId: String,
        audioFile: File,
        title: String?,
        artworkUri: Uri?,
        playbackSpeed: Float,
        queue: List<PodcastQueueItem>,
    ) {
        controller?.playWithMemory(podcastId, audioFile, title, artworkUri, playbackSpeed, queue)
    }

    suspend fun playRemembered(
        entry: PodcastEntry,
        audioFile: File,
        title: String?,
        artworkUri: Uri?,
        queueCandidates: List<PodcastEntry>,
        filesDir: File,
        resolveArtwork: (PodcastEntry) -> Uri?,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastPlaybackCoordinator.playRemembered") {
        val autoContinue = autoContinuePlayback()
        val queue = if (autoContinue) {
            queueCandidates.mapNotNull { candidate ->
                val relPath = candidate.audioFilePath ?: return@mapNotNull null
                val audio = File(filesDir, relPath)
                if (!audio.exists()) return@mapNotNull null
                PodcastQueueItem(
                    podcastId = candidate.id,
                    audioFile = audio,
                    title = candidate.articleTitle ?: candidate.title,
                    artworkUri = resolveArtwork(candidate),
                )
            }
        } else {
            emptyList()
        }
        playWithMemory(
            podcastId = entry.id,
            audioFile = audioFile,
            title = title,
            artworkUri = artworkUri,
            playbackSpeed = currentPlaybackSpeed(),
            queue = queue,
        )
    }

    suspend fun crossfadeAroundWithSettings(
        switchWithoutWaitingFadeOut: Boolean = false,
        mid: suspend () -> Unit,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastPlaybackCoordinator.crossfadeAroundWithSettings") {
        val live = controller
        if (live == null) {
            mid()
            return
        }
        live.crossfadeAroundWithSettings(switchWithoutWaitingFadeOut, mid)
    }

    fun seekToPreviousMediaItemIfAvailable(): Boolean =
        controller?.seekToPreviousMediaItemIfAvailable() ?: false

    fun seekToNextMediaItemIfAvailable(): Boolean =
        controller?.seekToNextMediaItemIfAvailable() ?: false

    fun pause() {
        controller?.pause()
    }

    suspend fun fadeVolumeTo(target: Float, durationMs: Int) {
        controller?.fadeVolumeTo(target, durationMs)
    }

    fun resume() {
        controller?.resume()
    }

    fun stop() {
        controller?.stop()
    }

    fun handlePodcastDeleted(id: String) {
        controller?.handlePodcastDeleted(id)
    }

    companion object {
        private val IdleTransport = MutableStateFlow(PodcastPlaybackTransportState())
        private val IdleProgress = MutableStateFlow(PodcastCurrentProgressState())

        fun articleLinkedFavoriteLink(entry: PodcastEntry, nowFavorite: Boolean): String? {
            val link = entry.articleLink
            return if (nowFavorite &&
                entry.type == PodcastType.ARTICLE &&
                !link.isNullOrBlank()
            ) {
                link
            } else {
                null
            }
        }

        fun fallback(): PodcastPlaybackCoordinator =
            PodcastPlaybackCoordinator(null, null, null)
    }
}
