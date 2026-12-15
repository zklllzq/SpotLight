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
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.min
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

import com.xmankevin.lightspot.ui.unified.chrome.BottomBarEdgeLightingIslandPunch
import com.xmankevin.lightspot.ui.unified.chrome.BottomCapsuleBarChromePolicy
import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.LocalBottomBarEdgeLightingIslandPunch
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedBottomCapsuleIslandChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedBottomToolbarPanelChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.bottomBarEdgeLightingIslandPunchRect
import com.xmankevin.lightspot.ui.unified.chrome.catalogLiquidBottomBarHighlightBarClampedHalfH
import com.xmankevin.lightspot.ui.unified.chrome.catalogLiquidBottomBarHighlightCornerRadiusPx
import com.xmankevin.lightspot.ui.unified.chrome.catalogLiquidBottomBarHighlightHalfExtents
import com.xmankevin.lightspot.ui.unified.chrome.catalogLiquidBottomBarInteractiveHighlight
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedInteractiveChromePreviewHaptic
import com.xmankevin.lightspot.ui.unified.chrome.resolveBottomCapsuleBarChromePolicy
import com.xmankevin.lightspot.ui.unified.chrome.shouldUseHdrWindowPressGlow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeOuterTransform
import com.xmankevin.lightspot.ui.unified.glass.CatalogBottomIslandIdleHighlightAlpha
import com.xmankevin.lightspot.ui.unified.glass.CatalogBottomIslandPressedScale
import com.xmankevin.lightspot.ui.unified.glass.CatalogBottomIslandRimAgsl
import com.xmankevin.lightspot.ui.unified.glass.CatalogBottomIslandRimColorAlpha
import com.xmankevin.lightspot.ui.unified.glass.CatalogBottomIslandRimWidth
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.catalogBottomIslandUniformRim
import com.xmankevin.lightspot.ui.unified.glass.catalogBottomIslandVisualScale
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidBottomIsland
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidBottomTabsHiddenLayer
import com.xmankevin.lightspot.ui.unified.chrome.resolveSpec
/**
 * P1 源码锁：底栏岛兄弟采样 + CombinedBackdrop + 外条禁整板 OuterTransform。
 */
class BottomCapsuleIslandSamplingRegressionTest {

    @Test
    fun sourceLock_solutionCIslandUsesRememberCombinedBackdrop_notHazeLayer() {
        val island = locateSource("UnifiedBottomCapsuleIsland.kt")
        val text = island.readCode()
        assertTrue(
            "方案 C 岛必须 import/调用 rememberCombinedBackdrop（app/ 源，禁只锁 visual-preview/refs）",
            text.hasCode("import com.kyant.backdrop.backdrops.rememberCombinedBackdrop") &&
                text.hasCode("rememberCombinedBackdrop("),
        )
        assertTrue(
            "隐藏染色行须 layerBackdrop",
            text.hasCode("layerBackdrop("),
        )
        assertFalse(
            "岛文件禁止 HazeEnhancedFrostedLayer（C 不得用 Haze 冒充）",
            text.hasCode("HazeEnhancedFrostedLayer("),
        )
        val hiddenStart = text.indexOf("layerBackdrop(")
        val combinedStart = text.indexOf("rememberCombinedBackdrop(")
        assertTrue("须同时有隐藏层与 CombinedBackdrop", hiddenStart >= 0 && combinedStart >= 0)
        assertTrue(
            "岛须抄 Catalog Combined(页面, tabsBackdrop)；隐藏行 drawBackdrop 录进 tabsBackdrop；岛 layerBlock 缩放",
            text.hasCode("pageBackdrop ?: tabsBackdrop") &&
                text.hasCode("tabsBackdrop") &&
                text.hasCode("catalogLiquidBottomTabsHiddenLayer(") &&
                text.hasCode("catalogLiquidBottomIsland(") &&
                !text.hasCode("rememberPressRevealedBackdrop(") &&
                !text.hasCode("islandScale") &&
                !text.hasCode("barBackdrop"),
        )
        val catalogBranch = KotlinAst.parse(island)
            .collectDescendantsOfType<KtIfExpression>()
            .singleOrNull { it.condition?.text == "useCatalogIsland" }
            ?.then
            ?.text
            .orEmpty()
        assertTrue(
            "方案 C 持久岛须套 ChromeHost 统一光晕（HDR 开时走窗口 overlay）",
            text.hasCode("if (useCatalogIsland)") &&
                catalogBranch
                    .let { catalogHost ->
                        catalogHost.hasCode("UnifiedInteractiveChromeHost") &&
                            catalogHost.hasCode("touchModifier") &&
                            catalogHost.hasCode("fillMaxSize")
                    } &&
                text.hasCode("pressGlow = true"),
        )
        assertTrue(
            "底栏岛禁止 confineGlowToHostShape=true（那会关掉 HDR 窗口光晕，只剩 SDR 裁切层）",
            text.hasCode("confineGlowToHostShape = false") &&
                !text.hasCode("confineGlowToHostShape = true"),
        )
        val islandTuning = tuningPresetInitializer("UnifiedBottomCapsuleIslandChromeTuning")
        assertTrue(
            "岛默认 tuning 须开统一光晕且不裁进 shape，才能走 shouldUseHdrWindowPressGlow",
            islandTuning.hasCode("pressGlow = true") &&
                islandTuning.hasCode("confineGlowToHostShape = false"),
        )
    }

