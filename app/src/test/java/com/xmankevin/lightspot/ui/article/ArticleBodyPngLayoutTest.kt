package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.data.article.ArticleImageBlockLayout
import com.xmankevin.lightspot.data.article.ArticleOpaqueCrop
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBodyPngLayoutTest {

    @Test
    fun transparentPng_doesNotKeepWidescreenPlaceholder() {
        val block = ArticleBlock.ImageBlock(
            url = "https://example.com/logo.png",
            caption = null,
            width = 800,
            height = 450,
        )
        val initial = ArticleImageBlockLayout.initialAspectRatio(block, cachedRatio = null)
        assertFalse(initial.isFinite())
        assertFalse(ArticleImageBlockLayout.hasReliableHtmlAspectRatio(block))
        val decoded = ArticleImageBlockLayout.aspectRatioFromDecoded(block, 400, 120)
        assertEquals(400f / 120f, decoded!!, 0.001f)
        assertTrue(ArticleImageBlockLayout.shouldApplyDecodedAspectRatio(16f / 9f, decoded))
        assertNotEquals(16f / 9f, decoded, 0.01f)
    }

    @Test
    fun opaqueBox_cropsTransparentBottomFromCanvas() {
        val width = 4
        val height = 8
        val pixels = IntArray(width * height)
        for (y in 0 until 3) {
            for (x in 0 until width) {
                pixels[y * width + x] = 0xFF112233.toInt()
            }
        }
        val box = ArticleImageBlockLayout.opaqueContentBox(pixels, width, height)
        assertEquals(4, box!![2])
        assertEquals(3, box[3])
        val ratio = ArticleImageBlockLayout.aspectRatioFromOpaqueBox(box)
        assertEquals(4f / 3f, ratio!!, 0.001f)
        val layout = ArticleImageBlockLayout.layoutSizeFromDecoded(width, height, box[2], box[3])
        assertEquals(4 to 3, layout)
    }

    @Test
    fun jpeg_stillUsesHtmlOrWidescreenFallback() {
        val inline = ArticleBlock.ImageBlock(
            url = "https://example.com/a.jpg",
            caption = null,
            width = 120,
            height = 80,
        )
        assertEquals(
            16f / 9f,
            ArticleImageBlockLayout.initialAspectRatio(inline, cachedRatio = null),
            0.001f,
        )
        val wide = ArticleBlock.ImageBlock(
            url = "https://example.com/b.jpg",
            caption = null,
            width = 800,
            height = 450,
        )
        assertEquals(
            800f / 450f,
            ArticleImageBlockLayout.initialAspectRatio(wide, cachedRatio = null),
            0.001f,
        )
    }

    @Test
    fun samePngLink_redecodeOverridesStaleCache() {
        val block = ArticleBlock.ImageBlock(
            url = "https://cdn.example.com/old.png",
            caption = null,
            width = 1600,
            height = 900,
        )
        val stale = ArticleImageBlockLayout.initialAspectRatio(block, cachedRatio = 16f / 9f)
        assertEquals(16f / 9f, stale, 0.001f)
        val live = ArticleImageBlockLayout.aspectRatioFromDecoded(block, 320, 80)
        assertEquals(320f / 80f, live!!, 0.001f)
        assertTrue(ArticleImageBlockLayout.shouldApplyDecodedAspectRatio(stale, live))
    }

    @Test
    fun opaqueCrop_keepsOriginSoDrawCanSlideTheCanvas() {
        val width = 6
        val height = 8
        val pixels = IntArray(width * height)
        for (y in 2 until 5) {
            for (x in 1 until 4) {
                pixels[y * width + x] = 0xFF112233.toInt()
            }
        }
        val crop = ArticleOpaqueCrop.fromBox(
            ArticleImageBlockLayout.opaqueContentBox(pixels, width, height),
            width,
            height,
        )
        assertEquals(1, crop!!.left)
        assertEquals(2, crop.top)
        assertEquals(3, crop.width)
        assertEquals(3, crop.height)
        assertTrue(crop.isInset)
        assertFalse(crop.hasTransparency)
    }

    @Test
    fun thinTransparentFringe_keepsImageChrome() {
        assertFalse(ArticleImageBlockLayout.hidesImageElevationForTransparentSamples(828, 286_488))
        assertFalse(ArticleImageBlockLayout.hidesImageElevationForTransparentSamples(1_313, 401_024))
        assertFalse(ArticleImageBlockLayout.hidesImageElevation(828, 345, 828, 346))
        assertFalse(ArticleImageBlockLayout.hidesImageElevation(831, 481, 832, 482))
    }

    @Test
    fun trulyTransparentPng_stillHidesImageChrome() {
        assertTrue(ArticleImageBlockLayout.hidesImageElevationForTransparentSamples(30, 1000))
        assertTrue(ArticleImageBlockLayout.hidesImageElevation(200, 80, 800, 450))
        val view = SourceGuard.readFamily("ui/article/NativeArticleImageBlock.kt")
        assertTrue(view.hasCode("hidePngShadow = ArticleOpaqueCropCache.get(block.url)?.hasTransparency == true"))
        assertFalse(view.hasCode("ArticleOpaqueCropCache.bitmap(block.url) != null"))
        assertTrue(view.hasCode("Modifier.clip(imageShape)"))
    }

    @Test
    fun pngWithoutRatio_keepsAVisibleSlotAndCropsInsetCanvas() {
        val view = SourceGuard.readFamily("ui/article/NativeArticleImageBlock.kt")
        val body = SourceGuard.readFamily("ui/article/ArticleBodyImage.kt")
        assertTrue(view.hasCode("Modifier.height(PngPendingSlotHeight)"))
        assertTrue(view.hasCode("hidePngShadow"))
        assertTrue(body.hasCode("detectTransparentPadding = true"))
        assertFalse(body.hasCode("ArticlePngOpaqueFrame"))
        assertFalse(ArticleImageBlockLayout.hidesImageElevationForTransparentSamples(4, 1000))
        assertTrue(ArticleImageBlockLayout.hidesImageElevationForTransparentSamples(30, 1000))
        assertFalse(view.contains("else Modifier,\n"))
    }

    @Test
    fun emptyPixels_haveNoOpaqueBox() {
        val pixels = IntArray(4)
        assertNull(ArticleImageBlockLayout.opaqueContentBox(pixels, 2, 2))
    }

    /** 透明底黑字表格（ainowinstitute Figure-A/B）：黑字不能因为和透明角同为 RGB 0 被裁掉。 */
    @Test
    fun transparentCorner_keepsBlackTextAroundColoredBand() {
        val width = 6
        val height = 6
        val pixels = IntArray(width * height)
        for (x in 0 until width) {
            pixels[x] = 0xFF000000.toInt()
            pixels[(height - 1) * width + x] = 0xFF000000.toInt()
        }
        for (y in 0 until height) {
            pixels[y * width + 1] = 0xFF000000.toInt()
            pixels[y * width + width - 1] = 0xFF000000.toInt()
        }
        pixels[0] = 0
        for (x in 0 until width) pixels[2 * width + x] = 0xFFB8F0E0.toInt()
        assertNull(ArticleImageBlockLayout.contentBoxIgnoringCornerColor(pixels, width, height))
    }

    @Test
    fun opaqueCornerColor_stillCropsToDrawing() {
        val width = 6
        val height = 6
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }
        pixels[1 * width + 1] = 0xFF000000.toInt()
        pixels[2 * width + 2] = 0xFF000000.toInt()
        val box = ArticleImageBlockLayout.contentBoxIgnoringCornerColor(pixels, width, height)
        assertEquals(listOf(1, 1, 2, 2), box!!.toList())
    }
}
