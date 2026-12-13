package com.xmankevin.lightspot.data.llm.translate

import android.app.Application
import android.graphics.RectF
import com.xmankevin.lightspot.data.article.pdf.PdfSourcePage
import com.xmankevin.lightspot.data.article.pdf.PdfTextRegion
import com.xmankevin.lightspot.data.article.pdf.PdfTextSource
import com.xmankevin.lightspot.data.article.pdf.pdfParagraphs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class PdfParagraphTranslationTest {
    private fun line(text: String, y: Int, x: Int = 36, width: Int = 240, height: Int = 12) =
        PdfTextRegion(text, RectF(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat()), false)

    private fun document(vararg pages: List<PdfTextRegion>) =
        PdfTextSource(pages.mapIndexed { index, regions -> PdfSourcePage(index, 600, 800, regions) })

    @Test
    fun joinsColumnsAndAdjacentPagesAroundRunningHeadersAndFootnotes() = runTest {
        val source = document(
            listOf(
                line("Journal 1", 12),
                line("The development of inter-", 680),
                line("national trade depends on", 80, x = 322, height = 612),
                line("1 Footnote", 744),
            ),
            listOf(line("Journal 2", 12), line("local demand.", 80), line("Conclusion", 140)),
            emptyList(),
        )
        val paragraph = "The development of international trade depends on local demand."
        val translation = "国际贸易的发展，取决于各地的需求。"
        val output = translatePdfParagraphs(source) { input ->
            assertEquals(listOf(listOf("Journal 1", paragraph, "1 Footnote"), listOf("Journal 2", "Conclusion"), emptyList()), input)
            listOf(listOf("期刊一", translation, "脚注"), listOf("期刊二", "结论"), emptyList())
        }
        assertEquals(listOf(4, 3, 0), output.map { it.size })
        assertEquals("国际贸易的发展，", output[0][1])
        assertEquals(translation, output[0][1] + output[0][2] + output[1][1])
        assertTrue(output.flatten().all { it.isNotBlank() })
        assertEquals(listOf("期刊一", "脚注", "期刊二", "结论"), listOf(output[0][0], output[0][3], output[1][0], output[1][2]))
    }

    @Test
    fun shortOcrTailRetainsItsOwnBoxButTranslatesWithTheLongLine() = runTest {
        val scanned = listOf(line("The last train will arrive", 80), line("soon.", 96, width = 50)).map { it.copy(ocr = true) }
        val regions = pdfParagraphs(emptyList(), scanned, 600)
        assertEquals(scanned, regions)
        val output = translatePdfParagraphs(document(regions)) { input ->
            assertEquals("The last train will arrive soon.", input.single().single())
            listOf(listOf("末班列车即将到站。"))
        }
        assertEquals("末班列车即将到站。", output.single().joinToString(""))
        assertTrue(output.single().all { it.isNotBlank() })
    }

    @Test
    fun closedSentenceIndentHeadingCaptionLargeGapAndBlankPageStopContinuation() = runTest {
        val first = listOf(
            line("First sentence.", 40), line("lower case", 56),
            line("indented paragraph", 72, x = 56), line("Chapter Three", 88),
            line("a new section", 104), line("Figure 1: data", 120),
            line("caption details", 136), line("below a photo", 650),
        )
        val last = listOf(line("unrelated material", 80))
        val source = document(first, emptyList(), last)
        val expected = source.pages.map { page -> page.regions.map { it.text } }
        assertEquals(expected, translatePdfParagraphs(source) { assertEquals(expected, it); it })
    }

    @Test
    fun preservesWordBoundariesAndOriginalFrameIdentityForUnchangedTranslation() = runTest {
        val source = document(listOf(line("这是一段", 80), line("连续文字。", 96)))
        val original = translatePdfParagraphs(source) { input ->
            assertEquals("这是一段连续文字。", input.single().single())
            input
        }
        assertEquals(listOf("这是一段", "连续文字。"), original.single())
        val translated = "One continuous sentence, with a map 🗺️ and a café."
        val parts = translatePdfParagraphs(source) { listOf(listOf(translated)) }.single()
        assertEquals(translated, parts.joinToString(""))
        assertEquals("One continuous sentence,", parts.first().trim())
    }

    @Test
    fun unsplittableWordRetriesOnlyAffectedFramesAndDoesNotDuplicateTheMergedOutput() = runTest {
        val source = document(listOf(line("This is", 80), line("it.", 96), line("Appendix", 144)))
        var calls = 0
        val output = translatePdfParagraphs(source) { input ->
            if (++calls == 1) {
                assertEquals(listOf("This is it.", "Appendix"), input.single())
                listOf(listOf("是", "附录"))
            } else {
                assertEquals(listOf("This is", "it."), input.single())
                listOf(listOf("这是", "它。"))
            }
        }
        assertEquals(2, calls)
        assertEquals(listOf("这是", "它。", "附录"), output.single())
    }

    @Test
    fun cancelledTranslationDoesNotRetryOrPublish() = runTest {
        val source = document(listOf(line("This is", 80), line("it.", 96)))
        try {
            translatePdfParagraphs(source) { throw CancellationException("stop translating") }
            fail("cancellation was swallowed")
        } catch (e: CancellationException) {
            assertEquals("stop translating", e.message)
        }
    }
}
