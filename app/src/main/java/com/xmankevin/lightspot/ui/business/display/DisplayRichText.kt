package com.xmankevin.lightspot.ui.business.display

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.image.scheduleImageCachePersist
import com.xmankevin.lightspot.ui.business.ImageLoadingPlaceholder
import com.xmankevin.lightspot.ui.business.TableInlineImageDisplayWidth
import com.xmankevin.lightspot.ui.business.UnifiedImage
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.business.UnifiedAnimatedImage
import com.xmankevin.lightspot.data.image.ArticleImageUrls
import com.xmankevin.lightspot.ui.unified.observe.registerDisplay
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import com.xmankevin.lightspot.util.video.VideoUrlParser
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.size
import com.xmankevin.lightspot.util.display.formatSpansForDisplay

private const val TOOLTIP_OVERLAY_FADE_MS = 120

/**
 * 文章富文本 span 渲染（DCS 展示层入口）。
 * 默认 [precomputed]=true：假定 spans 已由 Gateway/ sidecar 格式化，渲染层不再二次 CJK 规则。
 */
@Composable
fun DisplayRichText(
    spans: List<SpanSegment>,
    modifier: Modifier = Modifier,
    kind: DisplayTextKind = DisplayTextKind.Body,
    precomputed: Boolean = true,
    baseStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    textAlign: TextAlign? = null,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    onTooltipOverlayShown: ((String?) -> Unit)? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    stillImage: (@Composable (url: String, modifier: Modifier) -> Unit)? = null,
) {
    if (spans.isEmpty()) return
    val normalizedSpans = remember(spans, kind, precomputed) {
        if (precomputed) {
            spans
        } else {
            DisplayCopyGateway.formatSpansForDisplay(spans, kind)
        }
    }
    val cachedArticleLinks = cachedArticles?.keys ?: emptySet()
    val highlightBg = MaterialTheme.colorScheme.tertiaryContainer
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val externalLinkColor = MaterialTheme.colorScheme.primary
    val (annotatedString, emojiPlaceholders, linkDecorationPlaceholders) = remember(
        normalizedSpans,
        baseStyle,
        highlightBg,
        codeBg,
        cachedArticleLinks,
        externalLinkColor,
    ) {
        buildSpansAnnotatedString(
            normalizedSpans,
            baseStyle,
            highlightBg,
            codeBg,
            cachedArticleLinks,
            externalLinkColor,
        )
    }
    val onImageClickState = rememberUpdatedState(onImageClick)
    val stillImageState = rememberUpdatedState(stillImage)
    val inlineImages = normalizedSpans.filterIsInstance<SpanSegment.InlineImageSpan>()
    val bodyFontSize = baseStyle.fontSize
    val inlineSlot = with(LocalDensity.current) { TableInlineImageDisplayWidth.toSp() }
    val inlineContentMap = remember(inlineImages, emojiPlaceholders, linkDecorationPlaceholders, bodyFontSize, inlineSlot) {
        val imageMap = inlineImages.associate { img ->
            "img_${img.url}" to InlineTextContent(
                placeholder = Placeholder(
                    width = inlineSlot,
                    height = inlineSlot,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                ),
            ) {
                val inlineModel = img.url
                var imageBounds by remember(inlineModel) { mutableStateOf(IntRect.Zero) }
                val clickMod = if (onImageClickState.value != null) {
                    Modifier
                        .onGloballyPositioned { coords ->
                            imageBounds = coords.boundsInWindow().roundToIntRect()
                        }
                        .clickable {
                            onImageClickState.value?.invoke(inlineModel, imageBounds)
                        }
                } else {
                    Modifier
                }
                if (ArticleImageUrls.isLikelyGifUrl(inlineModel)) {
                    UnifiedAnimatedImage(
                        model = inlineModel,
                        contentDescription = null,
                        modifier = Modifier.size(TableInlineImageDisplayWidth).then(clickMod),
                        contentScale = ContentScale.Fit,
                        loadingContent = { ImageLoadingPlaceholder(useShimmer = true) },
                        preferredReferer = UrlOriginUtil.urlOrigin(articleLink),
                    )
                } else {
                    val imageMod = Modifier.size(TableInlineImageDisplayWidth).then(clickMod)
                    val slot = stillImageState.value
                    if (slot != null) {
                        slot(inlineModel, imageMod)
                    } else {
                        UnifiedImage(
                            model = inlineModel,
                            contentDescription = null,
                            modifier = imageMod,
                            contentScale = ContentScale.Fit,
                            loadingContent = { ImageLoadingPlaceholder(useShimmer = true) },
                            preferredReferer = UrlOriginUtil.urlOrigin(articleLink),
                            onImageCached = ::scheduleImageCachePersist,
                        )
                    }
                }
            }
        }
        val emojiMap = emojiPlaceholders.associate { (key, run) ->
            key to InlineTextContent(
                placeholder = Placeholder(
                    width = 1.em,
                    height = 1.em,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                ),
            ) {
                EmojiInlineContent(run = run, fontSize = bodyFontSize)
            }
        }
        val linkDecMap = linkDecorationPlaceholders.associate { (key, symbol) ->
            key to InlineTextContent(
                placeholder = Placeholder(
                    width = 1.em,
                    height = 1.em,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                ),
            ) {
                LinkDecorationInlineContent(symbol = symbol, fontSize = bodyFontSize)
            }
        }
        imageMap + emojiMap + linkDecMap
    }
    val layoutResult = remember { mutableStateOf<TextLayoutResult?>(null) }
    var tooltipState by remember { mutableStateOf<TooltipOverlayState?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var bubbleSize by remember { mutableStateOf(IntSize.Zero) }
    var tooltipVisible by remember { mutableStateOf(false) }
    val tooltipAlpha by animateFloatAsState(
        targetValue = if (tooltipVisible) 1f else 0f,
        animationSpec = tween(durationMillis = TOOLTIP_OVERLAY_FADE_MS, easing = FastOutSlowInEasing),
        label = "tooltipOverlayAlpha",
    )
    val hasLinksOrTooltips = onLinkClick != null ||
        normalizedSpans.any { it is SpanSegment.TextSpan && it.tooltip != null }
    Box(
        modifier = modifier.onGloballyPositioned { containerSize = it.size },
    ) {
        Text(
            text = annotatedString,
            style = baseStyle.copy(color = color).let {
                if (textAlign != null) it.copy(textAlign = textAlign) else it
            },
            inlineContent = inlineContentMap,
            modifier = Modifier.registerDisplay(annotatedString.text, kind.name).then(
                if (hasLinksOrTooltips) {
                Modifier.pointerInput(annotatedString) {
                    detectTapGestures(
                        onTap = { offset ->
                            tooltipVisible = false
                            layoutResult.value?.let { result ->
                                val pos = result.getOffsetForPosition(offset)
                                annotatedString.getStringAnnotations("URL", pos, pos)
                                    .firstOrNull()?.let { onLinkClick?.invoke(it.item) }
                            }
                        },
                        onLongPress = { offset ->
                            layoutResult.value?.let { result ->
                                val pos = result.getOffsetForPosition(offset)
                                val tooltip = annotatedString.getStringAnnotations("tooltip", pos, pos).firstOrNull()
                                val next = tooltip?.item?.let { TooltipOverlayState(text = it, anchor = offset) }
                                tooltipState = next
                                tooltipVisible = next != null
                                if (next != null) {
                                    onTooltipOverlayShown?.invoke(articleLink)
                                }
                            }
                        },
                    )
                }
            } else {
                Modifier
            },
            ),
            onTextLayout = { layoutResult.value = it },
        )
        val activeTooltip = tooltipState
        if (activeTooltip != null) {
            LaunchedEffect(activeTooltip.text, activeTooltip.anchor) {
                delay(2000)
                tooltipVisible = false
            }
            LaunchedEffect(tooltipVisible, activeTooltip.text, activeTooltip.anchor) {
                if (!tooltipVisible) {
                    delay(TOOLTIP_OVERLAY_FADE_MS.toLong())
                    if (!tooltipVisible) {
                        tooltipState = null
                    }
                }
            }
            DisplayText(
                text = activeTooltip.text,
                kind = DisplayTextKind.Raw,
                precomputed = true,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(1f)
                    .onGloballyPositioned { bubbleSize = it.size }
                    .graphicsLayer(alpha = tooltipAlpha)
                    .offset {
                        computeTooltipOverlayOffset(
                            anchor = activeTooltip.anchor,
                            containerSize = containerSize,
                            bubbleSize = bubbleSize,
                        )
                    }
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

internal fun computeTooltipOverlayOffset(
    anchor: Offset,
    containerSize: IntSize,
    bubbleSize: IntSize,
    marginPx: Int = 16,
    verticalGapPx: Int = 12,
): IntOffset {
    val maxX = (containerSize.width - bubbleSize.width - marginPx).coerceAtLeast(marginPx)
    val proposedX = (anchor.x - bubbleSize.width / 2f).roundToInt()
    val x = proposedX.coerceIn(marginPx, maxX)

    val maxY = (containerSize.height - bubbleSize.height - marginPx).coerceAtLeast(marginPx)
    val yAbove = (anchor.y - bubbleSize.height - verticalGapPx).roundToInt()
    val yBelow = (anchor.y + verticalGapPx).roundToInt()
    val y = if (yAbove >= marginPx) {
        yAbove
    } else {
        yBelow.coerceIn(marginPx, maxY)
    }
    return IntOffset(x, y)
}

private data class TooltipOverlayState(
    val text: String,
    val anchor: Offset,
)

private fun buildSpansAnnotatedString(
    spans: List<SpanSegment>,
    baseStyle: androidx.compose.ui.text.TextStyle,
    highlightBg: Color,
    codeBg: Color,
    cachedArticleLinks: Set<String>,
    externalLinkColor: Color,
): Triple<AnnotatedString, List<Pair<String, String>>, List<Pair<String, String>>> {
    val emojiPlaceholders = mutableListOf<Pair<String, String>>()
    val linkDecorationPlaceholders = mutableListOf<Pair<String, String>>()
    val annotatedString = buildAnnotatedString {
        var emojiIndex = 0
        var linkDecIndex = 0
        for (span in spans) {
            when (span) {
                is SpanSegment.LinkDecorationSpan -> {
                    val key = "linkdec_$linkDecIndex"
                    linkDecIndex++
                    linkDecorationPlaceholders.add(key to span.symbol)
                    if (span.link != null) pushStringAnnotation(tag = "URL", annotation = span.link)
                    appendInlineContent(key, span.symbol)
                    if (span.link != null) pop()
                }
                is SpanSegment.TextSpan -> {
                    val style = SpanStyle(
                        fontWeight = if (span.bold) FontWeight.Bold else null,
                        fontStyle = if (span.italic) FontStyle.Italic else null,
                        textDecoration = buildTextDecoration(span),
                        fontFamily = if (span.code) FontFamily.Monospace else null,
                        fontSize = when {
                            span.fontSize != null -> (baseStyle.fontSize.value * span.fontSize).sp
                            span.small -> (baseStyle.fontSize.value * 0.85f).sp
                            span.superscript || span.subscript -> (baseStyle.fontSize.value * 0.75f).sp
                            else -> TextUnit.Unspecified
                        },
                        baselineShift = when {
                            span.superscript -> BaselineShift.Superscript
                            span.subscript -> BaselineShift.Subscript
                            else -> null
                        },
                        color = span.color?.let { Color(it) } ?: Color.Unspecified,
                        letterSpacing = span.letterSpacing?.let { it.sp } ?: TextUnit.Unspecified,
                        background = when {
                            span.highlight -> highlightBg
                            span.code -> codeBg
                            span.backgroundColor != null -> Color(span.backgroundColor)
                            else -> Color.Unspecified
                        },
                    )
                    val text = when (span.textTransform) {
                        "uppercase" -> span.text.uppercase()
                        "lowercase" -> span.text.lowercase()
                        "capitalize" -> span.text.split(" ").joinToString(" ") { w ->
                            w.replaceFirstChar { c -> c.uppercase() }
                        }
                        else -> span.text
                    }
                    fun appendTextWithEmojiAsInline(currentStyle: SpanStyle) {
                        for ((run, isEmoji) in text.toEmojiRuns()) {
                            if (isEmoji) {
                                val key = "emoji_$emojiIndex"
                                emojiIndex++
                                emojiPlaceholders.add(key to run)
                                appendInlineContent(key, run)
                            } else {
                                withStyle(currentStyle) { append(run) }
                            }
                        }
                    }
                    if (span.link != null) {
                        pushStringAnnotation(tag = "URL", annotation = span.link)
                        val isExternalLink = !VideoUrlParser.isVideoUrl(span.link) &&
                            span.link !in cachedArticleLinks
                        val linkStyle = if (isExternalLink) {
                            style.copy(
                                color = externalLinkColor,
                                textDecoration = TextDecoration.Underline,
                            )
                        } else {
                            style
                        }
                        appendTextWithEmojiAsInline(linkStyle)
                        pop()
                    } else if (span.tooltip != null) {
                        pushStringAnnotation(tag = "tooltip", annotation = span.tooltip)
                        appendTextWithEmojiAsInline(style)
                        pop()
                    } else {
                        appendTextWithEmojiAsInline(style)
                    }
                }
                is SpanSegment.InlineImageSpan -> {
                    appendInlineContent("img_${span.url}", "[图片]")
                }
            }
        }
    }
    return Triple(annotatedString, emojiPlaceholders, linkDecorationPlaceholders)
}

@Composable
private fun EmojiInlineContent(run: String, fontSize: TextUnit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = run,
            fontSize = fontSize,
            lineHeight = fontSize,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
}

@Composable
private fun LinkDecorationInlineContent(symbol: String, fontSize: TextUnit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = symbol, fontSize = fontSize)
    }
}

private fun buildTextDecoration(span: SpanSegment.TextSpan): TextDecoration? {
    val decorations = mutableListOf<TextDecoration>()
    if (span.underline) decorations.add(TextDecoration.Underline)
    if (span.strikethrough) decorations.add(TextDecoration.LineThrough)
    return if (decorations.isEmpty()) null else TextDecoration.combine(decorations)
}

private fun isEmojiCodePoint(codePoint: Int): Boolean = when {
    codePoint in 0x1F300..0x1F9FF -> true
    codePoint in 0x2600..0x26FF -> true
    codePoint in 0x2700..0x27BF -> true
    codePoint in 0x25A0..0x25FF -> true
    else -> false
}

private fun String.toEmojiRuns(): List<Pair<String, Boolean>> {
    if (isEmpty()) return emptyList()
    return runCatching {
        val list = mutableListOf<Pair<String, Boolean>>()
        var i = 0
        while (i < length) {
            val cp = codePointAt(i)
            val isEmoji = isEmojiCodePoint(cp)
            val charCount = Character.charCount(cp)
            val run = substring(i, i + charCount)
            val last = list.lastOrNull()
            if (last != null && last.second == isEmoji) {
                list[list.lastIndex] = (last.first + run) to isEmoji
            } else {
                list.add(run to isEmoji)
            }
            i += charCount
        }
        list
    }.getOrElse { listOf(this to false) }
}
