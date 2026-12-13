package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶段 3b · 6.1：图片渲染 4→2。
 *
 * SDR Coil 只走 [com.xmankevin.lightspot.ui.business.UnifiedImage] /
 * [com.xmankevin.lightspot.ui.business.UnifiedAnimatedImage]；
 * 字节实况/HEIF 只走 [LivePhotoStillHost]。
 * 正文入口仍是 [ArticleImageBlockContent]（mem-031）。
 * 表内轻量只是 chrome 包装，像素不得另开 Coil / HDR / Live。
 */
class ArticleImageRenderPathGuardTest {

    @Test
    fun bodyEntry_staysArticleImageBlockContent() {
        val renderer = SourceGuard.readFamily("ui/article/NativeArticleRenderer.kt")
        val imageBlock = renderer.let { KotlinAst.functionTail(it, "ImageBlockView") }
        assertTrue(imageBlock.hasCode("ArticleImageBlockContent("))
        val body = SourceGuard.readFamily("ui/article/ArticleBodyImage.kt")
        assertTrue(body.hasCode("internal fun ArticleImageBlockContent("))
        assertTrue(body.hasCode("UnifiedImage("))
        assertTrue(body.hasCode("UnifiedAnimatedImage("))
        assertTrue(body.hasCode("LivePhotoStillHost("))
    }

    @Test
    fun failedRequestsBelongToTheArticleCompositionNotTheProcess() {
        val list = KotlinAst.functionTail(SourceGuard.read("ui/article/ArticleBlockList.kt"), "ArticleBlockList")
        assertTrue(list.hasCode("val imageFailures = rememberArticleImageFailures(currentArticle?.link)"))
        assertTrue(list.hasCode("LocalArticleImageFailures provides imageFailures"))
        val block = KotlinAst.functionTail(SourceGuard.read("ui/article/NativeArticleImageBlock.kt"), "ImageBlockView")
        val body = KotlinAst.functionTail(SourceGuard.read("ui/article/ArticleBodyImage.kt"), "ArticleImageBlockContent")
        assertTrue(block.hasCode("val imageFailures = LocalArticleImageFailures.current"))
        assertTrue(block.hasCode("imageFailures?.isFailed(block.url)"))
        assertTrue(body.hasCode("val imageFailures = LocalArticleImageFailures.current"))
        assertTrue(body.hasCode("imageFailures?.mark(url)"))
    }

    @Test
    fun cachedParallelCoilPath_mustNotExist() {
        val body = SourceGuard.readFamily("ui/article/ArticleBodyImage.kt")
        assertFalse(
            "Cached 不得另开 rememberAsyncImagePainter 管线",
            body.hasCode("fun ArticleImageBlockCachedImage("),
        )
        assertFalse(
            "Cached GIF 不得另开 SubcomposeAsyncImage 管线",
            body.hasCode("fun ArticleImageBlockCachedAnimatedImage("),
        )
        assertFalse(
            "正文 SDR 禁止本文件 rememberAsyncImagePainter",
            body.hasCode("rememberAsyncImagePainter"),
        )
        assertFalse(
            "正文 SDR 禁止本文件 SubcomposeAsyncImage",
            body.hasCode("SubcomposeAsyncImage"),
        )
        assertFalse(
            body.hasCode("articleCachedCrossDisposePainterCache"),
        )
    }

    @Test
    fun tableCell_pixelsAreUnifiedImageFamilyOnly() {
        val cell = SourceGuard.readFamily("ui/article/ArticleTableCellContent.kt")
        assertTrue(cell.hasCode("ArticleTableCellLightweightStillImage"))
        assertFalse(cell.hasCode("ArticleImageBlockContent("))
        val light = SourceGuard.readFamily("ui/article/ArticleTableCellLightweightImage.kt")
        assertTrue(light.hasCode("UnifiedImage("))
        assertTrue(light.hasCode("UnifiedAnimatedImage("))
        assertFalse(light.hasCode("rememberAsyncImagePainter"))
        assertFalse(light.hasCode("SubcomposeAsyncImage"))
        assertFalse(light.hasCode("HdrImageSurfaceView("))
        assertFalse(light.hasCode("LivePhotoStillHost("))
        assertFalse(light.hasCode("ArticleImageBlockContent("))
    }

    @Test
    fun liveHost_keepsByteDecodeOnly() {
        val host = SourceGuard.readFamily("ui/article/LivePhotoStillHost.kt")
        assertTrue(host.hasCode("fun LivePhotoStillHost("))
        assertTrue(host.hasCode("decodeLiveCover("))
        // 封面解码纯逻辑已下沉 data/article/livephoto/LivePhotoCoverDecode.kt：宿主只调用，解码器锚点跟着走
        val decode = SourceGuard.read("data/article/livephoto/LivePhotoCoverDecode.kt")
        assertTrue(decode.hasCode("fun decodeLiveCover("))
        assertTrue(decode.hasCode("HdrStillBitmapDecoder.decodePreservingGainmap"))
        assertFalse(host.hasCode("fun decodeLiveCover("))
        assertFalse(host.hasCode("UnifiedImage("))
        assertFalse(host.hasCode("rememberAsyncImagePainter"))
        assertFalse(host.hasCode("SubcomposeAsyncImage"))
        assertFalse(host.hasCode("import coil3"))
    }

    @Test
    fun articlePixelEngines_areTwoFamilies() {
        val articleRoot = SourceGuard.mainJavaRoot().resolve("ui/article")
        val files = articleRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        val coilPainterFiles = files.filter { file ->
            val text = file.readCode()
            text.hasCode("rememberAsyncImagePainter") || text.hasCode("SubcomposeAsyncImage(")
        }.map { it.name }
        assertEquals(
            "ui/article 不得再自建 Coil painter；SDR 必须订 UnifiedImage 族",
            emptyList<String>(),
            coilPainterFiles,
        )
        val unifiedCallers = files.filter {
            val t = it.readCode()
            t.hasCode("UnifiedImage(") || t.hasCode("UnifiedAnimatedImage(")
        }.map { it.name }.sorted()
        val liveHostDecl = files.filter {
            it.readCode().hasCode("fun LivePhotoStillHost(")
        }.map { it.name }
        assertEquals(listOf("LivePhotoStillHost.kt"), liveHostDecl)
        assertTrue(unifiedCallers.contains("ArticleBodyImage.kt"))
        assertTrue(unifiedCallers.contains("ArticleTableCellLightweightImage.kt"))
    }
}
