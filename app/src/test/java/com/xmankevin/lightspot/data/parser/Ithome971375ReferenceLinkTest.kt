package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Test

class Ithome971375ReferenceLinkTest {

    @Test
    fun split_bare_url_spans_in_reference_list_are_linkified() {
        val html = javaClass.getResource("/ithome_971375_reference.html")!!.readText()
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/0/971/375.htm")
        val links = blocks.filterIsInstance<ArticleBlock.ListBlock>()
            .flatMap { it.items }
            .flatMap { it.spans }
            .filterIsInstance<SpanSegment.TextSpan>()
            .mapNotNull { it.link }

        assertEquals(1, links.size)
        assertEquals(
            "https://govfacts.org/long-term-challenges-future/demographic-changes/declining-birth-rates/us-birth-rate-hits-historic-low-what-it-means-for-americas-future/",
            links.single(),
        )
    }
}
