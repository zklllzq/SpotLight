package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationLinkLexiconTest {

    @Test
    fun stopgap_yieldsTemporaryCores_measureAloneDoesNot() {
        val stopgap = TranslationLinkLexicon.destCoresForAnchor("passed a stopgap measure")
        assertTrue(stopgap.contains("临时措施") || stopgap.contains("临时"))
        val measureOnly = TranslationLinkLexicon.destCoresForAnchor("passed a spending measure")
        assertFalse(measureOnly.any { it.contains("临时") })
    }

    @Test
    fun earlyAugust_yieldsMonthStartBeforeBareMonth() {
        val cores = TranslationLinkLexicon.destCoresForAnchor("passed in early August")
        val firstMonth = cores.first { it.contains("月") }
        assertTrue(firstMonth.contains("初"))
    }

    @Test
    fun catastrophic_outranksDecried() {
        val cores = TranslationLinkLexicon.destCoresForAnchor("widely decried as catastrophic")
        val disasterAt = cores.indexOfFirst { it.contains("灾难") }
        val criticizeAt = cores.indexOfFirst { it.contains("批评") || it.contains("谴责") }
        assertTrue(disasterAt >= 0)
        assertTrue(criticizeAt < 0 || disasterAt < criticizeAt)
    }
}
