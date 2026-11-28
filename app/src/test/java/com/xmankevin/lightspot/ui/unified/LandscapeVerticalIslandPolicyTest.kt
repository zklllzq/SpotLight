package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.ui.unified.fade.topBarFilterStartFadeVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

class LandscapeVerticalIslandPolicyTest {

    @Test
    fun parentTopBarFilterRow_dropsOnlyTheStartFade() {
        assertFalse(topBarFilterStartFadeVisible(hideStartFade = true, canScrollBackward = true))
        assertTrue(topBarFilterStartFadeVisible(hideStartFade = false, canScrollBackward = true))
        assertFalse(topBarFilterStartFadeVisible(hideStartFade = false, canScrollBackward = false))
        val topBar = readRepo("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedTopBar.kt")
        assertTrue(topBar.hasCode("LocalHideTopBarFilterStartFade provides blendWithNavigationRail"))
    }

    @Test
    fun verticalGroup_rests32dpAboveTheBottomAndMayScalePastIt() {
        assertEquals(32f, LandscapeIslandBottomMargin.value, 0.01f)
        val bar = readRepo("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedBottomToolbar.kt")
        assertTrue(bar.hasCode("padding(bottom = LandscapeIslandBottomMargin)"))
        assertTrue(bar.hasCode("align(Alignment.BottomCenter)"))
        assertTrue(bar.hasCode("clip = false"))
    }

    @Test
    fun wideScreenMargin_isNotCappedAt96() {
        val layout = landscapeCapsuleLength(available = 800.dp, slotCount = 4)
        assertTrue(layout.horizontalMargin.value > 96f)
    }

    @Test
    fun topPlate_isHollowExactlyAtTheOccluderWithNoFadeBand() {
        val island = TopPlateOccluder(
            centerX = 160f,
            centerY = 400f,
            halfW = 128f,
            halfH = 400f,
            radius = 128f,
        )
        assertEquals(0f, maskAlpha(160f, 400f, island, null), 0.001f)
        assertEquals(0f, maskAlpha(287f, 400f, island, null), 0.001f)
        assertEquals(0.5f, maskAlpha(288f, 400f, island, null), 0.001f)
        assertEquals(1f, maskAlpha(289f, 400f, island, null), 0.001f)
        assertEquals(1f, maskAlpha(0f, 20f, island, null), 0.001f)
        val policy = readRepo(
            "src/main/java/com/xmankevin/lightspot/ui/unified/LandscapeVerticalIslandPolicy.kt",
        )
        assertFalse(policy.hasCode("LandscapeTopPlateOccluderFade"))
        assertTrue(policy.hasText("clamp(d + 0.5, 0.0, 1.0)"))
    }

    @Test
    fun maskShader_usesTheSameFormulaAsTheReference() {
        // 下面 [maskAlpha] / [sdf] 是着色器的逐式参照；着色器改了公式，这里必须一起改。
        val policy = readRepo(
            "src/main/java/com/xmankevin/lightspot/ui/unified/LandscapeVerticalIslandPolicy.kt",
        )
        listOf(
            "float rad = clamp(r, 0.0, min(b.x, b.y));",
            "float2 q = abs(p) - b + float2(rad);",
            "return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - rad;",
            "float2 sc = max(s, float2(0.0001));",
            "return sdRound(p / sc, b, r) * min(sc.x, sc.y);",
            "float a = clamp(d + 0.5, 0.0, 1.0);",
        ).forEach { assertTrue(it, policy.hasText(it)) }
    }

    @Test
    fun topPlate_holeFollowsAStretchedOccluderAsAnEllipse() {
        // 播放器圆半径 40，按压拉成 X 1.2 / Y 0.9：窗口里是半轴 48 × 36 的椭圆。
        val bead = TopPlateOccluder(
            centerX = 100f,
            centerY = 100f,
            halfW = 40f,
            halfH = 40f,
            radius = 40f,
            scaleX = 1.2f,
            scaleY = 0.9f,
        )
        assertEquals(0f, maskAlpha(100f + 47f, 100f, null, bead), 0.001f)
        assertEquals(1f, maskAlpha(100f + 49f, 100f, null, bead), 0.001f)
        assertEquals(0f, maskAlpha(100f, 100f + 35f, null, bead), 0.001f)
        assertEquals(1f, maskAlpha(100f, 100f + 37f, null, bead), 0.001f)
    }

