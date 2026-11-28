package com.xmankevin.lightspot.ui.article
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import android.annotation.SuppressLint
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.xmankevin.lightspot.ui.business.ArticleTableBlockView
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.data.ithome.IthomeEventDetail
import com.xmankevin.lightspot.data.ithome.IthomeEventTimeFormatter
import com.xmankevin.lightspot.data.ithome.IthomeLiveInfo
import com.xmankevin.lightspot.data.image.scheduleImageCachePersist
import com.xmankevin.lightspot.util.calendar.IthomeEventCalendarHelper
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardCornerRadius
import com.xmankevin.lightspot.ui.unified.UnifiedCardShape
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.business.UnifiedImage
import com.xmankevin.lightspot.ui.unified.TagFlowContentSizeAnimMs
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.UnifiedTagWithVisibilityAnimation
import com.xmankevin.lightspot.ui.business.display.DisplayRichText
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.SelectableCopyText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.article.video.VideoBlockView
import com.xmankevin.lightspot.ui.business.feed.FeedCard
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.util.video.VideoUrlParser
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue



internal const val ARTICLE_DEBUG_TAG = "ArticleDebug"

/** 1=Start, 2=Center, 3=End, 4=Justify */
internal fun intToTextAlign(value: Int?): TextAlign? = when (value) {
    1 -> TextAlign.Start
    2 -> TextAlign.Center
    3 -> TextAlign.End
    4 -> TextAlign.Justify
    else -> null
}


/** 文章页标题区域（原生渲染头部）。 */
@Composable
fun ArticleTitleView(
    title: String,
    modifier: Modifier = Modifier,
    precomputed: Boolean = false,
) {
    SelectableCopyText {
        DisplayText(
            text = title,
            kind = DisplayTextKind.Title,
            precomputed = precomputed,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = ArticleTitleFontWeight),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = ArticleTitleVerticalPadding),
        )
    }
}

/** v14810 QA 优化3：文章页标题字重——比 SemiBold 粗一档、不到 Bold（用户：调粗到 middle 偏上、不到 bold）。 */
val ArticleTitleFontWeight = FontWeight(650)

/** 正文大标题自带上下留白；下方紧邻内容据此换算对称间距。 */
val ArticleTitleVerticalPadding = 8.dp

/** 文章正文与收藏一句话之间的虚线分隔，配合段间距使用。使用 onSurfaceVariant 保证与 contentAreaBackground 在亮/暗模式下均可区分。 */
@Composable
fun ArticleSummaryDivider(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val density = LocalDensity.current
    val dashPx = with(density) { 8.dp.toPx() }
    val gapPx = with(density) { 6.dp.toPx() }
    androidx.compose.foundation.Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
    ) {
        drawLine(
            color = color,
            start = Offset.Zero,
            end = Offset(size.width, 0f),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f)
        )
    }
}

