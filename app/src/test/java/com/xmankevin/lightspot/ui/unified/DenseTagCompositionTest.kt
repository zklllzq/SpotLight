package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromePressGlowComposition
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevateHost
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedMenuOpenHaptic
import com.xmankevin.lightspot.ui.unified.chrome.rememberInteractiveChromePressReveal
import com.xmankevin.lightspot.ui.unified.chrome.shouldComposeInteractiveChromePressGlow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeOuterTransform
/**
 * 标签密集页 / 面板开合 / 分页横滑：降低首帧与邻页组合成本，禁止用关玻璃/拆形变/转场 displayOnly 顶卡顿。
 */
class DenseTagCompositionTest {

    @Test
    fun menu_onlyComposedWhenLongPressed() {
        assertTrue(shouldComposeTagChipMenu(isLongPressed = true))
        assertFalse(shouldComposeTagChipMenu(isLongPressed = false))
    }

    @Test
    fun pager_denseTagBeyondViewportIsZero() {
        assertEquals(0, DenseTagPagerBeyondViewportPageCount)
    }

    @Test
    fun subPageEnter_matchesSettingsAvDuration() {
        assertEquals(500, com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy.GROW_OPEN_MS)
    }

    @Test
    fun flowRow_sizeAnim_skippedOnHoldOrPaged() {
        assertFalse(
            denseTagFlowRowShouldAnimateContentSize(appearMotionHold = true, paged = false),
        )
        assertFalse(
            denseTagFlowRowShouldAnimateContentSize(appearMotionHold = false, paged = true),
        )
        assertTrue(
            denseTagFlowRowShouldAnimateContentSize(appearMotionHold = false, paged = false),
        )
    }

    @Test
    fun colorSizeMotion_skippedOnHomeFeedOrDenseHold() {
        assertTrue(skipDenseTagColorAndSizeMotion(homeFeedSkipInitial = true, denseTagAppearHold = false))
        assertTrue(skipDenseTagColorAndSizeMotion(homeFeedSkipInitial = false, denseTagAppearHold = true))
        assertFalse(skipDenseTagColorAndSizeMotion(homeFeedSkipInitial = false, denseTagAppearHold = false))
    }

    @Test
    fun pressGlow_whenActive_idleSkipped_pressAndReleaseStillCompose() {
        assertFalse(
            shouldComposeInteractiveChromePressGlow(
                pressGlowEnabled = true,
                fingerDown = false,
                releaseAnimProgress = -1f,
            ),
        )
        assertTrue(
            shouldComposeInteractiveChromePressGlow(
                pressGlowEnabled = true,
                fingerDown = true,
                releaseAnimProgress = -1f,
            ),
        )
        assertTrue(
            shouldComposeInteractiveChromePressGlow(
                pressGlowEnabled = true,
                fingerDown = false,
                releaseAnimProgress = 0f,
            ),
        )
        assertFalse(
            shouldComposeInteractiveChromePressGlow(
                pressGlowEnabled = false,
                fingerDown = true,
                releaseAnimProgress = 0f,
            ),
        )
        assertTrue(
            shouldComposeInteractiveChromePressGlow(
                pressGlowEnabled = true,
                fingerDown = false,
                releaseAnimProgress = -1f,
                awaitingFirstGlowPresentation = true,
            ),
        )
    }

