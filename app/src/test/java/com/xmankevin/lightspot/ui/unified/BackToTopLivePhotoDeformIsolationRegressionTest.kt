package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromeHostZIndex
import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromePortal
import com.xmankevin.lightspot.ui.unified.chrome.LocalFloatingChromePortalEnabled
import com.xmankevin.lightspot.ui.unified.chrome.LocalLayerBackdropFloatingChromeActive
import com.xmankevin.lightspot.ui.unified.chrome.LocalLayerBackdropFloatingChromeCoordinator
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedCapsuleButtonShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeOverlays
import com.xmankevin.lightspot.ui.unified.chrome.unifiedButtonShadow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedCircleSoftShadow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeOuterTransform
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.liquidGlassBackdropEffect
import com.xmankevin.lightspot.ui.unified.glass.resolveBottomToolbarBackdrop
/**
 * 回顶 OuterTransform 须经本层 [LayerBackdropFloatingChromeHost] 画在 page layerBackdrop **外**，
 * 且仅前台 TAB 登记（禁 MainActivity 全局 Host / Popup）。
 * 实况 HDR Surface 与 cover layerBackdrop 分离另锁。
 */
class BackToTopLivePhotoDeformIsolationRegressionTest {

    private fun read(pathFromAppSrc: String): String = SourceGuard.read(pathFromAppSrc)

    @Test
    fun backToTop_portalsToLayerBackdropFloatingChrome_notGlobalShellOrPopup() {
        val button = read("ui/unified/UnifiedBackToTop.kt")
        val container = button.let { KotlinAst.functionTail(it, "BackToTopContainer") }
        assertTrue(
            "回顶须经 LayerBackdropFloatingChromePortal",
            container.hasCode("LayerBackdropFloatingChromePortal"),
        )
        assertTrue(
            "Portal 内仍保留 Column + AnimatedVisibility",
            container.hasCode("Column(") && container.hasCode("AnimatedVisibility("),
        )
        assertFalse(
            "禁止 Popup 做回顶",
            button.hasCode("Popup(") || button.hasCode("PopupProperties"),
        )
        assertFalse(
            "禁止已删除的 ShellFloating 命名",
            button.hasCode("ShellFloatingOverlay"),
        )
        assertFalse(
            "ShellFloatingOverlay.kt 须已删除",
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/ShellFloatingOverlay.kt").isFile ||
                SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/ShellFloatingOverlay.kt").isFile,
        )
        val main = read("MainActivity.kt")
        assertFalse(
            "MainActivity 禁止挂全局 ShellFloating / LayerBackdropFloating Host",
            main.hasCode("ShellFloatingOverlay") ||
                main.hasCode("shellFloatingOverlay") ||
                main.hasCode("LayerBackdropFloatingChromeHost("),
        )
    }

    @Test
    fun adaptiveScaffold_andPortraitHost_drawFloatingChromeOutsideLayerBackdrop() {
        val scaffold = read("ui/unified/AdaptiveScaffold.kt")
        assertTrue(
            "Scaffold 须提供 FloatingChrome coordinator",
            scaffold.hasCode("LocalLayerBackdropFloatingChromeCoordinator provides"),
        )
        assertTrue(
            "Scaffold 须挂 FloatingChromeHost（回顶等）",
            scaffold.hasCode("LayerBackdropFloatingChromeHost("),
        )
        // v14803：全页 layerBackdrop 归 Scaffold / Portrait Host 自持（原先挂在 TopBarFrosted 列表节点）。
        // 不变式不变：浮动 chrome（回顶 OuterTransform）绝不落进 page layerBackdrop 子树，
        // 否则实况 HDR Surface 会随按压形变。两处各用不同手段达成，分别锁。
        assertTrue(
            "Scaffold 须自持全页 layerBackdrop（v14803 唯一 Page 源）",
            scaffold.hasCode("layerBackdrop(pageBackdrop)"),
        )
        assertFloatingChromeHostIsSiblingOfPageSource("AdaptiveScaffold.kt", scaffold)

        val portrait = read("ui/unified/PortraitForegroundPageCaptureHost.kt")
        assertTrue(
            "Portrait Host 须自持前台全页 layerBackdrop",
            portrait.hasCode("layerBackdrop(pageBackdrop)"),
        )
        // Portrait Host 不自挂 Host，而是关掉 portal：回顶就地返回不绘制，天然不入源子树。
        assertTrue(
            "Portrait Host 须关闭浮动 chrome portal（回顶不得落进前台 layerBackdrop 子树）",
            portrait.hasCode("LocalFloatingChromePortalEnabled provides false"),
        )
        assertFalse(
            "Portrait Host 禁止在自身源子树内再挂 FloatingChromeHost",
            portrait.hasCode("LayerBackdropFloatingChromeHost("),
        )
    }