    @Test
    fun islandTuning_usesUnifiedHdrWindowGlow_notConfinedSdrClip() {
        val spec = UnifiedInteractiveChromeProfile.CapsuleButton.resolveSpec(
            UnifiedBottomCapsuleIslandChromeTuning,
        )
        assertTrue(spec.pressGlow)
        assertFalse(
            "底栏岛须走统一 HDR 窗口光晕，禁止 confineGlowToHostShape 降成 SDR 裁切层",
            spec.confineGlowToHostShape,
        )
        assertFalse(
            "底栏岛禁止统一缘光（用户只要按压光晕，不要滑块上下描边）",
            spec.edgeLighting,
        )
        assertTrue(
            shouldUseHdrWindowPressGlow(
                confineGlowToHostShape = spec.confineGlowToHostShape,
                overlayCoordinatorPresent = true,
                hdrDisplayEnabled = true,
                deviceHdrCapable = true,
                sdkInt = 34,
            ),
        )
    }

    @Test
    fun snappedSlotIndex_roundsToNearestAndClamps() {
        assertEquals(
            1,
            bottomCapsuleIslandSnappedSlotIndex(
                translationPx = 90f,
                insetPx = 10f,
                slotWidthPx = 80f,
                slotCount = 3,
            ),
        )
        assertEquals(
            0,
            bottomCapsuleIslandSnappedSlotIndex(
                translationPx = -40f,
                insetPx = 10f,
                slotWidthPx = 80f,
                slotCount = 3,
            ),
        )
        assertEquals(
            2,
            bottomCapsuleIslandSnappedSlotIndex(
                translationPx = 400f,
                insetPx = 10f,
                slotWidthPx = 80f,
                slotCount = 3,
            ),
        )
    }

