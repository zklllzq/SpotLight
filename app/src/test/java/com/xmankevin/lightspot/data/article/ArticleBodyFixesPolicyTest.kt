package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.llm.favoritesummary.stripFavoriteWordCountTail
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.video.YoutubeEmbedPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBodyFixesPolicyTest {

    @Test
    fun container_shell_gives_way_but_single_prose_paragraph_is_kept() {
        val shells = com.xmankevin.lightspot.data.parser.ArticleShellCandidatePolicy()
        val nav = listOf(ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("首页 新闻 科技 登录"))))
        assertFalse(shells.accept(nav))
        val body = List(3) {
            ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("这是一段足够长的正文内容，用来代表真正的文章段落。".repeat(2))))
        }
        assertEquals(body, shells.longerOf(body))
        assertEquals(nav, shells.longerOf(emptyList()))
        val brief = listOf(
            ArticleBlock.ParagraphBlock(
                listOf(SpanSegment.TextSpan("公开资料显示中餐是中国人有关食材选择加工组配烹调及美食享用的相关知识和实践该遗产项目融汇于日常生活与节庆礼仪之中")),
            ),
        )
        assertTrue(com.xmankevin.lightspot.data.parser.ArticleShellCandidatePolicy().accept(brief))
    }

    @Test
    fun leading_heading_matching_title_is_dropped() {
        val blocks = listOf(
            ArticleBlock.HeadingBlock(1, listOf(SpanSegment.TextSpan("同一标题"))),
            ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("正文"))),
        )
        val kept = ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings("同一标题", blocks)
        assertEquals(1, kept.size)
        assertTrue(kept.single() is ArticleBlock.ParagraphBlock)
    }

    @Test
    fun leading_heading_matches_title_with_apostrophe_and_site_suffix() {
        val blocks = listOf(
            ArticleBlock.HeadingBlock(1, listOf(SpanSegment.TextSpan("Bob’s Company"))),
            ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("正文"))),
        )
        val kept = ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings(
            "Bob's Company | Armin Ronacher's Thoughts and Writings",
            blocks,
        )
        assertEquals(1, kept.size)
    }

    @Test
    fun javascript_shell_is_not_reusable_body() {
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("This page needs JavaScript"))),
        )
        assertTrue(JavaScriptShellBodyPolicy.blocksAreOnlyShell(blocks))
        val described = listOf(
            ArticleBlock.HeadingBlock(1, listOf(SpanSegment.TextSpan("Bel: a chat assistant"))),
            ArticleBlock.ParagraphBlock(
                listOf(
                    SpanSegment.TextSpan(
                        "Bel runs an encrypted model on your device and only you can read the answer. Bel needs JavaScript.",
                    ),
                ),
            ),
        )
        assertFalse(JavaScriptShellBodyPolicy.blocksAreOnlyShell(described))
        assertFalse(
            ArticleProsePolicy.isArticleBody(
                listOf(ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("Ask anything")))),
            ),
        )
        assertTrue(
            ArticleProsePolicy.isArticleBody(
                listOf(
                    ArticleBlock.ParagraphBlock(
                        listOf(SpanSegment.TextSpan("a".repeat(ArticleProsePolicy.MinParagraphChars))),
                    ),
                ),
            ),
        )
        val chineseParagraph = "公开资料显示中餐是中国人有关食材选择加工组配烹调及美食享用的相关知识和实践该遗产项目融汇于日常生活与节庆礼仪之中"
        assertTrue(chineseParagraph.length < ArticleProsePolicy.MinParagraphChars)
        assertTrue(
            ArticleProsePolicy.isArticleBody(
                listOf(ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan(chineseParagraph)))),
            ),
        )
        assertFalse(
            ArticleProsePolicy.isArticleBody(
                listOf(ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("立即下载 登录 注册")))),
            ),
        )
        assertTrue(JavaScriptShellBodyPolicy.opensOriginalPageImmediately(520, hasReadableHtml = false))
        assertFalse(JavaScriptShellBodyPolicy.opensOriginalPageImmediately(404, hasReadableHtml = false))
    }

    @Test
    fun favorite_word_count_tail_is_removed() {
        assertEquals("今天的摘要", stripFavoriteWordCountTail("今天的摘要（字数：199）"))
    }

    @Test
    fun youtube_base_uses_article_page() {
        assertEquals(
            "https://example.com/post",
            YoutubeEmbedPolicy.baseUrl("https://example.com/post"),
        )
        assertEquals(
            "https://example.com/post",
            YoutubeEmbedPolicy.playbackDocumentBase("https://example.com/post", "https://youtu.be/abc"),
        )
        assertEquals(
            "https://youtu.be/abc",
            YoutubeEmbedPolicy.playbackDocumentBase(null, "https://youtu.be/abc"),
        )
        assertEquals("", YoutubeEmbedPolicy.playbackDocumentBase(null, "not a url"))
        val html = YoutubeEmbedPolicy.iframeHtml("abc", "https://example.com/post")
        assertTrue(html.contains("www.youtube.com/embed/abc"))
        assertTrue(html.contains("origin=https%3A%2F%2Fexample.com"))
        assertFalse(html.contains("youtube-nocookie.com"))
        assertTrue(YoutubeEmbedPolicy.isPlayerError(152))
    }
}
