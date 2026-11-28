package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs
import com.xmankevin.lightspot.util.display.DisplayTextKind

/** 含行内图的正文拆成的懒列表项，及行内图预取用的地址。 */
internal data class ArticleSplitBody(
    val rows: List<ArticleBodyLazyRow>,
    val imageUrls: List<String>,
)

/** 正文没有行内图时返回 null，走整篇一项的跨段落选区文档。 */
@Composable
internal fun rememberArticleSplitBody(
    blocks: List<ArticleBlock>,
    blockKeys: List<String>,
): ArticleSplitBody? = remember(blocks, blockKeys) {
    if (!articleBodyHasInlineImage(blocks)) return@remember null
    val rows = groupArticleBodyRows(expandArticleBodyEntries(blocks, blockKeys))
    ArticleSplitBody(
        rows = rows,
        imageUrls = rows.mapNotNull { (it as? ArticleBodyLazyRow.Image)?.entry?.url },
    )
}

/** 拆行正文：两图之间的文字合成一项共用一份选区（整块行走 [blockContent]），图片行走行内图槽。 */
internal fun LazyListScope.articleSplitBodyItems(
    split: ArticleSplitBody,
    reach: ArticleInlineReachStore,
    skipMotion: Boolean,
    listMotion: ListItemMotionSpecs,
    excludesSelection: (blockIndex: Int) -> Boolean,
    blockContent: @Composable (blockIndex: Int, modifier: Modifier) -> Unit,
    onLinkClick: ((String) -> Unit)?,
    cachedArticles: Map<String, FeedItem>?,
    articleLink: String?,
    onImageClick: ((String, IntRect) -> Unit)?,
    mediaDecodeAllowed: Boolean,
) {
    split.rows.forEach { row ->
        when (row) {
            is ArticleBodyLazyRow.TextRun -> item(key = row.lazyKey, contentType = "body_text_run") {
                SelectionContainer {
                    Column(articleBodyItemMotionModifier(skipMotion = skipMotion, listMotion = listMotion, base = Modifier.fillMaxWidth())) {
                        val rowModifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        row.entries.forEach { entry ->
                            key(entry.lazyKey) {
                                ArticleBodyTextRunEntry(entry, rowModifier, excludesSelection, blockContent, onLinkClick, cachedArticles, articleLink)
                            }
                        }
                    }
                }
            }
            is ArticleBodyLazyRow.Image -> item(key = row.lazyKey, contentType = "body_image_row") {
                ArticleBodyLazyImageRow(
                    entry = row.entry,
                    modifier = articleBodyItemMotionModifier(
                        skipMotion = skipMotion,
                        listMotion = listMotion,
                        base = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ),
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                    mediaDecodeAllowed = mediaDecodeAllowed,
                    imageOrdinal = row.ordinal,
                    reach = reach,
                )
            }
        }
    }
}

@Composable
private fun ArticleBodyTextRunEntry(
    entry: ArticleBodyLazyEntry.Textual,
    modifier: Modifier,
    excludesSelection: (blockIndex: Int) -> Boolean,
    blockContent: @Composable (blockIndex: Int, modifier: Modifier) -> Unit,
    onLinkClick: ((String) -> Unit)?,
    cachedArticles: Map<String, FeedItem>?,
    articleLink: String?,
) {
    when (entry) {
        is ArticleBodyLazyEntry.Whole -> if (excludesSelection(entry.blockIndex)) {
            DisableSelection { blockContent(entry.blockIndex, modifier) }
        } else {
            blockContent(entry.blockIndex, modifier)
        }
        is ArticleBodyLazyEntry.Text -> ArticleBodyLazyTextRow(entry, modifier, onLinkClick, cachedArticles, articleLink)
    }
}

@Composable
private fun ArticleBodyLazyTextRow(
    entry: ArticleBodyLazyEntry.Text,
    modifier: Modifier,
    onLinkClick: ((String) -> Unit)?,
    cachedArticles: Map<String, FeedItem>?,
    articleLink: String?,
) {
    val paragraph = entry.paragraph
    if (paragraph != null) {
        ArticleBodyLazyParagraphTextRow(entry, paragraph, modifier, onLinkClick, cachedArticles, articleLink)
        return
    }
    val nest = entry.listDepth?.let { (8 + it * 24).dp } ?: 0.dp
    Row(
        modifier.padding(start = nest),
        verticalAlignment = Alignment.Top,
    ) {
        if (entry.marker != null) {
            ArticleListMarker(entry.marker)
        }
        ArticleRichText(
            spans = entry.spans,
            modifier = Modifier.weight(1f),
            onLinkClick = onLinkClick,
            cachedArticles = cachedArticles,
            articleLink = articleLink,
        )
    }
}

/** 段落拆出的文字行：字样、对齐、方向与 [ParagraphBlockView] 一致；首行缩进和上下间距只给段首段尾。 */
@Composable
private fun ArticleBodyLazyParagraphTextRow(
    entry: ArticleBodyLazyEntry.Text,
    paragraph: ArticleBlock.ParagraphBlock,
    modifier: Modifier,
    onLinkClick: ((String) -> Unit)?,
    cachedArticles: Map<String, FeedItem>?,
    articleLink: String?,
) {
    val bodyStyle = MaterialTheme.typography.bodyMedium
    val edgePadding = with(LocalDensity.current) { bodyStyle.lineHeight.toDp() } * 0.6f
    val style = paragraph.textIndent
        ?.takeIf { entry.firstInBlock }
        ?.let { bodyStyle.copy(textIndent = TextIndent(firstLine = it.sp)) }
        ?: bodyStyle
    val layoutDir = when (paragraph.direction) {
        "rtl" -> LayoutDirection.Rtl
        "ltr" -> LayoutDirection.Ltr
        else -> LocalLayoutDirection.current
    }
    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        ArticleRichText(
            spans = entry.spans,
            modifier = modifier.padding(
                top = if (entry.firstInBlock) edgePadding else 0.dp,
                bottom = if (entry.lastInBlock) edgePadding else 0.dp,
            ),
            kind = DisplayTextKind.Paragraph,
            baseStyle = style,
            textAlign = intToTextAlign(paragraph.textAlign),
            onLinkClick = onLinkClick,
            cachedArticles = cachedArticles,
            articleLink = articleLink,
        )
    }
}

@Composable
private fun ArticleBodyLazyImageRow(
    entry: ArticleBodyLazyEntry.Image,
    modifier: Modifier,
    articleLink: String?,
    onImageClick: ((String, IntRect) -> Unit)?,
    mediaDecodeAllowed: Boolean,
    imageOrdinal: Int,
    reach: ArticleInlineReachStore,
) {
    val nest = entry.listDepth?.let { (8 + it * 24).dp } ?: 0.dp
    Row(
        modifier.padding(start = nest),
        verticalAlignment = Alignment.Top,
    ) {
        if (entry.marker != null) {
            ArticleListMarker(entry.marker)
        }
        ArticleInlinePipelineSlot(
            url = entry.url,
            articleLink = articleLink,
            onImageClick = onImageClick,
            mediaDecodeAllowed = mediaDecodeAllowed,
            imageOrdinal = imageOrdinal,
            reach = reach,
        )
    }
}