    @Test
    fun sourceLock_islandDragSnapsWithUnifiedPreviewHaptic() {
        val text = locateSource("UnifiedBottomCapsuleIsland.kt").readCode()
        assertTrue(
            "拖岛对准槽位须走统一预选 haptic",
            text.hasCode("performUnifiedInteractiveChromePreviewHaptic"),
        )
        assertTrue(
            "须有 Catalog DampedDragAnimation 拖岛，且拖动 snapToValue 跟手",
            text.hasCode("DampedDragAnimation") &&
                text.hasCode("snapToValue("),
        )
        assertTrue(
            "方案 C 岛须走 Catalog LiquidBottomTabs 岛配方",
            text.hasCode("catalogLiquidBottomIsland"),
        )
        assertFalse(
            "方案 C 岛禁止 enableLens = false 霜化",
            text.hasCode("enableLens = false"),
        )
        assertTrue(
            "松手须 Catalog spring(1, 1000) 吸附，禁止立刻把 dragIndex 赋成整数槽",
            text.hasCode("CatalogBottomIslandSettleSpring") &&
                text.hasCode("dampingRatio = 1f") &&
                text.hasCode("stiffness = 1000f") &&
                text.hasCode("Animatable(") &&
                !text.hasCode("dragIndex = snapped.toFloat()"),
        )
        assertTrue(
            "点击非选中 TAB 须弹簧滑过去，禁止 LaunchedEffect 里瞬间赋值 dragIndex",
            text.hasCode("LaunchedEffect(selectedIndex)") &&
                text.hasCode("animation.animateToValue(target.toFloat())") &&
                !text.hasCode("dragIndex = lastSnapIndex.toFloat()"),
        )
        assertTrue(
            "限位内 1:1 跟手；越界才 overscroll 位移 + sampleDragDelta 形变",
            text.hasCode("catalogBottomIslandOverscrollTranslationPx(") &&
                text.hasCode("sampleDragDelta(") &&
                text.hasCode("clampToUnit = false"),
        )
        val gesture = locateSource("BottomCapsuleIslandDragGesture.kt").readCode()
        assertTrue(
            "限位内跟手须用窗口坐标 + bottomCapsuleIslandFollowFinger，禁止岛局部 positionChange 累加",
            text.hasCode("bottomCapsuleIslandFollowFingerPointer(") &&
                gesture.hasCode("bottomCapsuleIslandFollowFinger(") &&
                gesture.hasCode("localToWindowByCoordinateChain(") &&
                gesture.hasCode("inspectDragGestures(") &&
                !text.hasCode("touchModifier = animation.modifier") &&
                !gesture.hasCode("positionChange()"),
        )
        assertTrue(
            "光晕须用岛内绝对触点，禁止窗口 delta 叠到 touchNormalized",
            text.hasCode("bottomCapsuleIslandGlowNormalized(") &&
                gesture.hasCode("onFollow(follow, fingerDeltaX, change.position)") &&
                !text.hasCode("current.x + fingerDeltaX / size.width"),
        )
    }

    @Test
    fun glowNormalized_usesIslandLocalFinger_notWindowDelta() {
        val size = androidx.compose.ui.unit.IntSize(80, 56)
        val grab = bottomCapsuleIslandGlowNormalized(
            localPosition = androidx.compose.ui.geometry.Offset(20f, 28f),
            contentSize = size,
        )
        assertEquals(0.25f, grab.x, 0.001f)
        assertEquals(0.5f, grab.y, 0.001f)
        val sameLocalAfterIslandMoved = bottomCapsuleIslandGlowNormalized(
            localPosition = androidx.compose.ui.geometry.Offset(20f, 28f),
            contentSize = size,
        )
        assertEquals(
            "岛 1:1 跟手后局部触点不变，光晕应仍落在抓取点",
            grab.x,
            sameLocalAfterIslandMoved.x,
            0.001f,
        )
        val pastEdge = bottomCapsuleIslandGlowNormalized(
            localPosition = androidx.compose.ui.geometry.Offset(200f, 28f),
            contentSize = size,
        )
        assertEquals(1.35f, pastEdge.x, 0.001f)
    }

    @Test
    fun tabSelectionAmount_followsSliderLeavingTheSelectedSlot() {
        assertEquals(1f, bottomTabSelectionAmount(0f, 0), 0.001f)
        assertEquals(0.4f, bottomTabSelectionAmount(0.6f, 0), 0.001f)
        assertEquals(0f, bottomTabSelectionAmount(1f, 0), 0.001f)
        assertEquals(0.6f, bottomTabSelectionAmount(0.6f, 1), 0.001f)
    }

    @Test
    fun tabSelection_withoutCatalogIsland_followsSelectedSlot() {
        val noIslandBranch = KotlinAst.parse(locateSource("UnifiedBottomToolbar.kt"))
            .collectDescendantsOfType<KtIfExpression>()
            .singleOrNull { it.condition?.text == "!showCatalogIsland" }
            ?.then
            ?.text
            .orEmpty()
        assertTrue(
            "没有选中岛时没人写滑块位置，底栏须自己把 dragIndex 同步到选中槽位，否则 TAB 选中色停在初始那一格",
            noIslandBranch.hasCode("plate.dragIndex = selectedSlotIndex.toFloat()"),
        )
    }

