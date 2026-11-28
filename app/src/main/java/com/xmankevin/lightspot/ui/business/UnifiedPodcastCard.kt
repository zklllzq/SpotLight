package com.xmankevin.lightspot.ui.business
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.UnifiedCardGradientSelectionBorder
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import android.annotation.SuppressLint
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.unified.UnifiedSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 统一播客卡片：展示播客名称、生成时间、文章标题/话题/日期，
 * 以及播放控制（上一首、后退10秒、播放/暂停、前进10秒、下一首）、可拖拽进度条、全屏展开按钮。
 *
 * 支持三种状态：
 * - [PodcastStatus.GENERATING]：Shimmer 骨架屏 + 按钮禁用
 * - [PodcastStatus.FAILED]：错误提示 + 重试按钮
 * - [PodcastStatus.SUCCESS]：正常播放控制
 *
 * 使用 [UnifiedCard] 作为内层容器，外层为主题色渐变描边（与资讯首页摘要卡片风格一致），默认 [UnifiedCardGroupPosition.Single]。
 */
/**
 * @param articleMetaByLink 文章 link -> (来源, 发布时间)。历史播客未存 source/pubDate 时用此解析并显示，可为 null。
 * @param isSelected 是否被选中（用户点击卡片后仅选中并描边，不进入全页）；与「正在播放」共用描边样式。
 * @param onSelect 点击卡片时调用，用于选中该卡片；进入全页需点击「全屏」按钮触发 [onExpand]。
 * @param onOpenArticle 仅文章播客：副标题行右侧跳转入口，点击打开该文章内容页；为 null 时不显示。
 * @param useCompactTitleForArticlePodcast 为 true 时（如文章页内嵌播客卡片），文章播客标题仅显示「文章播客」，不显示文章标题。
 * @param showArticleMetaInHeader 为 false 时（如文章内容页内嵌播客卡片），不显示文章来源、文章时间及「阅读文章」副标题行，仅保留标题与收藏按钮。
 */
@Composable
@SuppressLint("ModifierParameter")
fun UnifiedPodcastCard(
    entry: PodcastEntry,
    playbackState: PlaybackState,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onExpand: () -> Unit,
    onRetry: () -> Unit = {},
    onSkipPrevious: (() -> Unit)? = null,
    onSkipNext: (() -> Unit)? = null,
    showSkipControls: Boolean = true,
    modifier: Modifier = Modifier,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    articleMetaByLink: Map<String, Pair<String, String>>? = null,
    isSelected: Boolean = false,
    onSelect: () -> Unit = {},
    onOpenArticle: (() -> Unit)? = null,
    useCompactTitleForArticlePodcast: Boolean = false,
    showArticleMetaInHeader: Boolean = true,
    onToggleFavorite: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    expandEnabled: Boolean = true,
    /** 列表入口卡才登记位置；文章页里的同一期播客卡不是入口，登记会把列表卡的返回落点抢走。 */
    registerEntryAnchor: Boolean = true,
) {
    val isPlayingCard = playbackState.currentPodcastId == entry.id &&
        (playbackState.isPlaying || playbackState.autoContinueCountdownSec != null)
    val showBorder = isPlayingCard || isSelected
    UnifiedCardGradientSelectionBorder(
        selected = showBorder,
        modifier = modifier,
    ) {
        val articleAnchor = entry.articleLink
        if (registerEntryAnchor && !articleAnchor.isNullOrBlank()) {
            val entryScope = com.xmankevin.lightspot.ui.unified.LocalEntryScope.current
            androidx.compose.runtime.SideEffect {
                com.xmankevin.lightspot.ui.unified.EntryAnchorStore.alias(
                    com.xmankevin.lightspot.ui.unified.EntryAnchorStore.scoped(entryScope, articleAnchor),
                    com.xmankevin.lightspot.ui.unified.EntryAnchorStore.scoped(entryScope, entry.id),
                )
            }
        }
        UnifiedCard(
            onClick = onSelect,
            modifier = Modifier.fillMaxWidth(),
            anchorKey = entry.id.takeIf { registerEntryAnchor },
            groupPosition = groupPosition,
            cliId = "podcast.select.${entry.id}",
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                PodcastCardHeader(
                    entry = entry,
                    articleMetaByLink = articleMetaByLink,
                    onOpenArticle = if (entry.type == PodcastType.ARTICLE && !entry.articleLink.isNullOrBlank()) onOpenArticle else null,
                    useCompactTitleForArticlePodcast = useCompactTitleForArticlePodcast,
                    showArticleMetaInHeader = showArticleMetaInHeader,
                    onToggleFavorite = onToggleFavorite,
                    isFavorite = isFavorite,
                    favoriteCliId = "podcast.favorite.toggle.${entry.id}",
                )
                Spacer(Modifier.height(12.dp))
                when (entry.status) {
                    PodcastStatus.GENERATING -> GeneratingContent()
                    PodcastStatus.FAILED -> FailedContent(
                        failureReason = entry.failureReason,
                        onRetry = onRetry,
                        retryCliId = "podcast.retry.${entry.id}",
                    )
                    PodcastStatus.SUCCESS -> SuccessContent(
                        entry = entry,
                        playbackState = playbackState,
                        onPlayPause = onPlayPause,
                        onSeek = onSeek,
                        onExpand = onExpand,
                        onSkipPrevious = onSkipPrevious,
                        onSkipNext = onSkipNext,
                        showSkipControls = showSkipControls,
                        expandEnabled = expandEnabled,
                    )
                }
            }
        }
    }
}

