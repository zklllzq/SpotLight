package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.xmankevin.lightspot.ui.unified.menu.MenuCorner
import com.xmankevin.lightspot.ui.unified.menu.MenuWindowMargins
import com.xmankevin.lightspot.ui.unified.menu.menuHorizontalWrapAlignment
import com.xmankevin.lightspot.ui.unified.menu.menuTopLeftFor
import com.xmankevin.lightspot.ui.unified.menu.menuJointCollapseTranslation
import com.xmankevin.lightspot.ui.unified.menu.menuMotionLayerOrigin
import com.xmankevin.lightspot.ui.unified.menu.menuRoomInGrowDirection
import com.xmankevin.lightspot.ui.unified.menu.menuTransformOriginFor
import com.xmankevin.lightspot.ui.unified.menu.resolveMenuCornerAlignment
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §6 菜单四象限对齐（design D7 / spec `unified-menu-metaball-transition`）。
 *
 * 锁三件事：① 四象限映射；② `TransformOrigin` 由象限单点推导（§7 融球桥要消费同一个值）；
 * ③ `popupAlignment` 不再出现在公开 API 与任何 call site（mem-049 收紧，禁按 Screen 分叉）。
 */
class MenuCornerAlignmentTest {

    private val window = IntSize(1200, 2000)
    private val margins = MenuWindowMargins(left = 32, top = 32, right = 32, bottom = 32)
    private val menu = IntSize(300, 400)
    private val gap = 12

    private fun resolve(anchor: IntRect, menuSize: IntSize = menu) =
        resolveMenuCornerAlignment(
            anchorRect = anchor,
            menuSize = menuSize,
            windowSize = window,
            margins = margins,
            gapPx = gap,
            layoutDirection = LayoutDirection.Ltr,
        )

    /** 以按钮为中心构造锚点矩形（按钮 120×40）。 */
    private fun anchorAt(cx: Int, cy: Int) = IntRect(cx - 60, cy - 20, cx + 60, cy + 20)

    // ------------------------------------------------------------------ 生长侧限高

    @Test
    fun tallMenuInShortLandscapeWindow_isCappedToRoomBelowAnchor_soItStaysUnderTheButton() {
        val landscape = IntSize(3168, 1440)
        val anchor = IntRect(2996, 172, 3119, 295)
        val room = menuRoomInGrowDirection(anchor, landscape, margins, gap)
        assertEquals(1440 - 32 - 295 - 12, room)
        val tallMenu = IntSize(300, 1300)
        val capped = IntSize(tallMenu.width, minOf(tallMenu.height, room))
        val topLeft = menuTopLeftFor(
            resolveMenuCornerAlignment(anchor, capped, landscape, margins, gap, LayoutDirection.Ltr),
            anchor,
            capped,
            gap,
            LayoutDirection.Ltr,
        )
        assertEquals(anchor.bottom + gap, topLeft.y)
    }

    @Test
    fun anchorNearBottom_roomIsMeasuredAboveTheAnchor() {
        val anchor = anchorAt(300, 1900)
        assertEquals(anchor.top - gap - margins.top, menuRoomInGrowDirection(anchor, window, margins, gap))
    }

    @Test
    fun overlayHost_capsSurfaceHeightToGrowRoom() {
        val src = SourceGuard.readExact("ui/unified/UnifiedMenu.kt")
        assertTrue(src.hasCode(".heightIn(max = growRoomDp)"))
        assertTrue(src.hasCode("menuRoomInGrowDirection("))
    }

    // ------------------------------------------------------------------ 四象限

    @Test
    fun anchorInTopLeftQuadrantGrowsDownRightSoTheSharedCornerIsTopStart() {
        assertEquals(MenuCorner.TopStart, resolve(anchorAt(300, 500)))
    }

    @Test
    fun anchorInTopRightQuadrantGrowsDownLeftSoTheSharedCornerIsTopEnd() {
        assertEquals(MenuCorner.TopEnd, resolve(anchorAt(900, 500)))
    }

    @Test
    fun anchorInBottomLeftQuadrantGrowsUpRightSoTheSharedCornerIsBottomStart() {
        assertEquals(MenuCorner.BottomStart, resolve(anchorAt(300, 1500)))
    }

    @Test
    fun anchorInBottomRightQuadrantGrowsUpLeftSoTheSharedCornerIsBottomEnd() {
        assertEquals(MenuCorner.BottomEnd, resolve(anchorAt(900, 1500)))
    }

    // ------------------------------------------- 象限 ≡ 空间更大的一侧（可证）

