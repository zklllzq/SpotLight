package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.GradientCardButtonChrome
import com.xmankevin.lightspot.ui.unified.chrome.GradientCardFrostedMaterialFillAlpha
import com.xmankevin.lightspot.ui.unified.chrome.NestedSkipGlassStrongThemeScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.gradientCardFrostedScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.onTopBarSelectableChromeSurface
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.LocalOnGradientCard
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipNestedGlassSampling
import com.xmankevin.lightspot.ui.unified.glass.LocalUnifiedCardBackdrop
import com.xmankevin.lightspot.ui.unified.glass.UnifiedChromeGlassBackground
import com.xmankevin.lightspot.ui.unified.glass.UnifiedGlassSurface
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayChromeScope
import com.xmankevin.lightspot.ui.unified.glass.UnifiedWindowFrostedOverlayBackground
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassPipelineActive
import com.xmankevin.lightspot.test.guard.KotlinAst
/**
 * 方案 C 嵌套采样源拆除：弹窗/面板内层、普通卡、渐变卡不再建 LayerBackdrop；
 * 全屏画廊仅调用时建源；实况封面不建独立源。
 */
class NestedGlassSampleSourceGuardTest {

    @Test
    fun overlayChromeScope_doesNotCreateLayerBackdrop() {
        val glass = read("ui/unified/glass/UnifiedGlassSurface.kt")
        val scope = glass.let { KotlinAst.functionTail(it, "UnifiedOverlayChromeScope") }
        assertFalse(
            "弹窗/面板不得再注入 overlay LayerBackdrop 采样源",
            scope.hasCode("rememberLayerBackdrop") || scope.hasCode("LocalOverlayBackdrop provides"),
        )
        assertTrue(scope.hasCode("LocalSkipNestedGlassSampling provides true"))
        assertFalse(
            "背板不得再 layerBackdrop 导出给内层 chrome",
            glass.hasCode("overlayExportBackdrop"),
        )
    }

    @Test
    fun unifiedCard_doesNotAttachLayerBackdrop() {
        val card = read("ui/unified/UnifiedCard.kt")
        val content = card.substringAfter("private fun UnifiedCardContentWithOptionalBackdrop")
            .substringBefore("/**")
        assertTrue(content.hasCode("LocalSkipNestedGlassSampling provides true"))
        assertFalse(card.hasCode("rememberLayerBackdrop"))
        assertFalse(card.hasCode("layerBackdrop("))
        assertFalse(card.hasCode("LocalPageContentBackdrop"))
        assertFalse(card.hasCode("LocalUnifiedCardBackdrop provides"))
    }

    @Test
    fun gradientCard_doesNotAttachLayerBackdrop() {
        val card = read("ui/unified/chrome/GradientCardChrome.kt")
        assertFalse(card.hasCode("rememberLayerBackdrop"))
        assertFalse(card.hasCode("layerBackdrop("))
        assertTrue(card.hasCode("LocalSkipNestedGlassSampling provides true"))
        assertTrue(card.hasCode("LocalOnGradientCard provides true"))
    }

    @Test
    fun nestedUnselectedChrome_usesNeutralBarColorNotPrimaryContainer() {
        val glass = read("ui/unified/glass/UnifiedGlassSurface.kt")
        val fn = glass.let { KotlinAst.functionTail(it, "UnifiedChromeGlassBackground") }
        assertTrue(fn.hasCode("LocalSkipNestedGlassSampling"))
        assertTrue(
            "未选嵌套按钮/输入框材质须改中性 frostedChromeBarColor，减弱主题色",
            fn.hasCode("frostedChromeBarColor()"),
        )
        assertTrue(fn.hasCode("NestedSkipGlassStrongThemeScrimAlpha"))
    }

    @Test
    fun gradientCardFrosted_doesNotFillOpaqueWhite() {
        val chrome = read("ui/unified/chrome/GradientCardButtonChrome.kt")
        assertTrue(chrome.hasCode("GradientCardFrostedMaterialFillAlpha"))
        assertTrue(chrome.hasCode("barColor.copy(alpha = GradientCardFrostedMaterialFillAlpha)"))
        assertTrue(
            "微白罩须保留 gradientCardFrostedScrimAlpha，禁止只靠不透明白材质",
            chrome.hasCode("barColor.copy(alpha = scrimAlpha)"),
        )
    }

    @Test
    fun skipNested_stillMergesHdrGlassSampleSlots() {
        val layer = read("ui/unified/glass/LiquidGlassBackgroundLayer.kt")
        val fn = layer.let { KotlinAst.functionTail(it, "LiquidGlassBackgroundLayer") }
        assertTrue(
            "skipNested 有显式材质时仍须 withHdrGlassSampleBackdrops，否则卡内 HDR 静图角标采空",
            fn.hasCode("skipNested && sanitizedExplicit != null -> withHdrGlassSampleBackdrops(sanitizedExplicit)"),
        )
        assertTrue(
            "skipNested 无显式源时材质底也须 withHdrGlassSampleBackdrops",
            fn.hasCode("skipNested -> withHdrGlassSampleBackdrops(nestedMaterialFallback)"),
        )
    }

