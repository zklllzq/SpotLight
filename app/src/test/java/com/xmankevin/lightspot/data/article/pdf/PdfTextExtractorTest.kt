package com.xmankevin.lightspot.data.article.pdf

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.util.SparseArray
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfDocument
import androidx.pdf.content.PageMatchBounds
import androidx.pdf.content.PageSelection
import androidx.pdf.content.PdfPageTextContent
import androidx.pdf.content.SelectionBoundary
import com.google.mlkit.vision.text.Text
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalPdfApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class PdfTextExtractorTest {
    private fun document(count: Int) = mockk<PdfDocument>(relaxUnitFun = true) {
        every { pageCount } returns count
        coEvery { getPageInfo(any()) } answers { PdfDocument.PageInfo(firstArg(), 800, 600) }
    }

    @Test
    fun keepsPageIndicesBlankPagesAndNativePositionsAndClosesResources() = runTest {
        val doc = document(3)
        val source = mockk<PdfDocument.BitmapSource>(relaxUnitFun = true)
        val images = List(3) {
            Bitmap.createBitmap(60, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        }
        val box = RectF(20f, 40f, 210f, 54f)
        val text = "The first paragraph"
        coEvery { doc.getPageContent(0) } returns PdfDocument.PdfPageContent(
            listOf(PdfPageTextContent(emptyList(), text)), emptyList(),
        )
        coEvery { doc.getSelectionBounds(0, any<PointF>(), any<PointF>()) } returns PageSelection(
            0, SelectionBoundary(), SelectionBoundary(), listOf(PdfPageTextContent(listOf(box), text)),
        )
        coEvery { doc.getSelectionBounds(1, any<PointF>(), any<PointF>()) } returns null
        coEvery { doc.getPageContent(1) } returns null
        coEvery { doc.getSelectionBounds(2, any<PointF>(), any<PointF>()) } returns PageSelection(
            2, SelectionBoundary(), SelectionBoundary(), listOf(PdfPageTextContent(listOf(box), "first")),
        )
        coEvery { doc.getPageContent(2) } returns PdfDocument.PdfPageContent(
            listOf(PdfPageTextContent(emptyList(), text)), emptyList(),
        )
        coEvery { doc.searchDocument(text, 2..2) } returns SparseArray<List<PageMatchBounds>>().apply {
            put(2, listOf(PageMatchBounds(listOf(box), 0)))
        }
        every { doc.getPageBitmapSource(any()) } returns source
        coEvery { source.getBitmap(any(), null) } returnsMany images
        val result = PdfTextExtractionEngine.extractDocument(doc)
        val expected = listOf(PdfTextRegion(text, box, false))
        assertEquals(
            listOf(
                PdfSourcePage(0, 600, 800, expected),
                PdfSourcePage(1, 600, 800, emptyList()),
                PdfSourcePage(2, 600, 800, expected),
            ),
            result.pages,
        )
        assertTrue(images.all { it.isRecycled })
        verify(exactly = 3) { source.close() }
        verify(exactly = 1) { doc.close() }
    }

    @Test
    fun unpositionedNativeTextSurvivesMissingSelectionSearchAndOcr() = runTest {
        val doc = document(1)
        val source = mockk<PdfDocument.BitmapSource>(relaxUnitFun = true)
        val text = "First paragraph\nSecond paragraph\nFirst paragraph"
        coEvery { doc.getPageContent(0) } returns PdfDocument.PdfPageContent(
            listOf(PdfPageTextContent(emptyList(), text)), emptyList(),
        )
        coEvery { doc.getSelectionBounds(0, any<PointF>(), any<PointF>()) } returns null
        coEvery { doc.searchDocument(any(), 0..0) } returns SparseArray<List<PageMatchBounds>>()
        every { doc.getPageBitmapSource(0) } returns source
        coEvery { source.getBitmap(any(), null) } returns Bitmap.createBitmap(60, 80, Bitmap.Config.ARGB_8888)
        val result = PdfTextExtractionEngine.extractDocument(doc)
        assertEquals(text, result.favoriteContent().text)
        val regions = result.pages.single().regions
        assertTrue(regions.all { it.bounds.isEmpty && !it.ocr })
        val ocr = PdfTextRegion("First  paragraph", RectF(12f, 20f, 140f, 35f), true)
        val merged = pdfParagraphs(regions, listOf(ocr), 600)
        assertEquals(text.lines(), merged.map { it.text })
        assertEquals(ocr.bounds, merged.first().bounds)
        assertTrue(merged.last().bounds.isEmpty)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun mixedPageMasksNativeTextAndProjectsOcrPixelsIntoPdfPoints() = runTest {
        val doc = document(1)
        val source = mockk<PdfDocument.BitmapSource>(relaxUnitFun = true)
        val engine = mockk<BundledChineseLatinOcrEngine>(relaxUnitFun = true)
        val image = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
            setPixel(60, 60, Color.BLACK)
            for (x in 20..80 step 5) setPixel(x, 300, Color.BLACK)
        }
        val native = PdfTextRegion("Introduction", RectF(20f, 20f, 190f, 35f), false)
        coEvery { doc.getPageContent(0) } returns PdfDocument.PdfPageContent(
            listOf(PdfPageTextContent(listOf(native.bounds), native.text)), emptyList(),
        )
        every { doc.getPageBitmapSource(0) } returns source
        coEvery { source.getBitmap(any(), null) } returns image
        val recognized = Text.Line(
            "A scanned paragraph", Rect(20, 300, 600, 330), emptyList<android.graphics.Point>(), "en",
            null, emptyList<Text.Element>(), .96f, 0f,
        )
        coEvery { engine.recognizeOwnedPage(any()) } answers {
            assertEquals(Color.WHITE, image.getPixel(60, 60))
            assertEquals(Color.BLACK, image.getPixel(20, 300))
            image.recycle()
            listOf(recognized)
        }
        val result = PdfTextExtractionEngine.extractDocument(doc, engine)
        assertEquals(
            listOf(native, PdfTextRegion("A scanned paragraph", RectF(10f, 150f, 300f, 165f), true)),
            result.pages.single().regions,
        )
        verify(exactly = 1) { engine.close() }
    }

    @Test
    fun cancelledRenderStopsBeforeNextPageAndReleasesDocumentAndPage() = runTest {
        val doc = document(2)
        val source = mockk<PdfDocument.BitmapSource>(relaxUnitFun = true)
        coEvery { doc.getSelectionBounds(0, any<PointF>(), any<PointF>()) } returns null
        coEvery { doc.getPageContent(0) } returns null
        every { doc.getPageBitmapSource(0) } returns source
        coEvery { source.getBitmap(any(), null) } throws CancellationException("cancel render")
        try {
            PdfTextExtractionEngine.extractDocument(doc)
            fail("render cancellation was swallowed")
        } catch (e: CancellationException) {
            assertEquals("cancel render", e.message)
        }
        verify(exactly = 1) { source.close() }
        verify(exactly = 1) { doc.close() }
    }

    @Test
    fun nativeWinsOverlapButNotSameSentenceElsewhere() {
        val native = PdfTextRegion("Repeated source text", RectF(10f, 20f, 200f, 34f), false)
        val duplicate = PdfTextRegion("Repealed source text", RectF(15f, 21f, 204f, 36f), true)
        val scan = native.copy(bounds = RectF(12f, 180f, 215f, 192f), ocr = true)
        assertEquals(listOf(native, scan), pdfParagraphs(listOf(native), listOf(duplicate, scan, scan), 600))
    }

    @Test
    fun ordersTwoColumnsAfterTitleAndJoinsWrappedLinesWithoutCoveringGutter() {
        val title = PdfTextRegion("Report title", RectF(100f, 10f, 500f, 28f), false)
        val left = PdfTextRegion("Document trans-", RectF(10f, 40f, 260f, 50f), false)
        val right = PdfTextRegion("扫描文档", RectF(320f, 40f, 560f, 50f), true)
        val native = listOf(title, left.copy(text = "lation results", bounds = RectF(10f, 54f, 240f, 64f)), left)
        val scanned = listOf(right.copy(text = "识别结果", bounds = RectF(320f, 54f, 565f, 64f)), right)
        assertEquals(
            listOf(
                title,
                PdfTextRegion("Document translation results", RectF(10f, 40f, 260f, 64f), false),
                PdfTextRegion("扫描文档识别结果", RectF(320f, 40f, 565f, 64f), true),
            ),
            pdfParagraphs(native, scanned, 600),
        )
    }

    @Test
    fun filtersLowConfidenceRotationUnsupportedScriptFormulasAndChartTicks() {
        val box = RectF(5f, 8f, 175f, 18f)
        val text = "Research and development"
        assertNull(pdfOcrLine(text, box, .35f, 0f))
        assertNull(pdfOcrLine(text, box, .95f, 75f))
        assertNull(pdfOcrLine("Русский текст", box, .95f, 0f))
        val scan = requireNotNull(pdfOcrLine(text, box, 0f, 0f))
        assertEquals(listOf(scan), pdfParagraphs(emptyList(), listOf(scan), 600))
        for (fragment in listOf("123.45%", "∫ dx", "E = mc²", "Revenue")) {
            assertTrue(pdfParagraphs(emptyList(), listOf(scan.copy(text = fragment)), 600).isEmpty())
        }
        assertTrue(pdfParagraphs(listOf(scan.copy(text = "E = mc²", ocr = false)), emptyList(), 600).isEmpty())
    }

    @Test
    fun clipsBoxesAndJoinsOnlyAdjacentRunsOnTheSameBaseline() {
        val first = RectF(-3f, 5f, 20f, 15f)
        val second = RectF(22f, 6f, 50f, 16f)
        val other = RectF(120f, 6f, 190f, 16f)
        val boxes = pdfLineBoxes(listOf(first, second, other, RectF(Float.NaN, 0f, 2f, 5f)), 2, 160, 200)
        assertEquals(listOf(RectF(0f, 5f, 50f, 16f), RectF(120f, 6f, 160f, 16f)), boxes)
        assertEquals(-3f, first.left, 0f)
    }

    @Test
    fun capsPosterBitmapAndSkipsBlankAndUnsupportedSizes() = runTest {
        val size = requireNotNull(pdfOcrSize(Int.MAX_VALUE, Int.MAX_VALUE))
        assertTrue(size.width <= 2304 && size.height <= 2304 && size.width * size.height <= 3_500_000)
        assertNull(pdfOcrSize(0, 300))
        assertNull(pdfOcrSize(100, Int.MAX_VALUE))
        val image = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        try {
            image.eraseColor(Color.WHITE)
            assertFalse(image.hasRemainingInk())
            for (x in 20..80 step 5) image.setPixel(x, 30, Color.BLACK)
            assertTrue(image.hasRemainingInk())
            // 只读位图不能就地遮挡原生文字：框内笔画按纸面看待，框外仍算剩余笔画。
            assertFalse(image.hasRemainingInk(listOf(Rect(15, 25, 90, 35))))
            image.setPixel(100, 60, Color.BLACK)
            for (x in 100..118 step 3) image.setPixel(x, 60, Color.BLACK)
            assertTrue(image.hasRemainingInk(listOf(Rect(15, 25, 90, 35))))
        } finally {
            image.recycle()
        }
    }
}
