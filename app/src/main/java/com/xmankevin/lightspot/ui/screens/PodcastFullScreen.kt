package com.xmankevin.lightspot.ui.screens

import android.annotation.SuppressLint
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.animateScrollBy
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import android.os.SystemClock
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.UnifiedFavoriteCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import kotlin.math.abs
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.ui.business.PodcastFullscreenSubtitleText
import com.xmankevin.lightspot.ui.business.rememberCurrentPodcastProgressMs
import com.xmankevin.lightspot.native.SystemTtsService
import com.xmankevin.lightspot.data.llm.orchestration.dailyPodcastDisplayTitle
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedContentFadeDurationMs
import com.xmankevin.lightspot.ui.theme.ForceLightSpotDarkContent
import com.xmankevin.lightspot.ui.unified.glass.LocalSampleExistingTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.fade.fadeVerticalEdgesToBackground

/** 字幕高亮颜色时长与资讯卡片列表进场一致。位移用同一套弹簧，不另写一套时长。 */
private const val SubtitleHighlightColorDurationMs = com.xmankevin.lightspot.ui.unified.CardListSoftEnterFadeMs
private val SubtitleListScrollSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow,
)
private val SubtitleColorTween = com.xmankevin.lightspot.ui.unified.SubtitleHighlightColorSpec
private val SubtitleScaleSpec = com.xmankevin.lightspot.ui.unified.SubtitleHighlightScaleSpec
private val SubtitleAnchorTopPadding = 32.dp
private val SubtitleParagraphSpacing = 20.dp
private const val SubtitleCurrentScale = 1.04f
internal const val SubtitleMaxSegments = 180
internal const val SubtitleMinSegmentChars = 12

internal fun buildPodcastSubtitleSegmentKey(
    text: String,
    startMs: Long?,
    index: Int,
): String {
    // 必须含 index：多段字幕可能对应同一 startMs（整除/零字节轮次），否则 LazyColumn key 冲突会出现多段同亮/错位。
    return if (startMs != null) "subtitle_${index}_$startMs" else "subtitle_${index}_${text.hashCode()}"
}

internal fun shouldBlockUnderlyingTouchWhenPodcastFullScreenVisible(
    isVisible: Boolean,
    isEmbeddedInDoublePane: Boolean = false,
): Boolean = isVisible && !isEmbeddedInDoublePane

/**
 * 仅用于**当前播放段**行的最小高度：容纳「非高亮 body」与「高亮 title + graphicsLayer 纵向缩放」后的绘制高度，
 * 减轻切段时该行测量突变带来的锚点偏移；其它段落不应用此高度，以保持 [SubtitleParagraphSpacing] 的段落间距观感。
 */
internal fun computeSubtitleSlotMinHeightPx(
    bodyHeightPx: Int,
    titleHeightPx: Int,
    highlightScale: Float
): Int {
    val scaledTitle = ceil(titleHeightPx * highlightScale.toDouble()).toInt()
    return maxOf(bodyHeightPx, scaledTitle)
}

private data class PodcastFullTitleAnimKey(val id: String, val title: String)

/**
 * 将 script 按句号、问号、叹号等句末边界拆段，便于与播放进度对齐。
 * D7：不再按逗号细切，避免生成「，\n」式过碎字幕与断续听感。
 */

/**
 * 全屏播客播放界面，含歌词滚动与播放控制。
 *
 * 共享元素过渡：若需从 UnifiedPodcastCard 过渡到此界面，需在父级使用 [UnifiedSharedTransitionLayout]
 * 包裹，并用 [AnimatedContent] 提供 [LocalArticleAnimatedVisibilityScope]，同时在卡片与全屏上
 * 使用相同 key（如 "podcast_\${entry.id}"）标注 sharedElement。
 */