    @Test
    fun occluders_areReportedInsideThePressDeformLayer() {
        val bar = readRepo("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedBottomToolbar.kt")
        val bead = readRepo("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedMiniPlayerBead.kt")
        val islandReport = bar.indexOf("topPlateOccluder.island = it.toTopPlateOccluder()")
        assertTrue(islandReport > bar.indexOf("background = {"))
        val beadReport = bead.indexOf("topPlateOccluder.bead = it.toTopPlateOccluder()")
        assertTrue(beadReport > bead.indexOf("UnifiedInteractiveChromeHost("))
    }

    @Test
    fun parentPaneTravel_keepsTheUnderRailOverflowWhileSwitching() {
        val flux = readRepo("src/main/java/com/xmankevin/lightspot/ui/HomeTabPagerFlux.kt")
        val podcast = readRepo("src/main/java/com/xmankevin/lightspot/ui/LightSpotPodcastTabLayer.kt")
        val layers = readRepo("src/main/java/com/xmankevin/lightspot/ui/unified/FluxFrameLayers.kt")
        assertTrue(flux.hasCode("underNavigationRail = LocalListExtendsUnderNavigationRail.current"))
        assertTrue(podcast.hasCode("underNavigationRail = LocalListExtendsUnderNavigationRail.current"))
        // 半透明离屏缓冲按图层边界截断：透明度所在的图层本身必须向 start 多占，只放开裁切轮廓不够。
        val travel = KotlinAst.functionTail(layers, "fluxPadParentTravel")
        val grow = travel.indexOf(".extendStartUnderNavigationRail(true)")
        val fadeLayer = travel.indexOf("travel(applyScale = false)")
        val inset = travel.indexOf(".insetStartUnderNavigationRail(true)")
        assertTrue(grow in 0 until fadeLayer)
        assertTrue(fadeLayer < inset)
        assertFalse(layers.hasCode("StartOverflowClipShape"))
    }

    @Test
    fun topBarListBackdrop_extendsUnderRailWithPlate() {
        val host = readRepo(
            "src/main/java/com/xmankevin/lightspot/ui/unified/glass/TopBarFrostedBackdrop.kt",
        )
        assertTrue(host.hasCode("extendListViewportUnderNavigationRail(blendWithNavigationRail)"))
        assertTrue(host.hasCode("insetStartUnderNavigationRail(blendWithNavigationRail)"))
    }

    @Test
    fun underRailOverflow_hasASingleLayoutImplementation() {
        // 伸进左栏的布局只许在 ListUnderNavigationRail 里写一份，各层只调用它。
        val owner = "ui/adaptive/ListUnderNavigationRail.kt"
        val users = listOf(
            "ui/unified/UnifiedTopBar.kt",
            "ui/unified/FluxFrameLayers.kt",
            "ui/unified/glass/TopBarFrostedBackdrop.kt",
        )
        for (path in users) {
            val code = readRepo("src/main/java/com/xmankevin/lightspot/$path")
            assertFalse(path, code.hasCode("NavigationRailWidth"))
            assertFalse(path, code.hasCode("placeRelative(-extra, 0)"))
            assertFalse(path, code.hasCode("place(-extra, 0)"))
        }
        val core = readRepo("src/main/java/com/xmankevin/lightspot/$owner")
        assertTrue(core.hasCode("fun Modifier.extendStartUnderNavigationRail("))
        assertTrue(core.hasCode("fun Modifier.insetStartUnderNavigationRail("))
        assertTrue(core.hasCode(".extendStartUnderNavigationRail(true)"))
    }

    @Test
    fun phoneLandscape_slotsStayAboveTheMiniPlayer() {
        val layout = landscapeCapsuleLength(available = 360.dp, slotCount = 3)
        assertEquals(80f, layout.capsuleWidth.value / 3f, 0.01f)
        assertEquals(60f, layout.horizontalMargin.value, 0.01f)
        assertTrue(layout.capsuleWidth.value / 3f >= MiniPlayerBeadSize.value)
    }

    @Test
    fun tightHeight_doesNotShrinkASlotBelowTheMiniPlayer() {
        val layout = landscapeCapsuleLength(available = 220.dp, slotCount = 3)
        assertTrue(layout.capsuleWidth.value / 3f + 0.05f >= MiniPlayerBeadSize.value)
    }

    @Test
    fun tablet_slotsGrowAboveThePhone() {
        val phone = landscapeCapsuleLength(available = 360.dp, slotCount = 3)
        val tablet = landscapeCapsuleLength(available = 840.dp, slotCount = 3)
        assertEquals(96f, tablet.capsuleWidth.value / 3f, 0.01f)
        assertTrue(tablet.capsuleWidth.value > phone.capsuleWidth.value)
    }

