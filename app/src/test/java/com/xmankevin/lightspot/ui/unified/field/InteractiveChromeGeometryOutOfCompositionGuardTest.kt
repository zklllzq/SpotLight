package com.xmankevin.lightspot.ui.unified.field

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 守卫 D17 / tasks 2.6：窗口几何计算不得回到 composition 热路径。
 *
 * 1.4.7.12 及以前，`UnifiedInteractiveChromePressGlow` 把 `LayoutCoordinates` 与布局矩形写进
 * `mutableStateOf`，`onGloballyPositioned` 每次布局都写 Snapshot → 滚动期逐组件触发重组，并在
 * composition 体里跑 `Shape.createOutline` + 四次 `localToWindow`。本守卫锁住三件事不许退回去。
 */
class InteractiveChromeGeometryOutOfCompositionGuardTest {

    private fun chromeSource(): String = SourceGuard.readUnifiedInteractiveChromeFamily()

    /**
     * 按压光晕路径的代码区间。
     *
     * 只锁 2.6 管辖的这一段：同文件另有 ClipEscape 宿主与面板根两处 `LayoutCoordinates` Snapshot 持有，
     * 属既有热路径，未纳入本 change 范围（见 `manual-qa.md` 遗留发现）。
     */
    private fun pressGlowRegion(): String {
        val source = chromeSource()
        val trail = source.indexOf("label = \"interactiveChromeGlowTrailLagX\"")
        assertTrue("未找到按压光晕路径的拖尾 lag 锚点", trail > 0)
        val start = source.indexOf("val coordinatesHolder = remember", trail)
        assertTrue("未找到按压光晕路径的坐标持有者锚点", start > 0)
        // 结束锚点须落在 createOutline 与 onGloballyPositioned 之后：门开后求值的 HDR 光晕分支起点。
        val end = source.indexOf("if (glowCoordinator != null && shouldHdrGlow", start)
        assertTrue("未找到按压光晕路径的结束锚点（门开后求值）", end > start)
        return source.substring(start, end)
    }

    @Test
    fun layoutCoordinatesAreNotHeldInSnapshotStateOnPressGlowPath() {
        val region = pressGlowRegion()

        assertTrue(
            "按压光晕路径禁止把 LayoutCoordinates 存进 Snapshot state（布局回调每次都写 → 滚动逐组件重组）",
            !region.hasCode("mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates") &&
                !region.hasCode("mutableStateOf<LayoutCoordinates"),
        )
        assertTrue(
            "按压光晕路径禁止把布局矩形存进 Snapshot state",
            !region.hasCode("mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)"),
        )
        assertTrue(
            "须改用非 Snapshot 的 InteractiveFieldCoordinatesHolder 持有坐标引用",
            chromeSource().hasCode("InteractiveFieldCoordinatesHolder()"),
        )
        assertTrue(
            "按压光晕路径禁止把 LayoutCoordinates 直接赋回可变坐标字段（须走 record）",
            !region.hasCode("coordinatesHolder.coordinates ="),
        )
    }

    @Test
    fun fourCornerWindowTransformIsDelegatedToPureFunction() {
        val source = chromeSource()

        // 四次 localToWindow(Offset(...)) 已抽到 computeInteractiveChromeWindowQuad
        val inlineTransformCount = Regex("""localToWindow\(Offset\(""").findAll(pressGlowRegion()).count()
        assertEquals(
            "四角变换须走 computeInteractiveChromeWindowQuad，不得在 composition 体内内联展开",
            0,
            inlineTransformCount,
        )
        assertTrue(
            source.hasCode("computeInteractiveChromeWindowQuad("),
        )
    }

    @Test
    fun outlineCreationSitsBehindTheDemandGate() {
        val source = chromeSource()
        val glowActiveDecl = source.indexOf("val glowActive = showPress || showRelease")
        assertTrue("须先声明 glowActive 需求门", glowActiveDecl > 0)

        val outlineIndex = source.indexOf("shape.createOutline(")
        assertTrue("createOutline 仍应存在（HDR 光晕圆角与 SDR 溢光取样都需要）", outlineIndex > 0)
        assertTrue(
            "createOutline 须位于 glowActive 声明之后，不得在门外无条件执行",
            outlineIndex > glowActiveDecl,
        )
        val region = pressGlowRegion()
        val localOutline = region.indexOf("shape.createOutline(")
        assertTrue("按压光晕路径须调用 createOutline", localOutline > 0)
        assertTrue(
            "createOutline 的前置条件须含 glowActive（静止滚动期不构造 Outline）",
            region.substring(0, localOutline).hasCode("glowActive"),
        )
    }

