package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.article.ArticleLeadingTitlePolicy
import com.xmankevin.lightspot.data.article.ArticleTranslatedDisplayCopy
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatedSegmentAlignmentPolicyTest {

    private fun text(s: String) = listOf(SpanSegment.TextSpan(s))

    private val sourceBlocks = listOf(
        ArticleBlock.HeadingBlock(1, text("Nvidia made 'non-public' agreement with China, top lawyer tells Congress")),
        ArticleBlock.ImageBlock(url = "https://example.com/a.jpg", caption = "Image caption, Tim Teter is Nvidia's top lawyer"),
        ArticleBlock.ParagraphBlock(text("By Kali Hays, Technology reporter")),
        ArticleBlock.ParagraphBlock(text("Updated 8 December 2026")),
        ArticleBlock.ParagraphBlock(
            text("A transcript of the testimony provided to the US Congress by Nvidia's top lawyer has been released."),
        ),
        ArticleBlock.ParagraphBlock(text("Here are four key takeaways after the publication of the transcripts.")),
        ArticleBlock.HeadingBlock(2, text("Nvidia's deal with China included 'weird provision'")),
        ArticleBlock.ParagraphBlock(
            text("Teter was questioned about the acquisition of Mellanox, a deal completed in 2020."),
        ),
        ArticleBlock.ParagraphBlock(
            text("Asked if it was strange, he said: \"I thought it was a weird provision. I didn't think it made any sense.\""),
        ),
    )

    private val sourceHtml = ArticleBlocksTranslationSource.toHtml(sourceBlocks)

    private val translatedTitle = "英伟达首席律师向国会披露与中国的“非公开”协议"

    private val translatedBody = """<div class="ls-translated-html">""" +
        "<p>$translatedTitle<br>图片说明，蒂姆·特特是英伟达的首席律师<br>作者：科技记者卡莉·海斯<br>更新于2026年12月8日<br>" +
        "英伟达首席律师向美国国会提供的证词记录已公布。</p>" +
        "<p>证词记录公布后，以下是四个关键要点。</p>" +
        "<p>英伟达与中国的协议包含“奇怪条款”<br>委员会就英伟达收购迈络思一事质询了特特——该交易于2020年完成。</p>" +
        "<p>当被问及是否觉得奇怪时，他回答说：“我觉得这是一项奇怪的条款。</p>" +
        "<p>我认为它毫无道理。</p>" +
        "<p>”</p>" +
        "</div>"

    private fun topTexts(html: String): List<String> {
        val doc = Jsoup.parseBodyFragment(html)
        val host = doc.body().selectFirst("div.ls-translated-html") ?: doc.body()
        return host.children().map { it.text() }
    }

    @Test
    fun br_merged_and_over_split_paragraphs_regroup_to_source_blocks() {
        val aligned = TranslatedSegmentAlignmentPolicy.alignToSourceSegments(translatedBody, sourceHtml)
        val tops = topTexts(aligned)
        assertEquals(9, tops.size)
        assertEquals(translatedTitle, tops[0])
        assertEquals("图片说明，蒂姆·特特是英伟达的首席律师", tops[1])
        assertEquals("更新于2026年12月8日", tops[3])
        assertEquals("英伟达与中国的协议包含“奇怪条款”", tops[6])
        assertEquals("当被问及是否觉得奇怪时，他回答说：“我觉得这是一项奇怪的条款。我认为它毫无道理。”", tops[8])
        val host = Jsoup.parseBodyFragment(aligned).body().selectFirst("div.ls-translated-html")
        assertEquals("h1", host?.child(0)?.tagName())
        assertEquals("h2", host?.child(6)?.tagName())
    }

    @Test
    fun translated_view_starts_with_title_block_and_drops_it_as_duplicate() {
        val merged = ArticleTranslatedDisplayCopy.computeBlocks(translatedBody, sourceBlocks, "https://example.com/a")
        assertEquals(sourceBlocks.size, merged.size)
        val head = merged.first() as ArticleBlock.HeadingBlock
        assertEquals(translatedTitle, head.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text })
        assertEquals("图片说明，蒂姆·特特是英伟达的首席律师", (merged[1] as ArticleBlock.ImageBlock).caption)
        val shown = ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings(
            translatedTitle,
            merged,
            sourceTitle = "Nvidia made 'non-public' agreement with China, top lawyer tells Congress",
            sourceBlocks = sourceBlocks,
        )
        assertEquals(merged.drop(1), shown)
    }

    @Test
    fun one_to_one_paragraphs_are_left_untouched() {
        val source = ArticleBlocksTranslationSource.toHtml(sourceBlocks.drop(4).take(2))
        val body = """<div class="ls-translated-html"><p>第一段。</p><p>第二段。</p></div>"""
        assertEquals(body, TranslatedSegmentAlignmentPolicy.alignToSourceSegments(body, source))
    }

    @Test
    fun truncated_translation_falls_back_to_source_for_missing_tail() {
        val source = ArticleBlocksTranslationSource.toHtml(sourceBlocks.drop(4))
        val body = """<div class="ls-translated-html">""" +
            "<p>英伟达首席律师向美国国会提供的证词记录已公布。</p>" +
            "<p>证词记录公布后，以下是四个关键要点。</p></div>"
        val tops = topTexts(TranslatedSegmentAlignmentPolicy.alignToSourceSegments(body, source))
        assertEquals(5, tops.size)
        assertEquals("证词记录公布后，以下是四个关键要点。", tops[1])
        assertTrue(tops.drop(2).all { it.first().isLetter() && it.first().code < 0x2E80 })
    }

    @Test
    fun cached_display_blocks_recompute_when_alignment_changes() {
        assertNotEquals(
            com.xmankevin.lightspot.util.hash.sha256Hex(translatedBody),
            ArticleTranslatedDisplayCopy.rawFingerprint(translatedBody),
        )
    }
}
