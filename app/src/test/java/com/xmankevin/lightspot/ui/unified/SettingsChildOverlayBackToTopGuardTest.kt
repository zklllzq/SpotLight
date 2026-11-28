package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 设置子栈 overlay 打开时，MainActivity 全局 [LocalSettingsChildOverlayActive]=true
 * 只应盖住被叠住的 L2；L3 前台页与横屏左栏父级必须再 provides false，否则回顶整段不组合。
 */
class SettingsChildOverlayBackToTopGuardTest {

    @Test
    fun overlayPage_clearsChildOverlayFlagSoBackToTopCanShow() {
        val overlay = read("ui/adaptive/ChildPaneStackOverlay.kt")
        assertTrue(
            "ChildPaneStackOverlay 须在 overlay 根 provides false，HDR/实况验证等 L3 才能出回顶",
            overlay.hasCode("LocalSettingsChildOverlayActive provides false") &&
                overlay.hasCode("LocalPaneActive provides backHandlingEnabled"),
        )
        assertFalse(
            "未选中 TAB 保活 overlay 禁止写死 LocalPaneActive=true（HDR SurfaceView 会打孔穿层）",
            overlay.hasCode("LocalPaneActive provides true"),
        )
        assertTrue(
            "KDoc 须写明全局旗不得灭 overlay 自身回顶",
            SourceGuard.readRaw("ui/adaptive/PaneCompositionLocals.kt").let { it.contains("overlay 页自身") || it.contains("必须再 `provides false`") },
        )
    }

    @Test
    fun portraitArticleOverlay_clearsChildOverlayFlag() {
        val overlays = read("LightSpotAppPortraitOverlays.kt")
        assertTrue(
            "竖屏文章覆盖层是前台页（设置里打开的资讯也在这里画），须直接包 provides false，否则文章回顶不组合",
            overlays.hasCode(
                "LocalSettingsChildOverlayActive provides false, ) { ArticleDetailOverlay( visible = portraitArticleOverlayVisible,",
            ),
        )
    }

    @Test
    fun landscapeParents_clearChildOverlayFlag() {
        val layers = readUi("LightSpotHomeTabPagerLayers.kt")
        val settingsParent = layers
            .substringAfter("active = selectedTab == 2,")
            .substringBefore("右侧设置详情子页")
        assertTrue(
            "横屏设置左栏父级须 provides false，子级 HDR 验证打开时父级回顶仍在",
            settingsParent.hasCode("LocalSettingsChildOverlayActive provides false") &&
                settingsParent.hasCode("settingsContent()"),
        )
        val homeParent = layers
            .substringAfter("portalEnabled = selectedTab == 0,")
            .substringBefore("parentHost()")
        assertTrue(
            "横屏资讯左栏父级须 provides false",
            homeParent.hasCode("LocalSettingsChildOverlayActive provides false") &&
                homeParent.hasCode("homeContent()"),
        )
        val podcastParent = layers
            .substringAfter("active = selectedTab == 1,")
            .substringBefore("铰链避让")
        assertTrue(
            "横屏播客左栏父级须 provides false",
            podcastParent.hasCode("LocalSettingsChildOverlayActive provides false") &&
                podcastParent.hasCode("podcastContent()"),
        )
    }

    @Test
    fun backToTop_stillSuppressesCoveredL2Subtree() {
        val button = read("ui/unified/UnifiedButton.kt")
        val container = button.let { KotlinAst.functionTail(it, "BackToTopContainer") }
        assertTrue(
            "被盖住的 L2 仍须读 LocalSettingsChildOverlayActive 停绘回顶",
            container.hasCode("LocalSettingsChildOverlayActive.current) return"),
        )
        val scaffold = read("ui/unified/SettingsSubpageScaffold.kt")
        assertTrue(scaffold.hasCode("if (!paneActive || childOverlayActive) return"))
    }

    private fun read(pathFromLightspot: String): String = SourceGuard.readFamily(pathFromLightspot)

    private fun readUi(name: String): String = SourceGuard.readFamily("ui/$name")
}