    @Test
    fun shortLandscape_doesNotDodgeTheCamera() {
        assertFalse(landscapeCameraDodgeEnabled(360.dp))
        assertTrue(landscapeCameraDodgeEnabled(480.dp))
        assertEquals(
            0f,
            tabGlyphDodgePx(0f, 200f, 40f, 90f, 110f, dodgeEnabled = false),
            0.001f,
        )
    }

    @Test
    fun glyphDodge_staysInsideItsSlot() {
        assertEquals(-30f, tabGlyphDodgePx(0f, 200f, 40f, 90f, 110f, dodgeEnabled = true), 0.001f)
        assertEquals(0f, tabGlyphDodgePx(0f, 50f, 40f, 0f, 50f, dodgeEnabled = true), 0.001f)
        assertEquals(0f, tabGlyphDodgePx(100f, 80f, 40f, 20f, 80f, dodgeEnabled = true), 0.001f)
    }

    @Test
    fun verticalRail_usesTheSameCatalogIslandAsPortrait() {
        val bar = readRepo("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedBottomToolbar.kt")
        val rail = readRepo("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedAdaptiveTabBar.kt")
        assertTrue(bar.hasCode("verticalHiddenTint != null"))
        assertTrue(rail.hasCode("trackVertical = true"))
        assertTrue(rail.hasCode("BottomCapsuleIslandMode.Persistent"))
        assertTrue(rail.hasCode("verticalHiddenTint = {"))
    }

    @Test
    fun verticalRail_beadSitsAboveAFixedIsland() {
        // 播放器在岛上方长出，岛贴底不动；不再有「岛向下让位」。
        val bar = readRepo("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedBottomToolbar.kt")
        assertTrue(bar.hasCode(".padding(bottom = LandscapeIslandBottomMargin)"))
        assertTrue(bar.indexOf("leadingSibling()") < bar.indexOf("trackVertical = true,"))
    }

    @Test
    fun scaffold_doesNotDrawFullHeightRailPlate() {
        val scaffold = readRepo(
            "src/main/java/com/xmankevin/lightspot/ui/unified/AdaptiveScaffold.kt",
        )
        assertFalse(scaffold.hasCode("NavigationRailFrostedStrip("))
        assertFalse(SourceGuard.relativePaths { _, code -> code.hasCode("NavigationRailFrostedStrip") }.any())
    }

    @Test
    fun topBar_extendsExistingPlateWithoutANewSampleSite() {
        val topBar = readRepo(
            "src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedTopBar.kt",
        )
        assertTrue(topBar.hasCode("UnifiedRuntimeShaderCache.get(TopPlateOccluderMaskAgsl)"))
        assertFalse(topBar.hasCode("rememberLayerBackdrop("))
        assertFalse(topBar.hasCode("layerBackdrop("))
    }

    private fun readRepo(rel: String): String {
        val cwd = SourceGuard.repoFile("app")
        val file = listOf(File(cwd, rel), File(cwd, "app/$rel")).first { it.isFile }
        return file.readCode()
    }

    /** [TopPlateOccluderMaskAgsl] 的 CPU 参照：遮挡内 0、外 1，边上 1 像素抗锯齿。 */
    private fun maskAlpha(x: Float, y: Float, island: TopPlateOccluder?, bead: TopPlateOccluder?): Float {
        var d = Float.POSITIVE_INFINITY
        if (island != null) d = minOf(d, sdf(island, x, y))
        if (bead != null) d = minOf(d, sdf(bead, x, y))
        if (d == Float.POSITIVE_INFINITY) return 1f
        return (d + 0.5f).coerceIn(0f, 1f)
    }

    /** 着色器 `sdScaled(sdRound)` 的逐式参照（内负外正）。 */
    private fun sdf(shape: TopPlateOccluder, x: Float, y: Float): Float {
        val sx = shape.scaleX.coerceAtLeast(0.0001f)
        val sy = shape.scaleY.coerceAtLeast(0.0001f)
        val px = (x - shape.centerX) / sx
        val py = (y - shape.centerY) / sy
        val rad = shape.radius.coerceIn(0f, minOf(shape.halfW, shape.halfH))
        val qx = abs(px) - shape.halfW + rad
        val qy = abs(py) - shape.halfH + rad
        val outside = hypot(maxOf(qx, 0f), maxOf(qy, 0f))
        return (minOf(maxOf(qx, qy), 0f) + outside - rad) * minOf(sx, sy)
    }
}
