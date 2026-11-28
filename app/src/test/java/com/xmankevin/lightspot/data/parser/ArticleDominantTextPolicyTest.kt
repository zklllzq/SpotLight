package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleDominantTextPolicyTest {

    private val paragraphs = (1..10).map { "A tenant said the leasing assistant approved her payment date, paragraph $it of the story." }
    private val articleParagraphs = paragraphs.joinToString("") { "<p>$it</p>" }

    private fun text(blocks: List<ArticleBlock>): String = blocks.joinToString("\n") { block ->
        when (block) {
            is ArticleBlock.ParagraphBlock -> block.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
            is ArticleBlock.HeadingBlock -> block.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
            else -> ""
        }
    }

    @Test
    fun keywordFalsePositive_onDominantArticle_isKept_andBoilerplateOutsideIsDropped() {
        val html = """
            <html><body>
              <div class="main-menu"><p>Read distraction-free on Substack</p></div>
              <article class="typography newsletter-post post"><div class="available-content"><div class="body markup">$articleParagraphs</div></div></article>
              <div class="footer-wrap"><h4>Discussion about this post</h4><p>Comments</p></div>
              <noscript><div id="nojs-banner">This site requires JavaScript to run correctly.</div></noscript>
            </body></html>
        """.trimIndent()
        val body = text(ArticleContentParser.parse(html, "https://pub.example.com/p/a"))
        assertTrue(body.contains("paragraph 1 of the story"))
        assertTrue(body.contains("paragraph 10 of the story"))
        assertFalse(body.contains("Read distraction-free"))
        assertFalse(body.contains("Discussion about this post"))
        assertFalse(body.contains("requires JavaScript"))
    }

    @Test
    fun realNewsletterWidget_isStillDropped() {
        val html = """
            <html><body><article><div class="post-content">$articleParagraphs
              <div class="newsletter-signup"><p>Subscribe to our newsletter for weekly updates.</p></div>
            </div></article></body></html>
        """.trimIndent()
        val body = text(ArticleContentParser.parse(html, "https://news.example.com/a"))
        assertTrue(body.contains("paragraph 10 of the story"))
        assertFalse(body.contains("Subscribe to our newsletter"))
    }

    @Test
    fun commentSection_isNeverRescuedByLength() {
        val replies = (1..30).joinToString("") { "<p>Long reply number $it that keeps the discussion going on and on.</p>" }
        val html = """
            <html><body><main>
              <div class="post-content"><p>Short post body that opens the thread for everyone.</p><p>Second line.</p></div>
              <div id="comments">$replies</div>
            </main></body></html>
        """.trimIndent()
        val body = text(ArticleContentParser.parse(html, "https://forum.example.com/t/1"))
        assertFalse(body.contains("Long reply number"))
    }

    @Test
    fun noscriptImageFallback_isStillParsed() {
        val html = """
            <html><body><div class="post-content">$articleParagraphs
              <noscript><img src="https://cdn.example.com/photo.jpg" width="800" height="600"></noscript>
            </div></body></html>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://news.example.com/a")
        assertEquals(1, blocks.count { it is ArticleBlock.ImageBlock })
    }

    @Test
    fun holdsDominantText_needsShareAndMinimumLength() {
        val doc = org.jsoup.Jsoup.parse("<body><article>$articleParagraphs</article><aside><p>Side note.</p></aside></body>")
        val article = doc.selectFirst("article")
        val aside = doc.selectFirst("aside")
        assertNotNull(article)
        assertNotNull(aside)
        assertTrue(ArticleDominantTextPolicy.holdsDominantText(article!!))
        assertFalse(ArticleDominantTextPolicy.holdsDominantText(aside!!))
        val shortArticle = org.jsoup.Jsoup.parse("<body><article><p>Too short to matter.</p></article></body>").selectFirst("article")
        assertNotNull(shortArticle)
        assertFalse(ArticleDominantTextPolicy.holdsDominantText(shortArticle!!))
    }

    @Test
    fun dominantRecommendationLinkList_isNotRescued() {
        val links = paragraphs.joinToString("") { "<p><a href=\"https://news.example.com/x\">$it</a></p>" }
        val doc = org.jsoup.Jsoup.parse("<body><p>Short lead.</p><div class=\"related-posts\">$links</div></body>")
        val related = doc.selectFirst("div.related-posts")
        assertNotNull(related)
        assertTrue(ArticleDominantTextPolicy.holdsDominantText(related!!))
        assertFalse(ArticleDominantTextPolicy.overridesKeywordMatch(related, listOf("related")))
    }

    @Test
    fun dominantArticleElement_skipsCommentArticles() {
        val doc = org.jsoup.Jsoup.parse("<body><article class=\"comment-body\">$articleParagraphs</article></body>")
        assertNull(ArticleDominantTextPolicy.dominantArticleElement(doc.body()))
    }
}
