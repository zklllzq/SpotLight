package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.article.ArticleImageBlockLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentParserSiteFixturesTest {

    @Test
    fun ithome_related_reading_link_preserved() {
        val html = """
            <div id="paragraph">
              <p><strong>相关阅读：</strong></p>
              <ul class="small-size list-paddingleft-2">
                <li><p>《<a target="_blank" href="https://www.ithome.com/0/962/109.htm">谁给钱谁就是「全网第一」？央视起底网络测评的灰色生意经</a>》</p></li>
              </ul>
            </div>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/0/969/499.htm")
        val links = blocks.filterIsInstance<ArticleBlock.ListBlock>()
            .flatMap { it.items }
            .flatMap { it.spans }
            .filterIsInstance<SpanSegment.TextSpan>()
            .mapNotNull { it.link }
        assertTrue(links.any { it.contains("ithome.com/0/962/109") })
    }

    @Test
    fun tmtpost_hero_image_with_caption_promoted_to_image_block() {
        val html = """
            <div class="editor-content">
              <p><img src="https://images.tmtpost.com/uploads/images/hero.jpg" width="800" height="450" />图片来自 AI 生成</p>
            </div>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.tmtpost.com/nictation/8043821.html")
        val image = blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        assertEquals("https://images.tmtpost.com/uploads/images/hero.jpg", image.url)
        assertEquals("图片来自 AI 生成", image.caption)
    }

    @Test
    fun ifanr_merges_small_icon_with_following_headline() {
        val html = """
            <div class="ep-article__body">
              <p><img src="https://images.ifanr.cn/icon48.png" width="32" height="32" /></p>
              <p>苹果发布新品</p>
            </div>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.ifanr.com/1670457")
        assertTrue(blocks.any { block ->
            block is ArticleBlock.ParagraphBlock &&
                block.spans.any { it is SpanSegment.InlineImageSpan } &&
                block.spans.filterIsInstance<SpanSegment.TextSpan>().any { it.text.contains("苹果发布新品") }
        })
    }

    @Test
    fun ifanr_mobile_container_merges_emoji_with_headline() {
        val html = """
            <article class="o-single-content__body__content c-article-content s-single-article js-article">
              <div>
                <p style="float: left; width: 30px;">🎮</p>
                <div><p style="margin-bottom: 0;">Switch2 港版官宣涨价</p></div>
              </div>
            </article>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.ifanr.com/1670457")
        assertTrue(blocks.any { block ->
            block is ArticleBlock.ParagraphBlock &&
                block.spans.filterIsInstance<SpanSegment.TextSpan>().any { it.text.contains("🎮") } &&
                block.spans.filterIsInstance<SpanSegment.TextSpan>().any { it.text.contains("Switch2") }
        })
    }

    @Test
    fun ifanr_mobile_container_parses_h3_and_following_image() {
        val html = """
            <article class="c-article-content s-single-article">
              <h3>Switch2 港版官宣涨价</h3>
              <p><img src="https://s3.ifanr.com/images/ep/uploads/lark2pad_upload/test.jpg!720" alt="" /></p>
              <p>任天堂（香港）有限公司昨日发布官方公告。</p>
            </article>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.ifanr.com/1670457")
        assertTrue(blocks.any { it is ArticleBlock.HeadingBlock &&
            it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("Switch2") } })
        assertTrue(blocks.any { it is ArticleBlock.ImageBlock &&
            it.url.contains("s3.ifanr.com") })
    }

    @Test
    fun standalone_bold_line_promoted_to_heading() {
        val html = """
            <article class="post-content">
              <p><strong>Switch2 港版官宣涨价</strong></p>
              <p>正文段落内容。</p>
            </article>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.ifanr.com/1670400")
        assertTrue(blocks.any { it is ArticleBlock.HeadingBlock &&
            it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("Switch2") } })
    }

    @Test
    fun ithome_lazy_image_resolves_data_original_with_dimensions() {
        val html = """
            <div id="paragraph">
              <p style="text-align: center;">
                <img src="//img.ithome.com/images/v2/t.png" w="640" h="360" class="lazy"
                  data-original="https://img.ithome.com/newsuploadfiles/2026/6/600fbeb8-dc8c-4d54-a0cd-15dc4dfa1c47.jpg?x-bce-process=image/format,f_auto"
                  width="640" height="360">
              </p>
            </div>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/0/970/583.htm")
        val image = blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        assertTrue(image.url.contains("600fbeb8-dc8c-4d54-a0cd-15dc4dfa1c47"))
        assertEquals(640, image.width)
        assertEquals(360, image.height)
        assertTrue(ArticleImageBlockLayout.hasReliableHtmlAspectRatio(image))
    }

    @Test
    fun iqiyi_iframe_produces_video_block() {
        val html = """
            <div id="paragraph">
              <iframe src="https://open.iqiyi.com/developer/player_js/coopPlayerIndex.html?vid=abc123"></iframe>
            </div>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/")
        val videos = blocks.filterIsInstance<ArticleBlock.VideoBlock>()
        assertEquals(1, videos.size)
        assertEquals("iqiyi", videos[0].provider)
    }

    @Test
    fun ithome_paragraph_table_renders_as_table_block() {
        val html = """
            <div id="paragraph">
              <p>具体标的物包含：</p>
              <table><tbody><tr class="firstRow"><td colspan="6"><p style="text-align:center">标的物调查表</p></td></tr>
              <tr><td><p style="text-align:center">序号</p></td><td><p style="text-align:center">作品名称</p></td></tr></tbody></table>
            </div>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/0/971/376.htm")
        assertEquals(1, blocks.filterIsInstance<ArticleBlock.TableBlock>().size)
    }
}
