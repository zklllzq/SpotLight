package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeclaredArticleBodyPolicyTest {

    private val sentence = "Homebrew developers shared how the awards changed this year and why the community reacted."
    private val paragraphs = (1..12).map { "$sentence Paragraph $it." }
    private val declaredText = "Awards Cancelled\n \n\t\u00a0\n" + paragraphs.joinToString("\n \n\t\u00a0\n")

    private fun quote(text: String): String =
        "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\t", "\\t") + "\""

    private fun forumThreadHtml(withPostBody: Boolean = true): String {
        val jsonLd = """{"@context":"http://schema.org","@type":"DiscussionForumPosting","headline":"Awards Cancelled",""" +
            """"text":${quote(declaredText)},"comment":[{"@type":"Comment","text":"Short reply"}]}"""
        val postBody = if (withPostBody) {
            "<h3>Awards Cancelled</h3><p>&nbsp;</p>" + paragraphs.joinToString("<p>&nbsp;</p>") { "<p>$it</p>" }
        } else {
            "<p>Post body not rendered.</p>"
        }
        return """
            <html><head><script type="application/ld+json">$jsonLd</script></head><body>
            <main id="ipsLayout_body">
              <ul class="ipsToolList"><li><a href="#reply">Reply to this topic</a></li></ul>
              <div id="comments" data-role="tableRows">
                <article class="cPost ipsBox ipsComment">
                  <aside class="cAuthorPane">ZeroPage Homebrew</aside>
                  <div class="cPost_contentWrap">
                    <div data-role="commentContent" class="ipsType_richText">$postBody</div>
                  </div>
                </article>
                <article class="cPost ipsBox ipsComment">
                  <div data-role="commentContent" class="ipsType_richText"><p>Short reply</p></div>
                </article>
              </div>
            </main></body></html>
        """.trimIndent()
    }

    private fun text(blocks: List<ArticleBlock>): String = blocks.joinToString("\n") { block ->
        val spans = when (block) {
            is ArticleBlock.ParagraphBlock -> block.spans
            is ArticleBlock.HeadingBlock -> block.spans
            else -> emptyList()
        }
        spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
    }

    @Test
    fun forumThread_firstPostIsRecoveredFromDomWithFormatting() {
        val blocks = ArticleContentParser.parse(forumThreadHtml(), "https://forums.example.com/topic/1-a/")
        val body = text(blocks)
        assertTrue(blocks.any { it is ArticleBlock.HeadingBlock })
        assertTrue(body.contains("Paragraph 1."))
        assertTrue(body.contains("Paragraph 12."))
        assertFalse(body.contains("Reply to this topic"))
        assertFalse(body.contains("Short reply"))
    }

    @Test
    fun forumThread_withoutMatchingDom_fallsBackToDeclaredParagraphs() {
        val blocks = ArticleContentParser.parse(forumThreadHtml(withPostBody = false), "https://forums.example.com/topic/2-b/")
        val body = text(blocks)
        assertTrue(body.contains("Paragraph 1."))
        assertTrue(body.contains("Paragraph 12."))
        assertFalse(body.contains("Reply to this topic"))
    }

    @Test
    fun replacedContainerResult_dropsItsMediaHints() {
        val noise = "https://forums.example.com/noise.heic"
        val html = forumThreadHtml(withPostBody = false)
            .replace("<p>Post body not rendered.</p>", "<p>Post body not rendered.<img src=\"$noise\"></p>")
        val result = ArticleContentParser.parseWithMediaHints(html, "https://forums.example.com/topic/3-c/")
        assertTrue(text(result.blocks).contains("Paragraph 12."))
        assertFalse(result.mediaHints.containsKey(noise))
    }

    @Test
    fun containerResultCoveringDeclaredBody_isLeftUntouched() {
        val articleHtml = paragraphs.joinToString("") { "<p>$it</p>" }
        val json = """{"@type":"NewsArticle","articleBody":${quote(paragraphs.take(6).joinToString("\n"))}}"""
        val html = """<html><head><script type="application/ld+json">$json</script></head><body>""" +
            """<article><div class="article-body">$articleHtml</div></article><footer>Footer links</footer></body></html>"""
        val blocks = ArticleContentParser.parse(html, "https://news.example.com/a")
        assertEquals(12, blocks.count { it is ArticleBlock.ParagraphBlock })
    }

    @Test
    fun anchorContainer_picksSmallestContainerStartingWithDeclaredBody() {
        val doc = Jsoup.parse(forumThreadHtml())
        val anchor = requireNotNull(DeclaredArticleBodyPolicy.anchorContainer(doc.body(), declaredText))
        assertEquals("commentContent", anchor.attr("data-role"))
    }

    @Test
    fun anchorContainer_deeplyNestedPage_picksInnermostBody() {
        // Jsoup 默认最多嵌 512 层，再深会被摊平；取上限以内的深度。
        val depth = 400
        val body = "<div id=\"post\"><h3>Awards Cancelled</h3>" + paragraphs.joinToString("") { "<p>$it<br>&nbsp;</p>" } + "</div>"
        val html = "<html><body>" + "<div>".repeat(depth) + body + "<p>Reply</p>".repeat(3) + "</div>".repeat(depth) + "</body></html>"
        val doc = Jsoup.parse(html)
        val anchor = requireNotNull(DeclaredArticleBodyPolicy.anchorContainer(doc.body(), declaredText))
        assertEquals("post", anchor.id())
    }

    @Test
    fun anchorContainer_rejectsContainersThatDoNotStartWithDeclaredBody() {
        val doc = Jsoup.parse(forumThreadHtml(withPostBody = false))
        assertNull(DeclaredArticleBodyPolicy.anchorContainer(doc.body(), declaredText))
    }

    @Test
    fun underCovering_comparesCollapsedWhitespaceLength() {
        val declared = "a".repeat(1000)
        assertTrue(DeclaredArticleBodyPolicy.isUnderCovering(extractedChars = 20, declaredText = declared))
        assertFalse(DeclaredArticleBodyPolicy.isUnderCovering(extractedChars = 600, declaredText = declared))
        assertFalse(DeclaredArticleBodyPolicy.isUnderCovering(extractedChars = 600, declaredText = "a\n \n\t" + "a".repeat(998)))
    }

    @Test
    fun embeddedPolicy_readsDiscussionForumPostingText() {
        val doc = Jsoup.parse(forumThreadHtml())
        val declared = requireNotNull(EmbeddedArticleDataPolicy.declaredBody(doc))
        assertTrue(declared.plainText.contains("Paragraph 12."))
        assertFalse(declared.plainText.contains("Short reply"))
    }

    @Test
    fun htmlArticleBody_isComparedAsPlainText() {
        val html = """<html><head><script type="application/ld+json">""" +
            """{"@type":"NewsArticle","articleBody":${quote(paragraphs.joinToString("") { "<p><strong>$it</strong></p>" })}}""" +
            """</script></head><body><main><div class="post">""" +
            paragraphs.joinToString("") { "<p>$it</p>" } +
            """</div></main></body></html>"""
        val doc = Jsoup.parse(html)
        val declared = requireNotNull(EmbeddedArticleDataPolicy.declaredBody(doc))
        assertFalse(declared.plainText.contains("<"))
        assertTrue(declared.plainText.startsWith(sentence))
        assertNotNull(DeclaredArticleBodyPolicy.anchorContainer(doc.body(), declared.plainText))
    }

    @Test
    fun plainArticleBody_entitiesAreNotDoubleEscaped() {
        val body = paragraphs.joinToString("\\n") { "$it Tom &amp; Jerry&#8217;s" }
        val doc = Jsoup.parse(
            """<html><head><script type="application/ld+json">{"@type":"NewsArticle","articleBody":"$body"}</script></head><body></body></html>""",
        )
        val declared = requireNotNull(EmbeddedArticleDataPolicy.declaredBody(doc))
        assertTrue(declared.plainText.contains("Tom & Jerry\u2019s"))
        assertFalse(declared.plainText.contains("&amp;"))
    }
}