    @Test
    fun sourceLock_tagGridAndPanel_useDensePagerAndConditionalMenu() {
        val grid = locateUnified("TopicTagChipWithMenuGrid.kt").readCode()
        val pager = locateUnified("UnifiedPager.kt").readCode()
        val panel = SourceGuard.readFamily("ui/components/UnifiedPanel.kt")
        val tagSelectionPanel = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/panel/TagSelectionPanelContent.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/panel/TagSelectionPanelContent.kt")
        val tagSelection = tagSelectionPanel.readCode()
        val hiddenTags = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/panel/HiddenTagsPanelContent.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/panel/HiddenTagsPanelContent.kt")
        val hiddenPanel = hiddenTags.readCode()
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val tag = locateUnified("UnifiedTag.kt").readCode()
        val filterRow = locateUnified("UnifiedTopBarFilterTagRow.kt").readCode()
        assertTrue(
            "顶栏标签阴影挂在标签自己身上，和筛选按钮同一层，横滑才不会晚一帧",
            tag.hasCode("unifiedTopBarSelectableChromeShadow(shape)") &&
                !tag.hasCode("deferTopBarFilterTagShadow") &&
                !filterRow.hasCode("TopBarFilterTagRowShadowHost"),
        )
        val chipRow = SourceGuard.read("ui/unified/chrome/InteractiveChipOverflow.kt")
        assertTrue(
            "横滑标签行高度过渡不得裁切：animateContentSize 会先 clipToBounds，切掉标签上下阴影",
            !filterRow.hasCode("animateContentSize(") &&
                !chipRow.hasCode("animateContentSize(") &&
                filterRow.hasCode("UnifiedAnimateTagRowHeight(") &&
                chipRow.hasCode("UnifiedAnimateTagRowHeight(") &&
                filterRow.hasCode("UnifiedAnimateUnclippedContentHeight("),
        )
        val fade = SourceGuard.read("ui/unified/fade/HorizontalScrollFade.kt")
            .let { KotlinAst.functionTail(it, "revealPlateThroughContentEdges") }
        assertTrue(
            "浮层渐隐离屏层须在横轴外放，渐变带覆盖外放段，行内阴影才不被裁且跟着淡出",
            fade.hasCode("size.height + cross") && fade.hasCode("size.height + cross * 2f"),
        )
        val dense = locateUnified("DenseTagComposition.kt").readCode()
        val topic = locateScreens("TopicClassificationScreen.kt").readCode()
        val main = SourceGuard.readFamily("MainActivity.kt")
        val portraitHost = locateAdaptive("PortraitSettingsL2Host.kt").readCode()

        assertTrue(
            "标签网格须 beyondViewport=0，禁止邻页预组",
            grid.hasCode("beyondViewportPageCount = DenseTagPagerBeyondViewportPageCount"),
        )
        assertTrue(
            "面板分页标签须 beyondViewport=0",
            panel.hasCode("beyondViewportPageCount = DenseTagPagerBeyondViewportPageCount"),
        )
        assertTrue(
            "UnifiedHorizontalPager 须暴露 beyondViewportPageCount",
            pager.hasCode("beyondViewportPageCount: Int = PagerDefaults.BeyondViewportPageCount"),
        )
        assertTrue(
            "TagChipWithMenu 仅长按组合菜单",
            grid.hasCode("if (shouldComposeTagChipMenu(isLongPressed))"),
        )
        assertTrue(
            "长按弹出菜单须高质量微震动",
            grid.hasCode("performUnifiedMenuOpenHaptic"),
        )
        assertFalse(
            "禁止密集网格常驻 UnifiedMenu(expanded = isLongPressed)",
            grid.hasCode("expanded = isLongPressed"),
        )
        assertTrue(
            "密集 Tag WhenActive 仍用 shouldCompose 门控",
            chrome.hasCode("shouldComposeInteractiveChromePressGlow("),
        )
        assertTrue(
            "出现揭示须统一 rememberInteractiveChromePressReveal",
            chrome.hasCode("rememberInteractiveChromePressReveal("),
        )
        assertTrue(
            "面板默认 Resident 常驻 PressGlow",
            chrome.hasCode("InteractiveChromePressGlowComposition.Resident"),
        )
        assertTrue(
            "Tag 须 WhenActive 组合策略",
            tag.hasCode("InteractiveChromePressGlowComposition.WhenActive"),
        )
        assertTrue(
            "选择标签网格禁止每枚 Tag 进场 AnimatedVisibility",
            !panel.let { KotlinAst.functionTail(it, "FollowTagSelectChipGrid") }
                .hasCode("UnifiedTagWithVisibilityAnimation"),
        )
        assertTrue("标签网格须 DenseTagItemHost", grid.hasCode("DenseTagItemHost"))
        assertTrue("面板标签须 DenseTagItemHost", panel.hasCode("DenseTagItemHost"))
        assertTrue(
            "DenseTagItemHost 始终 ElevateHost",
            dense.hasCode("UnifiedInteractiveChromeElevateHost { content() }"),
        )
        assertTrue(
            "关注主题竖屏进场须 DenseTagSubPageSlide，先组合再长出",
            portraitHost.hasCode("DenseTagSubPageSlide(") &&
                dense.hasCode("fun DenseTagSubPageSlide("),
        )
        val slideFn = dense.let { KotlinAst.functionTail(it, "DenseTagSubPageSlide") }
        assertFalse("进场禁止设置页空闲预热", slideFn.hasCode("prewarm"))
        assertFalse(
            "进场禁止滑入前再等帧",
            slideFn.hasCode("withFrameNanos"),
        )
        assertFalse("MainActivity 禁止预热关注主题页", main.hasCode("prewarm"))
        assertTrue(locateUnified("DenseTagComposition.kt").readText().contains("禁止设置页空闲预热"))
        assertFalse(
            "禁止空壳 EnterShell 换树",
            topic.hasCode("TopicClassificationEnterShell") ||
                topic.hasCode("rememberDenseTagEnterContentReady") ||
                topic.hasCode("enterContentReady"),
        )
        assertFalse(
            "禁止再等 AV 结束后才 heavyListReady 旧门控名",
            topic.hasCode("heavyListReady"),
        )
        assertFalse(
            "推迟正文组合的帧等待已删除，禁止回潮",
            dense.hasCode("fun rememberDenseTagDeferredReady"),
        )
        assertFalse(
            "选择标签面板禁止占位后在拉起途中再挂正文（面板会先升到占位高再收回）",
            tagSelection.hasCode("rememberDenseTagDeferredReady(") ||
                tagSelection.hasCode(".height(scrollableMaxHeight)"),
        )
        assertTrue(
            "已隐藏标签面板须 ClipEscapeHost 在 Scroll 外（防左右裁切形变）",
            hiddenPanel.hasCode("UnifiedInteractiveChromeClipEscapeHost"),
        )
        assertTrue(
            "已隐藏标签长按菜单须 shouldCompose + 微震动",
            run {
                val hidden = hiddenPanel
                hidden.hasCode("shouldComposeTagChipMenu") &&
                    hidden.hasCode("performUnifiedMenuOpenHaptic")
            },
        )
        assertTrue(
            "Panel 独立 Dialog 窗须同窗 UnifiedMenuOverlayLayer",
            panel.hasCode("drawAbovePanelHost = true") &&
                panel.hasCode("panelSheetHostActive = true"),
        )
        assertTrue(
            "面板开着时根级弹窗层让位，改由同一绘制层盖在面板窗口上",
            panel.hasCode("dialogOverlayState.panelSheetHostActive = true"),
        )
        assertFalse(panel.hasCode("PanelDialogFullWindowPositionProvider"))
        assertFalse(panel.hasCode("applyDialogBlurRadiusPx"))
        assertTrue(
            "面板开着时弹窗不另关 dim；面板按弹窗进度沉到已有模糊和暗色下面",
            panel.hasCode("abovePanelBackdropProgress") &&
                panel.hasCode("applyUnderBackdrop"),
        )
        assertFalse(panel.hasCode("dialogCovering"))
        val overlays = locateApp("LightSpotAppPortraitOverlays.kt").readCode()
        assertTrue(overlays.hasCode("UnifiedDialogAbovePanelWindow("))
        assertTrue(overlays.hasCode("rememberHdrGlowLayerHdr()"))
        val dialogOverlay = locateUnified("UnifiedDialogOverlay.kt").readCode()
        assertTrue(dialogOverlay.hasCode("fun UnifiedDialogAbovePanelWindow("))
        assertTrue(dialogOverlay.hasCode("applyUnifiedDialogAbovePanelEdgeToEdge("))
        val windowEffects = locateUnified("UnifiedDialogWindowEffects.kt").readCode()
        assertTrue(
            windowEffects.hasCode("setDecorFitsSystemWindows(this, false)") &&
                windowEffects.hasCode("statusBarColor = android.graphics.Color.TRANSPARENT") &&
                windowEffects.hasCode("LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS"),
        )
        assertTrue(dialogOverlay.hasCode("dimAmount = 0f"))
        assertTrue(dialogOverlay.hasCode("setWindowAnimations(0)"))
        assertTrue(dialogOverlay.hasCode("HdrGlowOverlayRoot("))
        assertTrue(dialogOverlay.hasCode("LocalHdrGlowOverlayCoordinator provides glowCoordinator"))
        assertTrue(
            dialogOverlay.hasCode("UnifiedDialogOverlayLayer(") &&
                dialogOverlay.hasCode("drawAbovePanelHost = true"),
        )
        assertTrue(
            "根级弹窗层须在面板 sheet 活跃时跳过",
            dialogOverlay.hasCode("panelSheetHostActive && !drawAbovePanelHost"),
        )
        assertTrue(
            "面板之上的弹窗不自绘遮罩，进度交给面板沉层",
            dialogOverlay.hasCode("abovePanelBackdropProgress") &&
                dialogOverlay.hasCode("if (!drawAbovePanelHost)"),
        )
        val menu = locateUnified("UnifiedMenu.kt").readCode()
        assertTrue(
            "根级 Menu 层须在 panelSheetHostActive 时跳过",
            menu.hasCode("panelSheetHostActive && !drawAbovePanelHost"),
        )
        assertTrue(
            "横屏分栏菜单仍按 menuSplitPaneSide 定位，绘制走根级层",
            menu.hasCode("menuSplitPaneSide"),
        )
        assertFalse(
            "根级 Menu 层不得再按分栏跳过",
            menu.hasCode("drawAboveSplitPaneHost") ||
                menu.hasCode("drawAboveSplitPaneRow"),
        )
        assertFalse(
            "禁止转场期 ProvideDenseTagMotionActive",
            topic.hasCode("ProvideDenseTagMotionActive") ||
                panel.hasCode("ProvideDenseTagMotionActive") ||
                grid.hasCode("ProvideDenseTagMotionActive") ||
                dense.hasCode("ProvideDenseTagMotionActive"),
        )
        assertFalse(
            "禁止 LocalDenseTagMotionActive",
            dense.hasCode("LocalDenseTagMotionActive") ||
                tag.hasCode("LocalDenseTagMotionActive"),
        )
        assertFalse(
            "禁止转场期把标签打成 displayOnly",
            tag.hasCode("denseTagShouldRenderDisplayOnly") ||
                dense.hasCode("denseTagShouldRenderDisplayOnly"),
        )
        assertTrue(
            "可交互 Tag 可见层 OuterTransform 须 enabled = true",
            tag.hasCode("unifiedInteractiveChromeOuterTransform(pressState, enabled = true"),
        )
    }

