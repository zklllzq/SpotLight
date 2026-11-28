package com.xmankevin.lightspot.ui.screens

import android.annotation.SuppressLint
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import com.xmankevin.lightspot.ui.unified.captureForDialog
import com.xmankevin.lightspot.ui.unified.rememberDialogTriggerCenterHolder
import com.xmankevin.lightspot.ui.unified.trackDialogTriggerCenter
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.adaptive.FlushLiveSizeAfterPaneDragIdle
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.adaptive.shouldSkipPaneDragSizeSnapshot
import com.xmankevin.lightspot.ui.business.UnifiedPodcastCard
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.TopBarFilterChipSpacing
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionColor
import kotlinx.coroutines.channels.Channel
import com.xmankevin.lightspot.ui.business.feed.shouldCollapseSwipe
import com.xmankevin.lightspot.ui.business.feed.swipeRevealWidth
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/** 列表中非当前播放项使用稳定快照，避免 position 轮询触发全列表重组。 */
private val PodcastListIdlePlaybackState = PlaybackState()

// ── 左滑出现删除按钮的播客卡片（与资讯首页 SwipeActionCard 的滑动与恢复效果一致） ─────

private val PodcastCardRadius = 20.dp

@Composable
@SuppressLint("ModifierParameter")
internal fun SwipePodcastDeleteCardWithLivePlayback(
    entry: PodcastEntry,
    isCurrentPodcast: Boolean,
    livePlayback: PlaybackState,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onExpand: () -> Unit,
    onRetry: () -> Unit,
    showSkipControls: Boolean,
    onSkipPrevious: (() -> Unit)? = null,
    onSkipNext: (() -> Unit)? = null,
    groupPosition: UnifiedCardGroupPosition,
    expandedSwipeKey: () -> String?,
    onSwipeExpand: (id: String?, expanded: Boolean) -> Unit,
    onDeleteClick: (PodcastEntry) -> Unit,
    articleMetaByLink: Map<String, Pair<String, String>> = emptyMap(),
    isSelected: Boolean = false,
    onSelect: () -> Unit = {},
    onOpenArticle: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    expandEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    SwipePodcastDeleteCard(
        entry = entry,
        playbackState = if (isCurrentPodcast) livePlayback else PodcastListIdlePlaybackState,
        onPlayPause = onPlayPause,
        onSeek = onSeek,
        onExpand = onExpand,
        onRetry = onRetry,
        showSkipControls = showSkipControls,
        onSkipPrevious = onSkipPrevious,
        onSkipNext = onSkipNext,
        groupPosition = groupPosition,
        expandedSwipeKey = expandedSwipeKey,
        onSwipeExpand = onSwipeExpand,
        onDeleteClick = onDeleteClick,
        articleMetaByLink = articleMetaByLink,
        isSelected = isSelected,
        onSelect = onSelect,
        onOpenArticle = onOpenArticle,
        onToggleFavorite = onToggleFavorite,
        isFavorite = isFavorite,
        expandEnabled = expandEnabled,
        modifier = modifier,
    )
}