    @Test
    fun followFinger_isOneToOneInsideLimits_preservesGrabOffset_recordsOverscrollPastEdges() {
        val inside = bottomCapsuleIslandFollowFinger(
            startDragIndex = 1f,
            startFingerX = 100f,
            fingerX = 180f,
            slotWidthPx = 80f,
            maxIndex = 2f,
        )
        assertEquals(2f, inside.dragIndex, 0.001f)
        assertEquals(0f, inside.overscrollPx, 0.001f)

        val grab = bottomCapsuleIslandFollowFinger(
            startDragIndex = 0.5f,
            startFingerX = 50f,
            fingerX = 130f,
            slotWidthPx = 80f,
            maxIndex = 3f,
        )
        assertEquals(1.5f, grab.dragIndex, 0.001f)
        assertEquals(0f, grab.overscrollPx, 0.001f)

        val pastEnd = bottomCapsuleIslandFollowFinger(
            startDragIndex = 2f,
            startFingerX = 200f,
            fingerX = 240f,
            slotWidthPx = 80f,
            maxIndex = 2f,
        )
        assertEquals(2f, pastEnd.dragIndex, 0.001f)
        assertEquals(40f, pastEnd.overscrollPx, 0.001f)

        val pastStart = bottomCapsuleIslandFollowFinger(
            startDragIndex = 0f,
            startFingerX = 40f,
            fingerX = 0f,
            slotWidthPx = 80f,
            maxIndex = 2f,
        )
        assertEquals(0f, pastStart.dragIndex, 0.001f)
        assertEquals(-40f, pastStart.overscrollPx, 0.001f)
    }

    @Test
    fun overscrollTranslation_isZeroInsideRange_easesOutPastLimit() {
        assertEquals(
            0f,
            catalogBottomIslandOverscrollTranslationPx(
                overscrollPx = 0f,
                rangePx = 80f,
                maxTranslationPx = 8f,
            ),
            0.01f,
        )
        val half = catalogBottomIslandOverscrollTranslationPx(
            overscrollPx = 40f,
            rangePx = 80f,
            maxTranslationPx = 8f,
        )
        val full = catalogBottomIslandOverscrollTranslationPx(
            overscrollPx = 80f,
            rangePx = 80f,
            maxTranslationPx = 8f,
        )
        assertTrue("EaseOut(0.5) 应大于线性 4px、小于满幅 8px", half > 4f && half < 8f)
        assertEquals(8f, full, 0.01f)
        assertEquals(
            -full,
            catalogBottomIslandOverscrollTranslationPx(
                overscrollPx = -80f,
                rangePx = 80f,
                maxTranslationPx = 8f,
            ),
            0.01f,
        )
    }