    @Test
    fun chosenSideIsAlwaysTheRoomierOneSoQuadrantAndFitNeverDisagree() {
        // 对称边距下「锚点中心落在窗口哪半」与「哪侧剩余空间更大」是**同一判据**：
        //   roomDown > roomUp ⟺ windowH − anchor.bottom > anchor.top ⟺ 锚点中心 < windowH/2
        // 故不存在「象限首选放不下、需翻面」的情形——首选侧本就是空间最大的那侧。
        // 该性质是 §7 融球桥能直接复用 origin 的前提（桥不会在放不下时跑到另一侧）。
        for (cy in listOf(100, 400, 999, 1000, 1001, 1600, 1900)) {
            for (cx in listOf(80, 400, 599, 600, 601, 1000, 1120)) {
                val anchor = anchorAt(cx, cy)
                val corner = resolve(anchor)
                val growsDown = corner == MenuCorner.TopStart || corner == MenuCorner.TopEnd
                val roomDown = window.height - margins.bottom - anchor.bottom - gap
                val roomUp = anchor.top - gap - margins.top
                assertTrue(
                    "锚点 ($cx,$cy) 选了空间更小的一侧：down=$roomDown up=$roomUp corner=$corner",
                    if (growsDown) roomDown >= roomUp else roomUp >= roomDown,
                )
                val startAligned = corner == MenuCorner.TopStart || corner == MenuCorner.BottomStart
                val roomToEnd = window.width - margins.right - anchor.left
                val roomToStart = anchor.right - margins.left
                assertTrue(
                    "锚点 ($cx,$cy) 水平选了空间更小的一侧：toEnd=$roomToEnd toStart=$roomToStart corner=$corner",
                    if (startAligned) roomToEnd >= roomToStart else roomToStart >= roomToEnd,
                )
            }
        }
    }

    @Test
    fun aMenuThatFitsOnEitherSideAlwaysFitsOnTheChosenSide() {
        // 上一条性质的推论：只要有一侧放得下，被选中的那侧一定放得下（不会出现「选了放不下的一侧」）
        listOf(IntSize(300, 400), IntSize(300, 900), IntSize(1100, 400)).forEach { size ->
            for (cy in listOf(200, 900, 1100, 1800)) {
                val anchor = anchorAt(400, cy)
                val corner = resolve(anchor, size)
                val growsDown = corner == MenuCorner.TopStart || corner == MenuCorner.TopEnd
                val fitsDown = anchor.bottom + gap + size.height <= window.height - margins.bottom
                val fitsUp = anchor.top - gap - size.height >= margins.top
                if (fitsDown || fitsUp) {
                    assertTrue(
                        "菜单 $size 在锚点 y=$cy 处选了放不下的一侧（corner=$corner）",
                        if (growsDown) fitsDown else fitsUp,
                    )
                }
            }
        }
    }

    @Test
    fun anchorExactlyOnTheWindowCenterResolvesDeterministically() {
        // 正中锚点两侧空间相等，须有确定结果（否则测量抖动会让 origin 抽搐）：约定取向下 + 起始边
        val centered = anchorAt(window.width / 2, window.height / 2)
        assertEquals(MenuCorner.TopStart, resolve(centered))
        repeat(3) { assertEquals(MenuCorner.TopStart, resolve(centered)) }
    }

    @Test
    fun theDecisionIsPurelyGeometricSoEveryScreenGetsTheSameAnswer() {
        // 同一几何输入必须得到同一结果（无 Screen 参数可传 ⇒ 结构上不可能分叉，mem-049）
        val anchor = anchorAt(900, 1500)
        repeat(3) { assertEquals(MenuCorner.BottomEnd, resolve(anchor)) }
    }

    // ------------------------------------------------------- TransformOrigin

    @Test
    fun jointCollapseTranslation_followsPrimaryOnlyWhilePrimaryIsClosing() {
        assertEquals(-30f, menuJointCollapseTranslation(200f, 100f, 0.7f, enabled = true), 0.001f)
        assertEquals(0f, menuJointCollapseTranslation(200f, 100f, 0.7f, enabled = false), 0.001f)
        assertEquals(0f, menuJointCollapseTranslation(200f, 100f, 1f, enabled = true), 0.001f)
    }

