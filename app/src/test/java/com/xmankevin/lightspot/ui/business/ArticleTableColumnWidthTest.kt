package com.xmankevin.lightspot.ui.business

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.data.model.TableRow
import com.xmankevin.lightspot.data.parser.ArticleContentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ArticleTableColumnWidthTest {

    private fun cell(text: String, colSpan: Int = 1) = TableCell(
        spans = listOf(SpanSegment.TextSpan(text = text)),
        colSpan = colSpan,
    )

    private data class MeasureResult(val widths: IntArray, val density: androidx.compose.ui.unit.Density)

    private fun measureWidths(rows: List<TableRow>): MeasureResult {
        lateinit var result: IntArray
        lateinit var density: androidx.compose.ui.unit.Density
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            val textMeasurer = rememberTextMeasurer()
            val baseStyle = TextStyle(fontSize = 14.sp)
            density = LocalDensity.current
            MaterialTheme {
                result = measureTableColumnWidths(
                    rows = rows,
                    textMeasurer = textMeasurer,
                    baseStyle = baseStyle,
                    density = density,
                )
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        return MeasureResult(result, density)
    }

    @Test
    fun content_first_widths_do_not_expand_to_fill_narrow_viewport() {
        val rows = listOf(
            TableRow(
                cells = listOf(cell("序号"), cell("品牌"), cell("销量")),
                isHeader = true,
            ),
            TableRow(cells = listOf(cell("1"), cell("A"), cell("100"))),
        )
        val (widths, density) = measureWidths(rows)
        val minPx = with(density) { TableColumnMinWidth.roundToPx() }
        assertEquals(3, widths.size)
        assertTrue(widths.sum() < 720)
        widths.forEach { assertTrue(it >= minPx) }
    }

    @Test
    fun wide_table_keeps_tier_caps_and_allows_horizontal_scroll() {
        val rows = listOf(
            TableRow(
                cells = listOf(
                    cell("序号"),
                    cell("车企"),
                    cell("销量"),
                    cell("子品牌"),
                    cell("备注"),
                ),
                isHeader = true,
            ),
            TableRow(
                cells = listOf(
                    cell("1"),
                    cell("比亚迪"),
                    cell("403472 辆"),
                    cell("王朝 | 海洋"),
                    cell("同比增长 5.46%；新能源汽车累计销售超 1690 万辆。"),
                ),
            ),
        )
        val (widths, density) = measureWidths(rows)
        val narrowCap = with(density) { TableColumnMaxWidthNarrow.roundToPx() }
        val defaultCap = with(density) { TableColumnMaxWidthDefault.roundToPx() }
        val wideCap = with(density) { TableColumnMaxWidthWide.roundToPx() }
        assertTrue(widths[0] <= narrowCap)
        assertTrue(widths[1] <= defaultCap)
        assertTrue(widths[4] <= wideCap)
        assertTrue(widths[4] > widths[0])
        assertTrue(widths.sum() > with(density) { 240.dp.roundToPx() })
    }

    @Test
    fun remark_column_uses_wider_cap_than_brand_column() {
        val rows = listOf(
            TableRow(
                cells = listOf(
                    cell("车企"),
                    cell("销量"),
                    cell("子品牌"),
                    cell("备注"),
                ),
                isHeader = true,
            ),
            TableRow(
                cells = listOf(
                    cell("比亚迪"),
                    cell("403472 辆"),
                    cell("王朝 | 海洋"),
                    cell("同比增长 5.46%；新能源汽车累计销售超 1690 万辆，持续领跑国内新能源市场。"),
                ),
            ),
        )
        val maxWidths = resolveTableColumnMaxWidthsDp(rows, 4)
        assertEquals(TableColumnMaxWidthWide, maxWidths[3])
        assertEquals(TableColumnMaxWidthDefault, maxWidths[0])

        val (widths, density) = measureWidths(rows)
        val defaultCap = with(density) { TableColumnMaxWidthDefault.roundToPx() }
        val wideCap = with(density) { TableColumnMaxWidthWide.roundToPx() }
        assertEquals(4, widths.size)
        assertTrue(widths[0] <= defaultCap)
        assertTrue(widths[3] <= wideCap)
        assertTrue(widths[3] >= widths[0])
    }

    @Test
    fun ithome971389_assigns_wide_remark_and_default_other_columns() {
        val html = javaClass.getResource("/ithome_971389_paragraph.html")!!.readText()
        val table = ArticleContentParser.parse(
            html,
            "https://www.ithome.com/0/971/389.htm",
        ).filterIsInstance<ArticleBlock.TableBlock>().single()
        val maxWidths = resolveTableColumnMaxWidthsDp(table.rows, 4)
        assertEquals(TableColumnMaxWidthDefault, maxWidths[0])
        assertEquals(TableColumnMaxWidthWide, maxWidths[3])

        val (widths, density) = measureWidths(table.rows)
        assertTrue(widths[3] <= with(density) { TableColumnMaxWidthWide.roundToPx() })
        assertTrue(widths[0] <= with(density) { TableColumnMaxWidthDefault.roundToPx() })
    }

    @Test
    fun ithome971376_assigns_narrow_index_column() {
        val html = javaClass.getResource("/ithome_971376_intro_snippet.html")!!.readText()
        val table = ArticleContentParser.parse(
            html,
            "https://www.ithome.com/0/971/376.htm",
        ).filterIsInstance<ArticleBlock.TableBlock>().single()
        val maxWidths = resolveTableColumnMaxWidthsDp(table.rows, 6)
        assertEquals(TableColumnMaxWidthNarrow, maxWidths[0])
        assertEquals(TableColumnMaxWidthDefault, maxWidths[1])

        val (widths, density) = measureWidths(table.rows)
        val narrowCap = with(density) { TableColumnMaxWidthNarrow.roundToPx() }
        assertTrue(widths[0] <= narrowCap)
        assertTrue(widths[1] <= with(density) { TableColumnMaxWidthDefault.roundToPx() })
        assertTrue(widths[1] >= widths[0])
    }

    @Test
    fun mixed_text_and_image_cell_column_width_covers_image_and_text() {
        val url = "https://static.leiphone.com/uploads/new_website/cell.jpg"
        val imageCell = TableCell(
            spans = listOf(
                SpanSegment.TextSpan(text = "6.36英寸"),
                SpanSegment.InlineImageSpan(url = url),
            ),
        )
        val rows = listOf(
            TableRow(cells = listOf(cell("规格"), imageCell), isHeader = true),
        )
        val (widths, density) = measureWidths(rows)
        val minImageColPx = with(density) {
            (TableInlineImageDisplayWidth + 20.dp).roundToPx()
        }
        assertTrue(widths[1] >= minImageColPx)
    }

    @Test
    fun inline_image_cell_column_width_covers_display_size() {
        val url = "https://static.leiphone.com/uploads/new_website/cell.jpg"
        val imageCell = TableCell(spans = listOf(SpanSegment.InlineImageSpan(url = url)))
        val rows = listOf(
            TableRow(cells = listOf(cell("规格"), imageCell), isHeader = true),
            TableRow(cells = listOf(cell("屏幕"), imageCell)),
        )
        val (widths, density) = measureWidths(rows)
        val minImageColPx = with(density) {
            (TableInlineImageDisplayWidth + 20.dp).roundToPx()
        }
        assertTrue(widths[1] >= minImageColPx)

        val maxWidths = resolveTableColumnMaxWidthsDp(rows, 2)
        assertTrue(maxWidths[1] >= TableInlineImageDisplayWidth + 20.dp)
    }

    @Test
    fun inline_image_column_bumps_narrow_header_cap() {
        val url = "https://example.com/img.jpg"
        val imageCell = TableCell(spans = listOf(SpanSegment.InlineImageSpan(url = url)))
        val rows = listOf(
            TableRow(cells = listOf(cell("序号"), imageCell), isHeader = true),
        )
        val maxWidths = resolveTableColumnMaxWidthsDp(rows, 2)
        assertTrue(maxWidths[1] >= TableInlineImageDisplayWidth + 20.dp)
        assertEquals(TableColumnMaxWidthNarrow, maxWidths[0])
    }

    @Test
    fun content_and_description_headers_use_wide_column_cap() {
        val rows = listOf(
            TableRow(
                cells = listOf(
                    cell("名称"),
                    cell("正文内容"),
                    cell("详细描述"),
                ),
                isHeader = true,
            ),
            TableRow(
                cells = listOf(
                    cell("示例"),
                    cell("这是一段较长的正文内容，需要在较宽的列宽内换行展示。"),
                    cell("这是一段较长的描述文字，同样应使用宽列上限。"),
                ),
            ),
        )
        val maxWidths = resolveTableColumnMaxWidthsDp(rows, 3)
        assertEquals(TableColumnMaxWidthDefault, maxWidths[0])
        assertEquals(TableColumnMaxWidthWide, maxWidths[1])
        assertEquals(TableColumnMaxWidthWide, maxWidths[2])
    }
}