    @Test
    fun sourceLock_outerBarSuppressesPanelOuterTransform() {
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val toolbar = locateSource("UnifiedBottomToolbar.kt")
        val tuningBlock = tuningPresetInitializer("UnifiedBottomToolbarPanelChromeTuning")
        assertFalse(
            "Main 整条底栏须保留光晕/按压形变；默认 tuning 禁止 suppressPressTransform",
            tuningBlock.hasCode("suppressPressTransform = true"),
        )
        assertFalse(
            "外条壳不得对 PanelHost 再开整板弹簧（形变走 PanelHost 自己的 OuterTransform）",
            toolbar.readCode().hasCode("unifiedInteractiveChromeOuterTransform("),
        )
        assertTrue(
            "B→C 热区换算须同时检查 root.isAttached 并吞掉 localPositionOf NPE",
            chrome.hasCode("fun LayoutCoordinates.localPositionOfOrNull") &&
                chrome.hasCode("fun LayoutCoordinates.toRectInRootOrNull"),
        )
        val policy = locateSource("BottomCapsuleBarChromePolicy.kt").readCode()
        val toolbarText = toolbar.readCode()
        assertTrue(
            "有/无选中态条形背板共用 FrostedBarBackgroundLayer + BottomBar；Catalog 滑块仅方案 C 持久选中岛",
            toolbarText.hasCode("FrostedBarBackgroundLayer(") &&
                toolbarText.hasCode("LiquidGlassSolutionCStyle.BottomBar") &&
                toolbarText.hasCode("resolveBottomCapsuleBarChromePolicy(") &&
                toolbarText.hasCode("showCatalogIsland") &&
                !toolbarText.hasCode("catalogLiquidBottomBarContainer"),
        )
        assertTrue(
            "出岛闸门须收在底栏策略：仅 SolutionC + Persistent + 隐藏染色行",
            policy.hasCode("liquidMode == LiquidGlassRenderMode.SolutionC") &&
                policy.hasCode("islandMode == BottomCapsuleIslandMode.Persistent") &&
                policy.hasCode("hasHiddenTint"),
        )
        assertTrue(
            "编辑栏 PressOnly 不得出岛",
            locateSource("UnifiedBottomCapsuleIsland.kt").readCode()
                .hasCode("BottomCapsuleIslandMode.PressOnly -> false"),
        )
        assertFalse(
            "条形背板禁止再关 PanelHost 缘光来迁就 Catalog 外条",
            toolbar.readCode().hasCode("edgeLighting = false") ||
                toolbar.readCode().hasCode("edgeLighting = keepPanelEdgeLighting"),
        )
        assertTrue(
            "有选中岛也须保留外条缘光，与无选中底栏背板一致",
            policy.hasCode("keepPanelEdgeLighting = true") &&
                !policy.hasCode("keepPanelEdgeLighting = !showCatalogIsland"),
        )
        val tabRowSrc = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/BottomToolbarTabRow.kt")
            .takeIf { it.isFile }
            ?: File("../app/src/main/java/com/xmankevin/lightspot/ui/business/BottomToolbarTabRow.kt")
        assertTrue(
            "选中 TAB 色须与编辑栏「全选」同用 adaptiveTabSelectedColor",
            locateSource("UnifiedBottomCapsuleIsland.kt").readCode()
                .hasCode("adaptiveTabSelectedColor()") &&
                tabRowSrc.readCode().hasCode("adaptiveTabSelectedColor()"),
        )
        assertFalse(
            "Catalog 禁止 exportedBackdrop 把可见底板再喂给岛 Combined（那会在按下岛里画出底板虚边）",
            toolbar.readCode().hasCode("exportedBackdrop = exportedBarBackdrop") ||
                toolbar.readCode().hasCode("rememberLayerBackdrop()"),
        )
        val island = locateSource("UnifiedBottomCapsuleIsland.kt").readCode()
        assertTrue(
            "隐藏槽位须 layerBackdrop；岛 Combined 只采页面+隐藏行",
            island.hasCode("layerBackdrop(tabsBackdrop)") &&
                island.hasCode("rememberCombinedBackdrop("),
        )
        assertTrue(
            "有岛时外条缘光须画在 content 下，避免按下 78/56 透过滑块看到 64dp 背板虚边",
            chrome.hasCode("overlaysBehindContent") &&
                toolbarText.hasCode("overlaysBehindContent = suppressPanelPressChrome"),
        )
        assertTrue(
            "Catalog 岛禁止再叠统一缘光（会在滑块上下画出描边，用户未要求）",
            island.hasCode("edgeLighting = false") &&
                !island.hasCode("edgeLighting = true") &&
                !island.hasCode("edgeLighting = !useCatalogIsland"),
        )
        assertFalse(
            "按下岛不得关外条缘光",
            toolbarText.hasCode("edgeLighting = pressScaleProgress"),
        )
        val overlay = locateSource("UnifiedButtonEdgeLightingOverlay.kt").readCode()
        assertTrue(
            "有选中岛时（含静止）须挖掉外条岛占位顶/底缘光，禁止透进滑块成岛内上下光",
            overlay.hasCode("BlendMode.DstOut") &&
                overlay.hasCode("LocalBottomBarEdgeLightingIslandPunch") &&
                overlay.hasCode("bottomBarEdgeLightingIslandPunchRect") &&
                !overlay.hasCode("pressProgress > 0.001f") &&
                !overlay.hasCode("punch.pressProgress <= 0.001f"),
        )
        assertTrue(
            "挖孔高度须跟岛 footprint（punch.heightPx×scaleY）；禁止整列挖满 / 另挖上下亮缝取巧",
            overlay.hasCode("punch.heightPx * punch.scaleY") &&
                !overlay.hasCode("canvasSize.height + 1f") &&
                !overlay.hasCode("gutterTop") &&
                !overlay.hasCode("gutterBottom"),
        )
        assertTrue(
            "岛须上报缘光挖孔占地，且视觉缩放与 Catalog layerBlock 同源",
            island.hasCode("onEdgeLightingPunch") &&
                island.hasCode("catalogBottomIslandVisualScale(") &&
                locateSource("CatalogLiquidGlass.kt").readCode()
                    .hasCode("catalogBottomIslandVisualScale(animation)"),
        )
        val catalogGlass = locateSource("CatalogLiquidGlass.kt").readCode()
        val islandRecipe = catalogGlass.substringAfter("fun Modifier.catalogLiquidBottomIsland")
        assertTrue(
            "岛须 SDF 匀宽描边（CatalogBottomIslandRimAgsl）；禁止 Kyant Highlight / Path 差集横边显粗",
            catalogGlass.hasCode("CatalogBottomIslandRimAgsl") &&
                catalogGlass.hasCode("catalogBottomIslandUniformRim") &&
                catalogGlass.hasText("rimWidth") &&
                catalogGlass.hasText("aaPx") &&
                islandRecipe.hasCode("catalogBottomIslandUniformRim") &&
                islandRecipe.hasCode("highlight = { null }") &&
                !islandRecipe.hasCode("Highlight.Default") &&
                !islandRecipe.hasCode("Highlight.Plain") &&
                !catalogGlass.hasCode("PathOperation.Difference"),
        )
        assertTrue(
            "匀宽描边静止也可见",
            islandRecipe.hasCode("CatalogBottomIslandIdleHighlightAlpha") &&
                catalogGlass.hasCode("CatalogBottomIslandRimWidth"),
        )
        assertFalse(
            "禁止关外条缘光 / 岛高贴满 / HDR rim / idle lens 取巧",
            toolbarText.hasCode("edgeLighting = false") ||
                catalogGlass.hasCode("CatalogBottomIslandHdrRimBand") ||
                catalogGlass.hasCode("CatalogBottomIslandIdleLensFactor") ||
                catalogGlass.hasCode("showSdrRimHighlight") ||
                catalogGlass.hasCode("BottomCapsuleIslandHdrRimGlow"),
        )
        assertTrue(
            "Catalog 岛高保持 56.dp，禁止贴满 64.dp 外条消亮缝",
            locateSource("UnifiedBottomCapsuleIsland.kt").readCode()
                .hasCode("val BottomCapsuleIslandHeight = 56.dp") &&
                !locateSource("UnifiedBottomCapsuleIsland.kt").readCode()
                    .hasCode("BottomCapsuleIslandHeight = BottomToolbarCapsuleContentHeight"),
        )
        assertTrue(
            "有选中岛也须 keepPanelEdgeLighting = true",
            policy.hasCode("keepPanelEdgeLighting = true"),
        )
        assertFalse(
            "本笔已回退岛 HDR 周缘；禁止再挂 BottomCapsuleIslandHdrRimGlow / rimBand",
            locateSource("UnifiedBottomCapsuleIsland.kt").readCode()
                .hasCode("BottomCapsuleIslandHdrRimGlow") ||
                SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/BottomCapsuleIslandHdrRimGlow.kt").isFile ||
                SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/BottomCapsuleIslandHdrRimGlow.kt").isFile,
        )
        val frag = listOf(
            SourceGuard.repoFile("app/src/main/assets/shaders/fs_hdr_glow.frag"),
            SourceGuard.repoFile("app/src/main/assets/shaders/fs_hdr_glow.frag"),
            File("../app/src/main/assets/shaders/fs_hdr_glow.frag"),
        ).firstOrNull { it.isFile }?.readCode()
            ?: error("找不到 fs_hdr_glow.frag（cwd=${File(".").canonicalPath}）")
        assertFalse(
            "按压 glow shader 禁止残留 uRimBand 岛缘分支",
            frag.contains("uRimBand"),
        )
        assertTrue(
            "方案 C 外条须有滑块 InteractiveHighlight 绘制（catalogLiquidBottomBarInteractiveHighlight）",
            locateSource("CatalogLiquidBottomBarInteractiveHighlight.kt").isFile &&
                locateSource("UnifiedBottomToolbar.kt").readCode()
                    .hasCode("catalogLiquidBottomBarInteractiveHighlight("),
        )
        val shellBg = locateSource("UnifiedBottomToolbar.kt").readCode()
            .let { KotlinAst.functionTail(it, "UnifiedBottomToolbarCapsuleShell") }
        assertTrue(
            "光晕须在胶囊 clip 内、FrostedBar 之上（兄弟层），禁止未裁切矩形",
            shellBg.hasCode("unifiedAntiAliasedClip(BottomToolbarCapsuleShape)") &&
                shellBg.indexOf("FrostedBarBackgroundLayer") <
                shellBg.indexOf("catalogLiquidBottomBarInteractiveHighlight("),
        )
        assertTrue(
            "光晕层自身也须 clip 到外条胶囊，禁止画到 64dp 条外",
            shellBg.indexOf("catalogLiquidBottomBarInteractiveHighlight(").let { hi ->
                hi > 0 &&
                    shellBg.lastIndexOf(
                        "unifiedAntiAliasedClip(BottomToolbarCapsuleShape)",
                        hi,
                    ) > shellBg.indexOf("FrostedBarBackgroundLayer")
            },
        )
        val highlightSrc = locateSource("CatalogLiquidBottomBarInteractiveHighlight.kt").readCode()
        assertTrue(
            "光晕须先 drawContent 再画 Plus（盖在毛玻璃可见侧）",
            highlightSrc.hasCode("drawContent()") &&
                highlightSrc.indexOf("drawContent()") <
                highlightSrc.indexOf("BlendMode.Plus"),
        )
        assertTrue(
            "外条柔光须胶囊 SDF + 条内 barSdf 裁切跟岛形变，禁止纯圆形径向",
            highlightSrc.hasCode("CatalogBottomBarHighlightCapsuleSdfAgsl") &&
                highlightSrc.hasCode("catalogLiquidBottomBarHighlightHalfExtents") &&
                highlightSrc.hasText("insideBar") &&
                highlightSrc.hasText("barSdf") &&
                highlightSrc.hasCode("islandScaleX") &&
                !highlightSrc.hasCode("CatalogBottomBarHighlightRadiusIslandFactor") &&
                !highlightSrc.hasCode("size.minDimension * 1.5f"),
        )
        assertFalse(
            "拖岛禁止先画整条 drawRect(Plus) 均匀提亮",
            Regex(
                """drawRect\(\s*Color\.White\.copy\(alpha = CatalogBottomBarHighlightFillAlpha""",
            ).containsMatchIn(highlightSrc),
        )
        assertFalse(
            "按钮文件禁止 InteractiveHighlight（按压仍走统一 chrome）",
            locateSource("UnifiedButton.kt").readCode().hasCode("InteractiveHighlight"),
        )
        assertTrue(
            "隐藏行采样须回 56dp 胶囊，禁止改矩形铺满 64dp 换透镜内容",
            island.hasCode("shape = IslandShape") &&
                island.hasCode("height(BottomCapsuleIslandHeight)"),
        )
        val hiddenRecipe = locateSource("CatalogLiquidGlass.kt").readCode()
            .let { KotlinAst.functionTail(it, "catalogLiquidBottomTabsHiddenLayer") }
        assertFalse(
            "隐藏行禁止 Highlight/lens，避免按下把 56dp 胶囊描边采进 Combined",
            hiddenRecipe.hasCode("Highlight") || hiddenRecipe.hasCode("lens("),
        )
    }

