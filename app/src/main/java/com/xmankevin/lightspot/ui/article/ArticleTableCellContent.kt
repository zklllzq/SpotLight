package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntRect
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.ui.business.TableCellBlockStackSpacing
import com.xmankevin.lightspot.ui.business.display.DisplayRichText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.network.UrlOriginUtil
/**
 * 表格单元格块状排版：含 [SpanSegment.InlineImageSpan] 时按 span 顺序纵向堆叠（图与文换行，非同行 inline）。
 * 图走 [ArticleTableCellLightweightStillImage]，禁止表内挂 HDR SurfaceView / LiveHost。
 */
@Composable
internal fun ArticleTableCellBlockContent(
    spans: List<SpanSegment>,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle,
    color: Color,
    textAlign: TextAlign? = null,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
) {
    val columnAlign = when (textAlign) {
        TextAlign.Center -> Alignment.CenterHorizontally
        TextAlign.End, TextAlign.Right -> Alignment.End
        else -> Alignment.Start
    }
    val referer = UrlOriginUtil.urlOrigin(articleLink)
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = columnAlign,
    ) {
        var hasPriorBlock = false
        spans.forEach { span ->
            when (span) {
                is SpanSegment.TextSpan -> {
                    if (span.text.isBlank()) return@forEach
                    if (hasPriorBlock) {
                        Spacer(modifier = Modifier.height(TableCellBlockStackSpacing))
                    }
                    DisplayRichText(
                        spans = listOf(span),
                        kind = DisplayTextKind.Body,
                        baseStyle = baseStyle,
                        color = color,
                        textAlign = textAlign,
                        onLinkClick = onLinkClick,
                        cachedArticles = cachedArticles,
                        articleLink = articleLink,
                        onTooltipOverlayShown = ArticleDetailWindowDebugTracker::markTooltipOverlayShown,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    hasPriorBlock = true
                }
                is SpanSegment.InlineImageSpan -> {
                    if (hasPriorBlock) {
                        Spacer(modifier = Modifier.height(TableCellBlockStackSpacing))
                    }
                    ArticleTableCellLightweightStillImage(
                        url = span.url,
                        preferredReferer = referer,
                        onImageClick = onImageClick,
                    )
                    hasPriorBlock = true
                }
                is SpanSegment.LinkDecorationSpan -> {
                    if (hasPriorBlock) {
                        Spacer(modifier = Modifier.height(TableCellBlockStackSpacing))
                    }
                    DisplayRichText(
                        spans = listOf(span),
                        kind = DisplayTextKind.Body,
                        baseStyle = baseStyle,
                        color = color,
                        textAlign = textAlign,
                        onLinkClick = onLinkClick,
                        cachedArticles = cachedArticles,
                        articleLink = articleLink,
                        onTooltipOverlayShown = ArticleDetailWindowDebugTracker::markTooltipOverlayShown,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    hasPriorBlock = true
                }
            }
        }
    }
}
