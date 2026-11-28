package com.xmankevin.lightspot.service

import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.xmankevin.lightspot.data.podcast.PodcastBgmCoordinator
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackEngine
import com.xmankevin.lightspot.data.podcast.PodcastSessionGatedPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
/**
 * 播客后台播放：MediaSession 唯一系统会话；进度与切歌由 [PodcastPlaybackEngine] 单写。
 *
 * 早恢复只使用 BootstrapStores（StateStore / PositionStore），等待同一 StartupGate
 * 后才允许触及 DeferredRuntime（不得在 Ready 前碰首页运行时）。
 */
@OptIn(UnstableApi::class)
class PodcastPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var engine: PodcastPlaybackEngine? = null
    private var bgm: PodcastBgmCoordinator? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val rt get() = PodcastPlaybackGraph.require()

    override fun onCreate() {
        super.onCreate()
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus */ true)
            .build()
            .apply {
                pauseAtEndOfMediaItems = true
            }
        val store = rt.podcastPlaybackStateStore
        val writer = store.bindEngine(this)
        val bgmCoordinator = PodcastBgmCoordinator(this)
        bgm = bgmCoordinator
        val gated = PodcastSessionGatedPlayer(
            hub = rt.podcastPlaybackCommandHub,
            ids = rt.podcastPlaybackCommandIds,
            player = player,
        )
        mediaSession = MediaSession.Builder(this, gated).build()
        serviceScope.launch {
            rt.startupGate.awaitReady()
            rt.podcastSettingsDataStore.bgmVolumePercent.collect { percent ->
                bgmCoordinator.setCommittedPercent(percent)
            }
        }
        serviceScope.launch {
            rt.startupGate.awaitReady()
            if (!serviceScope.isActive) return@launch
            val created = PodcastPlaybackEngine(
                player = player,
                store = store,
                writer = writer,
                positionStore = rt.podcastPlaybackPositionStore,
                mediaFactory = rt.podcastMediaItemFactory,
                memoryEnabled = { rt.podcastSettingsDataStore.progressMemoryEnabled.first() },
                autoContinueEnabled = { rt.podcastSettingsDataStore.autoContinuePlayback.first() },
                crossfadeDurationMs = { rt.podcastSettingsDataStore.trackCrossfadeDurationMs.first() },
                entryById = { id ->
                    rt.podcastDataStore.getAll().first().find { it.id == id }
                },
                bgm = bgmCoordinator,
                scope = serviceScope,
            )
            created.start()
            if (!serviceScope.isActive) {
                created.release()
                return@launch
            }
            engine = created
            rt.podcastPlaybackCommandHub.attach(created)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player ?: return
        if (!player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        val current = engine
        if (current != null) {
            current.persistOnDestroy(rt.appScope)
            rt.podcastPlaybackCommandHub.detach(current)
            current.release()
            engine = null
        }
        rt.podcastPlaybackStateStore.unbindEngine(this)
        bgm?.release()
        bgm = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }
}