    /**
     * 结构锁：[LayerBackdropFloatingChromeHost] 调用行须**位于** `layerBackdrop(pageBackdrop)` 之后
     * 且缩进**严格更浅**——证明它是源 Box 的兄弟而非子级。
     *
     * 用缩进而非字符串黑名单：源归属可随架构迁移（v14803 已从 TopBarFrosted 迁到 Scaffold），
     * 但「Host 在源外」这条不变式必须始终可验。
     */
    private fun assertFloatingChromeHostIsSiblingOfPageSource(fileName: String, source: String) {
        val lines = source.split('\n')
        val backdropLine = lines.indexOfFirst { it.contains("layerBackdrop(pageBackdrop)") }
        val hostLine = lines.indexOfFirst { it.contains("LayerBackdropFloatingChromeHost(") }
        assertTrue("$fileName 未找到 layerBackdrop(pageBackdrop)", backdropLine >= 0)
        assertTrue("$fileName 未找到 LayerBackdropFloatingChromeHost(", hostLine >= 0)
        assertTrue(
            "$fileName：FloatingChromeHost 须在 page layerBackdrop 之后绘制",
            hostLine > backdropLine,
        )
        fun indentOf(index: Int): Int = lines[index].let { it.length - it.trimStart().length }
        assertTrue(
            "$fileName：FloatingChromeHost 缩进 ${indentOf(hostLine)} 须浅于 " +
                "layerBackdrop(pageBackdrop) 的 ${indentOf(backdropLine)}，" +
                "否则回顶落进 page 源子树（实况 HDR Surface 会跟手形变）",
            indentOf(hostLine) < indentOf(backdropLine),
        )
    }

    @Test
    fun homeTabPager_gatesFloatingChromeActivePerSelectedTab() {
        val pager = read("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(
            "须门控 LocalLayerBackdropFloatingChromeActive",
            pager.hasCode("LocalLayerBackdropFloatingChromeActive provides"),
        )
        assertTrue(
            "资讯 TAB 门控须含 selectedTab == 0",
            pager.hasCode("selectedTab == 0") &&
                pager.hasCode("LocalLayerBackdropFloatingChromeActive"),
        )
    }

    @Test
    fun topBarShell_keepsFloatingOverlayOutsideMenuSampleBackdrop() {
        val host = read("ui/unified/glass/TopBarFrostedBackdrop.kt")
        assertTrue(
            "须拆分 floatingOverlayContent",
            host.hasCode("floatingOverlayContent"),
        )
    }

    @Test
    fun livePhotoStillHost_reportsHdrSlotsToPageWithoutCoverLayerBackdrop() {
        val host = read("ui/article/LivePhotoStillHost.kt")
        assertFalse(
            "方案 C 不得再为封面建独立 layerBackdrop",
            host.hasCode("layerBackdrop(coverBackdrop)"),
        )
        assertTrue(
            "静图/视频须上报页级 HDR 采样槽，供全页源合成",
            host.hasCode("ReportHdrGlassSampleSlot"),
        )
        val afterHdr = host.substringAfter("renderHdrStill -> HdrImageSurfaceView")
            .substringBefore("else -> ReportHdrGlassSampleSlot")
        assertFalse(
            "HdrImageSurfaceView 分支不得套封面 layerBackdrop",
            afterHdr.hasCode("layerBackdrop(coverBackdrop)"),
        )
    }

