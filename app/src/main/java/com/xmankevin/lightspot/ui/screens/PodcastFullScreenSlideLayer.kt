package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.ui.business.LocalPodcastPlayback
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import com.xmankevin.lightspot.ui.adaptive.resolveExpandedPodcastEntryForPlaybackFollow
import com.xmankevin.lightspot.ui.adaptive.shouldFullScreenSkipDrivePlayer
import com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore
import com.xmankevin.lightspot.ui.unified.FluxGrowPage
import com.xmankevin.lightspot.ui.unified.FluxPaneGroupLeaveCoordinator
import com.xmankevin.lightspot.ui.unified.MiniPlayerBeadGlyph
import com.xmankevin.lightspot.ui.unified.PODCAST_MINI_ANCHOR_KEY
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import com.xmankevin.lightspot.data.podcast.resolvePodcastArtworkUri
import kotlinx.coroutines.launch
import java.io.File

/**
 * 全屏页切到相邻条目时写回壳层「展开中的播客」。只由 MainActivity 用 [com.xmankevin.lightspot.LightSpotAppChrome.showExpandedPodcastEntry] 提供；
 * 不在本层另记一份，否则横竖屏换宿主后会退回最初展开的那条。
 */
/** 播客全页层身份：转屏取回入口、大屏右栏整组换 L2 都按它认这一层。 */
internal const val PODCAST_FULL_LAYER = "podcast_full"

internal val LocalPodcastFullScreenShowEntry = staticCompositionLocalOf<(PodcastEntry) -> Unit> {
    error("LocalPodcastFullScreenShowEntry")
}

/**
 * 播客全屏「竖向滑入/滑出」统一层：横竖屏共用，消除两处重复的播放/拖动/切歌/倍速/收藏回调。
 *
 * - 进入从下往上滑、退出从上往下滑（[tween] 260ms，与内容保留窗对齐，保证滑出动画完整）。
 * - [entry] 为空时用上次条目播完退出动画（[lastEntry] 保留）。
 * - 切歌后全局 [entry] 可能晚一帧才跟随；本层在 composition 内按
 *   [com.xmankevin.lightspot.ui.adaptive.resolveExpandedPodcastEntryForPlaybackFollow]
 *   立刻切到新曲，避免滑块先归零。全局状态仍由 MainActivity effect 回写。
 *
 * @param trackQueue 传给 [PodcastFullScreen] 做标题 Crossfade 与上一首/下一首导航；为 null 时无切歌按钮。
 * @param playQueueCandidates 起播时传给 [playPodcastWithProgress] 的候选队列（用于自动续播）。
 * @param artworkUriFor 解析封面 Uri；竖屏从文章页展开时可用文章封面，默认用条目封面。
 * @param zIndex 非空时叠加 zIndex（横屏右栏播客层用 20f 盖在子栈之上）。
 */
