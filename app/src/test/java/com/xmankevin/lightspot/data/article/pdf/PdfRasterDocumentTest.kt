package com.xmankevin.lightspot.data.article.pdf

import java.io.ByteArrayOutputStream
import java.util.zip.InflaterInputStream
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfRasterDocumentTest {
    @Test
    fun pageTreeCrossReferencesAndCompressedLengthsMatchActualBytes() = runTest {
        val sink = ByteArrayOutputStream()
        val pdf = PdfRasterPageStore(sink)
        for (page in listOf(0, 0, 1)) {
            pdf.appendPage(page, 240, 320, 2, 2) { y, row ->
                row[0] = 0xff123456.toInt()
                row[1] = 0xff000000.toInt() or (page shl 16) or y
            }
        }
        assertEquals(listOf(0, 0, 1), pdf.finish())
        val bytes = sink.toByteArray()
        val data = bytes.toString(Charsets.ISO_8859_1)
        assertTrue(data.startsWith("%PDF-1.4\n"))
        assertTrue(data.endsWith("%%EOF\n"))
        val xref = data.substringAfterLast("startxref\n").substringBefore('\n').toInt()
        val table = data.substring(xref).lines()
        assertEquals("xref", table[0])
        assertEquals("0 15", table[1])
        val offsets = (1..14).associateWith { id ->
            table[2 + id].take(10).toInt().also { assertTrue(data.startsWith("$id 0 obj\n", it)) }
        }
        assertTrue(data.startsWith("2 0 obj\n<< /Type /Pages /Count 3 /Kids [3 0 R 7 0 R 11 0 R ", offsets.getValue(2)))
        for ((index, image) in listOf(5, 9, 13).withIndex()) {
            val start = data.indexOf("\nstream\n", offsets.getValue(image)) + 8
            val length = data.substring(offsets.getValue(image + 1)).lines()[1].toInt()
            assertTrue(data.startsWith("\nendstream\n", start + length))
            val rgb = InflaterInputStream(bytes.inputStream(start, length)).use { it.readBytes() }
            val p = if (index == 2) 1.toByte() else 0.toByte()
            assertArrayEquals(byteArrayOf(18, 52, 86, p, 0, 0, 18, 52, 86, p, 0, 1), rgb)
        }
    }

    @Test
    fun cancellationInterruptsCompressionBeforeThePageFinishes() = runTest {
        val sizes = mutableListOf<Pair<Int, Int>>()
        val document = PdfRasterPageStore(ByteArrayOutputStream()) { w, h -> sizes += w to h }
        document.appendPage(0, 612, 918, 2, 3) { _, row -> row.fill(-1) }
        var rows = 0
        val job = launch {
            document.appendPage(1, 400, 400, 400, 400) { _, _ ->
                if (++rows == 3) cancel()
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(rows in 3..35)
        assertEquals(listOf(612 to 918), sizes)
    }
}