// ── Generating 状态：持续渐变的生成中横条 ───────────────────────────────────────

@Composable
private fun GeneratingContent() {
    GeneratingBar(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp),
    )
}

/** 生成中横条：持续从左到右流动的渐变动画，示意内容正在生成。 */
@Composable
private fun GeneratingBar(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(generatingBarBrush()),
    )
}

@Composable
private fun generatingBarBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "generatingBar")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "generatingBarTranslate",
    )
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    val flowColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    // 较宽的渐变带从左向右持续流动，形成「持续生成」的视觉效果
    val bandHalfWidth = 280f
    return Brush.linearGradient(
        colors = listOf(baseColor, flowColor, baseColor),
        start = Offset(translateAnim - bandHalfWidth, 0f),
        end = Offset(translateAnim + bandHalfWidth, 0f),
    )
}

// ── Failed 状态：错误提示 + 重试 ─────────────────────────────────────────────

@Composable
private fun FailedContent(failureReason: String?, onRetry: () -> Unit, retryCliId: String? = null) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DisplayText(
            text = failureReason?.takeIf { it.isNotBlank() } ?: "生成失败，请重试",
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        UnifiedCapsuleButton(
            onClick = onRetry,
            icon = Icons.Default.Refresh,
            text = "重试",
            cliId = retryCliId,
        )
    }
}

// ── Success 状态：播放控制 + 进度条 ──────────────────────────────────────────

