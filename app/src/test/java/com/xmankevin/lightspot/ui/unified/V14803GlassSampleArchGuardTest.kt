package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromeKeyTopBar
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarMenuSampleBackdrop
import com.xmankevin.lightspot.ui.unified.glass.TopBarFrostedBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.UnifiedChromeGlassBackground
import com.xmankevin.lightspot.ui.unified.glass.UnifiedGlassSurface
import com.xmankevin.lightspot.ui.unified.glass.resolveDialogPageBackdropCaptureAtCallSite
import com.xmankevin.lightspot.ui.unified.glass.resolveGlassSampleBackdrop
import com.xmankevin.lightspot.ui.unified.glass.sanitizeBackdropAgainstSelfSample
/**
 * v14803 统一玻璃采样架构守卫（Task 2 RED → Task 3–4 GREEN）。
 *
 * 锁：菜单一律当前全页源、TopBar portal 禁止、Session 生产接入、Dialog/Panel dead intercept。
 */
class V14803GlassSampleArchGuardTest {

    private fun locate(relative: String): File = SourceGuard.locate(relative)

    @Test
    fun unifiedMenu_samplesCurrentFullPageSourceNotTopBarChain() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedMenu.kt").readCode()
        assertFalse(
            "菜单禁止 MenuSampleOrigin 分流；顶栏与页内一律当前全页源",
            text.hasCode("MenuSampleOrigin") || text.hasCode("menuSampleOrigin"),
        )
        assertTrue(
            "菜单 Backdrop 须走与弹窗相同的当前全页捕获",
            text.hasCode("fun resolveMenuPageBackdropCapture") &&
                text.hasCode("resolveDialogPageBackdropCaptureAtCallSite()"),
        )
        assertFalse(
            "禁止菜单再走 Haze 捕获",
            text.hasCode("fun resolveMenuPageHazeCapture") ||
                text.hasCode("resolveMenuChromeHazeSnapshot()"),
        )
        assertTrue(
            "二级菜单须注入一级捕获的全页 Backdrop，避免采到被盖住的 Tab",
            text.hasCode("LocalPageContentBackdrop provides entry.chromeBackdrop"),
        )
    }

    @Test
    fun adaptiveScaffold_wiresFloatingChromeHost() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/AdaptiveScaffold.kt").readCode()
        assertTrue(
            "AdaptiveScaffold 须挂 LayerBackdropFloatingChromeHost（回顶 portal）",
            text.hasCode("LayerBackdropFloatingChromeHost"),
        )
    }

    @Test
    fun unifiedTopBarPageShell_rendersTopBarInlineNotPortal() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/TopBarFrostedBackdrop.kt").readCode()
        assertTrue(
            "顶栏须在 overlayContent 内联绘制",
            text.hasCode("overlayContent = {") && text.hasCode("if (topBarVisible)"),
        )
        assertFalse(
            "顶栏禁止经 LayerBackdropFloatingChromeKeyTopBar portal",
            text.hasCode("LayerBackdropFloatingChromeKeyTopBar"),
        )
    }

    @Test
    fun glassSampleBridge_hasBackdropResolve() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/GlassSampleBridge.kt").readCode()
        assertTrue(
            "GlassSampleBridge 须提供 resolveGlassSampleBackdrop",
            text.hasCode("fun resolveGlassSampleBackdrop"),
        )
    }

    @Test
    fun unifiedChromeGlassBackground_usesGlassSampleBridge() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedGlassSurface.kt").readCode()
        assertTrue(
            "UnifiedChromeGlassBackground 须走 Backdrop 采样（禁止 Haze）",
            text.hasCode("sanitizeBackdropAgainstSelfSample") &&
                !text.hasCode("resolveGlassSampleHaze("),
        )
    }

    @Test
    fun unifiedDialog_scrimCoversTopBar_withoutPanelDeadZone() {
        val dialogFiles = listOf("UnifiedDialog.kt", "UnifiedDialogOverlay.kt")
            .map { locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/$it").readCode() }
        assertTrue(
            "弹窗遮罩须盖住顶栏：禁止挂面板的顶栏死区钳制（会把 scrim 裁到顶栏下）",
            dialogFiles.none { it.hasCode("unifiedOverlayBelowTopBarDeadZone") },
        )
        val overlay = dialogFiles[1]
        assertTrue(
            "overlay 遮罩层铺满并画 scrim",
            overlay.hasCode(".fillMaxSize()") && overlay.hasCode("drawRect(Color.Black.copy(alpha = scrim.value))"),
        )
    }

    @Test
    fun unifiedPanel_enforcesBelowTopBarDeadZone() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt").readCode()
        assertTrue(
            "UnifiedPanel 须挂 unifiedOverlayBelowTopBarDeadZone（钳到顶栏 measuredTopBarHeight 之下）",
            text.hasCode(".unifiedOverlayBelowTopBarDeadZone()"),
        )
        val clamp = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedOverlayBelowTopBar.kt").readCode()
        assertTrue(clamp.hasCode("measuredTopBarHeight"))
    }

    @Test
    fun topBarFrostedBackdropHost_convergesMenuSampleToScaffoldPageSource() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/TopBarFrostedBackdrop.kt").readCode()
        assertFalse(
            "禁止每屏再录一份 menuSampleBackdrop：Menu 须采脚手架全页 Backdrop",
            text.hasCode("val menuSampleBackdrop"),
        )
        assertEquals(
            "每屏仅剩 listBackdrop 一次 rememberLayerBackdrop 调用（顶栏玻璃专用）",
            1,
            Regex("""rememberLayerBackdrop\s*[({]""").findAll(text).count(),
        )
        assertTrue(
            "Menu 采样源须为 LocalPageContentBackdrop（含列表 + 顶栏 chrome）",
            text.hasCode("LocalTopBarMenuSampleBackdrop provides pageContentBackdrop"),
        )
        assertTrue(
            "顶栏玻璃仍须采不含自身的 listBackdrop（自采样物理约束）",
            text.hasCode("layerBackdrop(listBackdrop)") &&
                text.hasCode("LocalTopBarBackdrop provides listBackdrop"),
        )
        assertFalse(
            "禁止顶栏 overlay 再为 Menu 自挂 hazeSource",
            text.hasText("须单独注册以便 Menu 采到主工具行"),
        )
        assertTrue(
            "顶栏 overlay 须 LocalInsidePageHazeSource=false（树标记：不在页 layerBackdrop 内）",
            text.hasCode("LocalInsidePageHazeSource provides false"),
        )
    }

    @Test
    fun podcastFullScreen_noIndependentTopBarHost() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/screens/PodcastFullScreen.kt").readCode()
        assertFalse(
            "PodcastFullScreen 不应再包独立 TopBarFrostedBackdropHost",
            text.hasCode("TopBarFrostedBackdropHost("),
        )
    }

    @Test
    fun unifiedButton_hasChromeProfilePodcastTransport() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt").readCode()
        assertTrue(
            "UnifiedButton 须定义 PodcastTransport chrome profile",
            text.hasCode("PodcastTransport") || text.hasCode("UnifiedChromeProfile"),
        )
    }

    @Test
    fun unifiedTag_supportsDenseTagChromeProfile() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedTag.kt").readCode()
        assertTrue(
            "UnifiedTag 须按 chromeProfile 决定是否 live blur 采样",
            text.hasCode("chromeProfile: UnifiedChromeProfile") && text.hasCode("chromeProfile.usesLiveBlurSampling()"),
        )
        val large = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedSelectableLargeTag.kt").readCode()
        assertTrue("Large 可选中标签须传 DenseTag profile", large.hasCode("chromeProfile = UnifiedChromeProfile.DenseTag"))
    }

    @Test
    fun unifiedChromeProfile_fileExists() {
        assertTrue(
            "UnifiedChromeProfile 须存在",
            SourceGuard.locate("ui/unified/chrome/UnifiedChromeProfile.kt").isFile,
        )
    }

    @Test
    fun articleMediaUrlPolicy_fileExists() {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/media/ArticleMediaUrlPolicy.kt"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/util/ArticleMediaUrlPolicy.kt"),
            File("../app/src/main/java/com/xmankevin/lightspot/data/media/ArticleMediaUrlPolicy.kt"),
        )
        assertTrue(
            "ArticleMediaUrlPolicy 须存在",
            candidates.any { it.isFile },
        )
    }

    @Test
    fun articleMediaSidecarStore_fileExists() {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/media/ArticleMediaSidecarStore.kt"),
            File("../app/src/main/java/com/xmankevin/lightspot/data/media/ArticleMediaSidecarStore.kt"),
        )
        assertTrue(
            "ArticleMediaSidecarStore 须存在",
            candidates.any { it.isFile },
        )
    }

    @Test
    fun livePhotoPairedAssetResolver_fileExists() {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/media/LivePhotoPairedAssetResolver.kt"),
            File("../app/src/main/java/com/xmankevin/lightspot/data/media/LivePhotoPairedAssetResolver.kt"),
        )
        assertTrue(
            "LivePhotoPairedAssetResolver 须存在",
            candidates.any { it.isFile },
        )
    }

    @Test
    fun topBarPortal_singleOwnerRenderWhenUsed() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/LayerBackdropFloatingChrome.kt").readCode()
        assertTrue(
            "若仍登记 TopBar portal key，须 single-owner（stack.lastOrNull）",
            text.hasCode("LayerBackdropFloatingChromeKeyTopBar") &&
                text.hasCode("stack.lastOrNull()"),
        )
    }

    @Test
    fun auditRssMediaUrlsScript_fileExists() {
        val sh = listOf(
            File("scripts/audit-rss-media-urls.sh"),
            File("../scripts/audit-rss-media-urls.sh"),
        )
        val py = listOf(
            File("scripts/audit-rss-media-urls.py"),
            File("../scripts/audit-rss-media-urls.py"),
        )
        val baseline = listOf(
            File("scripts/rss-media-audit-baseline.json"),
            File("../scripts/rss-media-audit-baseline.json"),
        )
        assertTrue("audit-rss-media-urls.sh 须存在", sh.any { it.isFile })
        assertTrue("audit-rss-media-urls.py 须存在", py.any { it.isFile })
        assertTrue("rss-media-audit-baseline.json 须存在", baseline.any { it.isFile })
    }
}