    @Test
    fun sourceLock_noTintOnlyOrTransformStripInDenseTagFix() {
        val dense = locateUnified("DenseTagComposition.kt").readCode()
        assertFalse(dense.hasCode("LocalInteractiveChromeLiveBlurSuppressed"))
        assertFalse(dense.hasCode("shouldSuppressInteractiveChromeLiveBlur"))
        val denseRaw = locateUnified("DenseTagComposition.kt").readText()
        assertTrue(denseRaw.contains("Haze"))
        assertTrue(denseRaw.contains("OuterTransform"))
        assertTrue(dense.hasCode("DenseTagSubPageSlide"))
        assertTrue("标签密集子页走统一整页层生命周期", dense.hasCode("FluxGrowPage("))
        val growPage = KotlinAst.functionTail(locateUnified("FluxPaneMotion.kt").readCode(), "FluxGrowPage")
        assertTrue("转屏重挂跳过进场须直接在位", growPage.hasCode("snapTo(1f)"))
    }

    private fun locateUnified(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")

    private fun locateAdaptive(fileName: String): File =
        SourceGuard.locate("ui/adaptive/$fileName")

    private fun locateApp(fileName: String): File =
        SourceGuard.locate(fileName)

    private fun locateScreens(fileName: String): File =
        SourceGuard.locate("ui/screens/$fileName")

    private fun locateComponents(fileName: String): File =
        SourceGuard.locate("ui/components/$fileName")
}