@Composable
private fun SuccessContent(
    entry: PodcastEntry,
    playbackState: PlaybackState,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onExpand: () -> Unit,
    onSkipPrevious: (() -> Unit)?,
    onSkipNext: (() -> Unit)?,
    showSkipControls: Boolean,
    expandEnabled: Boolean = true,
) {
    val isCurrentPodcast = playbackState.currentPodcastId == entry.id
    val isPlaying = isCurrentPodcast && playbackState.isPlaying
    val autoContinueCountdownSec = if (isCurrentPodcast) playbackState.autoContinueCountdownSec else null
    val currentMs = rememberCurrentPodcastProgressMs(isCurrentPodcast = isCurrentPodcast, entryId = entry.id)
    val totalMs = if (isCurrentPodcast && playbackState.totalDurationMs > 0) {
        playbackState.totalDurationMs
    } else {
        entry.audioDurationMs ?: 0L
    }
    val transportEnabled = isPlaying && totalMs > 0

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlaybackProgressBar(
            currentMs = currentMs,
            totalMs = totalMs,
            onSeek = onSeek,
            autoContinueCountdownSec = autoContinueCountdownSec,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showSkipControls) {
                UnifiedCircleButton(
                    onClick = { onSkipPrevious?.invoke() },
                    icon = Icons.Default.SkipPrevious,
                    contentDescription = "上一首",
                    enabled = onSkipPrevious != null && transportEnabled,
                    chromeProfile = UnifiedChromeProfile.PodcastTransport,
                    cliId = "podcast.transport.prev",
                )
                Spacer(Modifier.width(8.dp))
            }
            UnifiedCircleButton(
                onClick = { onSeek((currentMs - 10_000).coerceAtLeast(0L)) },
                icon = Icons.Default.Replay10,
                contentDescription = "后退 10 秒",
                enabled = transportEnabled,
                chromeProfile = UnifiedChromeProfile.PodcastTransport,
                cliId = "podcast.transport.back10",
            )
            Spacer(Modifier.width(8.dp))
            PodcastPrimaryTransportButton(
                isPlaying = isPlaying,
                autoContinueCountdownSec = autoContinueCountdownSec,
                onClick = onPlayPause,
                cliId = "podcast.transport.play.${entry.id}",
            )
            Spacer(Modifier.width(8.dp))
            UnifiedCircleButton(
                onClick = { onSeek((currentMs + 10_000).coerceAtMost(totalMs)) },
                icon = Icons.Default.Forward10,
                contentDescription = "前进 10 秒",
                enabled = transportEnabled,
                chromeProfile = UnifiedChromeProfile.PodcastTransport,
                cliId = "podcast.transport.forward10",
            )
            if (showSkipControls) {
                Spacer(Modifier.width(8.dp))
                UnifiedCircleButton(
                    onClick = { onSkipNext?.invoke() },
                    icon = Icons.Default.SkipNext,
                    contentDescription = "下一首",
                    enabled = onSkipNext != null && transportEnabled,
                    chromeProfile = UnifiedChromeProfile.PodcastTransport,
                    cliId = "podcast.transport.next",
                )
            }
            Spacer(Modifier.weight(1f))
            UnifiedCircleButton(
                onClick = onExpand,
                icon = Icons.Default.OpenInFull,
                contentDescription = "全屏",
                enabled = expandEnabled,
                chromeProfile = UnifiedChromeProfile.PodcastTransport,
                cliId = "podcast.transport.expand",
            )
        }
    }
}

@Composable
private fun PlaybackProgressBar(
    currentMs: Long,
    totalMs: Long,
    onSeek: (Long) -> Unit,
    autoContinueCountdownSec: Int? = null,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableLongStateOf(0L) }
    var pendingTapSeekMs by remember { mutableLongStateOf(-1L) }
    var dragChangeCount by remember { mutableLongStateOf(0L) }

    val displayCurrentMs = when {
        isDragging -> dragPositionMs
        pendingTapSeekMs >= 0 -> pendingTapSeekMs
        else -> currentMs
    }

    LaunchedEffect(currentMs) {
        if (pendingTapSeekMs >= 0 && kotlin.math.abs(currentMs - pendingTapSeekMs) <= 2000L) {
            pendingTapSeekMs = -1L
        }
    }

    val sliderValue = if (totalMs > 0) displayCurrentMs.toFloat() / totalMs.toFloat() else 0f

    UnifiedSlider(
        value = sliderValue.coerceIn(0f, 1f),
        onValueChange = { fraction ->
            isDragging = true
            dragChangeCount += 1L
            dragPositionMs = (fraction * totalMs).toLong()
        },
        onValueChangeFinished = {
            val targetMs = dragPositionMs
            isDragging = false
            val isTapSeek = dragChangeCount <= 1L
            pendingTapSeekMs = if (isTapSeek) targetMs else -1L
            dragChangeCount = 0L
            onSeek(targetMs)
        },
        modifier = Modifier.fillMaxWidth(),
        cliId = "podcast.seek",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PodcastPlaybackElapsedLabel(
                autoContinueCountdownSec = autoContinueCountdownSec,
                elapsedMs = displayCurrentMs,
                isDragging = isDragging,
            )
        }
        PodcastPlaybackTotalDurationLabel(totalMs = totalMs)
    }
}

// ── 工具函数 ─────────────────────────────────────────────────────────────────

private fun formatTimestamp(epochMs: Long): String =
    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(epochMs))
