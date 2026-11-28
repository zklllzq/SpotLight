package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastPlaybackProgressSsoTGuardTest {

    @Test
    fun controller_hasNoPositionPoll_andDoesNotWritePodcastJson() {
        val controller = readMain("data/podcast/PodcastPlaybackController.kt")
        assertFalse(controller.hasCode("POSITION_POLL"))
        assertFalse(controller.hasCode("startPositionUpdates"))
        assertFalse(controller.hasCode("delay(400"))
        assertFalse(controller.hasCode("updatePlaybackPosition"))
        assertTrue(controller.hasCode("PodcastPlaybackCommandHub"))
        assertTrue(SourceGuard.readRaw("data/podcast/PodcastPlaybackController.kt").contains("断连不清"))
    }

    @Test
    fun engine_ownsFourHundredMsTick() {
        val engine = readMain("data/podcast/PodcastPlaybackEngine.kt")
        assertTrue(engine.hasCode("POSITION_TICK_INTERVAL_MS"))
        assertTrue(engine.hasCode("tickProgressIfChanged"))
        assertTrue(engine.hasCode("PlaybackPositionCheckpointIntervalMs"))
        assertFalse(engine.hasCode("updatePlaybackPosition"))
        assertTrue(
            "暂停须用 playWhenReady 同步 BGM，不能只看 isPlaying",
            engine.hasCode("mainPlaying = player.playWhenReady"),
        )
        assertTrue(engine.hasCode("incomingSwitchUncommitted"))
        assertTrue(engine.hasCode("runIncomingSwitch"))
        assertTrue(engine.hasCode("shouldPublishPlayerSnapshot"))
        val skip = engine.let { KotlinAst.functionTail(it, "skip") }
        assertTrue(
            "seekTo 同步 listener 会把新曲 0ms 公开，须挡到 publishAtomic 之后",
            skip.hasCode("runIncomingSwitch"),
        )
        val progressPolicy = readMain("data/podcast/PodcastPlaybackProgressPolicy.kt")
        assertTrue(
            "player 报 0 不得覆盖 lastKnown 记忆位置",
            progressPolicy.hasCode("playerPositionMs == 0L && lastKnownPositionMs > 0L"),
        )
        val pauseBlock = engine.substringAfter("is PodcastPlaybackCommand.Pause").substringBefore("is PodcastPlaybackCommand.Resume")
        assertTrue(pauseBlock.hasCode("syncBgm(seekSnap = false)"))
        assertTrue(engine.hasCode("onPlayWhenReadyChanged"))
        val playWhenReadyBlock = engine.let { KotlinAst.functionTail(it, "onPlayWhenReadyChanged") }
        assertTrue(
            "曲目自然结束 pauseAtEnd 须从 playWhenReady 变化启动续播，不能等 isPlaying 已写成 false",
            playWhenReadyBlock.hasCode("maybeHandlePlaybackEnded"),
        )
        assertTrue(engine.hasCode("mainDurationMs"))
    }

    @Test
    fun mainActivity_collectsTransport_notCombinedPlaybackState() {
        val main = readMain("MainActivity.kt")
        assertTrue(main.hasCode("playback.transport.collectAsStateWithLifecycle()"))
        assertFalse(main.hasCode("podcastPlaybackController.playbackState.collectAsStateWithLifecycle()"))
        assertFalse(main.hasCode("updatePlaybackPosition"))
        assertTrue(main.hasCode("playRemembered("))
    }

    @Test
    fun currentCard_subscribesProgressOnlyWhenCurrent() {
        val hook = readMain("ui/business/PodcastCurrentProgress.kt")
        assertTrue(hook.hasCode("LocalPodcastPlayback.current.currentProgress"))
        assertTrue(hook.hasCode("IdlePodcastProgressFlow"))
        assertTrue(hook.hasCode("collectAsState"))
        assertTrue(hook.hasCode("PodcastDisplayedProgressPolicy.resolveDisplayedAndHeldMs"))
        assertFalse(
            "切曲 id 尚未对齐时不得把当前条闪成 0",
            hook.hasCode("if (live.podcastId == entryId) live.positionMs else 0L"),
        )
        val card = readMain("ui/business/UnifiedPodcastCard.kt")
        assertTrue(card.hasCode("rememberCurrentPodcastProgressMs"))
        val full = readMain("ui/screens/PodcastFullScreen.kt")
        assertTrue(full.hasCode("rememberCurrentPodcastProgressMs"))
    }

    @Test
    fun podcastTab_pausedCurrentKeepsLivePlaybackAndOneCardInstance() {
        val screen = readMain("ui/screens/PodcastScreen.kt")
        // 左滑删除卡已按所有权拆到 PodcastScreenSwipeDeleteCard.kt；调用点仍在 PodcastScreen.kt
        val swipeCard = readMain("ui/screens/PodcastScreenSwipeDeleteCard.kt")
        val liveFn = swipeCard.let { KotlinAst.functionTail(it, "SwipePodcastDeleteCardWithLivePlayback") }
        assertTrue(liveFn.hasCode("isCurrentPodcast"))
        assertTrue(liveFn.hasCode("if (isCurrentPodcast) livePlayback else PodcastListIdlePlaybackState"))
        assertFalse(
            "暂停的当前卡片不得因 isPlaying=false 拆成另一套卡片实例",
            liveFn.hasCode("if (useLivePlayback)"),
        )
        assertEquals(1, Regex("SwipePodcastDeleteCard\\(").findAll(liveFn).count())
        val call = screen.substringAfter("SwipePodcastDeleteCardWithLivePlayback(")
            .substringBefore("onPlayPause = {")
        assertTrue(call.hasCode("isCurrentPodcast = entry.id == currentPlayingPodcastId"))
        assertFalse(call.hasCode("transportPlayback.isPlaying"))
        assertFalse(call.hasCode("autoContinueCountdownSec != null"))
    }

    @Test
    fun fullScreen_keepsSliderOutsideTrackCrossfade() {
        val full = readMain("ui/screens/PodcastFullScreen.kt")
        val host = full.let { KotlinAst.functionTail(it, "PodcastFullScreenTrackAndControls") }
        assertTrue(host.hasCode("Crossfade("))
        assertTrue(host.hasCode("PlaybackControlsSection("))
        assertTrue(host.hasCode("subtitleClockMs"))
        // PlaybackControlsSection 已拆到 PodcastFullScreenPlaybackControls.kt；TrackBody 为全屏文件末函数
        val body = full.substringAfter("private fun PodcastFullScreenTrackBody")
        assertFalse(
            "字幕 Crossfade 内不得再挂进度滑块，否则切歌会重挂并瞬移",
            body.hasCode("UnifiedSlider("),
        )
        assertFalse(body.hasCode("PlaybackControlsSection("))
        val controls = readMain("ui/screens/PodcastFullScreenPlaybackControls.kt")
        assertTrue(controls.hasCode("internal fun PlaybackControlsSection("))
        assertTrue("滑块须只挂在控制区文件", controls.hasCode("UnifiedSlider("))
    }

    @Test
    fun fullScreenLayer_resolvesFollowedEntryInComposition() {
        val layer = readMain("ui/screens/PodcastFullScreenSlideLayer.kt")
        assertTrue(layer.hasCode("resolveExpandedPodcastEntryForPlaybackFollow"))
        assertTrue(layer.hasCode("lastAlignedPlaybackId"))
        assertTrue(layer.hasCode("displayEntry?.let { shown ->"))
    }

    @Test
    fun service_doesNotTouchHomeViewModel() {
        val service = readMain("service/PodcastPlaybackService.kt")
        assertFalse(service.hasCode("HomeViewModel"))
        assertTrue(service.hasCode("PodcastPlaybackEngine"))
        val gateAt = service.indexOf("startupGate.awaitReady()")
        assertTrue("引擎须在 StartupGate 就绪后才创建", gateAt >= 0 && gateAt < service.indexOf("PodcastPlaybackEngine("))
        val onDestroy = service.substringAfter("override fun onDestroy()")
        val unbindAt = onDestroy.indexOf("podcastPlaybackStateStore.unbindEngine(this)")
        val engineOnly = onDestroy.indexOf("if (current != null)")
        assertTrue(unbindAt > engineOnly)
        assertTrue(onDestroy.substring(engineOnly, unbindAt).hasCode("engine = null"))
        val bgm = readMain("data/podcast/PodcastBgmCoordinator.kt")
        assertFalse(
            "暂停 BGM 不得只在 isPlaying 时才 pause，缓冲态会漏停",
            bgm.hasCode("if (player.isPlaying) player.pause()"),
        )
        assertFalse(
            "循环绕回 position==0 不得 seek，会概率性卡 1–2 秒",
            bgm.hasCode("currentPosition == 0"),
        )
        assertTrue(bgm.hasCode("PodcastBgmClockPolicy"))
        assertTrue(bgm.hasCode("PodcastBgmTransportPolicy"))
        assertTrue(bgm.hasCode("PodcastBgmTimelinePolicy.bgmStartMs"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
