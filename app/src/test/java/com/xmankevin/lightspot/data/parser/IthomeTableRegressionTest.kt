package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.ui.business.splitTableRowsForDisplay
import com.xmankevin.lightspot.ui.business.tableLogicalColumnCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** IT 之家真实表格 fixture 回归：解析、列数、分区拆分。 */
@RunWith(Parameterized::class)
class IthomeTableRegressionTest(
    private val fixtureResource: String,
    private val articleLink: String,
    private val expectedColumns: Int,
    private val expectColumnHeaderInSplit: Boolean,
) {

    @Test
    fun fixture_parses_as_single_table_with_expected_columns() {
        val html = javaClass.getResource(fixtureResource)!!.readText()
        val table = ArticleContentParser.parse(html, articleLink)
            .filterIsInstance<ArticleBlock.TableBlock>()
            .single()
        assertTrue(table.rows.isNotEmpty())
        assertEquals(expectedColumns, tableLogicalColumnCount(table.rows))

        val split = splitTableRowsForDisplay(table.rows)
        if (expectColumnHeaderInSplit) {
            assertEquals(1, split.columnHeaderRows.size)
            assertTrue(split.bodyRows.isNotEmpty())
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun fixtures(): Collection<Array<Any>> = listOf(
            arrayOf("/ithome_971376_table.html", "https://www.ithome.com/0/971/376.htm", 6, true),
            arrayOf("/ithome_971376_intro_snippet.html", "https://www.ithome.com/0/971/376.htm", 6, true),
            arrayOf("/ithome_971389_table.html", "https://www.ithome.com/0/971/389.htm", 4, true),
            arrayOf("/ithome_971389_paragraph.html", "https://www.ithome.com/0/971/389.htm", 4, true),
            arrayOf("/ithome_1003872_table.html", "https://www.ithome.com/1/003/872.htm", 3, true),
        )
    }
}
