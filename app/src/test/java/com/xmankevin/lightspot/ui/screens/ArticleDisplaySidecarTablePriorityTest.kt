package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.display.ArticleDisplaySidecarPolicy.shouldPreferRawBlocksOverStaleSidecar
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleDisplaySidecarTablePriorityTest {

    @Test
    fun stale_flat_sidecar_yields_to_raw_table() {
        val raw = listOf(
            ArticleBlock.TableBlock(
                rows = listOf(
                    com.xmankevin.lightspot.data.model.TableRow(
                        cells = listOf(
                            com.xmankevin.lightspot.data.model.TableCell(
                                spans = listOf(SpanSegment.TextSpan("序号")),
                            ),
                        ),
                        isHeader = true,
                    ),
                ),
            ),
        )
        val flatSidecar = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("序号"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("作品名称"))),
        )
        assertTrue(shouldPreferRawBlocksOverStaleSidecar(raw, flatSidecar))
    }

    @Test
    fun sidecar_with_table_not_stale() {
        val raw = listOf(
            ArticleBlock.TableBlock(rows = emptyList()),
        )
        val sidecar = listOf(
            ArticleBlock.TableBlock(rows = emptyList()),
        )
        assertFalse(shouldPreferRawBlocksOverStaleSidecar(raw, sidecar))
    }
}