@Composable
internal fun PodcastFullScreenSlideLayer(
    visible: Boolean,
    entry: PodcastEntry?,
    trackQueue: List<PodcastEntry>?,
    playQueueCandidates: List<PodcastEntry>,
    playbackState: PlaybackState,
    context: Context,
    playPodcastWithProgress: (
        PodcastEntry,
        File,
        String?,
        Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onBack: () -> Unit,
    onToggleFavorite: (PodcastEntry) -> Unit,
    modifier: Modifier = Modifier,
    artworkUriFor: (PodcastEntry) -> Uri? = { resolvePodcastArtworkUri(context, it) },
    zIndex: Float? = null,
    /** 横屏父子级下未选中 TAB 时本层仍组合但不接管返回键，避免抢隐藏 TAB 的返回；竖屏默认 true。 */
    backHandlingEnabled: Boolean = true,
    /** 是否向 shell 注册顶栏采样；横屏父级仍可见时须 false。 */
    reportShellChrome: Boolean = backHandlingEnabled,
    /** 大屏右栏整组换 L2：本层是新进来的那层时在位出现，由外层行程带进来。 */
    enterByTravel: Boolean = false,
    /** 大屏右栏整组换 L2 时，全页里换条目按两个 L2 入口的方向走。 */
    group: FluxPaneGroupLeaveCoordinator? = null,
) {
    val scope = rememberCoroutineScope()
    val showEntry = LocalPodcastFullScreenShowEntry.current
    var lastEntry by remember { mutableStateOf<PodcastEntry?>(null) }
    var lastAlignedPlaybackId by remember { mutableStateOf<String?>(null) }
    if (entry != null) {
        lastEntry = entry
        if (playbackState.currentPodcastId == entry.id) {
            lastAlignedPlaybackId = entry.id
        }
    }
    val parentShown = entry ?: lastEntry
    val followQueue = if (!trackQueue.isNullOrEmpty()) trackQueue else playQueueCandidates
    val displayEntry = resolveExpandedPodcastEntryForPlaybackFollow(
        shown = parentShown,
        playingId = playbackState.currentPodcastId,
        lastPlaybackIdForExpandFollow = lastAlignedPlaybackId,
        queue = followQueue,
    )
    val layerModifier = modifier
        .fillMaxSize()
        .let { if (zIndex != null) it.zIndex(zIndex) else it }
    val padPane = LocalAdaptiveInfo.current?.canUseDoublePane == true
    val screenCorners = com.xmankevin.lightspot.ui.unified.rememberFluxScreenCorners()
    val portraitCorners = if (
        screenCorners.topStart.value <= 0f && screenCorners.topEnd.value <= 0f &&
        screenCorners.bottomStart.value <= 0f && screenCorners.bottomEnd.value <= 0f
    ) {
        val fallback = com.xmankevin.lightspot.ui.unified.SystemDisplayCornerFallbackDp
        com.xmankevin.lightspot.ui.unified.SystemDisplayCornerRadii(fallback, fallback, fallback, fallback)
    } else {
        screenCorners
    }
    // 横屏切到竖屏后，竖屏这条拉起整段都要带着屏幕圆角，不能是直角片。
    val portraitCornerClip = if (padPane) {
        Modifier
    } else {
        Modifier.clip(com.xmankevin.lightspot.ui.unified.systemDisplayCornerShape(portraitCorners))
    }
    // 转屏会换一棵全页。本层的 remember 记不住上一方向打开的那张卡，要沿用进程里那一层的入口。
    val carriedAnchor = FluxGrowOriginStore.layerAnchor(PODCAST_FULL_LAYER)
    var growKey by rememberSaveable { mutableStateOf<String?>(null) }
    if (
        visible && (
            FluxGrowOriginStore.podcastMiniArmed ||
                FluxGrowOriginStore.isFresh()
            )
    ) {
        growKey = FluxGrowOriginStore.openedAnchorKey
    } else if (visible && growKey == null && carriedAnchor != null) {
        growKey = carriedAnchor
    }
    val stickGrow = growKey != null && (
        com.xmankevin.lightspot.ui.unified.EntryAnchorStore.rect(growKey!!) != null ||
            FluxGrowOriginStore.podcastMiniArmed ||
            growKey == carriedAnchor
        )
    if (stickGrow) {
        FluxGrowPage(
            visible = visible,
            modifier = layerModifier,
            pad = padPane,
            revealsCoveredParent = !padPane,
            hidesCoveredParentWhenSettled = !padPane,
            backEnabled = backHandlingEnabled,
            onBack = onBack,
            sourceRefreshKey = displayEntry?.id,
            startClosed = FluxGrowOriginStore.podcastMiniArmed ||
                FluxGrowOriginStore.isFresh(),
            closeMatchesOpen = true,
            dissolveToMiniPlayer = FluxGrowOriginStore.podcastMiniArmed ||
                growKey == PODCAST_MINI_ANCHOR_KEY,
            anchorIdentity = PODCAST_FULL_LAYER,
            enterByTravel = enterByTravel,
            fallbackAnchorKey = growKey,
            endFadeEarly = playbackState.currentPodcastId == null,
            forcedCorners = if (padPane) null else portraitCorners,
            onCloseFinished = {
                FluxGrowOriginStore.podcastMiniArmed = false
                growKey = null
                FluxGrowOriginStore.restoreContentAnchor()
            },
            closingGlyph = { iconFraction ->
                MiniPlayerBeadGlyph(
                    progress = if (playbackState.totalDurationMs > 0L) {
                        playbackState.currentPositionMs.toFloat() / playbackState.totalDurationMs.toFloat()
                    } else {
                        0f
                    },
                    isPlaying = playbackState.isPlaying,
                    iconFraction = iconFraction,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        ) {
            com.xmankevin.lightspot.ui.unified.FluxColumnSwitch(
                targetState = displayEntry,
                contentKey = { it?.id },
                modifier = Modifier.fillMaxSize(),
                group = group,
            ) { switchedEntry ->
            PodcastFullScreenLayerBody(
                displayEntry = switchedEntry,
                playbackState = playbackState,
                trackQueue = trackQueue,
                playQueueCandidates = playQueueCandidates,
                context = context,
                playPodcastWithProgress = playPodcastWithProgress,
                onBack = onBack,
                onToggleFavorite = onToggleFavorite,
                artworkUriFor = artworkUriFor,
                backHandlingEnabled = backHandlingEnabled,
                reportShellChrome = reportShellChrome,
                scope = scope,
                showEntry = showEntry,
            )
            }
        }
    } else {
    AnimatedVisibility(
        visible = visible,
        modifier = layerModifier,
        enter = if (enterByTravel) {
            androidx.compose.animation.EnterTransition.None
        } else {
            slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(FluxFrameMotionPolicy.PODCAST_GROW_MS),
            ) + fadeIn(tween(FluxFrameMotionPolicy.PODCAST_GROW_MS))
        },
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(FluxFrameMotionPolicy.PODCAST_GROW_MS),
        ) + fadeOut(tween(durationMillis = FluxFrameMotionPolicy.PODCAST_GROW_MS - 40, delayMillis = 40)),
        label = "podcastFullScreenSlideLayer",
    ) {
        Box(Modifier.fillMaxSize().then(portraitCornerClip)) {
        PodcastFullScreenLayerBody(
            displayEntry = displayEntry,
            playbackState = playbackState,
            trackQueue = trackQueue,
            playQueueCandidates = playQueueCandidates,
            context = context,
            playPodcastWithProgress = playPodcastWithProgress,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite,
            artworkUriFor = artworkUriFor,
            backHandlingEnabled = backHandlingEnabled,
            reportShellChrome = reportShellChrome,
            scope = scope,
            showEntry = showEntry,
        )
        }
    }
    }
}

@Composable
private fun PodcastFullScreenLayerBody(
    displayEntry: PodcastEntry?,
    playbackState: PlaybackState,
    trackQueue: List<PodcastEntry>?,
    playQueueCandidates: List<PodcastEntry>,
    context: Context,
    playPodcastWithProgress: (
        PodcastEntry,
        File,
        String?,
        Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onBack: () -> Unit,
    onToggleFavorite: (PodcastEntry) -> Unit,
    artworkUriFor: (PodcastEntry) -> Uri?,
    backHandlingEnabled: Boolean,
    reportShellChrome: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
    showEntry: (PodcastEntry) -> Unit,
) {
        displayEntry?.let { shown ->
            val controller = LocalPodcastPlayback.current
            PodcastFullScreen(
                entry = shown,
                playbackState = playbackState,
                trackQueue = trackQueue,
                backHandlingEnabled = backHandlingEnabled,
                reportShellChrome = reportShellChrome,
                onPlayPause = {
                    controller.handleEntryPrimaryTransport(
                        entryId = shown.id,
                        scope = scope,
                        playDifferentEntry = {
                            shown.audioFilePath?.let { path ->
                                val file = File(context.filesDir, path)
                                if (file.exists()) {
                                    playPodcastWithProgress(
                                        shown,
                                        file,
                                        shown.articleTitle ?: shown.title,
                                        artworkUriFor(shown),
                                        playbackState.currentPodcastId,
                                        playbackState.currentPositionMs,
                                        playQueueCandidates,
                                    )
                                }
                            }
                        },
                    )
                },
                onSeek = { positionMs ->
                    val file = shown.audioFilePath?.let { File(context.filesDir, it) }
                    if (file != null && file.exists()) {
                        scope.launch {
                            val sp = controller.currentPlaybackSpeed()
                            controller.seekToOrLoad(
                                shown.id,
                                file,
                                positionMs,
                                shown.articleTitle ?: shown.title,
                                artworkUriFor(shown),
                                playbackSpeed = sp,
                            )
                        }
                    }
                },
                onBack = onBack,
                onSkipPrevious = trackQueue?.let { lst ->
                    val idx = lst.indexOfFirst { it.id == shown.id }
                    if (idx > 0) {
                        {
                            val prev = lst[idx - 1]
                            if (!shouldFullScreenSkipDrivePlayer(playbackState.currentPodcastId, shown.id)) {
                                showEntry(prev)
                            } else scope.launch {
                                controller.crossfadeAroundWithSettings(switchWithoutWaitingFadeOut = true) {
                                    val advanced = controller.seekToPreviousMediaItemIfAvailable()
                                    if (!advanced) {
                                        prev.audioFilePath?.let { path ->
                                            val f = File(context.filesDir, path)
                                            if (f.exists()) {
                                                playPodcastWithProgress(
                                                    prev,
                                                    f,
                                                    prev.articleTitle ?: prev.title,
                                                    artworkUriFor(prev),
                                                    playbackState.currentPodcastId,
                                                    playbackState.currentPositionMs,
                                                    lst,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        null
                    }
                },
                onSkipNext = trackQueue?.let { lst ->
                    val idx = lst.indexOfFirst { it.id == shown.id }
                    if (idx >= 0 && idx < lst.size - 1) {
                        {
                            val next = lst[idx + 1]
                            if (!shouldFullScreenSkipDrivePlayer(playbackState.currentPodcastId, shown.id)) {
                                showEntry(next)
                            } else scope.launch {
                                controller.crossfadeAroundWithSettings(switchWithoutWaitingFadeOut = true) {
                                    val advanced = controller.seekToNextMediaItemIfAvailable()
                                    if (!advanced) {
                                        next.audioFilePath?.let { path ->
                                            val f = File(context.filesDir, path)
                                            if (f.exists()) {
                                                playPodcastWithProgress(
                                                    next,
                                                    f,
                                                    next.articleTitle ?: next.title,
                                                    artworkUriFor(next),
                                                    playbackState.currentPodcastId,
                                                    playbackState.currentPositionMs,
                                                    lst,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        null
                    }
                },
                onSpeedChange = { speed ->
                    scope.launch {
                        controller.setPlaybackSpeed(speed)
                        if (playbackState.currentPodcastId == shown.id) {
                            controller.setPlaybackSpeed(speed)
                        }
                    }
                },
                onToggleFavorite = onToggleFavorite,
            )
        }
}

