package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.translate.TranslationParagraphCommit
class TranslationParagraphCommitTest {

    @Test
    fun assemble_keepsGoodDestAndFillsFailedWithSource() {
        val goodSrc = "The company announced a quarterly profit and outlined its next product cycle."
        val goodDst = "该公司公布了季度利润，并概述了下一轮产品周期。"
        val badSrc = "This paragraph explains the regulatory background in several sentences for coverage."
        val body = TranslationParagraphCommit.assembleDisplayBody(
            sourceUnits = listOf(goodSrc, badSrc),
            destUnits = listOf(goodDst, ""),
            isHtml = false,
            joinWith = "\n\n",
        )
        assertTrue(body.contains(goodDst))
        assertTrue(body.contains(badSrc))
        assertEquals(1, TranslationParagraphCommit.committedCount(listOf(goodSrc, badSrc), listOf(goodDst, ""), false))
        assertEquals(listOf(1), TranslationParagraphCommit.failedIndices(listOf(goodSrc, badSrc), listOf(goodDst, ""), false))
        assertTrue(TranslationParagraphCommit.isPartialSuccess(listOf(goodSrc, badSrc), listOf(goodDst, ""), false))
        assertFalse(TranslationParagraphCommit.shouldRefuseArticleSuccess(listOf(goodSrc, badSrc), listOf(goodDst, ""), false))
    }

    @Test
    fun blankSourceUnit_isStructuralKeepNotFailure() {
        val goodSrc = "The company announced a quarterly profit and outlined its next product cycle."
        val goodDst = "该公司公布了季度利润，并概述了下一轮产品周期。"
        val sources = listOf(goodSrc, "<p></p>")
        val dests = listOf(goodDst, "<p></p>")
        val body = TranslationParagraphCommit.assembleDisplayBody(sources, dests, isHtml = true, joinWith = "")
        assertTrue(body.contains(goodDst))
        assertTrue(body.contains("<p></p>"))
        assertEquals(2, TranslationParagraphCommit.committedCount(sources, dests, true))
        assertTrue(TranslationParagraphCommit.failedIndices(sources, dests, true).isEmpty())
        assertFalse(TranslationParagraphCommit.isPartialSuccess(sources, dests, true))
    }

    @Test
    fun toOutcome_nullWhenNothingCommitted() {
        assertNull(
            TranslationParagraphCommit.toOutcome(
                title = "题",
                sourceUnits = listOf("Hello world, this is a short note about shipping."),
                destUnits = listOf(""),
                isHtml = false,
                joinWith = "\n\n",
            ),
        )
        val goodSrc = "The company announced a quarterly profit and outlined its next product cycle."
        val goodDst = "该公司公布了季度利润，并概述了下一轮产品周期。"
        val outcome = TranslationParagraphCommit.toOutcome(
            title = "题",
            sourceUnits = listOf(goodSrc),
            destUnits = listOf(goodDst),
            isHtml = false,
            joinWith = "\n\n",
        )
        assertNotNull(outcome)
        assertFalse(outcome!!.partialSuccess)
        assertEquals(1, outcome.committedUnitCount)
    }
}
