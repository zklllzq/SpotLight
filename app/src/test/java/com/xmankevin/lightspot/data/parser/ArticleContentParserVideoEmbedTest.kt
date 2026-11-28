package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentParserVideoEmbedTest {

    @Test
    fun paragraph_with_centered_bilibili_iframe_produces_VideoBlock() {
        val html =
            """<div class="content"><p style="text-align: center;"><iframe class="ithome_video bilibili" src="https://player.bilibili.com/player.html?bvid=bv1SWDKBZETg&amp;autoplay=0" width="100%"></iframe></p></div>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/0/936/057.htm")
        val videos = blocks.filterIsInstance<ArticleBlock.VideoBlock>()
        assertEquals(1, videos.size)
        assertTrue(videos[0].url.contains("bilibili.com"))
    }

    @Test
    fun paragraph_with_only_nested_iframe_in_span_produces_VideoBlock() {
        val html =
            """<p><span><iframe src="https://player.bilibili.com/player.html?bvid=test"></iframe></span></p>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/")
        assertEquals(1, blocks.filterIsInstance<ArticleBlock.VideoBlock>().size)
    }

    @Test
    fun paragraph_with_text_then_direct_iframe_preserves_order() {
        val html =
            """<p>见视频：<iframe src="https://player.bilibili.com/player.html?bvid=abc"></iframe></p>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/")
        assertTrue(blocks[0] is ArticleBlock.ParagraphBlock)
        assertTrue(blocks[1] is ArticleBlock.VideoBlock)
    }

    // ── EmbedWebBlock 新增测试 ──

    @Test
    fun ithome_event_card_iframe_produces_EventCardBlock() {
        val html = """<iframe src="https://img.ithome.com/app/calendar/event_card.html?id=3995" title="WWDC 2025"></iframe>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/0/936/057.htm")
        val cards = blocks.filterIsInstance<ArticleBlock.EventCardBlock>()
        assertEquals(1, cards.size)
        assertEquals(3995, cards[0].eventId)
        assertEquals("WWDC 2025", cards[0].iframeTitle)
    }

    @Test
    fun ithome_event_card_multi_id_produces_multiple_EventCardBlocks() {
        val html = """<iframe src="https://img.ithome.com/app/calendar/event_card.html?id=1,2" title="双日程"></iframe>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/")
        val cards = blocks.filterIsInstance<ArticleBlock.EventCardBlock>()
        assertEquals(2, cards.size)
        assertEquals(1, cards[0].eventId)
        assertEquals(2, cards[1].eventId)
    }

    @Test
    fun unknown_iframe_falls_back_to_ParagraphBlock() {
        val html = """<iframe src="https://example.com/some-widget"></iframe>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/")
        assertEquals(0, blocks.filterIsInstance<ArticleBlock.EmbedWebBlock>().size)
        assertEquals(0, blocks.filterIsInstance<ArticleBlock.VideoBlock>().size)
        val paras = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>()
        assertEquals(1, paras.size)
        assertTrue(paras[0].spans.isNotEmpty())
    }

    @Test
    fun img_with_generic_alt_图片_drops_caption() {
        val html = """<p><img src="https://example.com/a.png" alt="图片" /></p>"""
        val blocks = ArticleContentParser.parse(html, "https://example.com/")
        val imgs = blocks.filterIsInstance<ArticleBlock.ImageBlock>()
        assertEquals(1, imgs.size)
        assertNull(imgs[0].caption)
    }

    @Test
    fun img_with_meaningful_alt_keeps_caption() {
        val html = """<p><img src="https://example.com/a.png" alt="Agent OS 架构示意图" /></p>"""
        val blocks = ArticleContentParser.parse(html, "https://example.com/")
        val imgs = blocks.filterIsInstance<ArticleBlock.ImageBlock>()
        assertEquals(1, imgs.size)
        assertEquals("Agent OS 架构示意图", imgs[0].caption)
    }

    @Test
    fun figure_figcaption_generic_图片_drops_caption() {
        val html =
            """<figure><img src="https://example.com/a.png" alt=""/><figcaption>图片</figcaption></figure>"""
        val blocks = ArticleContentParser.parse(html, "https://example.com/")
        val imgs = blocks.filterIsInstance<ArticleBlock.ImageBlock>()
        assertEquals(1, imgs.size)
        assertNull(imgs[0].caption)
    }

    @Test
    fun wordpress_core_emoji_img_becomes_text_not_ImageBlock() {
        val html =
            """<p>Hello <img src="https://s.w.org/images/core/emoji/15.0.0/72x72/1f389.png" alt="🎉" class="wp-smiley" style="height: 1em;"/> end</p>"""
        val blocks = ArticleContentParser.parse(html, "https://example.com/post")
        assertEquals(0, blocks.filterIsInstance<ArticleBlock.ImageBlock>().size)
        val para = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>().single()
        val text = para.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
        assertTrue(text.contains("Hello"))
        assertTrue(text.contains("🎉"))
        assertTrue(text.contains("end"))
    }

    @Test
    fun sentinel_lazy_url_falls_back_to_real_src() {
        val html =
            """<p><img src="https://cdn.example.com/real.jpg" data-original="undefined" /></p>"""
        val blocks = ArticleContentParser.parse(html, "https://news.example.com/0/998/912.htm")
        val imgs = blocks.filterIsInstance<ArticleBlock.ImageBlock>()
        assertEquals(1, imgs.size)
        assertTrue(imgs[0].url.contains("real.jpg"))
        assertFalse(imgs[0].url.contains("undefined"))
    }

    @Test
    fun player_wrap_with_dead_poster_becomes_VideoBlock() {
        val html =
            """<p style="text-align: center;"><a href="https://social.example.com/user/mid123" class="cms_super_player" target="_blank"><img src="//img.example.com/images/v2/t.png" class="lazy" data-original="undefined"></a></p>"""
        val blocks = ArticleContentParser.parse(html, "https://news.example.com/0/998/912.htm")
        val videos = blocks.filterIsInstance<ArticleBlock.VideoBlock>()
        assertEquals(1, videos.size)
        assertEquals("https://social.example.com/user/mid123", videos[0].url)
        assertTrue(videos[0].poster.isNullOrBlank() || !videos[0].poster.orEmpty().contains("undefined"))
        assertEquals(0, blocks.filterIsInstance<ArticleBlock.ImageBlock>().size)
    }

    @Test
    fun youtube_image_wrap_becomes_VideoBlock_with_poster() {
        val html =
            """<p><a href="https://www.youtube.com/watch?v=dQw4w9WgXcQ"><img src="https://cdn.example.com/thumb.jpg" /></a></p>"""
        val blocks = ArticleContentParser.parse(html, "https://blog.example.com/post")
        val videos = blocks.filterIsInstance<ArticleBlock.VideoBlock>()
        assertEquals(1, videos.size)
        assertTrue(videos[0].url.contains("youtube.com"))
        assertEquals("https://cdn.example.com/thumb.jpg", videos[0].poster)
        assertEquals("youtube", videos[0].provider)
    }

    @Test
    fun social_screenshot_without_player_hint_stays_ImageBlock() {
        val html =
            """<p><a href="https://social.example.com/4073292684/RgPj1jnKv"><img src="https://cdn.example.com/shot.jpg" width="800" height="600" /></a></p>"""
        val blocks = ArticleContentParser.parse(html, "https://news.example.com/article")
        assertEquals(0, blocks.filterIsInstance<ArticleBlock.VideoBlock>().size)
        val imgs = blocks.filterIsInstance<ArticleBlock.ImageBlock>()
        assertEquals(1, imgs.size)
        assertTrue(imgs[0].url.contains("shot.jpg"))
    }

    @Test
    fun EmbedWebBlock_gson_round_trip_without_upgrade() {
        val original = ArticleBlock.EmbedWebBlock(
            url = "https://img.ithome.com/app/calendar/event_card.html?id=3995",
            title = "测试事件",
            estimatedHeight = 320
        )
        val json = ArticleBlockJson.toJson(listOf(original))
        val decoded = ArticleBlockJson.fromJsonWithoutUpgrade(json)
        assertEquals(1, decoded.size)
        val result = decoded[0] as? ArticleBlock.EmbedWebBlock
        assertNotNull(result)
        assertEquals(original.url, result!!.url)
        assertEquals(original.title, result.title)
        assertEquals(original.estimatedHeight, result.estimatedHeight)
    }
}
