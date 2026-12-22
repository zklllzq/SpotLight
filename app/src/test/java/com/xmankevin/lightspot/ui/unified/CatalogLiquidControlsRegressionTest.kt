package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.AnimateInteractiveChromeDeform
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedSwitchToggleHaptic
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.SolutionCMaterialBackdrop
import com.xmankevin.lightspot.ui.unified.glass.catalogBottomIslandUniformRim
import com.xmankevin.lightspot.ui.unified.glass.catalogBottomIslandVisualScale
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidSliderThumb
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidToggleThumb
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidTrackIdleColor
import com.xmankevin.lightspot.ui.unified.glass.liquidGlassBackdropEffect
import com.xmankevin.lightspot.ui.unified.glass.rememberCatalogScaledBackdrop
import com.xmankevin.lightspot.ui.unified.glass.resolveLiquidGlassBackdrop
/**
 * 3b 源码锁：方案 C 开关/滑条走 catalog 配方；按钮只换玻璃、按压仍统一 chrome。
 */
class CatalogLiquidControlsRegressionTest {

    @Test
    fun sourceLock_switchCUsesCardColorAndScaledTrack() {
        val text = locate("UnifiedSwitch.kt").readCode()
        assertTrue(text.hasCode("LiquidGlassDispatch.resolveMode"))
        assertTrue(text.hasCode("catalogLiquidToggleThumb(thumbBackdrop"))
        assertTrue(text.hasCode("rememberLayerBackdrop()"))
        assertTrue(text.hasCode("rememberCatalogScaledBackdrop"))
        assertTrue(text.hasCode("restScaleX = 2f / 3f"))
        assertTrue(text.hasCode("pressedScaleX = 0.75f"))
        assertTrue(text.hasCode("restScaleY = 0f"))
        assertTrue(text.hasCode("pressedScaleY = 0.75f"))
        assertTrue(text.hasCode("rememberCombinedBackdrop"))
        assertTrue(text.hasCode("SolutionCMaterialBackdrop"))
        assertTrue(text.hasCode("LocalCardPanelBackground"))
        assertFalse(text.hasCode("LocalPageContentBackdrop"))
        assertFalse(text.hasCode("resolveLiquidGlassBackdrop"))
        assertTrue(text.hasCode("snapshotFlow { fraction }"))
        assertTrue(text.hasCode("snapshotFlow { checked }"))
        val dragStopped = text.substringAfter("onDragStopped = {").substringBefore("onDrag = {")
        assertFalse(
            "松手须让 press 撑过弹簧位移，禁止 onDragStopped 里 animateToValue",
            dragStopped.hasCode("animateToValue"),
        )
        assertTrue(text.hasCode("colorScheme.primary"))
        assertTrue(text.hasCode("performUnifiedSwitchToggleHaptic"))
        assertTrue(text.hasCode("animateFloatAsState"))
        assertTrue(text.hasCode("UnifiedSwitchSlotWidth"))
        assertTrue(text.hasCode("Alignment.CenterEnd"))
        assertTrue(text.hasCode("UnifiedContentFadeDurationMs"))
        assertTrue(text.hasCode("liquidToggleTreatAsDrag"))
        assertTrue(text.hasCode("LocalViewConfiguration.current.touchSlop"))
        assertTrue(text.hasCode("dragTravel.getDistance()"))
        assertFalse("点击抖动不得因 1px 横移就当成拖动", text.hasCode("dragAmount.x != 0f"))
        assertFalse("B↔C 换皮不得 Crossfade 改布局尺寸", text.hasCode("Crossfade"))
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        assertTrue(chrome.hasCode("fun performUnifiedSwitchToggleHaptic"))
        assertTrue(chrome.hasCode("PRIMITIVE_TICK"))
        assertFalse("禁抄 Catalog iOS 绿", text.hasCode("0xFF34C759") || text.hasCode("0xFF30D158"))
        assertFalse("方案 C 不得走霜化 liquidGlassBackdropEffect", text.hasCode("liquidGlassBackdropEffect"))
    }

