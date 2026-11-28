package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 表格 Layout 禁止 minIntrinsicHeight（无界测高 → 资讯页滚动掉帧）。
 * 表内图须走轻量路径，禁止 ArticleInScopeStillImage / ArticleImageBlockContent。
 */
class ArticleTableScrollPerfRegressionTest {

    private fun readSrc(relative: String): String {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
        )
        return roots.first { it.exists() }.readCode()
    }

    @Test
    fun table_grid_layout_does_not_use_min_intrinsic_height() {
        val src = readSrc("ui/business/ArticleTableBlock.kt")
        assertFalse(
            "TableGridLayout must not call minIntrinsicHeight (unbounded measure jank)",
            src.hasCode(".minIntrinsicHeight(") || src.hasCode("measurable.minIntrinsicHeight"),
        )
        assertTrue(src.hasCode("maxHeight = Constraints.Infinity"))
    }

    @Test
    fun table_grid_layout_measures_each_child_once() {
        val src = readSrc("ui/business/ArticleTableBlock.kt")
        val measureBlock = src.substringAfter("{ measurables, _ ->")
            .substringBefore("\n}\n")
        val measureCalls = Regex("""measurables\[i\]\.measure\(""").findAll(measureBlock).count()
        assertTrue(
            "每个 Measurable 只能 measure 一次（二次 measure 在 Lookahead 下闪退）; found=$measureCalls",
            measureCalls == 1,
        )
        assertFalse(
            "禁止 Constraints.fixed 二次定高重测",
            measureBlock.hasCode("Constraints.fixed("),
        )
        val raw = com.xmankevin.lightspot.test.guard.SourceGuard.readRaw("ui/business/ArticleTableBlock.kt")
        assertTrue(raw.contains("禁止二次 measure 同一 Measurable") || raw.contains("只 measure 一次"))
    }

    @Test
    fun table_cell_image_uses_lightweight_path_not_full_hdr_pipeline() {
        val cell = readSrc("ui/article/ArticleTableCellContent.kt")
        assertTrue(cell.hasCode("ArticleTableCellLightweightStillImage"))
        assertFalse(cell.hasCode("ArticleInScopeStillImage"))
        val light = readSrc("ui/article/ArticleTableCellLightweightImage.kt")
        assertTrue(light.hasCode("UnifiedImage("))
        assertFalse(light.hasCode("HdrImageSurfaceView("))
        assertFalse(light.hasCode("LivePhotoStillHost("))
        assertFalse(light.hasCode("ArticleImageBlockContent("))
        assertTrue(
            "表内图须 aspectRatio 自适应高度，禁止锁死 .height(TableInlineImageDisplayWidth)",
            light.hasCode("aspectRatio(displayAspect)"),
        )
        assertFalse(light.hasCode(".height(TableInlineImageDisplayWidth)"))
        assertTrue(
            "表内图须与正文同圆角，hero mem-053 同源",
            light.hasCode("ArticleImageShape"),
        )
        assertTrue(
            "表内图须注册全屏锚点，与正文 ImageBlock 同 Coordinator 路径",
            light.hasCode("ArticleFullscreenGalleryAnchorRegistry.update"),
        )
        assertTrue(light.hasCode(".shadow(") && light.hasCode(".clip("))
    }
}
