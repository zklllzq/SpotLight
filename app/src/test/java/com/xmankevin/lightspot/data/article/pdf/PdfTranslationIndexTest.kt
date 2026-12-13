package com.xmankevin.lightspot.data.article.pdf

import com.xmankevin.lightspot.data.article.PdfPageExpansion
import com.xmankevin.lightspot.data.article.PdfTranslation
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfTranslationIndexTest {
    private val edition = PdfTranslation(
        "translated", listOf(0, 1, 1, 2), listOf(3), listOf(800, 900, 700), listOf(940, 900, 400, 700),
        pageExpansions = listOf(
            listOf(PdfPageExpansion(10.5f, 100f, 25.5f), PdfPageExpansion(100f, 300f, 54.5f)),
            emptyList(),
            emptyList(),
        ),
    )

    private fun encode() = ByteArrayOutputStream().apply {
        DataOutputStream(this).use { edition.writeIndex(it, 11200L) }
    }.toByteArray()

    private fun decode(bytes: ByteArray, length: Long = 11200L) =
        DataInputStream(ByteArrayInputStream(bytes)).use { readPdfTranslationIndex(it, length, edition.uri) }

    private fun assertRejectedBeforeWrite(entry: PdfTranslation) {
        val out = ByteArrayOutputStream()
        assertThrows(IllegalStateException::class.java) {
            DataOutputStream(out).use { entry.writeIndex(it, 11200L) }
        }
        assertEquals(0, out.size())
    }

    @Test
    fun cachedEditionPreservesReflowShortSupplementContinuationAndSkippedPage() {
        assertEquals(edition, decode(encode()))
    }

    @Test
    fun mismatchedOrIncompleteIndexCannotPositionAnotherDocument() {
        val bytes = encode()
        assertThrows(IllegalStateException::class.java) { decode(bytes, 11199L) }
        assertThrows(EOFException::class.java) { decode(bytes.copyOf(bytes.size - 1)) }
        assertThrows(IllegalStateException::class.java) { decode(bytes + 0.toByte()) }
    }

    @Test
    fun rejectsMissingSourceAndTruncatedMainPageButAllowsShortContinuation() {
        val invalid = listOf(
            edition.copy(sourcePageIndices = listOf(0, 2, 1, 2)),
            edition.copy(pageHeights = listOf(700, 900, 400, 700)),
            edition.copy(pageHeights = listOf(940, 900, 0, 700)),
        )
        invalid.forEach(::assertRejectedBeforeWrite)
        val corrupt = encode()
        // 文件长度、页数之后为源页序列；首张译页不能跳过原第 1 页。
        ByteBuffer.wrap(corrupt).putInt(Long.SIZE_BYTES + Int.SIZE_BYTES, 1)
        assertThrows(IllegalStateException::class.java) { decode(corrupt) }
    }

    @Test
    fun rejectsMissingPageCallbacksAndInvalidSegmentsBeforeWriting() {
        assertRejectedBeforeWrite(edition.copy(pageExpansions = edition.pageExpansions.dropLast(1)))
        assertRejectedBeforeWrite(edition.copy(pageExpansions = edition.pageExpansions + listOf(emptyList<PdfPageExpansion>())))
        val first = PdfPageExpansion(100f, 200f, 60f)
        val invalid = listOf(
            listOf(first.copy(top = -1f)),
            listOf(first.copy(bottom = first.top)),
            listOf(first.copy(bottom = 801f)),
            listOf(first.copy(top = Float.NaN)),
            listOf(first.copy(bottom = Float.POSITIVE_INFINITY)),
            listOf(first.copy(extra = 0f)),
            listOf(first.copy(extra = -1f)),
            listOf(first.copy(extra = Float.NaN)),
            listOf(first.copy(extra = Float.POSITIVE_INFINITY)),
            listOf(first, PdfPageExpansion(150f, 300f, 20f)),
            listOf(first, PdfPageExpansion(0f, 50f, 20f)),
            listOf(first, PdfPageExpansion(300f, 400f, 81f)), // 两段累计超过主译页可用高度。
        )
        for (segments in invalid) {
            assertRejectedBeforeWrite(edition.copy(pageExpansions = listOf(segments, emptyList(), emptyList())))
        }
    }

    @Test
    fun damagedSegmentCountsAndCoordinatesAreRejectedOnRead() {
        val bytes = encode()
        // 首张原页两段，后两张原页各有一个零计数；续页没有独立的段表。
        val second = bytes.size - 2 * Int.SIZE_BYTES - 3 * Float.SIZE_BYTES
        val count = second - 3 * Float.SIZE_BYTES - Int.SIZE_BYTES
        assertThrows(EOFException::class.java) { decode(bytes.copyOf(count)) }
        for (badCount in listOf(-1, Int.MAX_VALUE)) {
            val corrupt = ByteBuffer.wrap(bytes.copyOf()).putInt(count, badCount)
            assertThrows(IllegalStateException::class.java) { decode(corrupt.array()) }
        }
        for (badTop in listOf(99f, Float.NaN)) {
            val corrupt = ByteBuffer.wrap(bytes.copyOf()).putFloat(second, badTop)
            assertThrows(IllegalStateException::class.java) { decode(corrupt.array()) }
        }
        val tooTall = ByteBuffer.wrap(bytes.copyOf()).putFloat(second + 2 * Float.SIZE_BYTES, 115f)
        assertThrows(IllegalStateException::class.java) { decode(tooTall.array()) }
    }
}
