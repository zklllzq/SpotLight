package com.xmankevin.lightspot.data.insight.favorite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteSummaryInputBudgetTest {
    @Test
    fun shortTextIsKeptAsIs() {
        val text = "第一页\n\n第二页"
        assertEquals(text, budgetPdfText(text, max = 100))
    }

    @Test
    fun longDocumentSamplesEveryPartOfTheFileWithinBudget() {
        val pages = (1..300).map { "第${it}页" + "内容".repeat(200) }
        val budgeted = budgetPdfText(pages.joinToString("\n\n"), max = 12_000)
        assertTrue(budgeted.length <= 12_000)
        assertTrue(budgeted.startsWith("第1页"))
        val sampled = budgeted.split("\n\n").map { it.substringBefore("内容") }
        assertTrue("后半份文档也要有覆盖", sampled.any { it.removePrefix("第").removeSuffix("页").toInt() > 250 })
    }

    @Test
    fun singleHugeBlockIsCutAtBudget() {
        assertEquals(50, budgetPdfText("字".repeat(500), max = 50).length)
    }
}