@Composable
@SuppressLint("ModifierParameter")
private fun SwipePodcastDeleteCard(
    entry: PodcastEntry,
    playbackState: PlaybackState,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onExpand: () -> Unit,
    onRetry: () -> Unit,
    showSkipControls: Boolean,
    onSkipPrevious: (() -> Unit)? = null,
    onSkipNext: (() -> Unit)? = null,
    groupPosition: UnifiedCardGroupPosition,
    expandedSwipeKey: () -> String?,
    onSwipeExpand: (id: String?, expanded: Boolean) -> Unit,
    onDeleteClick: (PodcastEntry) -> Unit,
    articleMetaByLink: Map<String, Pair<String, String>> = emptyMap(),
    isSelected: Boolean = false,
    onSelect: () -> Unit = {},
    onOpenArticle: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    expandEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val deleteTrigger = rememberDialogTriggerCenterHolder()
    val density = LocalDensity.current
    val offsetX = remember { Animatable(0f) }
    val dragDeltaChannel = remember { Channel<Float>(Channel.UNLIMITED) }
    var cardWidthPx by remember { mutableIntStateOf(0) }
    var cardHeightPx by remember { mutableIntStateOf(0) }
    val liveCardWidthPx = remember { AtomicInteger(0) }
    val liveCardHeightPx = remember { AtomicInteger(0) }
    // 左滑位移只在测量 / 绘制 / 回调里读；组合阶段只认越过 4px 阈值，拖动中被拖卡片不逐帧重组。
    val isExpanded by remember { derivedStateOf { offsetX.value < -4f } }
    val paneDrag = LocalAdaptivePaneDrag.current

    FlushLiveSizeAfterPaneDragIdle(liveCardWidthPx, liveCardHeightPx) { widthPx, heightPx ->
        if (widthPx > 0) cardWidthPx = widthPx
        if (heightPx > 0) cardHeightPx = heightPx
    }

    val closeSpec = com.xmankevin.lightspot.ui.unified.SwipeActionCloseSpec
    val expandedSwipeKeyLatest = rememberUpdatedState(expandedSwipeKey)
    LaunchedEffect(Unit) {
        snapshotFlow { expandedSwipeKeyLatest.value() }.collect { expandedKey ->
            if (shouldCollapseSwipe(epoch = 0, seenEpoch = 0, expandedKey = expandedKey, selfKey = entry.id)) {
                offsetX.animateTo(0f, closeSpec)
            }
        }
    }
    LaunchedEffect(isExpanded) {
        onSwipeExpand(entry.id, isExpanded)
    }

    val latestDensity = rememberUpdatedState(density)
    LaunchedEffect(Unit) {
        for (dragAmount in dragDeltaChannel) {
            val mw = liveCardWidthPx.get().takeIf { it > 0 }?.toFloat()
                ?: cardWidthPx.toFloat()
            if (mw <= 0f) continue
            val revealW = mw / 3f
            val gPx = with(latestDensity.value) { 8.dp.toPx() }
            val newVal = (offsetX.value + dragAmount).coerceIn(-revealW - gPx, 0f)
            offsetX.snapTo(newVal)
        }
    }

    val maxWidth = (liveCardWidthPx.get().takeIf { it > 0 } ?: cardWidthPx).toFloat()
    val revealWidth = maxWidth / 3f
    val gapDp = 8.dp
    val gapPx = with(density) { gapDp.toPx() }

    val actionHeightModifier = if (cardHeightPx > 0) {
        Modifier.height(with(density) { cardHeightPx.toDp() })
    } else {
        Modifier.wrapContentHeight()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .onSizeChanged { size ->
                liveCardWidthPx.set(size.width)
                if (!shouldSkipPaneDragSizeSnapshot(
                        sessionInProgress = paneDrag.inProgress(),
                        swipeExpanded = offsetX.value < -4f,
                    )
                ) {
                    cardWidthPx = size.width
                }
            },
    ) {
            if (isExpanded) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .swipeRevealWidth { (-offsetX.value - gapPx).coerceIn(0f, revealWidth.coerceAtLeast(0f)) }
                        .then(actionHeightModifier)
                        .graphicsLayer {
                            alpha = if (revealWidth > 0f) ((-offsetX.value) / (revealWidth + gapPx)).coerceIn(0f, 1f) else 0f
                        }
                        .clip(RoundedCornerShape(PodcastCardRadius))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .cliHit("podcast.delete.${entry.id}")
                        .trackDialogTriggerCenter(deleteTrigger)
                        .clickable {
                            deleteTrigger.captureForDialog()
                            onDeleteClick(entry)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TopBarFilterChipSpacing),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        UnifiedIcon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = unifiedDestructiveActionColor(),
                            size = UnifiedIconSize.Dp18,
                        )
                        DisplayText(
                            "删除",
                            style = MaterialTheme.typography.labelLarge,
                            color = unifiedDestructiveActionColor(),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        liveCardHeightPx.set(size.height)
                        if (!shouldSkipPaneDragSizeSnapshot(
                                sessionInProgress = paneDrag.inProgress(),
                                swipeExpanded = offsetX.value < -4f,
                            )
                        ) {
                            cardHeightPx = size.height
                        }
                    }
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .clip(RoundedCornerShape(PodcastCardRadius))
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val target = if (offsetX.value < -revealWidth / 2f) -revealWidth - gapPx else 0f
                                scope.launch {
                                    offsetX.animateTo(target, if (target == 0f) closeSpec else tween(150))
                                }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                dragDeltaChannel.trySend(dragAmount)
                            }
                        )
                    }
            ) {
                UnifiedPodcastCard(
                    entry = entry,
                    playbackState = playbackState,
                    onPlayPause = onPlayPause,
                    onSeek = onSeek,
                    onExpand = {
                        if (isExpanded) scope.launch { offsetX.animateTo(0f, closeSpec) }
                        else onExpand()
                    },
                    onRetry = onRetry,
                    showSkipControls = showSkipControls,
                    onSkipPrevious = onSkipPrevious,
                    onSkipNext = onSkipNext,
                    groupPosition = groupPosition,
                    articleMetaByLink = articleMetaByLink,
                    isSelected = isSelected,
                    onToggleFavorite = onToggleFavorite,
                    isFavorite = isFavorite,
                    onSelect = {
                        if (isExpanded) scope.launch { offsetX.animateTo(0f, closeSpec) }
                        onSelect()
                    },
                    onOpenArticle = onOpenArticle,
                    expandEnabled = expandEnabled,
                    modifier = Modifier.fillMaxWidth()
                )
            }
    }
}