    @Test
    fun transformOriginComesFromTheSharedCornerSoTheBridgeCanReuseIt() {
        assertEquals(TransformOrigin(0f, 0f), menuTransformOriginFor(MenuCorner.TopStart))
        assertEquals(TransformOrigin(1f, 0f), menuTransformOriginFor(MenuCorner.TopEnd))
        assertEquals(TransformOrigin(0f, 1f), menuTransformOriginFor(MenuCorner.BottomStart))
        assertEquals(TransformOrigin(1f, 1f), menuTransformOriginFor(MenuCorner.BottomEnd))
    }

    @Test
    fun everyCornerHasItsOwnOriginSoNoTwoQuadrantsCollapse() {
        val origins = MenuCorner.entries.map { menuTransformOriginFor(it) }
        assertEquals("四象限的 TransformOrigin 不得重复", origins.size, origins.distinct().size)
    }

    @Test
    fun wrapAlignmentFollowsTheHorizontalHalfSoNarrowMenusHugTheAnchorEdge() {
        assertEquals(
            androidx.compose.ui.Alignment.Start,
            menuHorizontalWrapAlignment(MenuCorner.TopStart),
        )
        assertEquals(
            androidx.compose.ui.Alignment.End,
            menuHorizontalWrapAlignment(MenuCorner.BottomEnd),
        )
    }

    // -------------------------------------------------------------- 落点几何

    @Test
    fun menuTouchesTheAnchorEdgeWithExactlyTheAuthorizedGap() {
        val anchor = anchorAt(300, 500)
        val topLeft = menuTopLeftFor(MenuCorner.TopStart, anchor, menu, gap, LayoutDirection.Ltr)
        assertEquals("向下生长时菜单顶边须距锚点底边恰好 gap", anchor.bottom + gap, topLeft.y)
        assertEquals("左对齐时菜单左边须与锚点左边齐", anchor.left, topLeft.x)

        val up = menuTopLeftFor(MenuCorner.BottomEnd, anchor, menu, gap, LayoutDirection.Ltr)
        assertEquals("向上生长时菜单底边须距锚点顶边恰好 gap", anchor.top - gap - menu.height, up.y)
        assertEquals("右对齐时菜单右边须与锚点右边齐", anchor.right - menu.width, up.x)
    }

    @Test
    fun rtlMirrorsStartAndEndSoTheSharedCornerStaysOnTheAnchorSide() {
        val anchor = anchorAt(300, 500)
        val ltr = menuTopLeftFor(MenuCorner.TopStart, anchor, menu, gap, LayoutDirection.Ltr)
        val rtl = menuTopLeftFor(MenuCorner.TopStart, anchor, menu, gap, LayoutDirection.Rtl)
        assertEquals("LTR 的 Start 是左边", anchor.left, ltr.x)
        assertEquals("RTL 的 Start 是右边", anchor.right - menu.width, rtl.x)
    }

    // ---------------------------------------------------- 公开 API 与 call site

    @Test
    fun popupAlignmentIsGoneFromThePublicApi() {
        val src = locate("UnifiedMenu.kt").readCode()
        assertFalse(
            "UnifiedMenu 仍保留 popupAlignment：call site 可绕过唯一决策函数（mem-049）",
            src.hasCode("popupAlignment"),
        )
        assertTrue(
            "UnifiedMenu 未接入 resolveMenuCornerAlignment",
            src.hasCode("resolveMenuCornerAlignment"),
        )
    }

    @Test
    fun motionBuffer_keepsScalePivotOnTheVisualCorner() {
        val room = 40f
        val layerW = 240f
        val layerH = 280f
        val topStart = menuMotionLayerOrigin(TransformOrigin(0f, 0f), layerW, layerH, room)
        assertEquals(room / layerW, topStart.pivotFractionX, 0.001f)
        assertEquals(room / layerH, topStart.pivotFractionY, 0.001f)
        val bottomEnd = menuMotionLayerOrigin(TransformOrigin(1f, 1f), layerW, layerH, room)
        assertEquals((room + 160f) / layerW, bottomEnd.pivotFractionX, 0.001f)
        assertEquals((room + 200f) / layerH, bottomEnd.pivotFractionY, 0.001f)
    }

    @Test
    fun noCallSitePassesAnAlignmentValue() {
        val offenders = sourceRoot().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readCode().hasCode("popupAlignment") }
            .map { it.name }
            .toList()
        assertTrue("以下文件仍在传 popupAlignment：$offenders", offenders.isEmpty())
    }

    private fun sourceRoot(): File =
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot").takeIf { it.isDirectory }
            ?: error("找不到源码根目录")

    private fun locate(name: String): File =
        SourceGuard.locate(
            if (name.contains("/")) name else if (name == "MainActivity.kt") name else "ui/unified/$name",
        )

}