@Composable
@SuppressLint("ModifierParameter")
fun PodcastFullScreen(
    entry: PodcastEntry,
    playbackState: PlaybackState,
    /** 非空时：切歌仅对字幕区做 [Crossfade]，底部进度条保持同一滑块实例并平滑跟到记忆/起点。 */
    trackQueue: List<PodcastEntry>? = null,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onBack: () -> Unit,
    onSkipPrevious: (() -> Unit)? = null,
    onSkipNext: (() -> Unit)? = null,
    onSpeedChange: (Float) -> Unit = {},
    onToggleFavorite: ((PodcastEntry) -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** 横屏父子级下，本页在未选中 TAB 仍保持组合（避免切 TAB 误放进场动画）；为 false 时不接管返回键，避免抢隐藏 TAB 的返回。 */
    backHandlingEnabled: Boolean = true,
    /** 是否向 shell 注册顶栏 Haze/Backdrop；横屏左栏仍可见时须 false，避免覆盖父级 Menu 采样。 */
    reportShellChrome: Boolean = backHandlingEnabled,
) {
    val adaptiveInfo = LocalAdaptiveInfo.current
    val isEmbeddedInDoublePane = adaptiveInfo?.canUseDoublePane == true
    UnifiedBackHandler(enabled = backHandlingEnabled) { onBack() }

    val displayTitle = when (entry.type) {
        PodcastType.DAILY -> dailyPodcastDisplayTitle(entry.dailyDate)
        else -> entry.title
    }
    val titleAnimTarget = remember(entry.id, displayTitle) {
        PodcastFullTitleAnimKey(entry.id, displayTitle)
    }
    // 页内采样源：UnifiedMenu 背板须采样本页（字幕/控制区），经 UnifiedTopBarPageShell 登记 shell chrome。
    // 流动色底上，顶栏和正文固定走暗色方案，避免亮色字色融进背景。
    CompositionLocalProvider(LocalSampleExistingTopBarBackdrop provides true) {
    ForceLightSpotDarkContent {
    UnifiedTopBarPageShell(
        // 色场往外多画了一圈给模糊核采样；屏上一律裁在本页内，横屏不跨分割线、不盖侧栏。
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
        reportShellChrome = reportShellChrome,
        backplateAlpha = 0f,
        topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                onBack = onBack,
                backIcon = Icons.Default.ExpandMore,
                backContentDescription = "收起",
                backCliHitId = "podcast.player.collapse",
                title = null,
                titleContent = {
                    AnimatedContent(
                        targetState = titleAnimTarget,
                        transitionSpec = {
                            fadeIn(
                                animationSpec = tween(
                                    UnifiedContentFadeDurationMs,
                                    easing = LinearOutSlowInEasing
                                )
                            ) togetherWith fadeOut(
                                animationSpec = tween(
                                    UnifiedContentFadeDurationMs,
                                    easing = LinearOutSlowInEasing
                                )
                            )
                        },
                        label = "podcastFullScreenTitle"
                    ) { state ->
                        DisplayText(
                            text = state.title,
                            kind = DisplayTextKind.Title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 18.sp,
                                lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            textAlign = TextAlign.Start
                        )
                    }
                },
                actions = {
                    if (onToggleFavorite != null) {
                        UnifiedFavoriteCircleButton(
                            isFavorite = entry.isFavorite,
                            onClick = { onToggleFavorite(entry) },
                            chromeProfile = UnifiedChromeProfile.PodcastTransport,
                            cliId = "podcast.player.favorite",
                        )
                    }
                },
            )
        },
        content = {
            PodcastFullscreenColorField(entry, playing = playbackState.isPlaying)
        },
        behindChrome = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clipToBounds(),
            ) {
            com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer(
                barColor = Color.Transparent,
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                preferTopBarBackdrop = true,
                enableLens = false,
            )
            }
        },
        overlay = { topBarHeight ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = topBarHeight),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (shouldBlockUnderlyingTouchWhenPodcastFullScreenVisible(
                                    isVisible = true,
                                    isEmbeddedInDoublePane = isEmbeddedInDoublePane,
                                )) {
                                Modifier.clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                    onClick = {}
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    PodcastFullScreenTrackAndControls(
                        entry = entry,
                        playbackState = playbackState,
                        trackQueue = trackQueue,
                        onPlayPause = onPlayPause,
                        onSeek = onSeek,
                        onSkipPrevious = onSkipPrevious,
                        onSkipNext = onSkipNext,
                        onSpeedChange = onSpeedChange,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
        },
    )
    }
    }
}

