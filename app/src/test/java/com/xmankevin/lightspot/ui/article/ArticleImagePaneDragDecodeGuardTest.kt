package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：横屏拖分割线时正文图不得跟 live 栏宽重建 Coil/HDR 键，
 * 也不得把 onGloballyPositioned 写进 Snapshot（每帧重组 → 预览闪空）。
 */
class ArticleImagePaneDragDecodeGuardTest {

    @Test
    fun imageBlockViewFreezesDecodeWidthAndBoundsOutOfSnapshot() {
        val source = nativeArticleRendererSource()
        val imageBlock = source.let { KotlinAst.functionTail(it, "ImageBlockView") }
        assertTrue(
            "ImageBlockView 须用 rememberArticleImageDecodeWidth 冻结 Coil 宽",
            imageBlock.hasCode("rememberArticleImageDecodeWidth()"),
        )
        assertFalse(
            "ImageBlockView 禁止 BoxWithConstraints 读 live maxWidth 喂解码",
            imageBlock.hasCode("BoxWithConstraints"),
        )
        assertFalse(
            "禁止 composition 用 live maxWidth 当 paneWidthPx",
            imageBlock.hasCode("maxWidth.roundToPx()"),
        )
        assertTrue(
            "窗口锚点须走非 Snapshot ArticleImageWindowBoundsHolder",
            imageBlock.hasCode("ArticleImageWindowBoundsHolder()"),
        )
        assertFalse(
            "禁止 onGloballyPositioned 写 imageBoundsInWindow Snapshot",
            imageBlock.hasCode("imageBoundsInWindow ="),
        )
    }

    @Test
    fun svgBlockViewFreezesDecodeWidth() {
        val source = nativeArticleRendererSource()
        val svgBlock = source.let { KotlinAst.functionTail(it, "SvgBlockView") }
        assertTrue(
            svgBlock.hasCode("rememberArticleImageDecodeWidth()"),
        )
        assertFalse(
            svgBlock.hasCode("BoxWithConstraints"),
        )
        assertFalse(
            svgBlock.hasCode("svgBitmapBoundsInWindow ="),
        )
    }

    @Test
    fun hdrGateDebugIsNotLoggedEveryComposition() {
        val source = articleBodyImageSource()
        val content = source.let { KotlinAst.functionTail(it, "ArticleImageBlockContent") }
        assertTrue(
            "HdrGateDebug 须在 LaunchedEffect 内，禁止 composition 每帧 Log.d",
            content.hasCode("LaunchedEffect(url, shouldHdr)"),
        )
        val beforeEffect = content.substringBefore("LaunchedEffect(url, shouldHdr)")
        assertFalse(
            beforeEffect.hasCode("HdrGateDebug"),
        )
    }

    @Test
    fun decodeWidthHelperFreezesOnlyWhileDragging() {
        val source = articleBodyImageSource()
        val fn = source.let { KotlinAst.functionTail(it, "rememberArticleImageDecodeWidth") }
        assertTrue(fn.hasCode("resolveArticleImageDecodeWidthPx("))
        assertTrue("会话实例须从 LocalAdaptivePaneDrag 取", fn.hasCode("LocalAdaptivePaneDrag.current"))
        assertTrue(fn.hasCode("paneDrag.inProgress()"))
        assertFalse("禁止退回进程级 object", fn.hasCode("AdaptivePaneDragSession.inProgress()"))
        assertFalse(
            "未拖动时不得永远冻在首帧宽",
            fn.hasCode("if (published.intValue > 1) return@onSizeChanged"),
        )
        assertFalse(
            "松手不得 addIdleListener 改解码宽（会闪空）",
            fn.hasCode("addIdleListener"),
        )
        assertFalse(
            "正文图解码宽不得依赖只包在滑块 overlay 内的 LocalAdaptivePaneDragging",
            source.hasCode("LocalAdaptivePaneDragging"),
        )
    }

    @Test
    fun imageBlockViewDoesNotDropHdBitmapWhenPaneWidthChanges() {
        val source = nativeArticleRendererSource()
        val imageBlock = source.let { KotlinAst.functionTail(it, "ImageBlockView") }
        assertFalse(
            "栏宽变化不得 ImageBlockHdBitmapCache.remove，否则松手/转屏图会闪空",
            imageBlock.hasCode("ImageBlockHdBitmapCache.remove"),
        )
    }

    private fun nativeArticleRendererSource(): String = readMain("ui/article/NativeArticleRenderer.kt")

    private fun articleBodyImageSource(): String = readMain("ui/article/ArticleBodyImage.kt")

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
