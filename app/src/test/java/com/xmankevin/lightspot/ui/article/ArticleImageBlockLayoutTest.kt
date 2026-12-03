package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.ArticleImageBlockLayout
import com.xmankevin.lightspot.data.model.ArticleBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleImageBlockLayoutTest {

    @Test
    fun initialAspectRatio_ignores_small_html_dimensions() {
        val block = ArticleBlock.ImageBlock(
            url = "https://example.com/a.jpg",
            caption = null,
            width = 120,
            height = 80,
        )
        assertEquals(16f / 9f, ArticleImageBlockLayout.initialAspectRatio(block, cachedRatio = null), 0.001f)
    }

    @Test
    fun initialAspectRatio_uses_large_html_dimensions() {
        val block = ArticleBlock.ImageBlock(
            url = "https://example.com/b.jpg",
            caption = null,
            width = 800,
            height = 450,
        )
        assertEquals(800f / 450f, ArticleImageBlockLayout.initialAspectRatio(block, cachedRatio = null), 0.001f)
    }

    @Test
    fun aspectRatioFromDecoded_overrides_inline_html() {
        val block = ArticleBlock.ImageBlock(
            url = "https://example.com/c.jpg",
            caption = null,
            width = 120,
            height = 120,
        )
        val ratio = ArticleImageBlockLayout.aspectRatioFromDecoded(block, 1600, 900)
        assertEquals(1600f / 900f, ratio!!, 0.001f)
    }

    @Test
    fun htmlDimensionsLookInline_detects_thumbnail_attrs() {
        assertTrue(ArticleImageBlockLayout.htmlDimensionsLookInline(120, 80))
    }

    @Test
    fun shouldApplyDecodedAspectRatio_updates_common_letterbox_drift() {
        // 16:9 容器 + 1.04× 旧门控会忽略 → letterbox；现须更新
        assertTrue(ArticleImageBlockLayout.shouldApplyDecodedAspectRatio(16f / 9f, 16f / 9f * 1.04f))
        assertTrue(ArticleImageBlockLayout.shouldApplyDecodedAspectRatio(16f / 9f, 1.65f))
        assertTrue(ArticleImageBlockLayout.shouldApplyDecodedAspectRatio(16f / 9f, 0.75f))
        // 浮点噪声不更新
        assertFalse(ArticleImageBlockLayout.shouldApplyDecodedAspectRatio(16f / 9f, 16f / 9f * 1.001f))
    }

    @Test
    fun displayWidthPx_icon_stays_intrinsic() {
        assertEquals(40, ArticleImageBlockLayout.displayWidthPx(1080, 40, 40))
    }

    @Test
    fun displayWidthPx_wide_content_fills_column() {
        assertEquals(1080, ArticleImageBlockLayout.displayWidthPx(1080, 2000, 1000))
    }

    @Test
    fun displayWidthPx_content_image_fills_column() {
        assertEquals(1080, ArticleImageBlockLayout.displayWidthPx(1080, 400, 300))
    }

    @Test
    fun svgRasterSidePx_is_positive() {
        assertTrue(ArticleImageBlockLayout.svgRasterSidePx(0) > 0)
    }

    @Test
    fun hasReliableHtmlAspectRatio_detects_block_level_dimensions() {
        val reliable = ArticleBlock.ImageBlock(
            url = "https://img.ithome.com/a.jpg",
            caption = null,
            width = 640,
            height = 360,
        )
        val inline = ArticleBlock.ImageBlock(
            url = "https://img.ithome.com/icon.png",
            caption = null,
            width = 120,
            height = 80,
        )
        assertTrue(ArticleImageBlockLayout.hasReliableHtmlAspectRatio(reliable))
        assertFalse(ArticleImageBlockLayout.hasReliableHtmlAspectRatio(inline))
    }
}