    @Test
    fun pageBodyCapsule_usesCardNestedChromeNotLivePageSample() {
        val btn = read("ui/unified/UnifiedButton.kt")
        val policy = btn.substringAfter("internal fun shouldUseInCardNestedChromeForPageBodyCapsule")
            .substringBefore("\n/** 统一圆形按钮")
        assertTrue(policy.hasCode("LocalSkipNestedGlassSampling.current"))
        assertTrue(policy.hasCode("onTopBarSelectableChromeSurface()"))
        val capsule = btn.substringAfter("fun UnifiedCapsuleButton(")
            .substringBefore("\nfun Unified")
        assertTrue(
            "页内胶囊须在组件内套卡内 skipNested，禁止只在某个 Screen 补丁",
            capsule.hasCode("shouldUseInCardNestedChromeForPageBodyCapsule"),
        )
        assertTrue(capsule.hasCode("LocalSkipNestedGlassSampling provides true"))
        val video = read("ui/article/video/VideoBlockView.kt")
        val openBtn = video.substringAfter("iframe 类嵌入视频")
            .substringBefore("\n    // 可见性兜底")
        assertTrue("资讯视频外开须走 UnifiedCapsuleButton", openBtn.hasCode("UnifiedCapsuleButton("))
        assertFalse("禁止把外开改成 UnifiedOptionValue", openBtn.hasCode("UnifiedOptionValue"))
        val chromeBg = read("ui/unified/glass/UnifiedGlassSurface.kt")
            .substringAfter("internal fun UnifiedChromeGlassBackground(")
            .substringBefore("\n/**\n * 液态玻璃管线是否激活")
        assertTrue(
            "skipNested 页内胶囊亮暗切换须 key 材质层，否则「在 XXX 打开」卡旧色",
            chromeBg.hasCode("key(") && chromeBg.hasCode("skipNested"),
        )
    }

    @Test
    fun podcastFullScreenSpeed_samplesExistingPageBackdrop() {
        val text = read("ui/screens/PodcastFullScreenPlaybackControls.kt")
        val block = text.substringAfter("private fun SpeedDropdown(")
            .substringBefore("\n}")
        assertTrue("语速须继续走 UnifiedCapsuleButton", block.hasCode("UnifiedCapsuleButton("))
        assertFalse(
            "全屏语速背板改采本页已有列表采样，不再套 skipNested 纯色",
            block.hasCode("LocalSkipNestedGlassSampling provides true"),
        )
        assertFalse("禁止为语速新开采样层", block.hasCode("rememberLayerBackdrop"))
        assertFalse("禁止把语速改成 UnifiedOptionValue", block.hasCode("UnifiedOptionValue"))
        val screen = read("ui/screens/PodcastFullScreen.kt")
        assertTrue(screen.hasCode("LocalSampleExistingTopBarBackdrop provides true"))
        assertFalse(screen.hasCode("rememberLayerBackdrop"))
    }

    @Test
    fun gallery_onlyCreatesBackdropInsideFullscreenOverlay() {
        val overlay = read("ui/screens/ArticleFullscreenImageOverlay.kt")
        val overlayRaw = SourceGuard.readRaw("ui/screens/ArticleFullscreenImageOverlay.kt")
        assertTrue(
            "画廊源须注明仅本次调用建源",
            overlayRaw.contains("仅全屏看图本次调用建源"),
        )
        assertTrue(
            "图像源须标 InsidePage，挡住源内自采",
            overlay.hasCode("LocalInsidePageBackdropSource provides true"),
        )
        assertTrue(
            "chrome 须是 layerBackdrop 兄弟，禁止再塞回源子树",
            overlayRaw.contains("chrome 是 layerBackdrop 兄弟（对齐 PortraitForegroundPageCaptureHost）"),
        )
        assertTrue(overlay.hasCode("FullscreenGalleryChromeBar("))
        val host = read("ui/screens/ArticleFullscreenGallery.kt")
        assertTrue(host.hasCode("if (displaySession == null) return"))
        assertFalse(
            "Host 空闲时不得 rememberLayerBackdrop",
            host.hasCode("rememberLayerBackdrop"),
        )
        val foreground = read("ui/screens/FullscreenGalleryForeground.kt")
        assertFalse(
            "图像层不得再挂采样 chrome",
            foreground.hasCode("FullscreenGalleryChromeBar"),
        )
        assertFalse(foreground.hasCode("rememberLayerBackdrop"))
        assertFalse(foreground.hasCode("layerBackdrop("))
        val chrome = read("ui/screens/FullscreenGalleryChrome.kt")
        assertTrue(chrome.hasCode("LocalInsidePageBackdropSource provides false"))
        assertFalse(chrome.hasCode("rememberLayerBackdrop"))
        assertFalse(chrome.hasCode("layerBackdrop("))
    }

    private fun read(relative: String): String = SourceGuard.read(relative)
}