    @Test
    fun pageCaptureHosts_provideHdrGlassSampleSlotRegistryForFloatingChrome() {
        val scaffold = read("ui/unified/AdaptiveScaffold.kt")
        assertTrue(
            "AdaptiveScaffold 须提供 HdrGlassSampleSlotRegistry",
            scaffold.hasCode("LocalHdrGlassSampleSlotRegistry provides"),
        )
        val portrait = read("ui/unified/PortraitForegroundPageCaptureHost.kt")
        assertTrue(
            "Portrait Host 须提供 HdrGlassSampleSlotRegistry",
            portrait.hasCode("LocalHdrGlassSampleSlotRegistry provides"),
        )
        val topBar = read("ui/unified/glass/TopBarFrostedBackdrop.kt")
        assertTrue(
            "TopBar 须复用页级 registry（ambient ?: remember）",
            topBar.hasCode("LocalHdrGlassSampleSlotRegistry.current"),
        )
        val button = read("ui/unified/UnifiedBackToTop.kt")
        val bttStart = button.indexOf("fun BackToTopCircleButton")
        assertTrue("须有 BackToTopCircleButton", bttStart >= 0)
        val btt = button.substring(bttStart)
        assertTrue(
            "回顶玻璃须 preferPageContentBackdrop / resolveBottomToolbarBackdrop",
            btt.hasCode("preferPageContentBackdrop = true") &&
                btt.hasCode("resolveBottomToolbarBackdrop()"),
        )
        assertTrue(
            "采页玻璃须走 Kyant layerBlock（inverse，禁拖页内 HDR）",
            btt.hasCode("layerBlock = glassLayerBlock"),
        )
        val deformStart = btt.indexOf("val deformLayerBlock")
        val glassStart = btt.indexOf("val glassLayerBlock")
        assertTrue("须有独立的形变层与玻璃层", deformStart in 0 until glassStart)
        val deformBlock = btt.substring(deformStart, glassStart)
        val glassBlock = btt.substring(glassStart, btt.indexOf("val elevate", glassStart))
        assertFalse(
            "形变层同时用于阴影层，禁止裁切（阴影画在圆外会被整圈裁掉）",
            deformBlock.hasCode("clip = true"),
        )
        assertTrue(
            "玻璃层须先套形变再单独裁圆（Kyant 采样块是外切正方形）",
            glassBlock.hasCode("deformLayerBlock()") &&
                glassBlock.hasCode("clip = true") &&
                glassBlock.hasCode("this.shape = circleShape"),
        )
        assertFalse(
            "禁止 OuterTransform 包住采页玻璃（会拖 HDR / 原位残影）",
            btt.hasCode("unifiedInteractiveChromeOuterTransform"),
        )
        assertTrue(
            "阴影须在 graphicsLayer(deform) 内；横屏亮色半透明玻璃禁用 platform shadow(clip)（会内切八边形）",
            btt.indexOf("graphicsLayer(deformLayerBlock)") <
                btt.indexOf("unifiedCircleSoftShadow") &&
                btt.hasCode("unifiedCircleSoftShadow") &&
                btt.hasCode("UnifiedCapsuleButtonShadowElevation") &&
                !btt.hasCode("unifiedButtonShadow"),
        )
        assertTrue(
            "回顶光晕须与圆钮同源 circularGlow + pivotEnabled=false",
            btt.hasCode("circularGlow = true") && btt.hasCode("pivotEnabled = false"),
        )
        assertFalse(
            "回顶禁止 Overlays 双轨",
            btt.hasCode("UnifiedInteractiveChromeOverlays"),
        )
        val liquid = read("ui/unified/glass/LiquidGlassBackdrop.kt")
        assertTrue(
            "liquidGlassBackdropEffect 须透传 layerBlock 给 drawPlainBackdrop",
            liquid.hasCode("layerBlock: (GraphicsLayerScope.() -> Unit)? = null") &&
                liquid.hasCode("layerBlock = layerBlock"),
        )
    }

    @Test
    fun floatingChromeHost_forbidsFullscreenGraphicsLayer() {
        val chrome = read("ui/unified/chrome/LayerBackdropFloatingChrome.kt")
        val host = chrome.substringAfter("internal fun LayerBackdropFloatingChromeHost")
            .substringBefore("internal const val LayerBackdropFloatingChromeHostZIndex")
        assertFalse(
            "Host 全屏根不得 graphicsLayer（破坏 SurfaceView HDR 挖洞）",
            host.hasCode("graphicsLayer"),
        )
        assertTrue(
            "Host 须清 InsidePage 标记以便采页 Backdrop",
            host.hasCode("LocalInsidePageBackdropSource provides false"),
        )
    }
}
