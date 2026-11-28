package com.xmankevin.lightspot.ui.business.feed

import androidx.compose.foundation.background
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.xmankevin.lightspot.ui.unified.captureForDialog
import com.xmankevin.lightspot.ui.unified.rememberDialogTriggerCenterHolder
import com.xmankevin.lightspot.ui.unified.trackDialogTriggerCenter
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.adaptive.FlushLiveSizeAfterPaneDragIdle
import com.xmankevin.lightspot.ui.adaptive.shouldSkipPaneDragSizeSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import com.xmankevin.lightspot.ui.screens.home.LocalFeedBackToTopLitePresentation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.cli.cliHit
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlin.math.roundToInt
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private val CardRadius = 20.dp

/** 左滑显示的自定义操作按钮配置，用于覆盖 [SwipeActionCard] 默认的收藏行为。 */
internal data class SwipeActionConfig(
    val label: String,
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val onAction: () -> Unit,
)

/** 左滑收藏和右滑更换分组都算展开。只认一边的话，另一边不会把已拉开的卡收回去。 */
internal fun swipeOffsetRevealed(offsetPx: Float): Boolean = offsetPx < -4f || offsetPx > 4f

/** 宽度在测量阶段由 [widthPx] 现算（与 [Modifier.width] 同样受入参约束）：拖动时只重测按钮，不重组整卡。 */
internal fun Modifier.swipeRevealWidth(widthPx: () -> Float): Modifier = layout { measurable, constraints ->
    val width = widthPx().roundToInt().coerceIn(constraints.minWidth, constraints.maxWidth)
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
internal fun SwipeActionCard(
    item: FeedItem,
    modifier: Modifier = Modifier,
    isFavoritesOnly: Boolean,
    isFavorited: Boolean,
    isRead: Boolean = false,
    isHasPodcast: Boolean = false,
    searchKeyword: String? = null,
    translatedTitle: String? = null,
    showOriginalTitleInList: Boolean? = null,
    formattedTitle: String? = null,
    formattedDescSnippet: String? = null,
    onFavorite: () -> Unit,
    onUnfavorite: () -> Unit,
    onClick: () -> Unit,
    /** 列表收回代次；只在副作用里读，打开文章 / 进入搜索不得让列表整批重组。 */
    collapseEpoch: () -> Int,
    /** 当前左滑展开卡片的 key；只在副作用里读，展开 / 收起不得让列表整批重组。 */
    expandedSwipeKey: () -> String?,
    onSwipeExpand: (link: String?, expanded: Boolean) -> Unit,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    lowRelevanceHint: Boolean = false,
    /** 卡片副标题行（与 AI 速览同位置）；非 null 时优先于 AI 速览预览。 */
    cardMetaPreview: FeedCardMetaPreview? = null,
    quickReadSummary: String? = null,
    relevanceReason: String? = null,
    changeSummary: String? = null,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
    isSelected: Boolean = false,
    /** 覆盖默认收藏操作，使用自定义滑动按钮（如「不感兴趣」）。为 null 时保持默认收藏行为。 */
    swipeActionOverride: SwipeActionConfig? = null,
    /** 右滑露出的操作。为 null 时不允许向右滑。 */
    leadingSwipeAction: SwipeActionConfig? = null,
    swipeHitId: String? = null,
    inboxTriageBucket: String? = null,
    content: (@Composable () -> Unit)? = null,
) {
    if (LocalFeedBackToTopLitePresentation.current) {
        FeedCardScrollLite(
            title = formattedTitle.orEmpty(),
            isRead = isRead,
            modifier = modifier,
            onClick = onClick,
            cliId = "article.card.${item.link}",
            anchorKey = item.link,
        )
        return
    }
    val scope = rememberCoroutineScope()
    val leadingTrigger = rememberDialogTriggerCenterHolder()
    val trailingTrigger = rememberDialogTriggerCenterHolder()
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val offsetX = remember { Animatable(0f) }
    val leadingSwipeEnabled = remember { AtomicBoolean(false) }
    leadingSwipeEnabled.set(leadingSwipeAction != null)
    var cardWidthPx by remember { mutableIntStateOf(0) }
    var cardHeightPx by remember { mutableIntStateOf(0) }
    val liveCardWidthPx = remember { AtomicInteger(0) }
    val liveCardHeightPx = remember { AtomicInteger(0) }
    val dragDeltaChannel = remember { Channel<Float>(Channel.UNLIMITED) }
    val latestCardWidthPx = rememberUpdatedState(cardWidthPx)
    val latestDensity = rememberUpdatedState(density)
    val paneDrag = LocalAdaptivePaneDrag.current

    FlushLiveSizeAfterPaneDragIdle(liveCardWidthPx, liveCardHeightPx) { widthPx, heightPx ->
        if (widthPx > 0) cardWidthPx = widthPx
        if (heightPx > 0) cardHeightPx = heightPx
    }

    /** 单列协程 consume drag deltas + snap：避免 onHorizontalDrag 每帧 scope.launch（非 suspend hook）在主线程积压协程。 */
    LaunchedEffect(Unit) {
        for (dragAmount in dragDeltaChannel) {
            val maxW = liveCardWidthPx.get().takeIf { it > 0 }?.toFloat()
                ?: latestCardWidthPx.value.toFloat()
            if (maxW <= 0f) continue
            val revealW = maxW / 3f
            val gapPxSafe = with(latestDensity.value) { 8.dp.toPx() }
            val newVal = (offsetX.value + dragAmount).coerceIn(
                -revealW - gapPxSafe,
                if (leadingSwipeEnabled.get()) revealW + gapPxSafe else 0f,
            )
            offsetX.snapTo(newVal)
        }
    }
    val showUnfavorite = isFavoritesOnly || isFavorited
    val actionLabel = swipeActionOverride?.label ?: (if (showUnfavorite) "取消收藏" else "收藏")
    val actionIcon = swipeActionOverride?.icon ?: (if (showUnfavorite) Icons.Default.Star else Icons.Outlined.StarBorder)
    val actionColor = swipeActionOverride?.containerColor ?: (if (showUnfavorite) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        Color(0xFFFFF3B0)
    })
    val actionTextColor = swipeActionOverride?.contentColor ?: (if (showUnfavorite) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        Color(0xFF4A3B00)
    })
    // 左滑位移只在测量 / 绘制 / 回调里读；组合阶段只认越过 4px 阈值，拖动中被拖卡片不逐帧重组。
    val leadingRevealed by remember { derivedStateOf { offsetX.value > 4f } }
    val trailingRevealed by remember { derivedStateOf { offsetX.value < -4f } }

    var lastFavorited by remember { mutableStateOf(isFavorited) }
    var lastRead by remember { mutableStateOf(isRead) }
    var displayedFavorited by remember { mutableStateOf(isFavorited) }
    var displayedRead by remember { mutableStateOf(isRead) }
    LaunchedEffect(isFavorited, isRead) {
        lastFavorited = isFavorited
        lastRead = isRead
        // 卡片未展开滑动时，直接同步显示状态，避免等待 snapshotFlow 触发
        if (offsetX.value >= -4f) {
            displayedFavorited = isFavorited
            displayedRead = isRead
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { swipeOffsetRevealed(offsetX.value) }
            .distinctUntilChanged()
            .collect { expanded ->
                onSwipeExpand(item.link, expanded)
                if (!expanded) {
                    displayedFavorited = lastFavorited
                    displayedRead = lastRead
                }
            }
    }

    val closeSpec = com.xmankevin.lightspot.ui.unified.SwipeActionCloseSpec
    val collapseEpochLatest = rememberUpdatedState(collapseEpoch)
    val expandedSwipeKeyLatest = rememberUpdatedState(expandedSwipeKey)
    LaunchedEffect(Unit) {
        var seenEpoch: Int? = null
        snapshotFlow { collapseEpochLatest.value() to expandedSwipeKeyLatest.value() }
            .collect { (epoch, expandedKey) ->
                val decision = collapseSwipeOnSample(seenEpoch, epoch, expandedKey, item.link)
                seenEpoch = decision.seenEpoch
                // 归位放到独立协程：拖动结束的 animateTo 会取消进行中的归位，
                // 若直接挂在本收集器上，收集器会被一起取消，之后打开文章就收不回。
                if (decision.collapse && offsetX.value != 0f) {
                    scope.launch { offsetX.animateTo(0f, closeSpec) }
                }
            }
    }

    Box(modifier = modifier.onSizeChanged { size ->
        liveCardWidthPx.set(size.width)
        if (!shouldSkipPaneDragSizeSnapshot(
                sessionInProgress = paneDrag.inProgress(),
                swipeExpanded = swipeOffsetRevealed(offsetX.value),
            )
        ) {
            cardWidthPx = size.width
        }
    }) {
        val maxWidth = cardWidthPx.toFloat()
        val revealWidth = maxWidth / 3f
        val gapDp = 8.dp
        val gapPx = with(density) { gapDp.toPx() }

        val actionHeightModifier = if (cardHeightPx > 0) {
            Modifier.height(with(density) { cardHeightPx.toDp() })
        } else {
            Modifier.wrapContentHeight()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            if (leadingSwipeAction != null && leadingRevealed) {
                val leading = leadingSwipeAction
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .zIndex(2f)
                        .swipeRevealWidth { (offsetX.value - gapPx).coerceIn(0f, revealWidth) }
                        .then(actionHeightModifier)
                        .graphicsLayer { alpha = (offsetX.value / (revealWidth + gapPx)).coerceIn(0f, 1f) }
                        .clip(RoundedCornerShape(CardRadius))
                        .background(leading.containerColor)
                        .cliHit("home.article.move_out.${item.link}")
                        .trackDialogTriggerCenter(leadingTrigger)
                        .clickable {
                            leadingTrigger.captureForDialog()
                            scope.launch {
                                try {
                                    offsetX.animateTo(0f, closeSpec)
                                } catch (_: CancellationException) {
                                    return@launch
                                }
                                leading.onAction()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        UnifiedIcon(
                            leading.icon,
                            contentDescription = null,
                            tint = leading.contentColor,
                            size = UnifiedIconSize.Dp18,
                        )
                        DisplayText(
                            text = leading.label,
                            kind = DisplayTextKind.Button,
                            style = MaterialTheme.typography.labelLarge,
                            color = leading.contentColor,
                        )
                    }
                }
            }
            if (trailingRevealed) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .zIndex(2f)
                        .swipeRevealWidth { (-offsetX.value - gapPx).coerceIn(0f, revealWidth) }
                        .then(actionHeightModifier)
                        // 按钮透明度由 offsetX 驱动，与卡片归位同一套动画，避免闪跳
                        .graphicsLayer { alpha = ((-offsetX.value) / (revealWidth + gapPx)).coerceIn(0f, 1f) }
                        .clip(RoundedCornerShape(CardRadius))
                        .background(actionColor)
                        .cliHit(
                            swipeHitId
                                ?: if (showUnfavorite) "home.favorite.remove.${item.link}"
                                else "home.favorite.add.${item.link}",
                        )
                        .trackDialogTriggerCenter(trailingTrigger)
                        .clickable {
                            trailingTrigger.captureForDialog()
                            if (swipeActionOverride != null) {
                                // 自定义操作：先归零滑动位移再回调，避免与列表项「整卡滑出」退场叠加错位；
                                // 列表侧用 AnimatedVisibility(slideOut) + 延时从 Lazy 数据源摘掉，保证立即滑走与补位位移动画。
                                scope.launch {
                                    try {
                                        offsetX.snapTo(0f)
                                    } catch (_: CancellationException) {
                                        // 项已从列表移除时协程可能被取消，忽略
                                    }
                                    swipeActionOverride.onAction()
                                }
                            } else {
                                // 收藏/取消收藏须立即回调：若在 animateTo 之后才调用，列表重组或设置页返回会取消协程导致未落库、无 AI 任务。
                                val newFavorited = !showUnfavorite
                                lastFavorited = newFavorited
                                displayedFavorited = newFavorited
                                if (showUnfavorite) onUnfavorite() else onFavorite()
                                scope.launch {
                                    offsetX.animateTo(0f, closeSpec)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        UnifiedIcon(
                            actionIcon,
                            contentDescription = null,
                            tint = actionTextColor,
                            size = UnifiedIconSize.Dp18,
                        )
                        DisplayText(
                            text = actionLabel,
                            kind = DisplayTextKind.Button,
                            style = MaterialTheme.typography.labelLarge,
                            color = actionTextColor
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
                    .onSizeChanged { size ->
                        liveCardHeightPx.set(size.height)
                        if (!shouldSkipPaneDragSizeSnapshot(
                                sessionInProgress = paneDrag.inProgress(),
                                swipeExpanded = swipeOffsetRevealed(offsetX.value),
                            )
                        ) {
                            cardHeightPx = size.height
                        }
                    }
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .clip(RoundedCornerShape(CardRadius))
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val target = when {
                                    leadingSwipeAction != null && offsetX.value > revealWidth / 2f ->
                                        revealWidth + gapPx
                                    offsetX.value < -revealWidth / 2f -> -revealWidth - gapPx
                                    else -> 0f
                                }
                                scope.launch { offsetX.animateTo(target, if (target == 0f) closeSpec else tween(150)) }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                dragDeltaChannel.trySend(dragAmount)
                            }
                        )
                    }
            ) {
                if (content != null) {
                    content()
                } else {
                    FeedCard(
                        item = item,
                        isRead = displayedRead,
                        isFavorited = displayedFavorited,
                        isHasPodcast = isHasPodcast,
                        searchKeyword = searchKeyword,
                        translatedTitle = translatedTitle,
                        showOriginalTitleInList = showOriginalTitleInList,
                        formattedTitle = formattedTitle,
                        formattedDescSnippet = formattedDescSnippet,
                        lowRelevanceHint = lowRelevanceHint,
                        cardMetaPreview = cardMetaPreview,
                        quickReadSummary = quickReadSummary,
                        relevanceReason = relevanceReason,
                        changeSummary = changeSummary,
                        relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
                        relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
                        isSelected = isSelected,
                        groupPosition = groupPosition,
                        inboxTriageBucket = inboxTriageBucket,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            focusManager.clearFocus()
                            if (swipeOffsetRevealed(offsetX.value)) scope.launch { offsetX.animateTo(0f, closeSpec) }
                            else onClick()
                        }
                    )
                }
            }
        }
    }
}
