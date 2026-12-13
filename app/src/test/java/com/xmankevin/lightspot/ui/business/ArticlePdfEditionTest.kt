package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.PdfPageExpansion
import com.xmankevin.lightspot.data.article.PdfTranslation
import org.junit.Assert.assertEquals
import org.junit.Test

class ArticlePdfEditionTest {
    private val map = listOf(0, 0, 0, 1, 2, 2)
    private val top = ArticlePdfScrollAnchor(0, 0f)
    private val reflow: List<List<PdfPageExpansion>> = listOf(
        emptyList(), emptyList(),
        listOf(PdfPageExpansion(100f, 200f, 100f), PdfPageExpansion(400f, 600f, 200f)),
    )

    private fun switch(
        from: ArticlePdfScrollAnchor,
        toTranslation: Boolean,
        previous: ArticlePdfScrollAnchor = top,
    ) = pdfEditionAnchor(
        from, previous, toTranslation, map, listOf(800, 800, 800), listOf(800, 600, 400, 800, 1200, 300), reflow,
    )

    @Test
    fun continuationPagesDoNotShiftTheOriginalPageNumber() {
        val original = ArticlePdfScrollAnchor(2, .6f)
        val translated = pdfEditionAnchor(original, top, true, map)
        assertEquals(ArticlePdfScrollAnchor(4, .6f), translated)
        assertEquals(original, pdfEditionAnchor(translated, top, false, map))
        val continuation = ArticlePdfScrollAnchor(5, .6f)
        val pageEnd = ArticlePdfScrollAnchor(2, 1f)
        assertEquals(pageEnd, pdfEditionAnchor(continuation, top, false, map))
        assertEquals(continuation, pdfEditionAnchor(pageEnd, continuation, true, map))
        // 离开原页末尾后就按原页位置映射，不再跳回续页。
        assertEquals(translated, pdfEditionAnchor(original, continuation, true, map))
        assertEquals(ArticlePdfScrollAnchor(3, .6f), pdfEditionAnchor(original.copy(page = 1), continuation, true, map))
    }

    @Test
    fun extendedPageTracksTheSameLineAndAClampedReturnDoesNotLoseSupplement() {
        val source = listOf(800, 800, 800)
        val output = listOf(800, 600, 400, 1200, 800, 800)
        val original = ArticlePdfScrollAnchor(1, .75f)
        val translated = pdfEditionAnchor(original, top, true, map, source, output)
        assertEquals(ArticlePdfScrollAnchor(3, .5f), translated)
        assertEquals(original, pdfEditionAnchor(translated, top, false, map, source, output))
        val supplement = ArticlePdfScrollAnchor(3, .875f)
        val bottom = pdfEditionAnchor(supplement, top, false, map, source, output)
        assertEquals(ArticlePdfScrollAnchor(1, 1f), bottom)
        assertEquals(supplement, pdfEditionAnchor(bottom, supplement, true, map, source, output))
        val bookmark = ArticlePdfEditionBookmark(supplement, original)
        assertEquals(supplement, bookmark.returnAnchor(original.copy(contentY = .7502f)))
        assertEquals(null, bookmark.returnAnchor(original.copy(contentY = .6f)))
    }

    @Test
    fun readingLineFollowsExpandedParagraphsAndInterveningImagesInBothDirections() {
        val points = listOf(
            0 to 0, 50 to 50, 100 to 100, 150 to 200, 200 to 300, 300 to 400,
            400 to 500, 500 to 700, 600 to 900, 700 to 1000, 800 to 1100,
        )
        for ((sourceY, translatedY) in points) {
            val original = ArticlePdfScrollAnchor(2, sourceY / 800f)
            val translated = switch(original, true)
            assertEquals(4, translated.page)
            assertEquals(translatedY / 1200f, translated.contentY, .000001f)
            val restored = switch(translated, false)
            assertEquals(original.page, restored.page)
            assertEquals(original.contentY, restored.contentY, .000001f)
        }
    }

    @Test
    fun onlySupplementAndContinuationKeepTheirOwnPositionBeyondReflowedBody() {
        val bottom = ArticlePdfScrollAnchor(2, 1f)
        val body = ArticlePdfScrollAnchor(4, 1000f / 1200)
        assertEquals(ArticlePdfScrollAnchor(4, 1100f / 1200), switch(bottom, true, body))
        val supplement = ArticlePdfScrollAnchor(4, 1150f / 1200)
        assertEquals(bottom, switch(supplement, false))
        assertEquals(supplement, switch(bottom, true, supplement))
        val continuation = ArticlePdfScrollAnchor(5, .625f)
        val original = switch(continuation, false)
        assertEquals(ArticlePdfScrollAnchor(2, 1f), original)
        assertEquals(continuation, switch(original, true, continuation))
        val landed = original.copy(contentY = .5f)
        val bookmark = ArticlePdfEditionBookmark(continuation, landed)
        assertEquals(continuation, bookmark.returnAnchor(landed))
        val moved = landed.copy(contentY = .875f)
        assertEquals(null, bookmark.returnAnchor(moved))
        assertEquals(body, switch(moved, true, continuation))
    }

    @Test
    fun onlyPublishedEditionCanReplaceOriginal() {
        val original = ArticleFileBody.PdfReady("original")
        val ready = original.copy(translation = PdfTranslation("translated", map, listOf(2)))
        assertEquals("original", original.copy(translating = true).displayedUri)
        assertEquals("original", original.copy(showTranslation = true).displayedUri)
        assertEquals("translated", ready.copy(showTranslation = true).displayedUri)
        assertEquals("original", ready.displayedUri)
    }
}