    @Test
    fun sourceLock_sliderCUsesTrackOnlyScaledBackdropKeepsSnapAndPrimary() {
        val text = locate("UnifiedSlider.kt").readCode()
        assertTrue(text.hasCode("LiquidGlassDispatch.resolveMode"))
        assertTrue(text.hasCode("catalogLiquidSliderThumb"))
        assertTrue(text.hasCode("catalogLiquidTrackIdleColor"))
        assertFalse(
            "禁止改轨道 drawBackdrop（layerBackdrop 自采样会闪退）",
            text.hasCode("catalogLiquidSliderInactiveRail"),
        )
        assertFalse(
            "禁止滑条 thumb 自定义 scrim 色",
            text.hasCode("catalogLiquidSliderThumbRestScrimColor") ||
                text.hasCode("thumbRestScrim"),
        )
        assertTrue(text.hasCode("LiquidSliderHorizontalGutter"))
        assertTrue(text.hasCode("gutterPx + innerTrackWidthPx * animation.progress"))
        assertTrue(text.hasCode("rememberCatalogScaledBackdrop"))
        assertTrue(text.hasCode("scaledTrack"))
        assertFalse(
            "滑条只采自己轨道，禁止 Combined 页/卡源",
            text.hasCode("rememberCombinedBackdrop") ||
                text.hasCode("resolveLiquidGlassBackdrop"),
        )
        assertFalse(
            "禁止滑条直采页 LayerBackdrop",
            text.hasCode("LocalPageContentBackdrop"),
        )
        assertTrue(text.hasCode("applyMagneticSnapToSliderSteps"))
        assertTrue(text.hasCode("liquidSliderValueFromFingerX"))
        assertTrue(text.hasCode("snapToValue("))
        assertTrue(text.hasCode("animateExternalValueTo"))
        assertTrue(text.hasCode("LiquidSliderExternalFollowSpec"))
        assertTrue(text.hasCode("rememberUpdatedState(value)"))
        assertTrue(text.hasCode("liquidSliderShouldFollowExternalValue"))
        val follow = text.substringAfter("liquidSliderShouldFollowExternalValue(isDrag, animation.value, v)")
            .substringBefore("rememberCatalogScaledBackdrop")
        assertTrue(follow.hasCode("liquidSliderShouldAnimateExternalJump"))
        assertTrue(follow.hasCode("animateExternalValueTo"))
        assertTrue(
            "大跳须平滑跟到记忆/起点，禁止一律 snapToValue",
            follow.hasCode("animateExternalValueTo(v, LiquidSliderExternalFollowSpec)"),
        )
        assertTrue(
            "播放 tick 小步可贴上，避免取消大跳动画",
            follow.hasCode("snapToValue(v)"),
        )
        assertTrue(text.hasCode("scaleX = animation.progress"))
        assertTrue(text.hasCode("withFrameNanos"))
        assertTrue(text.hasCode("colorScheme.primary"))
        assertFalse("禁抄 Catalog 滑条蓝", text.hasCode("0xFF0088FF") || text.hasCode("0xFF0091FF"))
        val glass = locate("CatalogLiquidGlass.kt").readCode()
        assertFalse(glass.hasCode("catalogLiquidSliderInactiveRail"))
        assertFalse(glass.hasCode("catalogLiquidSliderThumbRestScrimColor"))
        assertTrue(
            "滑条 thumb 静止须 Catalog 白面",
            glass.let { KotlinAst.functionTail(it, "catalogLiquidSliderThumb") }
                .hasCode("Color.White.copy(alpha = 1f - progress)"),
        )
    }

    @Test
    fun sourceLock_buttonsKeepUnifiedChromeAndForbidInteractiveHighlight() {
        val text = SourceGuard.readFamily("ui/unified/UnifiedButton.kt")
        assertTrue(text.hasCode("UnifiedInteractiveChromeHost"))
        assertTrue(text.hasCode("AnimateInteractiveChromeDeform"))
        assertTrue(text.hasCode("LiquidGlassSolutionCStyle.LiquidButton"))
        assertFalse(text.hasCode("InteractiveHighlight"))
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        assertTrue(chrome.hasCode("fun Modifier.unifiedInteractiveChromeOuterTransform"))
    }

    @Test
    fun sourceLock_catalogRecipesUseDrawBackdropHighlightInnerShadow() {
        val glass = locate("CatalogLiquidGlass.kt").readCode()
        assertTrue(glass.hasCode("fun Modifier.drawBackdrop") || glass.hasCode("drawBackdrop("))
        assertTrue(glass.hasCode("Highlight.Ambient"))
        assertTrue(glass.hasCode("InnerShadow"))
        assertTrue(glass.hasCode("pressProgress"))
        assertTrue(glass.hasCode("fun Modifier.catalogLiquidBottomTabsHiddenLayer"))
        assertFalse(glass.hasCode("rememberPressRevealedBackdrop"))
        assertFalse(glass.hasCode("exportedBackdrop = exportedBackdrop"))
        val islandRecipe = glass.substringAfter("fun Modifier.catalogLiquidBottomIsland")
        assertTrue(
            "岛须抄 Catalog LiquidBottomTabs：layerBlock 用 catalogBottomIslandVisualScale（78/56 + 速度形变）",
            islandRecipe.hasCode("catalogBottomIslandVisualScale(animation)") &&
                islandRecipe.hasCode("scaleX = visual.scaleX"),
        )
        assertTrue(
            "岛禁止 Kyant Highlight stroke；匀宽描边见 catalogBottomIslandUniformRim",
            islandRecipe.hasCode("highlight = { null }") &&
                islandRecipe.hasCode("catalogBottomIslandUniformRim"),
        )
        // 完整 InteractiveHighlight 类不迁入按钮路径；外条绘制见 CatalogLiquidBottomBarInteractiveHighlight
        assertFalse(glass.hasCode("class InteractiveHighlight"))
    }

    @Test
    fun liquidToggleTreatsSubSlopTravelAsTap() {
        assertFalse(liquidToggleTreatAsDrag(travelPx = 0f, touchSlopPx = 8f))
        assertFalse(liquidToggleTreatAsDrag(travelPx = 8f, touchSlopPx = 8f))
        assertTrue(liquidToggleTreatAsDrag(travelPx = 8.1f, touchSlopPx = 8f))
    }

    @Test
    fun sourceLock_dampedDragPortedWithoutInteractiveHighlightClassFile() {
        val drag = locate("DampedDragAnimation.kt")
        assertTrue(drag.isFile)
        val text = drag.readCode()
        assertTrue(drag.readText().contains("Apache"))
        assertTrue("snapToValue 须同步写 liveValue，禁止只靠协程晚一帧", text.hasCode("liveValue.floatValue = target"))
        assertTrue(text.hasCode("fun animateExternalValueTo"))
        assertFalse(
            "禁止迁入通用 InteractiveHighlight.kt（按钮禁）；外条用 CatalogLiquidBottomBarInteractiveHighlight",
            File(drag.parentFile, "InteractiveHighlight.kt").isFile,
        )
        assertTrue(
            "方案 C 底栏外条须有 Catalog 滑块光晕绘制",
            SourceGuard.locate("ui/unified/chrome/CatalogLiquidBottomBarInteractiveHighlight.kt").isFile,
        )
    }

    private fun locate(fileName: String): File =
        SourceGuard.locate(
            if (fileName.contains("/")) fileName else if (fileName == "MainActivity.kt") fileName else "ui/unified/$fileName",
        )

}
