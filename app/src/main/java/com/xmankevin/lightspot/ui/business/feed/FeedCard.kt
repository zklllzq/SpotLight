package com.xmankevin.lightspot.ui.business.feed

import androidx.compose.foundation.Image
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.Card
import com.xmankevin.lightspot.ui.unified.ReadFavoriteTags
import com.xmankevin.lightspot.data.insight.triage.inboxTriageBucketDisplayLabel
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.tween
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.filter
import com.xmankevin.lightspot.ui.unified.LocalListScrollSignals
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import com.xmankevin.lightspot.ui.screens.home.LocalFeedBackToTopLitePresentation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGradientSelectionBorder
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.article.SummaryOnlyArticlePolicy
import com.xmankevin.lightspot.data.insight.article.buildFeedAiPreviewPlainText
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.observe.ScreenNodeSpec
import com.xmankevin.lightspot.ui.unified.observe.screenNode
import com.xmankevin.lightspot.ui.unified.display.DisplayAnnotatedText
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.source.SourceLogoCache
import com.xmankevin.lightspot.util.time.formatPubDateDisplay
import java.util.Date

private val SummaryExpandDuration = 300
private val SummaryExpandEasing = FastOutSlowInEasing
private val SummaryTapScale = 0.95f

private val CardRadius = 20.dp
private val ImageRadius = 16.dp