@Composable
private fun PodcastFullScreenTrackAndControls(
    entry: PodcastEntry,
    playbackState: PlaybackState,
    trackQueue: List<PodcastEntry>?,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipPrevious: (() -> Unit)?,
    onSkipNext: (() -> Unit)?,
    onSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableLongStateOf(0L) }
    var pendingTapSeekMs by remember { mutableLongStateOf(-1L) }
    var dragChangeCount by remember { mutableLongStateOf(0L) }
    val isCurrentPodcast = playbackState.currentPodcastId == entry.id
    val isPlaying = isCurrentPodcast && playbackState.isPlaying
    val currentMs = rememberCurrentPodcastProgressMs(
        isCurrentPodcast = isCurrentPodcast,
        entryId = entry.id,
    )
    val totalMs = if (isCurrentPodcast && playbackState.totalDurationMs > 0) {
        playbackState.totalDurationMs
    } else {
        entry.audioDurationMs ?: 0L
    }
    val displayCurrentMs = when {
        isDragging -> dragPositionMs
        pendingTapSeekMs >= 0 -> pendingTapSeekMs
        else -> currentMs
    }
    val sliderValue = if (totalMs > 0) displayCurrentMs.toFloat() / totalMs.toFloat() else 0f
    LaunchedEffect(currentMs, pendingTapSeekMs) {
        if (pendingTapSeekMs >= 0 && abs(currentMs - pendingTapSeekMs) <= 2000L) {
            pendingTapSeekMs = -1L
        }
    }
    Column(modifier = modifier) {
        if (trackQueue != null) {
            Crossfade(
                targetState = entry.id,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                animationSpec = tween(260, easing = FastOutSlowInEasing),
                label = "podcastTrackInner",
            ) { trackId ->
                val trackEntry = trackQueue.firstOrNull { it.id == trackId } ?: entry.takeIf { it.id == trackId }
                if (trackEntry != null) {
                    PodcastFullScreenTrackBody(
                        entry = trackEntry,
                        playbackState = playbackState,
                        onPlayPause = onPlayPause,
                        onSeek = onSeek,
                        subtitleClockMs = if (trackEntry.id == entry.id) displayCurrentMs else null,
                    )
                } else {
                    Box(Modifier.fillMaxSize())
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                PodcastFullScreenTrackBody(
                    entry = entry,
                    playbackState = playbackState,
                    onPlayPause = onPlayPause,
                    onSeek = onSeek,
                    subtitleClockMs = displayCurrentMs,
                )
            }
        }
        PlaybackControlsSection(
            isPlaying = isPlaying,
            displayCurrentMs = displayCurrentMs,
            totalMs = totalMs,
            autoContinueCountdownSec = if (isCurrentPodcast) playbackState.autoContinueCountdownSec else null,
            sliderValue = sliderValue,
            isDragging = isDragging,
            onSliderValueChange = { fraction ->
                isDragging = true
                dragChangeCount += 1L
                dragPositionMs = (fraction * totalMs).toLong()
            },
            onSliderValueChangeFinished = {
                val targetMs = dragPositionMs
                isDragging = false
                val isTapSeek = dragChangeCount <= 1L
                pendingTapSeekMs = if (isTapSeek) targetMs else -1L
                dragChangeCount = 0L
                onSeek(targetMs)
            },
            onPlayPause = onPlayPause,
            onSkipPrevious = onSkipPrevious,
            onSkipNext = onSkipNext,
            onSeekBack10 = { onSeek((displayCurrentMs - 10_000).coerceAtLeast(0L)) },
            onSeekForward10 = { onSeek((displayCurrentMs + 10_000).coerceAtMost(totalMs)) },
            currentSpeed = playbackState.playbackSpeed,
            onSpeedChange = onSpeedChange,
            onShareText = { sharePodcastSubtitleText(context, entry, scope) },
            onShareAudio = { sharePodcastAudioFile(context, entry, scope) },
        )
    }
}

