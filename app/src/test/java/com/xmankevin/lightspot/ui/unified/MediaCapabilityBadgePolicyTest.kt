package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromePortal
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipNestedGlassSampling
import com.xmankevin.lightspot.ui.unified.glass.UnifiedChromeGlassBackground
class MediaCapabilityBadgePolicyTest {

    @Test
    fun stillImage_hdrAndLive_bothVisible() {
        val flags = MediaCapabilityBadgeFlags.resolve(
            isVideoComponent = false,
            willRenderHdr = true,
            isLivePhoto = true,
        )
        assertTrue(flags.showHdr)
        assertTrue(flags.showLive)
    }

    @Test
    fun videoComponent_neverShowsHdrEvenIfStreamHdr() {
        val flags = MediaCapabilityBadgeFlags.resolve(
            isVideoComponent = true,
            willRenderHdr = true,
            isLivePhoto = false,
        )
        assertFalse(flags.showHdr)
        assertFalse(flags.showLive)
    }

    @Test
    fun sourceLock_badgeUsesDisplayTextAndForbidsPopup() {
        val file = locate("MediaCapabilityBadgeRow.kt")
        val text = file.readCode()
        assertTrue(text.hasCode("DisplayText"))
        assertTrue(text.hasText("LIVE"))
        assertTrue(text.hasCode("LivePhotoBadgeIcon"))
        assertTrue(text.hasCode("UnifiedChromeGlassBackground"))
        assertTrue(text.hasCode("CompactChrome"))
        assertTrue(text.hasCode("unifiedTagFrostedScrimAlpha"))
        assertTrue(
            "角标须在组件内清 SkipNested，禁止各页各自包一层",
            text.hasCode("LocalSkipNestedGlassSampling provides false"),
        )
        assertFalse(text.hasCode("LayerBackdropFloatingChromePortal"))
        assertFalse(text.hasCode("InteractiveChipPressPopup"))
        assertFalse(text.hasCode("import com.xmankevin.lightspot.data."))
        assertFalse(
            "角标禁止实色半透明方块，须走方案 B/C 玻璃",
            text.hasCode("surface.copy(alpha = 0.72f)"),
        )
    }

    @Test
    fun willRenderHdrStill_requiresGateAndGainmap() {
        assertFalse(MediaCapabilityBadgeFlags.willRenderHdrStill(hdrGateOpen = true, decodedHasGainmap = false))
        assertFalse(MediaCapabilityBadgeFlags.willRenderHdrStill(hdrGateOpen = false, decodedHasGainmap = true))
        assertTrue(MediaCapabilityBadgeFlags.willRenderHdrStill(hdrGateOpen = true, decodedHasGainmap = true))
    }

    @Test
    fun sourceLock_articleBadgeUsesDecodedGainmapNotUrlGuess() {
        val text = locateUnderMain("ArticleBodyImage.kt").readCode()
        assertTrue(text.hasCode("decodedHasGainmap"))
        assertTrue(text.hasCode("HdrImageDetector.hasGainmap"))
        assertTrue(text.hasCode("willRenderHdrStill"))
        val liveHost = locateUnderMain("LivePhotoStillHost.kt").readCode()
        val liveDecode = locateUnderMain("LivePhotoCoverDecode.kt").readCode()
        assertTrue(
            "HEIC/实况 HDR 静图解码走 HdrStillBitmapDecoder（LivePhotoStillHost → data/article/livephoto/LivePhotoCoverDecode）",
            liveHost.hasCode("decodeLiveCover(") &&
                liveDecode.hasCode("HdrStillBitmapDecoder.decodePreservingGainmap"),
        )
        assertFalse(
            "角标不得用空 bitmap + URL 猜测",
            text.hasCode("isHdrSource(null"),
        )
        assertTrue(text.hasCode("HdrStillBitmapDecoder.decodePreservingGainmap"))
        val content = text.let { KotlinAst.functionTail(it, "ArticleImageBlockContent") }
        assertTrue(content.hasCode("UnifiedImage("))
        val hdrOverlay = "if (shouldHdr && hdrFrame != null && regionTiles == null && !isLivePhoto && !isHeifStill)"
        assertTrue(
            "HDR 只能叠在 painter 上，不得 else 整段替换像素层",
            content.indexOf("UnifiedImage(") in 0 until content.indexOf(hdrOverlay),
        )
        assertTrue(
            "Cached 静图也必须走 UnifiedImage，禁止旁路 Coil",
            content.hasCode("diskCacheKeyOverride = diskCacheKey"),
        )
        assertTrue(content.hasCode("ArticleImageCacheKeys.full(url)"))
        assertTrue(
            "HDR 叠层须等 UnifiedImage 出图；长图分块和实况封面不叠这一层",
            content.hasCode(hdrOverlay),
        )
        assertTrue(
            "角标必须画在圆角裁切层外面，否则 HDR SurfaceView 会把同层角标打穿",
            content.indexOf("clip(pixelClip)") in 0 until content.lastIndexOf("MediaCapabilityBadgeRow("),
        )
        val overlay = text.substringAfter("private fun ArticleImageBlockHdrImage(")
        assertFalse(
            "无 gainmap 时 HDR 层不得画占位盖住 painter",
            overlay.hasCode("ArticleImageBlockPlaceholder()"),
        )
    }

    @Test
    fun sourceLock_articleInlineAndTableUseInScopeStillImage() {
        val renderer = locateUnderMain("NativeArticleRenderer.kt").readCode()
        val rich = locateUnderMain("DisplayRichText.kt").readCode()
        assertTrue(rich.hasCode("stillImage"))
        assertTrue(renderer.hasCode("ArticleInScopeStillImage"))
        assertTrue(locateUnderMain("ArticleBodyImage.kt").readCode().hasCode("allowLowMemoryDecode = false"))
    }

    @Test
    fun sourceLock_nativeImageBlockUsesArticleImageBlockContent() {
        val renderer = SourceGuard.readFamily("ui/article/NativeArticleRenderer.kt")
        val imageBlock = renderer.let { KotlinAst.functionTail(it, "ImageBlockView") }
        assertTrue(imageBlock.hasCode("ArticleImageBlockContent"))
        assertTrue(imageBlock.hasCode("MediaCapabilityBadgeRow").not())
        val body = locateUnderMain("ArticleBodyImage.kt").readCode()
        assertTrue(body.hasCode("MediaCapabilityBadgeRow"))
    }

    @Test
    fun sourceLock_hdrVerificationOverlaysBadgeRow() {
        val screen = locateUnderMain("HdrVerificationScreen.kt").readCode()
        val gallery = locateUnderMain("HdrVerificationGallery.kt").readCode()
        assertTrue(screen.hasCode("MediaCapabilityBadgeRow"))
        assertTrue(gallery.hasCode("MediaCapabilityBadgeRow"))
        assertTrue(screen.hasCode("hasGainmap"))
    }

    private fun locate(fileName: String): File =
        SourceGuard.locate(
            if (fileName.contains("/")) fileName else if (fileName == "MainActivity.kt") fileName else "ui/unified/$fileName",
        )


    private fun locateUnderMain(fileName: String): File {
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory }
            ?: SourceGuard.repoFile("app/src/main/java")
        return root.walkTopDown().firstOrNull { it.name == fileName }
            ?: error("找不到 $fileName")
    }
}