    @Test
    fun edgeLightingIslandPunch_idleAndPressedBothCoverIslandFootprint() {
        val bar = androidx.compose.ui.geometry.Size(400f, 64f)
        val idle = BottomBarEdgeLightingIslandPunch(
            leftPx = 10f,
            widthPx = 80f,
            heightPx = 56f,
            scaleX = 1f,
            scaleY = 1f,
            pressProgress = 0f,
        )
        val idleRect = bottomBarEdgeLightingIslandPunchRect(bar, idle)
        requireNotNull(idleRect) { "静止也须挖孔，禁止外条上下光透进选中岛" }
        assertEquals(10f - 1f, idleRect.left, 0.01f)
        assertEquals(80f + 2f, idleRect.width, 0.01f)
        assertEquals((64f - 56f) / 2f - 1f, idleRect.top, 0.01f)
        assertEquals(56f + 2f, idleRect.height, 0.01f)

        val pressed = idle.copy(
            scaleX = CatalogBottomIslandPressedScale,
            scaleY = CatalogBottomIslandPressedScale,
            pressProgress = 1f,
        )
        val rect = bottomBarEdgeLightingIslandPunchRect(bar, pressed)
        requireNotNull(rect)
        val cx = 10f + 40f
        val cy = 32f
        val w = 80f * CatalogBottomIslandPressedScale + 2f
        val h = 56f * CatalogBottomIslandPressedScale + 2f
        assertEquals(cx - w / 2f, rect.left, 0.01f)
        assertEquals(cy - h / 2f, rect.top, 0.01f)
        assertEquals(w, rect.width, 0.01f)
        assertEquals(h, rect.height, 0.01f)
        assertTrue("按下 78/56 须盖住 64dp 条顶底缘", rect.top < 0f && rect.bottom > 64f)
    }

