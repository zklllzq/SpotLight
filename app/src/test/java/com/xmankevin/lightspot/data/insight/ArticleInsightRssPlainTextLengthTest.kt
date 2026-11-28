package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.article.stripBareUrlsForInsightThreshold
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
import com.xmankevin.lightspot.data.insight.store.InsightInputKind
class ArticleInsightRssPlainTextLengthTest {

    @Test
    fun rss_stripsIframeImgAndTags_forThreshold() {
        val longImg = "https://img.ithome.com/newsuploadfiles/2026/4/" + "a".repeat(120) + ".jpg?x-bce-process=image/format,f_auto"
        val html = buildString {
            append("<p data-vmark=\"08ea\">")
            append("正文".repeat(300))
            append("</p>")
            append("<iframe class=\"ithome_video bilibili\" src=\"https://player.bilibili.com/player.html?bvid=bv1SWDKBZETg&amp;autoplay=0\"></iframe>")
            append("<img src=\"")
            append(longImg)
            append("\" w=\"1080\" />")
        }
        val effective = ArticleInsightLlmPolicy.effectiveContentLengthForThreshold(html, InsightInputKind.RSS)
        assertTrue("effective=$effective", effective < ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD)
        assertFalse(ArticleInsightLlmPolicy.shouldRunLlm(html, InsightInputKind.RSS))
    }

    @Test
    fun rss_decodesEntitiesThenStripsTags() {
        val escaped = "&lt;p&gt;" + "字".repeat(5000) + "&lt;/p&gt;"
        val effective = ArticleInsightLlmPolicy.effectiveContentLengthForThreshold(escaped, InsightInputKind.RSS)
        assertTrue(effective >= ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD)
        assertTrue(ArticleInsightLlmPolicy.shouldRunLlm(escaped, InsightInputKind.RSS))
    }

    @Test
    fun full_body_usesRawLength() {
        // iframe 内长 URL 计入全文 raw 长度（英文阈值 10000），但 RSS 去标签后仅剩两侧短文本，仍低于阈值
        val iframe = "<iframe src=\"https://player.bilibili.com/" + "u".repeat(9500) + "\"></iframe>"
        val s = "x".repeat(400) + iframe + "y".repeat(400)
        assertTrue(
            ArticleInsightLlmPolicy.effectiveContentLengthForThreshold(s, InsightInputKind.FULL_BODY) >=
                ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD_ENGLISH,
        )
        assertTrue(ArticleInsightLlmPolicy.shouldRunLlm(s, InsightInputKind.FULL_BODY))
        assertTrue(
            ArticleInsightLlmPolicy.effectiveContentLengthForThreshold(s, InsightInputKind.RSS) <
                ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD,
        )
        assertFalse(ArticleInsightLlmPolicy.shouldRunLlm(s, InsightInputKind.RSS))
    }

    @Test
    fun defaultShouldRunLlm_matchesFullBody() {
        val s = "x".repeat(10000) + "<tag>"
        assertTrue(ArticleInsightLlmPolicy.shouldRunLlm(s))
        assertTrue(ArticleInsightLlmPolicy.shouldRunLlm(s, InsightInputKind.FULL_BODY))
    }

    @Test
    fun englishDominant_requires10000_chars_chinese_stays5000() {
        assertFalse(ArticleInsightLlmPolicy.shouldRunLlm("a".repeat(9999)))
        assertTrue(ArticleInsightLlmPolicy.shouldRunLlm("a".repeat(10000)))
        assertTrue(ArticleInsightLlmPolicy.isEnglishDominantForInsightThreshold("a".repeat(500), InsightInputKind.FULL_BODY))
        assertFalse(ArticleInsightLlmPolicy.isEnglishDominantForInsightThreshold("中".repeat(500), InsightInputKind.FULL_BODY))
        assertFalse(ArticleInsightLlmPolicy.shouldRunLlm("中".repeat(4999)))
        assertTrue(ArticleInsightLlmPolicy.shouldRunLlm("中".repeat(5000)))
    }

    // R8: 字数计算排除裸 URL

    @Test
    fun rss_bareImageUrlNotCounted_forThreshold() {
        // RSS description 去标签后剩裸图片 URL，剥离后仅短文，不应误过阈值
        val bareUrl = "https://img.example.com/" + "a".repeat(4000) + ".jpg"
        val desc = bareUrl + " 短文"
        val effective = ArticleInsightLlmPolicy.effectiveContentLengthForThreshold(desc, InsightInputKind.RSS)
        assertTrue("effective=$effective", effective < ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD)
        assertFalse(ArticleInsightLlmPolicy.shouldRunLlm(desc, InsightInputKind.RSS))
    }

    @Test
    fun rss_bareWwwUrlNotCounted_forThreshold() {
        val bareUrl = "www.example.com/" + "b".repeat(4000) + ".png"
        val desc = bareUrl + " 短文"
        val effective = ArticleInsightLlmPolicy.effectiveContentLengthForThreshold(desc, InsightInputKind.RSS)
        assertTrue("effective=$effective", effective < ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD)
    }

    @Test
    fun rss_normalUrlReferenceDoesNotAffectThreshold() {
        // 正文正常 URL 引用（剥离 URL 后正文仍足够长）应过阈值
        val prose = "正文".repeat(2000) // 4000 字
        val url = " https://example.com/page "
        val desc = prose + url + prose
        val effective = ArticleInsightLlmPolicy.effectiveContentLengthForThreshold(desc, InsightInputKind.RSS)
        assertTrue("effective=$effective", effective >= ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD)
    }

    @Test
    fun stripBareUrls_preservesAnchorTextAndProse() {
        val s = "正文 https://example.com/page 尾文"
        val stripped = stripBareUrlsForInsightThreshold(s)
        assertEquals("正文 尾文", stripped)
    }
}
