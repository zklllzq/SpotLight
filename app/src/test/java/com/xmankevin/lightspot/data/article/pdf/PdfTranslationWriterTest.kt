package com.xmankevin.lightspot.data.article.pdf

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.xmankevin.lightspot.data.article.PdfPageExpansion
import java.io.ByteArrayOutputStream
import java.util.zip.InflaterInputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35])
class PdfTranslationWriterTest {
    @Test
    fun replacesInPointCoordinatesWithoutTouchingAdjacentTextOrArtwork() = runTest {
        val page = PdfSourcePage(0, 240, 240, listOf(
            PdfTextRegion("old heading", RectF(10f, 10f, 180f, 35f), false),
            PdfTextRegion("unchanged", RectF(180f, 10f, 230f, 35f), false),
            PdfTextRegion("untranslated", RectF(10f, 35f, 180f, 55f), true),
        ))
        val bitmap = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            bitmap.setPixel(350, 30, Color.BLACK)
            bitmap.setPixel(360, 30, Color.BLUE)
            bitmap.setPixel(40, 70, Color.GREEN)
            bitmap.setPixel(10, 100, Color.RED)
            val layout = PdfTranslationLayoutEngine(bitmap, bitmap.height, page)
            val retained = layout.replace(listOf("New", " unchanged ", ""))
            assertEquals(listOf("未译 2", "未译 3"), retained.map { it.label })
            assertTrue(retained.all { it.translation == null })
            layout.drawMarkers(retained)
            assertEquals(Color.WHITE, bitmap.getPixel(350, 30))
            assertTrue((20 until 70).any { y -> (20 until 160).any { bitmap.getPixel(it, y) != Color.WHITE } })
            assertEquals(Color.BLUE, bitmap.getPixel(360, 30))
            assertEquals(Color.GREEN, bitmap.getPixel(40, 70))
            assertEquals(Color.RED, bitmap.getPixel(10, 100))
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun neighboringBodyBoxesWithSmallHeightDifferencesUseTheSameTypeSize() = runTest {
        val original = "word ".repeat(10)
        val page = PdfSourcePage(0, 180, 120, listOf(
            PdfTextRegion(original, RectF(10f, 10f, 130f, 40f), false),
            PdfTextRegion(original, RectF(10f, 70f, 130f, 104f), false),
        ))
        val bitmap = Bitmap.createBitmap(540, 360, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            val retained = PdfTranslationLayoutEngine(bitmap, bitmap.height, page)
                .replace(listOf("Sample", "Sample"))
            assertTrue(retained.isEmpty())
            fun inkWidth(rows: IntRange) = (30 until 390).count { x ->
                rows.any { y -> bitmap.getPixel(x, y) != Color.WHITE }
            }
            val first = inkWidth(30 until 120)
            assertTrue(first > 0)
            assertEquals(first, inkWidth(210 until 312))
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun mixedScanOverlapsFormulaAndTableRulesKeepOriginalPixelsAndMoveTextInOrder() = runTest {
        val page = PdfSourcePage(0, 240, 240, listOf(
            PdfTextRegion("first", RectF(0f, 0f, 230f, 30f), true),
            PdfTextRegion("keep", RectF(0f, 25f, 220f, 45f), false),
            PdfTextRegion("photo", RectF(0f, 50f, 230f, 90f), true),
            PdfTextRegion("x = y", RectF(0f, 100f, 230f, 135f), false),
            PdfTextRegion("table", RectF(0f, 150f, 230f, 220f), false),
            PdfTextRegion("missing coordinates", RectF(), false),
        ))
        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            val canvas = Canvas(bitmap)
            canvas.drawRect(0f, 60f, 230f, 85f, Paint().apply { color = Color.BLUE })
            canvas.drawRect(1f, 175f, 220f, 176f, Paint().apply { color = Color.BLACK })
            val before = bitmap.generationId
            val retained = PdfTranslationLayoutEngine(bitmap, 240, page)
                .replace(listOf("one", "keep", "two", "three", "four", "five"))
            assertEquals(before, bitmap.generationId)
            assertEquals(listOf("one", "two", "three", "four", "five"), retained.mapNotNull { it.translation })
            assertEquals("未译 2", retained[1].label)
            assertEquals("〔补译 6〕原文「missing coordinate…」 → five", retained.last().note())
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun unsafeFormulaPreservesWholeParagraphAndPairsMarkerWithUnicodeSupplement() = runTest {
        val page = PdfSourcePage(0, 240, 240, listOf(
            PdfTextRegion("original = text", RectF(0f, 0f, 200f, 24f), true),
        ))
        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            bitmap.setPixel(5, 12, Color.BLACK)
            val before = bitmap.generationId
            val text = "First\n次行🗺️\n最后一行"
            val layout = PdfTranslationLayoutEngine(bitmap, 240, page)
            val retained = layout.replace(listOf(text))
            assertEquals(before, bitmap.generationId)
            val block = retained.single()
            assertEquals("补译 1", block.label)
            assertEquals("〔${block.label}〕$text", block.note())
            val marker = checkNotNull(block.marker)
            assertTrue(!Rect.intersects(marker, Rect(0, 0, 200, 24)))
            layout.drawMarkers(retained)
            assertTrue((marker.top until marker.bottom).any { y ->
                (marker.left until marker.right).any { x -> bitmap.getPixel(x, y) != Color.WHITE }
            })
            assertEquals(Color.BLACK, bitmap.getPixel(5, 12))
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun tallOcrAndNativeParagraphsExpandInPlaceAndMoveCompleteArtworkWithoutFooter() = runTest {
        val page = PdfSourcePage(0, 240, 240, listOf(
            PdfTextRegion("native", RectF(10f, 10f, 210f, 26f), false),
            PdfTextRegion("scanned", RectF(10f, 80f, 210f, 96f), true),
        ))
        val translated = listOf("First\n次行🗺️\n最后一行", (1..20).joinToString("\n") { "Line $it" })
        val sink = ByteArrayOutputStream()
        val sizes = mutableListOf<Int>()
        val pdf = PdfRasterPageStore(sink) { _, height -> sizes += height }
        val pages = mutableListOf<List<PdfPageExpansion>>()
        PdfTranslationRenderEngine.appendPage(pdf, page, translated, { pages += it }) { bitmap, rect ->
            bitmap.setPixel(620, 40, Color.RED)
            Canvas(bitmap).drawRect(9f, 100f, 710f, 210f, Paint().apply { color = Color.BLUE })
            bitmap.setPixel(300, rect.bottom - 1, Color.GREEN)
        }
        assertEquals(listOf(0), pdf.finish())
        val segments = pages.single()
        assertEquals(listOf(10f, 80f), segments.map { it.top })
        assertEquals(listOf(26f, 96f), segments.map { it.bottom })
        val first = (segments.first().extra * 3).roundToInt()
        val full = first + (segments.last().extra * 3).roundToInt()
        assertTrue(full > 720 * .6f)
        assertEquals(240 + (full + 2) / 3, sizes.single())
        val rgb = firstImage(sink)
        assertEquals((720 + full) * 720 * 3, rgb.size)
        assertEquals(Color.WHITE, rgb.pixel(620, 40))
        assertTrue((78 until 78 + first).any { y -> (30..500).any { x -> rgb.pixel(x, y) != Color.WHITE } })
        assertTrue((100 until 210).all { y -> (9 until 710).all { x -> rgb.pixel(x, y + first) == Color.BLUE } })
        assertTrue((288 + full - 44 until 288 + full).any { y -> (30..500).any { x -> rgb.pixel(x, y) != Color.WHITE } })
        assertEquals(Color.GREEN, rgb.pixel(300, 719 + full))
    }

    @Test
    fun coloredLinkAndGrayScanCanFlowButAColorSwatchIsNotErased() = runTest {
        val page = PdfSourcePage(0, 240, 240, listOf(
            PdfTextRegion("Research report", RectF(10f, 10f, 210f, 28f), false),
            PdfTextRegion("Scanned paragraph", RectF(10f, 65f, 210f, 84f), true),
            PdfTextRegion("Figure legend", RectF(10f, 110f, 210f, 135f), false),
        ))
        val bitmap = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(245, 245, 245))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 36f; color = Color.BLUE }
            Canvas(bitmap).apply {
                drawText("Research report", 32f, 70f, paint)
                drawRect(42f, 340f, 76f, 372f, paint)
            }
            val layout = PdfTranslationLayoutEngine(bitmap, bitmap.height, page)
            val retained = layout.replace(listOf("Line one\nLine two\nLine three", "一\n二\n三", "图例"))
            assertEquals(listOf(3), retained.map { it.number })
            assertEquals(listOf(10f, 65f), layout.flow.expansions.map { it.top })
            assertEquals(Color.BLUE, bitmap.getPixel(50, 350))
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun noisyTintedScanStillFlowsAndPlacesMarkersOnItsOwnPaper() = runTest {
        val page = PdfSourcePage(0, 240, 240, listOf(
            PdfTextRegion("x = y", RectF(40f, 40f, 180f, 60f), true),
            PdfTextRegion("Scanned paragraph", RectF(10f, 100f, 210f, 116f), true),
        ))
        val bitmap = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(240, 236, 226))
            for (y in 0 until 720) for (x in 0 until 720) {
                if ((x * 7 + y * 13) % 11 == 0) bitmap.setPixel(x, y, Color.rgb(230, 228, 220))
            }
            val layout = PdfTranslationLayoutEngine(bitmap, bitmap.height, page)
            val retained = layout.replace(listOf("公式", (1..8).joinToString("\n") { "第 $it 行" }))
            assertEquals(listOf(100f), layout.flow.expansions.map { it.top })
            val marker = checkNotNull(retained.single().marker)
            assertTrue(layout.flow.isPaper(bitmap.getPixel(marker.left, marker.top)))
            assertTrue(layout.flow.paper != Color.WHITE)
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun parallelColumnsGrowIndependentlyUntilTheNextFullWidthFigure() = runTest {
        val page = PdfSourcePage(0, 240, 240, listOf(
            PdfTextRegion("left", RectF(10f, 10f, 112f, 25f), false),
            PdfTextRegion("right", RectF(128f, 10f, 230f, 42f), false),
        ))
        val sink = ByteArrayOutputStream()
        val pdf = PdfRasterPageStore(sink)
        val pages = mutableListOf<List<PdfPageExpansion>>()
        val lines = listOf("First\nSecond\nThird\nFourth\nFifth\nSixth\nLast", "A\nB\nC")
        PdfTranslationRenderEngine.appendPage(pdf, page, lines, { pages += it }) { bitmap, _ ->
            bitmap.setPixel(100, 95, Color.RED)
            bitmap.setPixel(680, 50, Color.GREEN)
            Canvas(bitmap).drawRect(0f, 150f, 720f, 225f, Paint().apply { color = Color.BLUE })
        }
        assertEquals(listOf(0), pdf.finish())
        val growth = (pages.single().single().extra * 3).roundToInt()
        val rgb = firstImage(sink)
        assertEquals((720 + growth) * 720 * 3, rgb.size)
        assertEquals(Color.RED, rgb.pixel(100, 95 + growth))
        assertEquals(Color.WHITE, rgb.pixel(680, 50))
        assertTrue((126 until 126 + growth).any { y -> (384..685).any { x -> rgb.pixel(x, y) == Color.BLACK } })
        assertTrue((150 until 225).all { y -> (0 until 720).all { x -> rgb.pixel(x, y + growth) == Color.BLUE } })
    }

    private fun firstImage(sink: ByteArrayOutputStream): ByteArray {
        val bytes = sink.toByteArray()
        val start = bytes.toString(Charsets.ISO_8859_1).indexOf("0 R >>\nstream\n") + "0 R >>\nstream\n".length
        return InflaterInputStream(bytes.inputStream(start, bytes.size - start)).use { it.readBytes() }
    }

    private fun ByteArray.pixel(x: Int, y: Int): Int {
        val i = (y * 720 + x) * 3
        return Color.rgb(this[i].toInt() and 255, this[i + 1].toInt() and 255, this[i + 2].toInt() and 255)
    }

    @Test
    fun markersAvoidOtherBlocksAndUseQuotedOriginalWhenNoWhiteSpaceExists() = runTest {
        val page = PdfSourcePage(0, 240, 240, listOf(
            PdfTextRegion("equation = 1", RectF(40f, 5f, 180f, 25f), false),
            PdfTextRegion("same", RectF(40f, 35f, 180f, 55f), false),
            PdfTextRegion("uncertain", RectF(0f, 100f, 240f, 240f), true),
        ))
        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            Canvas(bitmap).drawRect(0f, 76f, 240f, 240f, Paint().apply { color = Color.BLUE })
            val layout = PdfTranslationLayoutEngine(bitmap, 240, page)
            val retained = layout.replace(listOf("translated", "same", ""))
            assertEquals(listOf("补译 1", "未译 2", "未译 3"), retained.map { it.label })
            val markers = retained.mapNotNull { it.marker }
            assertEquals(2, markers.size)
            assertTrue(!Rect.intersects(markers[0], markers[1]))
            assertTrue(markers.none { slot -> page.regions.any { RectF.intersects(RectF(slot), it.bounds) } })
            assertEquals("〔未译 3〕原文「uncertain」", retained.last().note())
            layout.drawMarkers(retained)
            assertTrue((76 until 240).all { y -> (0 until 240).all { x -> bitmap.getPixel(x, y) == Color.BLUE } })
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun shortSupplementsStayOnTheirThreeOriginalPagesAndGrowOnlyAsNeeded() = runTest {
        val sink = ByteArrayOutputStream()
        val sizes = mutableListOf<Pair<Int, Int>>()
        val pdf = PdfRasterPageStore(sink) { width, height -> sizes += width to height }
        val region = PdfTextRegion("original = 1", RectF(40f, 15f, 190f, 35f), false)
        listOf(5, 4, 11).forEachIndexed { index, lines ->
            val page = PdfSourcePage(index, 240, 420, listOf(region))
            val text = (1..lines).joinToString("\n") { "line $it" }
            PdfTranslationRenderEngine.appendPage(pdf, page, listOf(text)) { bitmap, rect ->
                assertTrue(bitmap.width * bitmap.height <= 4_194_304)
                assertEquals(1260, rect.height())
                bitmap.setPixel(40, rect.bottom - 1, Color.BLUE)
            }
        }
        assertEquals(listOf(0, 1, 2), pdf.finish())
        assertEquals(3, sizes.size)
        assertTrue(sizes.all { (w, h) -> w == 240 && h in 439..672 })
        assertTrue(sizes[1].second < sizes[0].second && sizes[0].second < sizes[2].second)
        val bytes = sink.toByteArray()
        val data = bytes.toString(Charsets.ISO_8859_1)
        val boxes = Regex("""/MediaBox \[0 0 (\d+) (\d+)]""").findAll(data)
            .map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }.toList()
        assertEquals(sizes, boxes)
        val start = data.indexOf("0 R >>\nstream\n") + "0 R >>\nstream\n".length
        val rgb = InflaterInputStream(bytes.inputStream(start, bytes.size - start)).use { it.readBytes() }
        val last = (1259 * 720 + 40) * 3
        assertEquals(listOf(0, 0, -1), (last..last + 2).map { rgb[it].toInt() })
        assertTrue((1314 * 720 * 3 until rgb.size).any { rgb[it] != (-1).toByte() })
    }

    @Test
    fun successfulReplacementDoesNotEmitReservedSpace() = runTest {
        val sizes = mutableListOf<Pair<Int, Int>>()
        val pdf = PdfRasterPageStore(ByteArrayOutputStream()) { w, h -> sizes += w to h }
        val page = PdfSourcePage(0, 240, 360, listOf(
            PdfTextRegion("old heading", RectF(10f, 10f, 180f, 35f), false),
        ))
        PdfTranslationRenderEngine.appendPage(pdf, page, listOf("New")) { _, _ -> }
        assertEquals(listOf(0), pdf.finish())
        assertEquals(listOf(240 to 360), sizes)
    }

    @Test
    fun keepsScannedPageLabelsItBelowOriginalAndMapsEveryContinuation() = runTest {
        val sink = ByteArrayOutputStream()
        val sizes = mutableListOf<Pair<Int, Int>>()
        val pdf = PdfRasterPageStore(sink) { w, h -> sizes += w to h }
        val empty = PdfSourcePage(0, 240, 240, emptyList())
        lateinit var first: Bitmap
        PdfTranslationRenderEngine.appendPage(pdf, empty, emptyList()) { bitmap, rect ->
            first = bitmap
            Canvas(bitmap).drawRect(rect, Paint().apply { color = Color.BLUE })
        }
        assertTrue(first.isRecycled)
        val bytes = sink.toByteArray()
        val start = bytes.toString(Charsets.ISO_8859_1).indexOf("0 R >>\nstream\n") + "0 R >>\nstream\n".length
        val rgb = InflaterInputStream(bytes.inputStream(start, bytes.size - start)).use { it.readBytes() }
        val bodyBytes = 720 * 720 * 3
        assertEquals(720 * (720 + 54) * 3, rgb.size)
        assertTrue((0 until bodyBytes step 3).all {
            rgb[it] == 0.toByte() && rgb[it + 1] == 0.toByte() && rgb[it + 2] == (-1).toByte()
        })
        assertTrue((bodyBytes until rgb.size).any { rgb[it] != (-1).toByte() })

        val region = PdfTextRegion("equation = 1", RectF(0f, 0f, 100f, 16f), false)
        val text = (1..48).joinToString("\n") { "line $it" }
        PdfTranslationRenderEngine.appendPage(pdf, empty.copy(index = 1, regions = listOf(region)), listOf(text)) { _, _ -> }
        PdfTranslationRenderEngine.appendPage(pdf, empty.copy(index = 2), emptyList()) { _, _ -> }
        val mapping = pdf.finish()
        assertEquals(0, mapping.first())
        assertEquals(2, mapping.last())
        assertTrue(mapping.size >= 5)
        assertTrue(mapping.drop(1).dropLast(1).all { it == 1 })
        assertEquals(mapping.size, sizes.size)
        assertEquals(240 to 258, sizes[1])
        assertTrue(sizes.drop(2).dropLast(1).all { (w, h) -> w == 240 && h in 1..240 })
    }

    @Test
    fun cancelsAndRecyclesEvenForOversizedSource() = runTest {
        val sink = ByteArrayOutputStream()
        val page = PdfSourcePage(0, 100_000, 200_000, emptyList())
        lateinit var image: Bitmap
        try {
            PdfTranslationRenderEngine.appendPage(PdfRasterPageStore(sink), page, emptyList()) { bitmap, _ ->
                image = bitmap
                assertTrue(bitmap.width * bitmap.height <= 4_194_304)
                throw CancellationException("stop")
            }
            fail("cancellation swallowed")
        } catch (e: CancellationException) {
            assertEquals("stop", e.message)
        }
        assertTrue(image.isRecycled)
    }
}