    @Test
    fun bottomBarHighlightHalfExtents_followIslandPressAndVelocityScale() {
        val (idleW, idleH) = catalogLiquidBottomBarHighlightHalfExtents(
            islandWidthPx = 80f,
            islandHeightPx = 56f,
            islandScaleX = 1f,
            islandScaleY = 1f,
            pressProgress = 0f,
        )
        assertEquals(40f, idleW, 0.01f)
        assertEquals(28f, idleH, 0.01f)

        val (pressedW, pressedH) = catalogLiquidBottomBarHighlightHalfExtents(
            islandWidthPx = 80f,
            islandHeightPx = 56f,
            islandScaleX = CatalogBottomIslandPressedScale,
            islandScaleY = CatalogBottomIslandPressedScale,
            pressProgress = 1f,
        )
        assertEquals(40f * CatalogBottomIslandPressedScale, pressedW, 0.5f)
        assertEquals(28f * CatalogBottomIslandPressedScale, pressedH, 0.5f)
        assertTrue(pressedW > idleW)
        assertTrue(pressedH > idleH)

        val barH = 64f
        val pressedCorner = catalogLiquidBottomBarHighlightCornerRadiusPx(pressedW, pressedH)
        assertEquals(
            min(pressedW, pressedH),
            pressedCorner,
            0.01f,
        )
        assertEquals(
            31.5f,
            catalogLiquidBottomBarHighlightBarClampedHalfH(pressedH, barH),
            0.01f,
        )
        assertTrue(
            "按下岛半高可超条，但条内裁切后可见高度不超过条",
            catalogLiquidBottomBarHighlightBarClampedHalfH(pressedH, barH) < pressedH,
        )
    }

