package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfTranslationTaskTest {
    @Test
    fun longRegionDoesNotLoseTailOrSplitSurrogatePairs() {
        val text = "a".repeat(719) + "🗺" + " lengthy paragraph.".repeat(800) + " final phrase"
        val pages = listOf(listOf(text), emptyList(), listOf("x", "y"))
        val pieces = pdfPieces(pages)
        assertTrue(pieces.all { it.text.length <= 720 && !it.text.last().isHighSurrogate() })
        assertEquals(text, pieces.filter { it.page == 0 }.joinToString("") { it.text })
        val translations = pieces.associate { it.id to "${it.page}.${it.region}.${it.id}" }
        val assembled = assemblePdfRegions(pages, pieces, translations)
        assertEquals(3, assembled.size)
        assertTrue(assembled[1].isEmpty())
        assertEquals(2, assembled.last().size)
        assertEquals(translations.getValue(pieces.last().id), assembled.last().last())
        assertEquals(pieces.size - 2, assembled[0].single().split(" ").size)
    }

    @Test
    fun ordersBySourceNotResponseAndRetainsEmptyPages() {
        val pages = listOf(emptyList(), listOf("a", "b"), emptyList())
        val pieces = pdfPieces(pages)
        val decoded = decodePdfBatch(pieces, """{"items":[{"id":1,"text":"乙"},{"id":0,"text":"甲"}]}""")
        assertEquals(listOf(emptyList(), listOf("甲", "乙"), emptyList()), assemblePdfRegions(pages, pieces, decoded))
    }

    @Test
    fun longParagraphPrefersSentencesToCloserSpacesAndNeverDropsSource() {
        for (local in listOf(true, false)) {
            val sentence = "The estimate ".repeat(if (local) 40 else 100) + "was revised."
            val text = sentence + " The new value is 3.14, " + "more words ".repeat(200) + "结束。"
            val pages = listOf(listOf(text))
            val pieces = pdfPieces(pages, onDevice = local)
            assertEquals(sentence, pieces.first().text)
            assertEquals(text, pieces.joinToString("") { it.text })
            assertEquals(pages, assemblePdfRegions(pages, pieces, pieces.associate { it.id to it.text.trim() }))
            val translated = pieces.associate { it.id to "第${it.id}句。" }
            assertEquals(
                translated.values.joinToString(""),
                assemblePdfRegions(pages, pieces, translated).single().single(),
            )
        }
    }

    @Test
    fun missingDuplicateUnknownOrBlankRegionCannotBePublished() {
        val pieces = pdfPieces(listOf(listOf("source", "another")))
        listOf(
            """{"items":[{"id":0,"text":"甲"}]}""",
            """{"items":[{"id":0,"text":"甲"},{"id":0,"text":"乙"}]}""",
            """{"items":[{"id":0,"text":"甲"},{"id":2,"text":"乙"}]}""",
            """{"items":[{"id":0,"text":"甲"},{"id":1,"text":" "}]}""",
        ).forEach { raw -> assertThrows(IllegalArgumentException::class.java) { decodePdfBatch(pieces, raw) } }
    }
}
