package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.llm.favoritesummary.stripFavoriteWordCountTail
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.articleBlocksForDisplay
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
    fun raw_title_matches_display_formatted_leading_heading() {
        val cases = listOf(
            "Nvidia made 'non-public' agreement with China, top lawyer tells Congress",
            "苹果发布iPhone15新品",
            "你好,世界...",
        )
        for (title in cases) {
            val display = DisplayCopyGateway.articleBlocksForDisplay(
                listOf(
                    ArticleBlock.HeadingBlock(1, listOf(SpanSegment.TextSpan(title))),
                    ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("正文第一段"))),
                ),
            )
            val kept = ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings(title, display)
            assertEquals(title, 1, kept.size)
            assertTrue(title, kept.single() is ArticleBlock.ParagraphBlock)
        }
    }

    @Test
    fun spacing_and_width_differences_still_count_as_same_title() {
        assertTrue(ArticleLeadingTitlePolicy.sameTitle("苹果发布iPhone15", "苹果发布 iPhone 15"))
        assertTrue(ArticleLeadingTitlePolicy.sameTitle("你好,世界", "你好，世界。"))
        assertTrue(ArticleLeadingTitlePolicy.sameTitle("Wait...", "Wait…"))
        assertFalse(ArticleLeadingTitlePolicy.sameTitle("Nvidia made a deal", "Nvidia's deal with China included 'weird provision'"))
    }

    private fun heading(text: String) = ArticleBlock.HeadingBlock(level = 1, spans = listOf(SpanSegment.TextSpan(text)))
    private fun paragraph(text: String) = ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan(text)))

    private val sourceTitle = "Nvidia made 'non-public' agreement with Trump administration"
    private val sourceBlocks = listOf(
        heading(sourceTitle),
        paragraph("Nvidia has confirmed it made an agreement with the US government that was not made public, according to people familiar with the matter."),
    )

    @Test
    fun translated_heading_at_title_position_is_dropped_even_when_wording_differs() {
        val translated = listOf(
            heading("英伟达与特朗普政府达成「未公开」协议"),
            paragraph("据知情人士透露，英伟达已确认与美国政府达成了一项未公开的协议。"),
        )
        val shown = ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings(
            displayTitle = "英伟达与特朗普政府签署未公开协议",
            blocks = translated,
            sourceTitle = sourceTitle,
            sourceBlocks = sourceBlocks,
        )
        assertEquals(listOf(translated[1]), shown)
        assertEquals(translated, ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings("英伟达与特朗普政府签署未公开协议", translated))
    }

    @Test
    fun translated_block_is_kept_when_alignment_fails() {
        val merged = listOf(
            paragraph("英伟达与特朗普政府达成「未公开」协议。据知情人士透露，英伟达已确认与美国政府达成了一项未公开的协议，该协议此前从未对外披露，相关条款仍在审查之中。"),
        )
        assertEquals(
            merged,
            ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings("英伟达签署未公开协议", merged, sourceTitle, sourceBlocks),
        )
        val shifted = listOf(
            ArticleBlock.ImageBlock(url = "https://example.com/a.jpg"),
            heading("英伟达与特朗普政府达成「未公开」协议"),
            paragraph("据知情人士透露，英伟达已确认与美国政府达成了一项未公开的协议。"),
        )
        assertEquals(
            shifted,
            ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings("英伟达签署未公开协议", shifted, sourceTitle, sourceBlocks),
        )
    }

    @Test
    fun alignment_skip_reason_names_why_position_drop_did_not_run() {
        val merged = listOf(paragraph("英伟达与特朗普政府达成未公开协议，据知情人士透露相关条款仍在审查之中，这段译文比标题长出一截。"))
        assertEquals(
            "blockCount shown=1 source=2",
            ArticleLeadingTitlePolicy.translatedTitleAlignmentSkipReason("译题", merged, sourceTitle, sourceBlocks),
        )
        val shifted = listOf(
            ArticleBlock.ImageBlock(url = "https://example.com/a.jpg"),
            heading("英伟达与特朗普政府达成「未公开」协议"),
            paragraph("据知情人士透露，英伟达已确认与美国政府达成了一项未公开的协议。"),
        )
        assertEquals(
            "shapeMismatch index=0 source=HeadingBlock shown=ImageBlock",
            ArticleLeadingTitlePolicy.translatedTitleAlignmentSkipReason("译题", shifted, sourceTitle, sourceBlocks),
        )
        val longTranslated = listOf(heading("译".repeat(80)), paragraph("据知情人士透露，英伟达已确认与美国政府达成了一项未公开的协议。"))
        val longReason = ArticleLeadingTitlePolicy.translatedTitleAlignmentSkipReason("短", longTranslated, sourceTitle, sourceBlocks)
        assertTrue(longReason != null && longReason.startsWith("translatedLongerThanTitle index=0"))
        val aligned = listOf(
            heading("英伟达与特朗普政府达成「未公开」协议"),
            paragraph("据知情人士透露，英伟达已确认与美国政府达成了一项未公开的协议。"),
        )
        assertEquals(null, ArticleLeadingTitlePolicy.translatedTitleAlignmentSkipReason("另一译法", aligned, sourceTitle, sourceBlocks))
    }

    @Test
    fun alignment_skip_log_is_once_per_article_and_reason() {
        val link = "https://example.com/align-once-${System.nanoTime()}"
        assertTrue(ArticleLeadingTitlePolicy.claimTranslatedTitleAlignmentLog(link, "blockCount shown=1 source=2"))
        assertFalse(ArticleLeadingTitlePolicy.claimTranslatedTitleAlignmentLog(link, "blockCount shown=1 source=2"))
        assertTrue(ArticleLeadingTitlePolicy.claimTranslatedTitleAlignmentLog(link, "shapeMismatch index=0"))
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
            "",
            YoutubeEmbedPolicy.playbackDocumentBase(null, "https://youtu.be/abc"),
        )
        assertEquals(
            "",
            YoutubeEmbedPolicy.playbackDocumentBase(
                "https://www.youtube.com/embed/abc?feature=oembed",
                "https://www.youtube.com/embed/abc?feature=oembed",
            ),
        )
        assertEquals("", YoutubeEmbedPolicy.playbackDocumentBase(null, "not a url"))
        val html = YoutubeEmbedPolicy.iframeHtml("abc", "https://example.com/post")
        assertTrue(html.contains("www.youtube.com/embed/abc"))
        assertTrue(html.contains("origin=https%3A%2F%2Fexample.com"))
        assertFalse(html.contains("youtube-nocookie.com"))
        assertTrue(YoutubeEmbedPolicy.isPlayerError(152))
    }
}
