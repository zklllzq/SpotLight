package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatedHtmlParagraphRealignTest {

    @Test
    fun `buildTape 与 Element text 对齐且保留行内链接`() {
        val frag =
            "<p>Six months <a href=\"https://x\">streaming</a>${" tail".repeat(20)}.</p>"
        val p = Jsoup.parseBodyFragment(frag).selectFirst("p")!!
        val tape = TranslatedHtmlParagraphRealign.buildTape(p)
        assertNotNull(tape)
        val expected =
            p.text().replace('\u00A0', ' ').trim()
        assertEquals(expected, tape!!.plain)
        assertTrue(tape.atoms.any { it is TranslatedHtmlParagraphRealign.TextAtom })
    }

    @Test
    fun `粗粒度段落走 innerHtmlSliceForParagraph 仍可借 buildTape 保留 a`() {
        val html =
            """<p>start<a href="https://z">lnk</a>${"x".repeat(80)}</p>"""
        val p = Jsoup.parseBodyFragment(html).selectFirst("p")!!
        val coarse = TranslatedHtmlParagraphRealign.buildCoarseWholeParagraphPlainTape(p)
        assertNotNull(coarse)
        val slice =
            TranslatedHtmlParagraphRealign.innerHtmlSliceForParagraph(
                p,
                coarse!!,
                0,
                coarse.plain.length,
            )
        assertNotNull(slice)
        assertTrue(slice!!.contains("<a "))
    }

    @Test
    fun `无合法段界时不按比例硬切`() {
        assertNull(
            TranslatedHtmlParagraphRealign.proportionalPlainHalfOpenRanges(
                "中".repeat(100),
                listOf(50, 50),
            ),
        )
        val midName = "反对声浪促成 Susan Collins（共和党 -缅因州）加入条款" + "译".repeat(40)
        val ranges = TranslatedHtmlParagraphRealign.proportionalPlainHalfOpenRanges(
            midName,
            listOf(40, 40),
        )
        if (ranges != null) {
            val nameStart = midName.indexOf("Collins")
            val nameEnd = nameStart + "Collins".length
            for (r in ranges.dropLast(1)) {
                assertTrue(
                    "不得切在英文名中间",
                    r.endExclusive <= nameStart || r.endExclusive >= nameEnd,
                )
            }
        }
    }

    @Test
    fun `有句末时在句末切开`() {
        val plain = "第一句写完。" + "译".repeat(50)
        val ranges = TranslatedHtmlParagraphRealign.proportionalPlainHalfOpenRanges(
            plain,
            listOf(20, 50),
        )
        assertNotNull(ranges)
        assertEquals(2, ranges!!.size)
        assertEquals("第一句写完。", plain.substring(0, ranges[0].endExclusive))
    }
}