/** 三.2：已读卡片标题/副标题淡化的透明度（资讯/搜索/不感兴趣列表）。 */
private const val ReadDimAlpha = 0.45f

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeedCard(
    item: FeedItem,
    modifier: Modifier = Modifier,
    isRead: Boolean = false,
    isFavorited: Boolean = false,
    isHasPodcast: Boolean = false,
    searchKeyword: String? = null,
    translatedTitle: String? = null,
    showOriginalTitleInList: Boolean? = null,
    formattedTitle: String? = null,
    formattedDescSnippet: String? = null,
    /** AI 搜索结果相关性较低时，副标题显示「该结果相关性较低」。 */
    lowRelevanceHint: Boolean = false,
    /** 可选展示的标签列表（如关注主题页收藏摘要的标签） */
    displayTags: List<String>? = null,
    /** 卡片副标题行（与 AI 速览同位置）；非 null 时优先于 AI 速览预览。 */
    cardMetaPreview: FeedCardMetaPreview? = null,
    quickReadSummary: String? = null,
    relevanceReason: String? = null,
    changeSummary: String? = null,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
    /** 横屏分栏下右栏已打开该文章时为 true，显示与播客一致的渐变选中描边。 */
    isSelected: Boolean = false,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    /** 卡片底色；为 null 时使用主题默认。在面板内展示时传入页面背景色可与面板底色区分。 */
    cardContainerColor: androidx.compose.ui.graphics.Color? = null,
    /** AI 分流档位：现在读 / 稍后读 / 可跳过；普通列表不传。 */
    inboxTriageBucket: String? = null,
    onClick: () -> Unit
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollSignals = LocalListScrollSignals.current
    LaunchedEffect(item.source, item.sourceUrl, scrollSignals) {
        snapshotFlow { scrollSignals.isListScrollInProgress || scrollSignals.isFastScrolling }.first { !it }
        SourceLogoCache.ensureCached(context, item.source, item.sourceUrl)
    }

    val showOriginal = showOriginalTitleInList != false
    var displayedShowOriginal by remember(showOriginalTitleInList) { mutableStateOf(showOriginal) }
    val titleAlpha = remember { Animatable(1f) }
    LaunchedEffect(showOriginalTitleInList) {
        val target = showOriginalTitleInList ?: true
        if (displayedShowOriginal == target) return@LaunchedEffect
        titleAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        displayedShowOriginal = target
        titleAlpha.snapTo(0f)
        titleAlpha.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
    }
    val displayTitleAnimated = formattedTitle.orEmpty()
    val titlePrecomputed = true

    UnifiedCardGradientSelectionBorder(
        selected = isSelected,
        modifier = modifier,
    ) {
    UnifiedCard(
        onClick = onClick,
        modifier = Modifier
            .testTag("feed_item")
            .wrapContentHeight()
            .feedCardTitleNode(item.link, displayTitleAnimated),
        groupPosition = groupPosition,
        containerColor = cardContainerColor,
        cliId = "article.card.${item.link}",
        anchorKey = item.link,
        animateContentSize = false,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .size(100.dp)
                    .clip(RoundedCornerShape(ImageRadius))
            ) {
                FeedCardCoverImage(
                    item = item,
                    primaryCoverUrl = item.imageUrl?.takeIf { it.isNotBlank() }
                        ?: item.imageUrls.firstOrNull()?.takeIf { it.isNotBlank() },
                    logoFallback = SourceLogoCache.getLogoModel(context, item.source, item.sourceUrl)
                        ?.takeIf { it.isNotBlank() },
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 100.dp)
            ) {
                val kw = searchKeyword?.trim()?.takeIf { it.isNotBlank() }
                val titleHit = kw != null && displayTitleAnimated.contains(kw, ignoreCase = true)
                val highlightColor = MaterialTheme.colorScheme.primary
                // 三.2：已读 → 标题/副标题整体淡化表意（资讯/搜索/不感兴趣列表传入真实 isRead；关注主题/稍后阅读传 false 不表意）。
                val readContentAlpha = if (isRead) ReadDimAlpha else 1f
                val titleModifier = Modifier.graphicsLayer { alpha = titleAlpha.value * readContentAlpha }
                // 1. 标题
                if (kw != null && titleHit) {
                    DisplayAnnotatedText(
                        text = displayTitleAnimated,
                        kind = DisplayTextKind.Title,
                        precomputed = titlePrecomputed,
                        highlightKeyword = kw,
                        highlightColor = highlightColor,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = titleModifier,
                    )
                } else {
                    DisplayText(
                        text = displayTitleAnimated,
                        kind = DisplayTextKind.Title,
                        precomputed = titlePrecomputed,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = titleModifier
                    )
                }
                Spacer(Modifier.height(6.dp))
                // 2. 关键词所在内容预览（仅搜索结果时）
                if (kw != null && !titleHit) {
                    val snippetForDisplay = formattedDescSnippet.orEmpty()
                    if (snippetForDisplay.isNotBlank()) {
                        DisplayAnnotatedText(
                            text = snippetForDisplay,
                            kind = DisplayTextKind.Description,
                            precomputed = true,
                            highlightKeyword = kw,
                            highlightColor = highlightColor,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer { alpha = readContentAlpha },
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
                // 2.5 AI 搜索结果相关性较低时，副标题显示提示
                if (lowRelevanceHint) {
                    DisplayText(
                        text = "该结果相关性较低",
                        kind = DisplayTextKind.Description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(6.dp))
                }
                cardMetaPreview?.takeIf { it.body.isNotBlank() }?.let { preview ->
                    FeedCardMetaPreviewLine(
                        preview = preview,
                        readContentAlpha = readContentAlpha,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                val aiPreviewPlain = if (cardMetaPreview != null) {
                    ""
                } else {
                    val rawPreview = buildFeedAiPreviewPlainText(
                        quickReadSummary,
                        relevanceReason,
                        changeSummary,
                        relevanceAnchorTagToTopic,
                        relevanceAnchorCustomTopics,
                    )
                    displayCopyForUi(rawPreview, DisplayTextKind.Description)
                }
                if (aiPreviewPlain.isNotBlank()) {
                    val labelColor = MaterialTheme.colorScheme.primary
                    val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant
                    val speedReadLabelStyle = MaterialTheme.typography.labelSmall
                    val iconSlot = speedReadLabelStyle.fontSize
                    val speedReadInline = remember(labelColor, iconSlot) {
                        mapOf(
                            "aiSpeedReadIcon" to InlineTextContent(
                                Placeholder(
                                    width = iconSlot,
                                    height = iconSlot,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                                )
                            ) {
                                UnifiedIcon(
                                    image = Icons.SpeedRead,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    tint = labelColor,
                                )
                            }
                        )
                    }
                    Text(
                        text = buildAnnotatedString {
                            appendInlineContent("aiSpeedReadIcon", "\uFFFC")
                            append(" ")
                            withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) {
                                append("AI 速览")
                            }
                            append(" ")
                            withStyle(SpanStyle(color = bodyColor)) {
                                append(aiPreviewPlain)
                            }
                        },
                        style = speedReadLabelStyle,
                        inlineContent = speedReadInline,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = readContentAlpha }
                    )
                    Spacer(Modifier.height(6.dp))
                }
                // 3. 来源 +（实际 WAF 解锁失败后的仅摘要状态）+ 时间
                val failedSummaryOnlyLinks = LocalSummaryOnlyFailedLinks.current
                val showSummaryOnlyBadge = remember(item.link, failedSummaryOnlyLinks) {
                    SummaryOnlyArticlePolicy.shouldLabelSummaryOnly(item, failedSummaryOnlyLinks)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.graphicsLayer { alpha = readContentAlpha }
                ) {
                    UnifiedTag(
                        text = item.source,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (showSummaryOnlyBadge) {
                        UnifiedTag(
                            text = "仅摘要",
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        UnifiedIcon(
                            Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            size = UnifiedIconSize.Dp12,
                        )
                        DisplayText(
                            text = displayCopyForUi(formatPubDateDisplay(item.pubDate), DisplayTextKind.Tag),
                            kind = DisplayTextKind.Tag,
                            precomputed = true,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
                // 3.5 可选展示的标签（如关注主题页收藏摘要标签）
                val tagsToShow = displayTags?.filter { it.isNotBlank() }?.take(5)
                if (!tagsToShow.isNullOrEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tagsToShow.forEach { tag ->
                            UnifiedTag(
                                text = tag,
                                size = UnifiedTagSize.Normal,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                // 与标题/摘要等块之间一致的 6dp，再进入弹性空白；避免无标签时来源行紧贴 weight 导致与「播客/已读」行的可视间距和上方行距不一致
                Spacer(Modifier.height(6.dp))
                // 弹性空白：将标签组推到与封面图底部对齐，保证标签组底边到卡片底边 = 外层 Row padding = 16dp
                Spacer(Modifier.weight(1f))
                // 4. 向量化 + 播客 + 收藏 + 已读（右对齐，贴底）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ReadFavoriteTags(
                        isFavorited = isFavorited,
                        isHasPodcast = isHasPodcast,
                        leadingTag = inboxTriageBucket?.let { inboxTriageBucketDisplayLabel(it) },
                        label = "cardTags"
                    )
                }
            }
        }
        }
    }
    }
}

internal fun Modifier.feedCardTitleNode(link: String, title: String): Modifier {
    if (link.isBlank() || title.isBlank()) return this
    return screenNode(
        ScreenNodeSpec(
            id = "article.card.$link",
            kind = "control",
            meaning = title,
            text = title,
            label = title,
        ),
    )
}