    @Test
    fun uniformRim_widthConstantAlongCapsule() {
        assertTrue(
            "描边宽度须细（≤0.5.dp 量级）",
            CatalogBottomIslandRimWidth == 0.5.dp,
        )
        assertTrue(CatalogBottomIslandRimColorAlpha in 0.2f..0.5f)
        assertTrue(CatalogBottomIslandIdleHighlightAlpha in 0.5f..1f)
    }

    @Test
    fun sourceLock_tabLabelLayoutLockedAgainstFontWeightShift() {
        val src = locateSource("IconScaffolding.kt").readCode()
        assertTrue(
            "TAB 文案须锁 lineHeight，禁止 Black/Normal 把整列顶偏",
            src.hasCode("AdaptiveTabLabelLineHeight") &&
                src.hasCode("lineHeight = AdaptiveTabLabelLineHeight"),
        )
        assertTrue(
            "TAB 文案须锁占位高度",
            src.hasCode("AdaptiveTabLabelBoxHeight") &&
                src.hasCode(".height(AdaptiveTabLabelBoxHeight)"),
        )
        assertTrue(
            "底栏须 lockWeightForAlignment，与 Catalog 同字重对齐",
            src.hasCode("lockWeightForAlignment"),
        )
        val tabRow = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/BottomToolbarTabRow.kt")
            .takeIf { it.isFile }
            ?: File("../app/src/main/java/com/xmankevin/lightspot/ui/business/BottomToolbarTabRow.kt")
        val tabSrc = tabRow.readCode()
        assertTrue(
            "可见槽与隐藏槽须 CenterVertically，禁止隐藏行顶对齐把选中项抬高",
            tabSrc.hasCode("Arrangement.spacedBy(4.dp, Alignment.CenterVertically)"),
        )
        assertTrue(
            "底栏 TAB 须 lockWeightForAlignment",
            tabSrc.hasCode("lockWeightForAlignment = true"),
        )
    }

    private fun locateSource(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")

    /** 取统一 chrome tuning 预设的初始化表达式（只这一个属性，不连带后面的预设）。 */
    private fun tuningPresetInitializer(name: String): String =
        KotlinAst.parseMain("ui/unified/chrome/UnifiedInteractiveChromeTuningPresets.kt")
            .collectDescendantsOfType<KtProperty>()
            .single { it.name == name }
            .initializer
            ?.text
            .orEmpty()
}
