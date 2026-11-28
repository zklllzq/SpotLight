package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntRect
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.ui.business.TableCellBlockStackSpacing
import com.xmankevin.lightspot.ui.business.display.DisplayRichText
import com.xmankevin.lightspot.util.display.DisplayTextKind

/** 正文富文本：没有行内图时一整段排版；有行内图时文字段与图片槽按原顺序竖排。 */
@Composable
internal fun ArticleRichText(
    spans: List<SpanSegment>,
    modifier: Modifier = Modifier,
    kind: DisplayTextKind = DisplayTextKind.Body,
    baseStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    textAlign: TextAlign? = null,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    mediaDecodeAllowed: Boolean = true,
) {
    val runs = remember(spans) { inlineRuns(spans) }
    if (runs.none { it is ArticleInlineRun.Images }) {
        DisplayRichText(
            spans = spans,
            kind = kind,
            baseStyle = baseStyle,
            color = color,
            textAlign = textAlign,
            onLinkClick = onLinkClick,
            cachedArticles = cachedArticles,
            articleLink = articleLink,
            onTooltipOverlayShown = ArticleDetailWindowDebugTracker::markTooltipOverlayShown,
            onImageClick = onImageClick,
            modifier = modifier,
        )
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TableCellBlockStackSpacing)) {
        runs.forEach { run ->
            when (run) {
                is ArticleInlineRun.Text -> DisplayRichText(
                    spans = run.spans,
                    kind = kind,
                    baseStyle = baseStyle,
                    color = color,
                    textAlign = textAlign,
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onTooltipOverlayShown = ArticleDetailWindowDebugTracker::markTooltipOverlayShown,
                    modifier = Modifier.fillMaxWidth(),
                )
                is ArticleInlineRun.Images -> run.urls.forEach { url ->
                    ArticleInlinePipelineSlot(
                        url = url,
                        articleLink = articleLink,
                        onImageClick = onImageClick,
                        mediaDecodeAllowed = mediaDecodeAllowed,
                    )
                }
            }
        }
    }
}
