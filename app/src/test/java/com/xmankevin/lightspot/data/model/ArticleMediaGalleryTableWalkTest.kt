package com.xmankevin.lightspot.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleMediaGalleryTableWalkTest {

    @Test
    fun orderedMediaGalleryItems_walksTableBlockInlineImages() {
        val url = "https://static.leiphone.com/uploads/cell.jpg"
        val table = ArticleBlock.TableBlock(
            rows = listOf(
                TableRow(
                    cells = listOf(
                        TableCell(spans = listOf(SpanSegment.TextSpan("规格"))),
                        TableCell(spans = listOf(SpanSegment.InlineImageSpan(url))),
                    ),
                ),
            ),
        )
        val items = listOf(table).orderedMediaGalleryItems("https://www.leiphone.com/article.html")
        assertEquals(1, items.size)
        val remote = items.single() as ArticleMediaGalleryItem.RemoteImage
        assertEquals(url, remote.url)
    }

    @Test
    fun orderedMediaGalleryItems_emptyTableCell_doesNotDropSiblingImage() {
        val url = "https://static.leiphone.com/uploads/nested.jpg"
        val table = ArticleBlock.TableBlock(
            rows = listOf(
                TableRow(
                    cells = listOf(
                        TableCell(spans = emptyList()),
                        TableCell(spans = listOf(SpanSegment.InlineImageSpan(url))),
                    ),
                ),
            ),
        )
        val items = listOf(table).orderedMediaGalleryItems("https://www.leiphone.com/article.html")
        assertTrue(items.any { it is ArticleMediaGalleryItem.RemoteImage && it.url == url })
    }

    @Test
    fun orderedMediaGalleryItems_includesParagraphAndListInlineImages() {
        val paragraphUrl = "https://aresluna.org/images/a.avif"
        val listUrl = "https://aresluna.org/images/b.avif"
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(
                    SpanSegment.TextSpan("前文"),
                    SpanSegment.InlineImageSpan(paragraphUrl),
                ),
            ),
            ArticleBlock.ListBlock(
                ordered = false,
                items = listOf(
                    ListItem(spans = listOf(SpanSegment.InlineImageSpan(listUrl))),
                ),
            ),
        )
        val urls = blocks.orderedMediaGalleryItems("https://aresluna.org/ui-style-guides/")
            .filterIsInstance<ArticleMediaGalleryItem.RemoteImage>()
            .map { it.url }
        assertEquals(listOf(paragraphUrl, listUrl), urls)
    }
}