    @Test
    fun layoutCallbackRegistersReferenceWithoutGeometryWork() {
        // 同文件有多处 onGloballyPositioned，须取**按压光晕路径**那一处（含 coordinatesHolder.record）
        val callback = pressGlowRegion()
            .substringAfter(".onGloballyPositioned { coords ->")
            .substringBefore("\n            },")

        assertTrue("布局回调须经 InteractiveFieldCoordinatesHolder.record 登记坐标", callback.hasCode("coordinatesHolder.record(coords)"))
        assertTrue(
            "布局回调禁止 bump layoutAttachGeneration：宿主平移（分割线滑块）改 draw 期读 holder 推 HDR",
            !callback.hasCode("layoutAttachGeneration"),
        )
        assertTrue(
            "布局回调内禁止 createOutline（构造 Outline 是纯浪费），实际：$callback",
            !callback.hasCode("createOutline"),
        )
        assertTrue(
            "布局回调内禁止 localToWindow / boundsInWindow / positionInWindow 等矩阵变换，实际：$callback",
            !callback.hasCode("localToWindow") &&
                !callback.hasCode("boundsInWindow") &&
                !callback.hasCode("positionInWindow"),
        )
    }

    @Test
    fun hdrWindowQuadIsComputedInDrawNotComposition() {
        val source = chromeSource()
        val start = source.indexOf("val coordinatesHolder = remember")
        assertTrue("未找到按压光晕路径的坐标持有者锚点", start > 0)
        // 呼吸续绘那句「SDR 路径」在 coordinatesHolder 之后、drawWithContent 之前，不能当结束锚。
        // Canvas 溢光分支才是 HDR draw 段的终点（旧注释「Canvas 画光晕」已不在）。
        // 锚点不含收尾 `) {`：该分支条件会随门控增补（如 `&& hostAlpha > 0.01f`），锁死字面会误红。
        val sdrCanvas = source.indexOf("} else if (glowActive", start)
        assertTrue("未找到 SDR Canvas 溢光分支锚点", sdrCanvas > start)
        val region = source.substring(start, sdrCanvas)
        assertTrue(
            "HDR 窗口坐标须在 drawWithContent（layout 之后）现算，实际未找到 drawWithContent",
            region.hasCode(".drawWithContent"),
        )
        assertTrue(
            "draw 期须调用 computeInteractiveChromeWindowQuad",
            region.hasCode("computeInteractiveChromeWindowQuad("),
        )
        assertTrue(
            "禁止 composition 期 val windowQuad 订阅布局世代",
            !region.hasCode("val windowQuad = if ("),
        )
        assertTrue(
            "禁止 layoutAttachGeneration 热路径（宿主平移不得每帧重组 PressGlow）",
            !region.hasCode("layoutAttachGeneration"),
        )
        assertTrue(
            "draw 期须 register 到 HdrGlowOverlayCoordinator",
            region.hasCode("glowCoordinator.register("),
        )
    }

    @Test
    fun hdrGlowRedrawsWhenHostWindowPositionChanges() {
        val source = chromeSource()
        val draw = source.indexOf(".drawWithContent {")
        assertTrue(draw > 0)
        val beforeDraw = source.substring((draw - 180).coerceAtLeast(0), draw)
        assertTrue(
            "HDR 光晕在宿主窗口位置变化时须作废绘制并重登记，不能停在旧坐标",
            beforeDraw.hasCode("glowRedrawWhenHostWindowMoves()"),
        )
        assertTrue(source.hasCode("invalidateDraw()"))
        val callback = pressGlowRegion()
            .substringAfter(".onGloballyPositioned { coords ->")
            .substringBefore("\n            },")
        assertTrue(
            "位置跟随不得在布局回调里 bump 世代",
            !callback.hasCode("layoutAttachGeneration"),
        )
    }
}
