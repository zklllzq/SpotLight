package com.xmankevin.lightspot.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 正文块 JSON 必须与旧 Gson 输出逐字节一致：[com.xmankevin.lightspot.util.display.ArticleBlockFingerprint]
 * 与缓存判等依赖它，字节一变升级后整批 sidecar 会被当成过期重算。
 * 期望串按旧 Gson 规则手写：HTML 安全转义（`< > & = '` → `\u00xx`）、Double.toString 浮点、默认值与 null 不写。
 */
class ArticleBlockJsonByteCompatTest {

    @Test
    fun paragraphWithHtmlSensitiveText_matchesLegacyBytes() {
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(
                    SpanSegment.TextSpan(text = "a < b & c = 'd' > e", bold = true, color = 4294901760L, fontSize = 14.5f),
                    SpanSegment.LinkDecorationSpan(symbol = "↗", link = "https://x.test/?a=1&b=2"),
                ),
                textIndent = 2f,
            ),
        )
        val expected = "[{\"type\":\"ParagraphBlock\",\"spans\":[" +
            "{\"type\":\"TextSpan\",\"text\":\"a \\u003c b \\u0026 c \\u003d \\u0027d\\u0027 \\u003e e\",\"bold\":true," +
            "\"color\":4294901760,\"fs\":14.5}," +
            "{\"type\":\"LinkDecorationSpan\",\"symbol\":\"↗\",\"link\":\"https://x.test/?a\\u003d1\\u0026b\\u003d2\"}" +
            "],\"ti\":2.0}]"
        assertEquals(expected, ArticleBlockJson.toJson(blocks))
    }

    @Test
    fun structuralBlocks_matchLegacyFieldOrderAndOmissions() {
        val blocks = listOf(
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("标题"))),
            ArticleBlock.ListBlock(
                ordered = true,
                items = listOf(ListItem(spans = listOf(SpanSegment.TextSpan("一")), children = listOf(ListItem(listOf(SpanSegment.InlineImageSpan("u")))))),
                startIndex = 3,
            ),
            ArticleBlock.TableBlock(
                rows = listOf(TableRow(cells = listOf(TableCell(spans = emptyList(), colSpan = 2)), isHeader = true)),
            ),
            ArticleBlock.MathBlock(latex = "x^2", display = false),
            ArticleBlock.DividerBlock,
        )
        val expected = "[" +
            "{\"type\":\"HeadingBlock\",\"level\":2,\"spans\":[{\"type\":\"TextSpan\",\"text\":\"标题\"}]}," +
            "{\"type\":\"ListBlock\",\"ordered\":true,\"items\":[{\"spans\":[{\"type\":\"TextSpan\",\"text\":\"一\"}]," +
            "\"children\":[{\"spans\":[{\"type\":\"InlineImageSpan\",\"url\":\"u\"}]}]}],\"si\":3}," +
            "{\"type\":\"TableBlock\",\"rows\":[{\"isHeader\":true,\"cells\":[{\"spans\":[],\"colSpan\":2}]}]}," +
            "{\"type\":\"MathBlock\",\"lx\":\"x^2\",\"dp\":false}," +
            "{\"type\":\"DividerBlock\"}" +
            "]"
        assertEquals(expected, ArticleBlockJson.toJson(blocks))
    }

    @Test
    fun legacyBareSpanListItems_andUnknownBlocks_stillDecode() {
        val legacy = """[{"type":"ListBlock","ordered":false,"items":[[{"type":"TextSpan","text":"旧"}]]},{"type":"FutureBlock"}]"""
        val decoded = ArticleBlockJson.fromJsonWithoutUpgrade(legacy)
        assertEquals(1, decoded.size)
        val list = decoded.single() as ArticleBlock.ListBlock
        assertEquals("旧", (list.items.single().spans.single() as SpanSegment.TextSpan).text)
    }

    @Test
    fun roundTrip_preservesEveryBlock() {
        val blocks = listOf(
            ArticleBlock.QuoteBlock(spans = listOf(SpanSegment.TextSpan("q", italic = true)), children = listOf(ArticleBlock.ImageBlock("i", caption = "c", width = 10))),
            ArticleBlock.CodeBlock(language = "kt", code = "val a = 1 < 2"),
            ArticleBlock.SvgBlock(svgContent = "<svg/>", svgSidecarKey = "k"),
            ArticleBlock.DefinitionListBlock(listOf(DefinitionItem(term = listOf(SpanSegment.TextSpan("t")), definitions = listOf(listOf(SpanSegment.TextSpan("d")))))),
            ArticleBlock.VideoBlock(url = "v", poster = "p"),
            ArticleBlock.CollapsibleBlock(summary = "s", children = listOf(ArticleBlock.AudioBlock("a"))),
            ArticleBlock.EventCardBlock(eventId = 7, iframeTitle = "e"),
            ArticleBlock.AuthorCardBlock(name = "n", bio = "b"),
            ArticleBlock.UnsupportedBlock(raw = "r", reason = "why"),
        )
        assertEquals(blocks, ArticleBlockJson.fromJsonWithoutUpgrade(ArticleBlockJson.toJson(blocks)))
    }
}
