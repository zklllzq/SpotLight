package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBlocksTranslationSourceTableTest {

    @Test
    fun table_block_round_trips_through_html() {
        val html = javaClass.getResource("/ithome_971376_table.html")!!.readText()
        val parsed = ArticleContentParser.parse(html, "https://www.ithome.com/0/971/376.htm")
        val table = parsed.filterIsInstance<ArticleBlock.TableBlock>().single()
        val roundTripHtml = ArticleBlocksTranslationSource.toHtml(listOf(table))
        val reparsed = ArticleContentParser.parse(roundTripHtml, "https://www.ithome.com/0/971/376.htm")
        assertEquals(1, reparsed.filterIsInstance<ArticleBlock.TableBlock>().size)
    }
}
