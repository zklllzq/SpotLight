package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.data.article.resolveArticlePdfTopBarTitleVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticlePdfScrollGeometryTest {

    private fun geometry(
        firstVisiblePage: Int,
        firstPageTopPx: Float,
        nextPageTopPx: Float? = firstPageTopPx + Stride,
        fallbackStridePx: Float = 0f,
        pageCount: Int = 10,
    ) = articlePdfScrollGeometry(
        firstVisiblePage = firstVisiblePage,
        firstPageTopPx = firstPageTopPx,
        nextPageTopPx = nextPageTopPx,
        fallbackStridePx = fallbackStridePx,
        pageCount = pageCount,
        viewportHeightPx = Viewport,
        topInsetPx = TopInset,
        bottomInsetPx = BottomInset,
    )

    @Test
    fun atTop_fractionZero_firstPage() {
        val g = geometry(firstVisiblePage = 0, firstPageTopPx = TopInset.toFloat())
        assertNotNull(g)
        assertEquals(0f, g!!.fraction, 0.0001f)
        assertEquals(1, g.currentPage(10))
    }

    @Test
    fun readingLineInsideThirdPage_reportsPage3() {
        // 第 3 页（下标 2）顶边比阅读线高半页
        val g = geometry(firstVisiblePage = 2, firstPageTopPx = TopInset - Stride / 2f)!!
        assertEquals(2.5f, g.positionPages, 0.0001f)
        assertEquals(3, g.currentPage(10))
    }

    @Test
    fun pageAboveTopBar_stillCountsAsScrolledPast() {
        // 第 1 页还露在顶栏下，但阅读线已在第 2 页
        val g = geometry(firstVisiblePage = 0, firstPageTopPx = TopInset - Stride * 1.2f)!!
        assertEquals(2, g.currentPage(10))
    }

    @Test
    fun end_isFractionOne_andClampedPage() {
        val readable = (Viewport - TopInset - BottomInset).toFloat()
        val maxPosition = 10 - readable / Stride
        val g = geometry(
            firstVisiblePage = maxPosition.toInt(),
            firstPageTopPx = TopInset - (maxPosition - maxPosition.toInt()) * Stride,
        )!!
        assertEquals(1f, g.fraction, 0.001f)
        assertTrue(g.currentPage(10) in 9..10)
    }

    @Test
    fun scrollDelta_movesToTargetFraction() {
        val g = geometry(firstVisiblePage = 0, firstPageTopPx = TopInset.toFloat())!!
        val delta = g.scrollDeltaPx(0.5f)
        assertEquals(0.5f * g.maxPositionPages * Stride, delta, 0.01f)
        assertEquals(0f, g.scrollDeltaPx(0f), 0.0001f)
    }

    @Test
    fun strideFallsBack_whenOnlyOnePageVisible() {
        assertNull(geometry(firstVisiblePage = 3, firstPageTopPx = 0f, nextPageTopPx = null))
        val g = geometry(firstVisiblePage = 3, firstPageTopPx = 0f, nextPageTopPx = null, fallbackStridePx = Stride)
        assertEquals(Stride, g!!.stridePx, 0.0001f)
    }

    @Test
    fun documentShorterThanViewport_noIndicator() {
        assertNull(geometry(firstVisiblePage = 0, firstPageTopPx = TopInset.toFloat(), pageCount = 1))
    }

    @Test
    fun teardownJumpToTop_doesNotReplaceAnchor() {
        val kept = ArticlePdfScrollAnchor(12, 0.4f)
        assertEquals(kept, articlePdfNextAnchor(kept, ArticlePdfScrollAnchor(0, 0f)))
        // 拆掉时第 1 页还带着顶部内边距那么多的页内位移，不能当成新位置。
        assertEquals(kept, articlePdfNextAnchor(kept, ArticlePdfScrollAnchor(0, 0.24f)))
        assertEquals(ArticlePdfScrollAnchor(4, 0.5f), articlePdfNextAnchor(ArticlePdfScrollAnchor(5, 0.5f), ArticlePdfScrollAnchor(4, 0.5f)))
        val nearTop = ArticlePdfScrollAnchor(0, 0.02f)
        assertEquals(nearTop, articlePdfNextAnchor(nearTop, ArticlePdfScrollAnchor(0, 0f)))
        assertEquals(ArticlePdfScrollAnchor(0, 0f), articlePdfNextAnchor(ArticlePdfScrollAnchor(0, 0.01f), ArticlePdfScrollAnchor(0, 0f)))
        assertEquals(kept, articlePdfNextAnchor(ArticlePdfScrollAnchor(0, 0f), kept))
    }

    @Test
    fun anchorAtTop_isNotRestored() {
        assertFalse(articlePdfAnchorWorthRestoring(ArticlePdfScrollAnchor(0, 0f)))
        assertFalse(articlePdfAnchorWorthRestoring(ArticlePdfScrollAnchor(0, 0.01f)))
        assertTrue(articlePdfAnchorWorthRestoring(ArticlePdfScrollAnchor(0, 0.12f)))
        assertTrue(articlePdfAnchorWorthRestoring(ArticlePdfScrollAnchor(3, 0f)))
    }

    @Test
    fun sessionKeepsAnchorAcrossRotation_andStartsFreshOnReopen() {
        val link = "pdf-scroll-session-${System.nanoTime()}"
        val open = mapOf("home" to link, "settings-stack" to null)
        syncArticlePdfScrollSessions(open)
        val store = articlePdfScrollStore(link)
        store.anchor = ArticlePdfScrollAnchor(4, 0.12f)
        syncArticlePdfScrollSessions(open)
        assertSame(store, articlePdfScrollStore(link))
        assertEquals(ArticlePdfScrollAnchor(4, 0.12f), store.anchor)
        syncArticlePdfScrollSessions(mapOf("home" to null, "settings-stack" to link))
        assertSame(store, articlePdfScrollStore(link))
        assertEquals(4, store.anchor.page)
        syncArticlePdfScrollSessions(mapOf("home" to null, "settings-stack" to null))
        assertEquals(ArticlePdfScrollAnchor(0, 0f), store.anchor)
        syncArticlePdfScrollSessions(mapOf("home" to link, "settings-stack" to null))
        val reopened = articlePdfScrollStore(link)
        assertNotSame(store, reopened)
        assertEquals(ArticlePdfScrollAnchor(0, 0f), reopened.anchor)
        syncArticlePdfScrollSessions(mapOf("home" to null, "settings-stack" to null))
    }

    @Test
    fun closedWhileExitAnimating_keepsStoreUntilLastReaderDetaches() {
        val link = "pdf-scroll-exit-${System.nanoTime()}"
        syncArticlePdfScrollSessions(mapOf("home" to link))
        val store = articlePdfScrollStore(link)
        store.attachHost()
        store.anchor = ArticlePdfScrollAnchor(7, 0.3f)
        syncArticlePdfScrollSessions(mapOf("home" to null))
        assertEquals(ArticlePdfScrollAnchor(0, 0f), store.anchor)
        // 退场动画还没拆完就重新打开同一篇：旋转后的新入口要拿到同一份。
        syncArticlePdfScrollSessions(mapOf("home" to link))
        assertSame(store, articlePdfScrollStore(link))
        syncArticlePdfScrollSessions(mapOf("home" to null))
        assertSame(store, articlePdfScrollStore(link))
        store.detachHost()
        assertNotSame(store, articlePdfScrollStore(link))
    }

    @Test
    fun pdfTitle_showsOnceLeavingTop() {
        assertFalse(resolveArticlePdfTopBarTitleVisible(0))
        assertTrue(resolveArticlePdfTopBarTitleVisible(1))
    }

    private companion object {
        const val Stride = 1_200f
        const val Viewport = 2_400
        const val TopInset = 300
        const val BottomInset = 150
    }
}