/** 标签组区域（与 1.2.9 标签胶囊一致）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArticleTagsView(
    tags: List<String>,
    modifier: Modifier = Modifier,
    /** false：首帧即展示最终标签（如再次进入已收藏文章）时不播放入场动画，减轻卡顿与位移感 */
    animateTagAppearances: Boolean = true,
) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(
                if (animateTagAppearances) {
                    Modifier.animateContentSize(animationSpec = tween(durationMillis = TagFlowContentSizeAnimMs, easing = FastOutSlowInEasing))
                } else {
                    Modifier
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        tags.take(10).forEach { tag ->
            key(tag) {
                if (animateTagAppearances) {
                    UnifiedTagWithVisibilityAnimation(key = tag) {
                        UnifiedTag(
                            text = tag,
                            size = UnifiedTagSize.Large,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                } else {
                    UnifiedTag(
                        text = tag,
                        size = UnifiedTagSize.Large,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

@Composable
fun RenderBlock(
    block: ArticleBlock,
    modifier: Modifier = Modifier,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    onSvgClick: ((Int, IntRect) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    readLinks: Set<String> = emptySet(),
    favoriteLinks: Set<String> = emptySet(),
    onOpenArticle: ((FeedItem) -> Unit)? = null,
    currentArticle: FeedItem? = null,
    articleInsights: Map<String, ArticleInsight> = emptyMap(),
    /** 非 null 时 [ArticleBlock.EmbedWebBlock] 复用池内 WebView，减轻 LazyColumn 反复划入划出时的重载与掉帧 */
    embedWebViewPool: ArticleEmbedWebViewPool? = null,
    /** 外层 LazyColumn 的 [LazyListState]，仅顶层调用时提供；传入后 [VideoBlock] 可启用就地播放与可见性暂停 */
    listState: LazyListState? = null,
    /** 本 block 在外层 LazyColumn 中的稳定 key（由 [buildArticleBlockStableKeys] 生成）。嵌套调用时为 null */
    blockId: String? = null,
    /** 视频 Unsupported 分支降级为系统浏览器时使用；顶层调用时注入，嵌套时回退到 onLinkClick */
    onOpenExternalUrl: ((String) -> Unit)? = null,
    /** 正文块在 LazyColumn 中的序号，用于图片/视频首帧渲染分帧错峰。 */
    blockIndexInList: Int? = null,
    /** 图片首图解码成功或视频首帧可见时回调（每块可触发一次，由上层决定是否采纳首个媒体就绪）。 */
    onMediaRenderReady: ((String) -> Unit)? = null,
    /** false 时暂缓图片解码与视频封面挂载，与 LazyColumn 首 measure 错峰。 */
    mediaDecodeAllowed: Boolean = true,
    /** 全文 merge 等场景抑制图片分帧 defer，避免占位→解码二次闪变。 */
    suppressBodyListMotion: Boolean = false,
) {
    val articleLink = currentArticle?.link
    when (block) {
        is ArticleBlock.HeadingBlock -> HeadingBlockView(
            block,
            modifier,
            onLinkClick,
            cachedArticles,
            articleLink = articleLink,
            onImageClick = onImageClick,
            mediaDecodeAllowed = mediaDecodeAllowed,
        )
        is ArticleBlock.ParagraphBlock -> {
            val span = block.spans.singleOrNull()
            val link = (span as? SpanSegment.TextSpan)?.link
            if (link != null && block.spans.size == 1 && onLinkClick != null) {
                if (VideoUrlParser.isVideoUrl(link)) {
                    val videoInfo = VideoUrlParser.parse(link)
                    val syntheticBlockId = blockId ?: "paragraph_video_${link.hashCode()}"
                    DisableSelection {
                        VideoBlockView(
                            block = ArticleBlock.VideoBlock(
                                url = videoInfo?.displayUrl ?: link,
                                poster = videoInfo?.coverUrl,
                                provider = null
                            ),
                            blockId = syntheticBlockId,
                            modifier = modifier,
                            listState = listState,
                            articleLink = articleLink,
                            onOpenExternal = onOpenExternalUrl ?: onLinkClick,
                            onMediaRenderReady = onMediaRenderReady,
                            deferRenderFrames = mediaRenderDeferFrames(blockIndexInList),
                            mediaDecodeAllowed = mediaDecodeAllowed,
                        )
                    }
                    return
                }
                val cachedItem = cachedArticles?.get(link)
                if (cachedItem != null && onOpenArticle != null) {
                    val insight = articleInsights[cachedItem.link]
                    DisableSelection {
                        FeedCard(
                            item = cachedItem,
                            modifier = modifier,
                            isRead = cachedItem.link in readLinks,
                            isFavorited = cachedItem.link in favoriteLinks,
                            searchKeyword = null,
                            translatedTitle = null,
                            showOriginalTitleInList = null,
                            quickReadSummary = insight?.quickConclusion,
                            relevanceReason = insight?.relevanceReason,
                            changeSummary = insight?.changeSummary,
                            formattedTitle = displayCopyForUi(cachedItem.title, DisplayTextKind.Title),
                            groupPosition = UnifiedCardGroupPosition.Single,
                            onClick = { onOpenArticle(cachedItem) }
                        )
                    }
                    return
                }
            }
            ParagraphBlockView(
                block,
                modifier,
                onLinkClick,
                cachedArticles,
                articleLink = articleLink,
                onImageClick = onImageClick,
                mediaDecodeAllowed = mediaDecodeAllowed,
            )
        }
        is ArticleBlock.ImageBlock -> ImageBlockView(
            block = block,
            modifier = modifier,
            onImageClick = onImageClick,
            onLinkClick = onLinkClick,
            cachedArticles = cachedArticles,
            articleLink = articleLink,
            currentArticle = currentArticle,
            onImageDecoded = { onMediaRenderReady?.invoke("image") },
            deferDecodeFrames = imageBlockDecodeDeferFrames(
                block,
                blockIndexInList,
                suppressMergeMotion = suppressBodyListMotion,
            ),
            mediaDecodeAllowed = mediaDecodeAllowed,
            listState = listState,
            blockId = blockId ?: "image_${block.url.hashCode()}",
        )
        is ArticleBlock.QuoteBlock -> QuoteBlockView(
            block,
            modifier,
            onImageClick,
            onLinkClick,
            cachedArticles,
            readLinks,
            favoriteLinks,
            onOpenArticle,
            currentArticle,
            articleInsights,
            embedWebViewPool = embedWebViewPool,
            onOpenExternalUrl = onOpenExternalUrl,
            mediaDecodeAllowed = mediaDecodeAllowed,
        )
        is ArticleBlock.ListBlock -> ListBlockView(
            block,
            modifier,
            onLinkClick,
            cachedArticles,
            articleLink = articleLink,
            onImageClick = onImageClick,
            mediaDecodeAllowed = mediaDecodeAllowed,
        )
        is ArticleBlock.DefinitionListBlock -> DefinitionListBlockView(
            block,
            modifier,
            onLinkClick,
            cachedArticles,
            articleLink = articleLink,
            onImageClick = onImageClick,
            mediaDecodeAllowed = mediaDecodeAllowed,
        )
        is ArticleBlock.CodeBlock -> CodeBlockView(block, modifier)
        is ArticleBlock.MathBlock -> MathBlockView(block, modifier)
        is ArticleBlock.SvgBlock -> DisableSelection {
            SvgBlockView(
                block = block,
                modifier = modifier,
                articleLink = articleLink,
                blockIndex = blockIndexInList,
                onSvgClick = onSvgClick,
                deferDecodeFrames = mediaRenderDeferFrames(blockIndexInList),
                mediaDecodeAllowed = mediaDecodeAllowed,
                onImageDecoded = { onMediaRenderReady?.invoke("svg") },
            )
        }
        is ArticleBlock.DividerBlock -> DisableSelection { DividerBlockView(modifier) }
        is ArticleBlock.TableBlock -> ArticleTableBlockView(
            block = block,
            modifier = modifier,
            onLinkClick = onLinkClick,
            cachedArticles = cachedArticles,
            articleLink = articleLink,
            onImageClick = onImageClick,
        )
        is ArticleBlock.VideoBlock -> {
            val syntheticBlockId = blockId ?: "video_${block.url.hashCode()}"
            DisableSelection {
                VideoBlockView(
                    block = block,
                    blockId = syntheticBlockId,
                    modifier = modifier,
                    listState = listState,
                    articleLink = articleLink,
                    onOpenExternal = onOpenExternalUrl ?: onLinkClick ?: {},
                    onMediaRenderReady = onMediaRenderReady,
                    deferRenderFrames = mediaRenderDeferFrames(blockIndexInList),
                    mediaDecodeAllowed = mediaDecodeAllowed,
                )
            }
        }
        is ArticleBlock.AudioBlock -> DisableSelection { AudioBlockView(block, modifier, onLinkClick) }
        is ArticleBlock.CollapsibleBlock -> CollapsibleBlockView(
            block,
            modifier,
            onImageClick,
            onLinkClick,
            cachedArticles,
            readLinks,
            favoriteLinks,
            onOpenArticle,
            currentArticle,
            articleInsights,
            embedWebViewPool = embedWebViewPool,
            onOpenExternalUrl = onOpenExternalUrl,
        )
        is ArticleBlock.MiniProgramBlock -> DisableSelection {
            MiniProgramPreviewCard(block, modifier, onLinkClick)
        }
        is ArticleBlock.EmbedWebBlock -> DisableSelection {
            EmbedWebBlockView(block, modifier, embedWebViewPool)
        }
        is ArticleBlock.EventCardBlock -> DisableSelection {
            EventCardBlockView(
                block = block,
                modifier = modifier,
                onOpenExternalUrl = onOpenExternalUrl ?: onLinkClick,
            )
        }
        is ArticleBlock.AuthorCardBlock -> DisableSelection { AuthorCardBlockView(block, modifier) }
        is ArticleBlock.UnsupportedBlock -> UnsupportedBlockView(block, modifier)
    }
}

@Composable
internal fun ArticleTableCellText(
    spans: List<SpanSegment>,
    modifier: Modifier = Modifier,
    baseStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    textAlign: TextAlign? = null,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
) {
    if (spans.any { it is SpanSegment.InlineImageSpan }) {
        ArticleTableCellBlockContent(
            spans = spans,
            modifier = modifier,
            baseStyle = baseStyle,
            color = color,
            textAlign = textAlign,
            onLinkClick = onLinkClick,
            cachedArticles = cachedArticles,
            articleLink = articleLink,
            onImageClick = onImageClick,
        )
        return
    }
    DisplayRichText(
        spans = spans,
        kind = DisplayTextKind.Body,
        baseStyle = baseStyle,
        color = color,
        textAlign = textAlign,
        onLinkClick = onLinkClick,
        cachedArticles = cachedArticles,
        articleLink = articleLink,
        onTooltipOverlayShown = ArticleDetailWindowDebugTracker::markTooltipOverlayShown,
        onImageClick = onImageClick,
        stillImage = { url, imageModifier ->
            ArticleInScopeStillImage(
                url = url,
                modifier = imageModifier,
                preferredReferer = UrlOriginUtil.urlOrigin(articleLink),
                onImageCached = { cachedUrl, base64 ->
                    scheduleImageCachePersist(cachedUrl, base64)
                },
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun HeadingBlockView(
    block: ArticleBlock.HeadingBlock,
    modifier: Modifier = Modifier,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    mediaDecodeAllowed: Boolean = true,
) {
    val layoutDir = when (block.direction) {
        "rtl" -> LayoutDirection.Rtl
        "ltr" -> LayoutDirection.Ltr
        else -> null
    }
    val style = when (block.level) {
        1 -> MaterialTheme.typography.headlineMedium
        2 -> MaterialTheme.typography.titleLarge
        3 -> MaterialTheme.typography.titleMedium
        4 -> MaterialTheme.typography.titleSmall
        else -> MaterialTheme.typography.bodyMedium
    }
    Box(modifier = modifier) {
        if (layoutDir != null) {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                ArticleRichText(
                    spans = block.spans,
                    kind = DisplayTextKind.Title,
                    modifier = Modifier.padding(vertical = 8.dp),
                    baseStyle = style.copy(fontWeight = FontWeight.Bold),
                    textAlign = intToTextAlign(block.textAlign),
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                    mediaDecodeAllowed = mediaDecodeAllowed,
                )
            }
        } else {
            ArticleRichText(
                spans = block.spans,
                kind = DisplayTextKind.Title,
                modifier = Modifier.padding(vertical = 8.dp),
                baseStyle = style.copy(fontWeight = FontWeight.Bold),
                textAlign = intToTextAlign(block.textAlign),
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                articleLink = articleLink,
                onImageClick = onImageClick,
                mediaDecodeAllowed = mediaDecodeAllowed,
            )
        }
    }
}

@Composable
private fun ParagraphBlockView(
    block: ArticleBlock.ParagraphBlock,
    modifier: Modifier = Modifier,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    mediaDecodeAllowed: Boolean = true,
) {
    val density = LocalDensity.current
    val bodyStyle = MaterialTheme.typography.bodyMedium
    val lineHeightDp = with(density) { bodyStyle.lineHeight.toDp() }
    val verticalPadding = lineHeightDp * 0.6f
    val styleWithIndent = block.textIndent?.let { indentDp ->
        bodyStyle.copy(textIndent = TextIndent(firstLine = indentDp.sp))
    } ?: bodyStyle
    val layoutDir = when (block.direction) {
        "rtl" -> LayoutDirection.Rtl
        "ltr" -> LayoutDirection.Ltr
        else -> null
    }
    val rotationModifier = when (block.writingMode) {
        "vertical-rl" -> Modifier.graphicsLayer { rotationZ = 90f }
        "vertical-lr" -> Modifier.graphicsLayer { rotationZ = -90f }
        else -> Modifier
    }
    val textModifier = Modifier.padding(vertical = verticalPadding).then(rotationModifier)
    Box(modifier = modifier) {
        if (layoutDir != null) {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                ArticleRichText(
                    spans = block.spans,
                    kind = DisplayTextKind.Paragraph,
                    baseStyle = styleWithIndent,
                    textAlign = intToTextAlign(block.textAlign),
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                    mediaDecodeAllowed = mediaDecodeAllowed,
                )
            }
        } else {
            ArticleRichText(
                spans = block.spans,
                kind = DisplayTextKind.Paragraph,
                modifier = textModifier,
                baseStyle = styleWithIndent,
                textAlign = intToTextAlign(block.textAlign),
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                articleLink = articleLink,
                onImageClick = onImageClick,
                mediaDecodeAllowed = mediaDecodeAllowed,
            )
        }
    }
}

/** 与统一卡片一致的圆角 */
internal val ArticleImageCornerRadius = UnifiedCardCornerRadius

/** 正文图片、嵌入块、表格内图共用的裁切形状 */
internal val ArticleImageShape = UnifiedCardShape

/** 正文大图 HD 解码结果进程内缓存，LazyColumn 滚出再进入时避免重复 Coil 解码。 */
@Composable
private fun QuoteBlockView(
    block: ArticleBlock.QuoteBlock,
    modifier: Modifier = Modifier,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    readLinks: Set<String> = emptySet(),
    favoriteLinks: Set<String> = emptySet(),
    onOpenArticle: ((FeedItem) -> Unit)? = null,
    currentArticle: FeedItem? = null,
    articleInsights: Map<String, ArticleInsight> = emptyMap(),
    embedWebViewPool: ArticleEmbedWebViewPool? = null,
    onOpenExternalUrl: ((String) -> Unit)? = null,
    mediaDecodeAllowed: Boolean = true,
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val quoteBg = MaterialTheme.colorScheme.surfaceContainerLow
    val quoteBorderColor = MaterialTheme.colorScheme.outlineVariant
    val quoteTextColor = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, quoteBorderColor, RoundedCornerShape(8.dp))
            .background(quoteBg)
            .drawBehind {
                drawRect(
                    color = accentColor,
                    topLeft = Offset.Zero,
                    size = Size(4.dp.toPx(), size.height)
                )
            }
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
    ) {
        if (block.children.isNotEmpty()) {
            Column {
                block.children.forEach { childBlock ->
                    RenderBlock(
                        block = childBlock,
                        onImageClick = onImageClick,
                        onLinkClick = onLinkClick,
                        cachedArticles = cachedArticles,
                        readLinks = readLinks,
                        favoriteLinks = favoriteLinks,
                        onOpenArticle = onOpenArticle,
                        currentArticle = currentArticle,
                        articleInsights = articleInsights,
                        embedWebViewPool = embedWebViewPool,
                        onOpenExternalUrl = onOpenExternalUrl,
                        mediaDecodeAllowed = mediaDecodeAllowed,
                    )
                }
            }
        } else {
            ArticleRichText(
                spans = block.spans,
                baseStyle = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = quoteTextColor,
                textAlign = intToTextAlign(block.textAlign),
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                articleLink = currentArticle?.link,
                onImageClick = onImageClick,
                mediaDecodeAllowed = mediaDecodeAllowed,
            )
        }
    }
}

@Composable
private fun ListBlockView(
    block: ArticleBlock.ListBlock,
    modifier: Modifier = Modifier,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    mediaDecodeAllowed: Boolean = true,
) {
    Column(modifier = modifier.padding(vertical = 8.dp)) {
        RenderListItems(
            items = block.items,
            ordered = block.ordered,
            startIndex = block.startIndex,
            listStyleType = block.listStyleType,
            reversed = block.reversed,
            depth = 0,
            onLinkClick = onLinkClick,
            cachedArticles = cachedArticles,
            articleLink = articleLink,
            onImageClick = onImageClick,
            mediaDecodeAllowed = mediaDecodeAllowed,
        )
    }
}

@Composable
private fun DefinitionListBlockView(
    block: ArticleBlock.DefinitionListBlock,
    modifier: Modifier = Modifier,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    mediaDecodeAllowed: Boolean = true,
) {
    Column(modifier = modifier.padding(vertical = 8.dp)) {
        block.items.forEach { item ->
            if (item.term.isNotEmpty()) {
                ArticleRichText(
                    spans = item.term,
                    kind = DisplayTextKind.Title,
                    baseStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(bottom = 2.dp),
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                    mediaDecodeAllowed = mediaDecodeAllowed,
                )
            }
            item.definitions.forEach { defSpans ->
                ArticleRichText(
                    spans = defSpans,
                    modifier = Modifier.padding(start = 24.dp, bottom = 4.dp),
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                    mediaDecodeAllowed = mediaDecodeAllowed,
                )
            }
        }
    }
}

@Composable
private fun RenderListItems(
    items: List<ListItem>,
    ordered: Boolean,
    startIndex: Int,
    listStyleType: String?,
    reversed: Boolean,
    depth: Int,
    onLinkClick: ((String) -> Unit)?,
    cachedArticles: Map<String, FeedItem>?,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    mediaDecodeAllowed: Boolean = true,
) {
    val total = items.size
    val indexOffset = if (reversed) startIndex + total - 1 else startIndex
    items.forEachIndexed { index, item ->
        val number = if (reversed) indexOffset - index else indexOffset + index
        val marker = when {
            ordered -> formatListMarker(number, listStyleType, total) + " "
            depth == 0 -> "\u2022 "
            depth == 1 -> "\u25E6 "
            else -> "\u25AA "
        }
        Row(
            modifier = Modifier.padding(start = (8 + depth * 24).dp, top = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Start
        ) {
            ArticleListMarker(marker)
            ArticleRichText(
                spans = item.spans,
                modifier = Modifier.weight(1f),
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                articleLink = articleLink,
                onImageClick = onImageClick,
                mediaDecodeAllowed = mediaDecodeAllowed,
            )
        }
        item.children?.let { ch ->
            RenderListItems(
                items = ch,
                ordered = ordered,
                startIndex = startIndex,
                listStyleType = listStyleType,
                reversed = reversed,
                depth = depth + 1,
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                articleLink = articleLink,
                onImageClick = onImageClick,
                mediaDecodeAllowed = mediaDecodeAllowed,
            )
        }
    }
}

/** 列表序号 / 圆点；整块列表与拆行正文共用。 */
@Composable
internal fun ArticleListMarker(marker: String) {
    DisplayText(
        text = marker,
        modifier = Modifier.padding(end = 4.dp),
        kind = DisplayTextKind.Raw,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

internal fun formatListMarker(number: Int, listStyleType: String?, total: Int): String = when (listStyleType) {
    "lower-alpha" -> if (number in 1..26) "${('a' + number - 1)}." else "$number."
    "upper-alpha" -> if (number in 1..26) "${('A' + number - 1)}." else "$number."
    "lower-roman" -> "${toRoman(number)}."
    "upper-roman" -> "${toRoman(number).uppercase()}."
    "none" -> ""
    else -> "$number."
}

internal fun toRoman(n: Int): String {
    if (n < 1 || n > 3999) return n.toString()
    val values = listOf(1000 to "m", 900 to "cm", 500 to "d", 400 to "cd", 100 to "c", 90 to "xc", 50 to "l", 40 to "xl", 10 to "x", 9 to "ix", 5 to "v", 4 to "iv", 1 to "i")
    var num = n
    return buildString {
        for ((v, s) in values) while (num >= v) { append(s); num -= v }
    }
}

@Composable
private fun CodeBlockView(block: ArticleBlock.CodeBlock, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                shape = MaterialTheme.shapes.small
            )
            .padding(12.dp)
    ) {
        DisplayText(
            text = block.code,
            kind = DisplayTextKind.Code,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MathBlockView(block: ArticleBlock.MathBlock, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .then(if (block.display) Modifier.fillMaxWidth() else Modifier)
            .padding(vertical = 8.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                shape = MaterialTheme.shapes.small
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = if (block.display) Alignment.Center else Alignment.CenterStart
    ) {
        DisplayText(
            text = block.latex,
            kind = DisplayTextKind.Code,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun DividerBlockView(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(vertical = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun AudioBlockView(
    block: ArticleBlock.AudioBlock,
    modifier: Modifier = Modifier,
    onLinkClick: ((String) -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable { onLinkClick?.invoke(block.url) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.AudioFile,
            contentDescription = "音频",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        DisplayText(
            text = block.title ?: "音频",
            kind = DisplayTextKind.Title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CollapsibleBlockView(
    block: ArticleBlock.CollapsibleBlock,
    modifier: Modifier = Modifier,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    readLinks: Set<String> = emptySet(),
    favoriteLinks: Set<String> = emptySet(),
    onOpenArticle: ((FeedItem) -> Unit)? = null,
    currentArticle: FeedItem? = null,
    articleInsights: Map<String, ArticleInsight> = emptyMap(),
    embedWebViewPool: ArticleEmbedWebViewPool? = null,
    onOpenExternalUrl: ((String) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(8.dp))
            DisplayText(
                text = block.summary,
                kind = DisplayTextKind.Subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 12.dp, bottom = 12.dp)) {
                block.children.forEach { childBlock ->
                    RenderBlock(
                        block = childBlock,
                        onImageClick = onImageClick,
                        onLinkClick = onLinkClick,
                        cachedArticles = cachedArticles,
                        readLinks = readLinks,
                        favoriteLinks = favoriteLinks,
                        onOpenArticle = onOpenArticle,
                        currentArticle = currentArticle,
                        articleInsights = articleInsights,
                        embedWebViewPool = embedWebViewPool,
                        onOpenExternalUrl = onOpenExternalUrl,
                    )
                }
            }
        }
    }
}

/** 作者卡片：头像、名称、简介，样式参考资讯卡片，放在正文末尾。 */
