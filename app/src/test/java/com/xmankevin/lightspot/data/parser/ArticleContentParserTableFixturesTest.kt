package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.data.model.TableRow
import com.xmankevin.lightspot.data.model.orderedMediaGalleryItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentParserTableFixturesTest {

    private fun TableCell.text(): String =
        spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }

    private fun tableFrom(html: String, link: String): ArticleBlock.TableBlock {
        val blocks = ArticleContentParser.parse(html, link)
        return blocks.filterIsInstance<ArticleBlock.TableBlock>().single()
    }

    @Test
    fun ithome971376_intro_rows_are_label_value_pairs() {
        val html = javaClass.getResource("/ithome_971376_table.html")!!.readText()
        val table = tableFrom(html, "https://www.ithome.com/0/971/376.htm")
        val labelRow = table.rows[1]
        assertEquals(2, labelRow.cells.size)
        assertEquals(2, labelRow.cells[0].colSpan)
        assertEquals(4, labelRow.cells[1].colSpan)
        assertTrue(labelRow.cells[0].text().contains("拍品名称"))
        assertFalse(labelRow.isHeader)
    }

    @Test
    fun ithome971376_column_header_row_has_six_columns() {
        val html = javaClass.getResource("/ithome_971376_table.html")!!.readText()
        val table = tableFrom(html, "https://www.ithome.com/0/971/376.htm")
        val headerRow = table.rows.first { row ->
            row.isHeader && row.cells.size == 6 && row.cells.all { it.colSpan == 1 }
        }
        assertTrue(headerRow.cells.any { it.text().contains("序号") })
        assertTrue(headerRow.cells.any { it.text().contains("作品名称") })
    }

    @Test
    fun generic_th_thead_table_parses_with_header_row() {
        val html = """
            <div id="paragraph">
              <table>
                <thead><tr><th>指标</th><th>数值</th></tr></thead>
                <tbody><tr><td><p>营收</p></td><td><p>100 亿</p></td></tr></tbody>
              </table>
            </div>
        """.trimIndent()
        val table = tableFrom(html, "https://www.ithome.com/0/971/376.htm")
        assertEquals(2, table.rows.size)
        assertTrue(table.rows[0].isHeader)
        assertTrue(table.rows[0].cells[0].text().contains("指标"))
        assertFalse(table.rows[1].isHeader)
    }

    @Test
    fun tmtpost_editor_content_table_with_colspan() {
        val html = """
            <div class="editor-content">
              <table>
                <tbody>
                  <tr><td colspan="2"><p>规格项</p></td><td><p>价格</p></td></tr>
                  <tr><td><p>颜色</p></td><td><p>红色</p></td><td><p>99 元</p></td></tr>
                </tbody>
              </table>
            </div>
        """.trimIndent()
        val table = tableFrom(html, "https://www.tmtpost.com/nictation/8043821.html")
        assertEquals(2, table.rows.size)
        assertEquals(2, table.rows[0].cells[0].colSpan)
    }

    @Test
    fun ifanr_article_body_simple_table() {
        val html = """
            <article class="c-article-content s-single-article">
              <table>
                <tbody>
                  <tr><td><p>参数</p></td><td><p>配置</p></td></tr>
                  <tr><td><p>CPU</p></td><td><p>M4</p></td></tr>
                </tbody>
              </table>
            </article>
        """.trimIndent()
        val table = tableFrom(html, "https://www.ifanr.com/1670457")
        assertEquals(2, table.rows.size)
        assertTrue(table.rows[0].cells[0].text().contains("参数"))
        assertTrue(table.rows[1].cells[1].text().contains("M4"))
    }

    @Test
    fun minimal_table_without_tbody_parses_rows() {
        val html = """
            <div id="paragraph">
              <table>
                <tr><td><p>列 A</p></td><td><p>列 B</p></td></tr>
                <tr><td><p>1</p></td><td><p>2</p></td></tr>
              </table>
            </div>
        """.trimIndent()
        val table = tableFrom(html, "https://www.ithome.com/0/971/376.htm")
        assertEquals(2, table.rows.size)
        assertEquals(2, table.rows[0].cells.size)
        assertTrue(table.rows[0].isHeader)
        assertFalse(table.rows[1].isHeader)
    }

    @Test
    fun table_rowspan_colspan_preserved() {
        val html = """
            <div id="paragraph">
              <table>
                <tbody>
                  <tr><td rowspan="2"><p>合并</p></td><td><p>A</p></td></tr>
                  <tr><td><p>B</p></td></tr>
                </tbody>
              </table>
            </div>
        """.trimIndent()
        val table = tableFrom(html, "https://www.ithome.com/0/971/376.htm")
        assertEquals(2, table.rows[0].cells[0].rowSpan)
        assertEquals(2, table.rows.size)
    }

    @Test
    fun nested_p_in_td_text_extracted() {
        val html = """
            <table><tr><td><p>Hello</p><p>World</p></td><td><p>!</p></td></tr></table>
        """.trimIndent()
        val table = tableFrom(html, "https://example.com/article")
        assertTrue(table.rows[0].cells[0].text().contains("Hello"))
        assertTrue(table.rows[0].cells[0].text().contains("World"))
    }

    @Test
    fun normalize_fallback_preserves_table_for_editor_content() {
        val html = """
            <div class="editor-content">
              <table><tr><td><p>X</p></td><td><p>Y</p></td></tr></table>
            </div>
        """.trimIndent()
        val result = ArticleContentNormalizer.normalizeFromHtml(html, "https://www.tmtpost.com/nictation/1.html")
        assertEquals(1, result.blocks.filterIsInstance<ArticleBlock.TableBlock>().size)
    }

    @Test
    fun leiphone_table_cell_img_url_is_preserved_as_inline_image() {
        val url = "https://static.leiphone.com/uploads/new_website/cell.jpg"
        val html = """
            <div id="article-content">
              <table>
                <tbody>
                  <tr>
                    <td><p>规格</p></td>
                    <td><p><img src="$url" /></p></td>
                  </tr>
                </tbody>
              </table>
            </div>
        """.trimIndent()
        val table = tableFrom(html, "https://www.leiphone.com/article.html")
        val images = table.rows.flatMap { row ->
            row.cells.flatMap { cell -> cell.spans.filterIsInstance<SpanSegment.InlineImageSpan>() }
        }
        assertTrue(images.any { it.url == url })
        val gallery = listOf(table).orderedMediaGalleryItems("https://www.leiphone.com/article.html")
        assertTrue(gallery.any { it is com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem.RemoteImage && it.url == url })
    }

    @Test
    fun ueditor_empty_tr_rowspan_spacers_are_kept() {
        val html = """
            <div id="paragraph">
              <table>
                <tr><th>A</th><th>B</th></tr>
                <tr><td rowspan="3">左</td><td>上</td></tr>
                <tr></tr>
                <tr><td>下</td></tr>
              </table>
            </div>
        """.trimIndent()
        val table = tableFrom(html, "https://www.ithome.com/1/003/872.htm")
        assertEquals(4, table.rows.size)
        assertTrue(table.rows[2].cells.isEmpty())
        assertEquals(3, table.rows[1].cells[0].rowSpan)
        assertTrue(table.rows[3].cells[0].text().contains("下"))
    }
}