@Composable
private fun PodcastFullScreenTrackBody(
    entry: PodcastEntry,
    playbackState: PlaybackState,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    subtitleClockMs: Long?,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var systemTtsSubtitleGender by remember { mutableStateOf<String?>(null) }
    var systemTtsGenderRefresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (entry.style == PodcastStyle.SINGLE_NARRATE) {
            systemTtsGenderRefresh++
        }
    }
    LaunchedEffect(entry.style, entry.id, systemTtsGenderRefresh) {
        if (entry.style == PodcastStyle.SINGLE_NARRATE) {
            systemTtsSubtitleGender =
                SystemTtsService.inferSubtitleGenderLabelFromSystemDefaultVoice(context)
        } else {
            systemTtsSubtitleGender = null
        }
    }

    val isCurrentPodcast = playbackState.currentPodcastId == entry.id
    val isPlaying = isCurrentPodcast && playbackState.isPlaying
    val currentMs = rememberCurrentPodcastProgressMs(isCurrentPodcast = isCurrentPodcast, entryId = entry.id)
    val totalMs = if (isCurrentPodcast && playbackState.totalDurationMs > 0) {
        playbackState.totalDurationMs
    } else {
        entry.audioDurationMs ?: 0L
    }
    /** 仅当「本条即当前播放且已知正时长」时，才用进度映射字幕段，避免非当前条目用 currentMs=0 误映射到首段。 */
    val hasPlaybackAnchorForSubtitle = isCurrentPodcast && totalMs > 0L

    val (segments, roundsForDisplay) = remember(entry.script, entry.rounds) {
        val rounds = entry.rounds
        if (!rounds.isNullOrEmpty()) {
            val nonEmptyRounds = rounds.filter { it.text.trim().isNotEmpty() }
            // 只要有 rounds 就与 nonEmptyRounds 一一对应，禁止 compact：否则 segments 条数变少、与 rounds[i] / 时间轴错位，出现多段同时处于「邻段高亮带」。
            val segs = nonEmptyRounds.map { it.text.trim() }
            if (segs.isEmpty()) {
                val fallback = parseScriptToSegments(entry.script)
                (if (fallback.isEmpty() && !entry.script.isNullOrBlank()) listOf(entry.script.trim()) else fallback) to null
            } else {
                segs to nonEmptyRounds
            }
        } else {
            val parsed = parseScriptToSegments(entry.script)
            (if (parsed.isEmpty() && !entry.script.isNullOrBlank()) listOf(entry.script.trim()) else parsed) to null
        }
    }
    val segmentStartMs = remember(segments, entry.rounds, entry.preRoundAudioBytes, totalMs) {
        val allRounds = entry.rounds
        if (allRounds != null && allRounds.isNotEmpty() && allRounds.any { it.audioByteSize > 0 }) {
            segmentStartTimesMsFromAllRounds(allRounds, entry.preRoundAudioBytes ?: 0L, totalMs)
        } else {
            segmentStartTimesMs(segments, totalMs)
        }
    }
    val totalAudioBytes = remember(entry.rounds, entry.preRoundAudioBytes) {
        (entry.preRoundAudioBytes ?: 0L) + (entry.rounds?.sumOf { it.audioByteSize } ?: 0L)
    }
    val roundStartGlobalBytes = remember(entry.rounds, entry.preRoundAudioBytes) {
        computeNonEmptyRoundStartGlobalBytes(entry.rounds.orEmpty(), entry.preRoundAudioBytes ?: 0L)
    }
    val subtitleLines = remember(
        segments,
        segmentStartMs,
        totalMs,
        roundsForDisplay,
        entry.rounds,
        entry.preRoundAudioBytes,
        totalAudioBytes,
        roundStartGlobalBytes,
    ) {
        buildSubtitleDisplayLines(
            segments,
            segmentStartMs,
            totalMs,
            roundsForDisplay,
            roundStartGlobalBytes,
            totalAudioBytes,
        ).map { line -> line.copy(text = formatPodcastSubtitleText(line.text)) }
    }
    /** 每行对应估算的「本句起点」毫秒，用于进度映射到高亮行（同段拆行时与 [SubtitleDisplayLine.startMs] 不同）。 */
    val subtitleLineStartMs = remember(subtitleLines) {
        subtitleLines.map { it.seekMs }
    }

    val displayCurrentMs = subtitleClockMs ?: currentMs
    val currentSegmentIndex = when {
        !hasPlaybackAnchorForSubtitle -> -1
        subtitleLines.isEmpty() -> -1
        else -> indexOfSegmentForTimeMs(displayCurrentMs, subtitleLineStartMs, totalMs)
    }
    val latestCurrentSegmentIndex by rememberUpdatedState(currentSegmentIndex)
    var userTappedIndex by remember { mutableIntStateOf(-1) }
    var subtitleSeekLanded by remember { mutableStateOf(false) }
    val effectiveCurrentIndex = when {
        !hasPlaybackAnchorForSubtitle -> -1
        userTappedIndex >= 0 -> userTappedIndex
        else -> currentSegmentIndex
    }
    // 点击锚定：播放中随 currentSegmentIndex 推进释放；暂停时仍按逻辑段 [startMs, nextSegStart) 边界释放。
    PodcastSubtitleTapAnchorEffect(
        userTappedIndex = userTappedIndex,
        onUserTappedIndex = { userTappedIndex = it },
        seekLanded = subtitleSeekLanded,
        onSeekLanded = { subtitleSeekLanded = it },
        currentSegmentIndex = currentSegmentIndex,
        isPlaying = isPlaying,
        displayCurrentMs = displayCurrentMs,
        subtitleLines = subtitleLines,
        totalMs = totalMs,
    )

    val listState = remember(entry.id) {
        podcastFullScreenListStateMemory.getOrPut(entry.id) { LazyListState() }
    }
    var placedThisEntry by remember(entry.id) { mutableStateOf(false) }
    val isUserDraggingSubtitle by listState.interactionSource.collectIsDraggedAsState()
    var userScrollActive by remember { mutableStateOf(false) }
    var lastUserScrollTime by remember { mutableLongStateOf(0L) }
    val anchorPxFallback = remember(density) { with(density) { SubtitleAnchorTopPadding.roundToPx() } }

    suspend fun snapSubtitleRowToAnchor(segmentIndex: Int) {
        if (segmentIndex !in subtitleLines.indices) return
        suspend fun alignOnce() {
            var info = listState.layoutInfo
            var itemInfo = info.visibleItemsInfo.find { it.index == segmentIndex }
            if (itemInfo == null) {
                listState.animateScrollToItem(segmentIndex, scrollOffset = 0)
                awaitFrame()
                info = listState.layoutInfo
                itemInfo = info.visibleItemsInfo.find { it.index == segmentIndex }
            }
            if (itemInfo == null) {
                val beforePad = listState.layoutInfo.beforeContentPadding.takeIf { it > 0 } ?: anchorPxFallback
                val firstSegmentOffset = if (segmentIndex == 0) 0 else -beforePad
                listState.animateScrollToItem(segmentIndex, scrollOffset = firstSegmentOffset)
                awaitFrame()
                info = listState.layoutInfo
                itemInfo = info.visibleItemsInfo.find { it.index == segmentIndex } ?: return
            }
            val beforePad = info.beforeContentPadding.takeIf { it > 0 } ?: anchorPxFallback
            val anchorTopInContent = info.viewportStartOffset + beforePad
            val deltaPx = (itemInfo.offset - anchorTopInContent).toFloat()
            if (kotlin.math.abs(deltaPx) >= 0.5f) {
                listState.animateScrollBy(deltaPx, animationSpec = SubtitleListScrollSpec)
            }
        }
        alignOnce()
        awaitFrame()
        alignOnce()
    }

    suspend fun placeSubtitleRowNow(segmentIndex: Int) {
        if (segmentIndex !in subtitleLines.indices) return
        if (segmentIndex == 0) {
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) listState.scrollToItem(0)
            return
        }
        val beforePad = listState.layoutInfo.beforeContentPadding.takeIf { it > 0 } ?: anchorPxFallback
        listState.scrollToItem(segmentIndex, scrollOffset = -beforePad)
    }

    // 用户手势开始时进入“用户浏览字幕中”
    LaunchedEffect(isUserDraggingSubtitle) {
        if (isUserDraggingSubtitle) {
            userScrollActive = true
        }
    }

    // 用户浏览态下，只要检测到“未拖拽且未滚动”，就刷新停止时间（含惯性结束）。
    // 用 elapsedRealtime 防止系统时钟变化影响 5 秒计时。
    LaunchedEffect(listState.isScrollInProgress, userScrollActive) {
        if (userScrollActive && !isUserDraggingSubtitle && !listState.isScrollInProgress) {
            lastUserScrollTime = SystemClock.elapsedRealtime()
        }
    }

    val resumeAnchorIndex by rememberUpdatedState(currentSegmentIndex)
    val resumeUserScroll by rememberUpdatedState(userScrollActive)
    val resumeDragging by rememberUpdatedState(isUserDraggingSubtitle)

    // 回到前台后补锚，避免退后台期间布局变化导致字幕错位。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            delay(48L)
            if (resumeUserScroll || resumeDragging) return@launch
            if (resumeAnchorIndex !in subtitleLines.indices) return@launch
            if (!listState.isScrollInProgress) {
                snapSubtitleRowToAnchor(resumeAnchorIndex)
            }
        }
    }

    LaunchedEffect(entry.id, isCurrentPodcast) {
        userTappedIndex = -1
        userScrollActive = false
    }

    // 跟随时用 snapSubtitleRowToAnchor（含位移动画）锚定到 32dp；依赖 effectiveCurrentIndex 覆盖点击段与播放段。
    LaunchedEffect(
        effectiveCurrentIndex,
        userScrollActive,
        isUserDraggingSubtitle,
        entry.id,
        subtitleLines.size
    ) {
        if (subtitleLines.isEmpty()) return@LaunchedEffect
        if (userScrollActive || isUserDraggingSubtitle) return@LaunchedEffect
        if (effectiveCurrentIndex !in subtitleLines.indices) return@LaunchedEffect
        if (!placedThisEntry) {
            placeSubtitleRowNow(effectiveCurrentIndex)
            placedThisEntry = true
        } else {
            snapSubtitleRowToAnchor(effectiveCurrentIndex)
        }
    }

    // 根治：采用轮询状态机，避免 LaunchedEffect 竞争/取消导致“必现不回锚”。
    // 只要用户进入过浏览态，停止交互累计满 5 秒且当前静止，就一定执行一次回锚。
    LaunchedEffect(userScrollActive) {
        if (!userScrollActive) return@LaunchedEffect
        while (userScrollActive) {
            val stoppedAt = lastUserScrollTime
            val idleEnough = stoppedAt > 0L && (SystemClock.elapsedRealtime() - stoppedAt) >= 5000L
            val idleNow = !isUserDraggingSubtitle && !listState.isScrollInProgress
            val targetSegmentIndex = latestCurrentSegmentIndex
            if (idleEnough && idleNow && targetSegmentIndex in subtitleLines.indices) {
                snapSubtitleRowToAnchor(targetSegmentIndex)
                userScrollActive = false
                break
            }
            delay(120L)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val halfContainerHeight = maxHeight / 2
                val textMeasurer = rememberTextMeasurer()
                val subtitleBodyStyle = MaterialTheme.typography.bodyMedium
                val subtitleTitleStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .fadeVerticalEdgesToBackground(32.dp),
                    contentPadding = PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = SubtitleAnchorTopPadding,
                        bottom = halfContainerHeight,
                    ),
                    verticalArrangement = Arrangement.spacedBy(SubtitleParagraphSpacing)
                ) {
                val rounds = roundsForDisplay
                itemsIndexed(
                    items = subtitleLines,
                    key = { index, line ->
                        buildPodcastSubtitleSegmentKey(
                            text = line.text,
                            startMs = line.seekMs,
                            index = index
                        )
                    }
                ) { index, line ->
                    val text = line.text
                    val distanceToCurrent = if (effectiveCurrentIndex < 0) Int.MAX_VALUE else abs(index - effectiveCurrentIndex)
                    val isCurrent = distanceToCurrent == 0
                    val inActiveBand = isCurrent
                    fun onSegmentClick() {
                        userScrollActive = false
                        subtitleSeekLanded = false
                        userTappedIndex = index
                        scope.launch { listState.scroll(MutatePriority.UserInput) { } }
                        onSeek(line.seekMs)
                        if (!isPlaying) onPlayPause()
                    }
                    val bodyText = stripLeadingSpeakerGenderPrefix(text)
                    val srcIdx = line.sourceSegmentIndex
                    val fromRound = rounds?.getOrNull(srcIdx)?.let { round ->
                        speakerGenderLabel(round.speaker.orEmpty(), entry.style, srcIdx)
                    }
                    val singleNarrateFallback =
                        if (entry.style == PodcastStyle.SINGLE_NARRATE) systemTtsSubtitleGender ?: "女" else null
                    val speakerLabel = when {
                        entry.style == PodcastStyle.SINGLE_NARRATE ->
                            fromRound ?: singleNarrateFallback ?: "女"
                        else -> fromRound ?: singleNarrateFallback
                    }
                    val displayText = when {
                        speakerLabel != null && shouldShowPodcastSpeakerLabel(entry.style, line) ->
                            "$speakerLabel：$bodyText"
                        else -> bodyText
                    }
                    val targetColor = when {
                        isCurrent -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                    }
                    val color by animateColorAsState(
                        targetValue = targetColor,
                        animationSpec = if (inActiveBand) SubtitleColorTween else snap(),
                        label = "subtitleColor"
                    )
                    val blurRadius by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (isCurrent) 0.dp else 0.6.dp,
                        animationSpec = tween(SubtitleHighlightColorDurationMs),
                        label = "subtitleBlur",
                    )
                    val targetScale = when {
                        isCurrent -> SubtitleCurrentScale
                        else -> 1f
                    }
                    val scale by animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = if (inActiveBand) SubtitleScaleSpec else snap(),
                        label = "subtitleScale"
                    )
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val slotMinPx = remember(
                            displayText,
                            constraints.maxWidth,
                            subtitleBodyStyle,
                            subtitleTitleStyle,
                            density
                        ) {
                            val maxW = constraints.maxWidth.coerceAtLeast(1)
                            val bodyH = textMeasurer.measure(
                                text = AnnotatedString(displayText),
                                style = subtitleBodyStyle,
                                constraints = Constraints(maxWidth = maxW)
                            ).size.height
                            val titleH = textMeasurer.measure(
                                text = AnnotatedString(displayText),
                                style = subtitleTitleStyle,
                                constraints = Constraints(maxWidth = maxW)
                            ).size.height
                            computeSubtitleSlotMinHeightPx(bodyH, titleH, SubtitleCurrentScale)
                        }
                        val slotMinDp = with(density) { slotMinPx.toDp() }
                        Box(
                            modifier = Modifier
                                .animateItem(placementSpec = com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec, fadeInSpec = com.xmankevin.lightspot.ui.unified.ListItemFadeInSpec, fadeOutSpec = com.xmankevin.lightspot.ui.unified.ListItemFadeOutSpec)
                                .fillMaxWidth()
                                .then(
                                    if (isCurrent) Modifier.heightIn(min = slotMinDp) else Modifier
                                )
                                .podcastSubtitleLineTap(onDown = { scope.launch { listState.scroll(MutatePriority.UserInput) { } } }, onTap = { onSegmentClick() })
                        ) {
                            PodcastFullscreenSubtitleText(
                                text = displayText,
                                isCurrent = isCurrent,
                                color = color,
                                style = when {
                                    isCurrent -> MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold
                                    )
                                    else -> MaterialTheme.typography.bodyMedium
                                },
                                charEndTimesMs = rounds?.getOrNull(srcIdx)?.charEndTimesMs,
                                positionInLineMs = (displayCurrentMs - line.seekMs).coerceAtLeast(0L),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        clip = false
                                        scaleX = scale
                                        scaleY = scale
                                        transformOrigin = TransformOrigin(0.5f, 0f)
                                    }
                                    .then(
                                        if (blurRadius > 0.5.dp) {
                                            Modifier.blur(blurRadius)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
