package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import java.io.File

/**
 * 横屏父子级：Menu overlay 须在 anchor 所在 pane 内绘制，Backdrop/Haze 才能采到子级页内容。
 */
class MenuSplitPaneBackdropRegressionTest {

    @Test
    fun splitLine_includesRowOrigin() {
        assertEquals(480, resolveSplitPaneDividerWindowX(leftPaneWidthPx = 400, rowOriginWindowX = 80))
    }

    @Test
    fun resolveMenuSplitPaneSide_usesSplitLineNotLeftWidthAlone() {
        val leftPaneWidth = 400
        val rowOrigin = 80
        val splitLine = 480
        assertEquals(
            SplitPaneMenuHostSide.Left,
            resolveMenuSplitPaneSide(
                IntRect(left = rowOrigin + 10, top = 0, right = rowOrigin + 50, bottom = 40),
                leftPaneWidth,
                rowOrigin,
            ),
        )
        assertEquals(
            SplitPaneMenuHostSide.Right,
            resolveMenuSplitPaneSide(
                IntRect(left = splitLine + 8, top = 0, right = splitLine + 48, bottom = 40),
                leftPaneWidth,
                rowOrigin,
            ),
        )
        assertNull(resolveMenuSplitPaneSide(IntRect(0, 0, 1, 1), leftPaneWidthPx = 0, rowOriginWindowX = 0))
    }

    @Test
    fun resolveMenuPanePlacementForHost_rightPane_mapsAnchorIntoChildCoordinates() {
        val rowOrigin = 80
        val leftPaneWidth = 400
        val splitLine = 480
        val windowWidth = 1600
        val containerOffset = IntOffset(rowOrigin, 0)
        val anchorInWindow = IntRect(left = 900, top = 100, right = 940, bottom = 140)
        val relativeAnchor = IntRect(
            left = anchorInWindow.left - rowOrigin,
            top = anchorInWindow.top,
            right = anchorInWindow.right - rowOrigin,
            bottom = anchorInWindow.bottom,
        )
        val placement = resolveMenuPanePlacementForHost(
            relativeAnchor = relativeAnchor,
            containerOffset = containerOffset,
            windowPx = IntSize(windowWidth, 2400),
            paneSplitPx = leftPaneWidth,
            splitLineWindowX = splitLine,
            splitPaneRowOriginWindowX = rowOrigin,
            splitPaneHostSide = SplitPaneMenuHostSide.Right,
        )
        assertEquals(900 - splitLine, placement.anchorInPane.left)
        assertEquals(splitLine - rowOrigin, placement.paneDeltaX)
        assertEquals(windowWidth - splitLine, placement.paneSize.width)
    }

    @Test
    fun sourceLock_splitPaneMenuHostsInLandscapePanes() {
        val menu = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedMenu.kt",
        )
        val layers = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "LightSpotHomeTabPagerLayers.kt",
        )
        assertFalse(
            "横屏不得再在 Row 内挂 SplitPaneUnifiedMenuOverlayLayer（会落在页 layerBackdrop 里点不收）",
            layers.hasCode("SplitPaneUnifiedMenuOverlayLayer"),
        )
        assertFalse(
            "根级 Menu 层不得再按分栏跳过",
            menu.hasCode("drawAboveSplitPaneRow") ||
                menu.hasCode("drawAboveSplitPaneHost"),
        )
        assertTrue(
            "分栏定位仍按 menuSplitPaneSide",
            menu.hasCode("menuSplitPaneSide"),
        )
        assertTrue(
            "竖屏须清零 leftPaneSplitPx，避免根级 menu 被误跳过",
            layers.hasCode("if (useNavigationRail)") &&
                layers.hasCode("leftPaneSplitPx = if (useNavigationRail)"),
        )
        assertFalse(
            "禁止仅用 leftPaneWidth 与 anchor 窗口坐标比较（须 Row 原点）",
            menu.hasCode("anchorLeftWindow < paneSplitPx") &&
                !menu.hasCode("splitLineWindowX"),
        )
    }

    @Test
    fun sourceLock_splitPane_rootOverlayLayerMustDraw() {
        val menu = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedMenu.kt",
        )
        val activity = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "MainActivity.kt",
        )
        val layers = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "LightSpotHomeTabPagerLayers.kt",
        )
        val layerFn = menu.let { KotlinAst.functionTail(it, "UnifiedMenuOverlayLayer") }
        assertTrue(
            "KDoc 须写明横屏与竖屏共用根级层",
            SourceGuard.readRaw("ui/unified/UnifiedMenu.kt").contains("横屏父子级与竖屏共用本根级层"),
        )
        assertTrue(
            "有 entry 时根级层须画 UnifiedMenuOverlayHost",
            layerFn.hasCode("UnifiedMenuOverlayHost("),
        )
        assertFalse(
            "根级层不得按 paneSplitPx / 分栏开关提前 return",
            Regex(
                """if\s*\([^)]*(paneSplitPx|drawAboveSplitPane|menuSplitPaneSide)[^)]*\)[\s\S]{0,80}return""",
            ).containsMatchIn(layerFn),
        )
        assertFalse(
            "根级层签名不得再带分栏 skip 参数",
            menu.substringAfter("fun UnifiedMenuOverlayLayer(")
                .substringBefore("{")
                .hasCode("drawAboveSplitPane"),
        )
        val activityCallAt = activity.indexOf("UnifiedMenuOverlayLayer(")
        assertTrue("MainActivity 须挂根级 UnifiedMenuOverlayLayer", activityCallAt >= 0)
        val activityPrefix = activity.substring(
            (activityCallAt - 240).coerceAtLeast(0),
            activityCallAt,
        )
        assertFalse(
            "根级层调用不得包在 paneSplit / 分栏条件里",
            activityPrefix.hasCode("paneSplitPx") ||
                activityPrefix.hasCode("leftPaneSplitPx") ||
                activityPrefix.hasCode("useNavigationRail"),
        )
        assertFalse(
            "分栏页树不得再挂菜单 overlay 层",
            layers.hasCode("UnifiedMenuOverlayLayer(") ||
                layers.hasCode("SplitPaneUnifiedMenuOverlayLayer"),
        )
        val publisher = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedMenuItems.kt",
        )
        assertTrue(
            "相同快照须跳过 publish，避免 SideEffect 每帧互踢",
            publisher.hasCode("if (shouldSkipRedundantUnifiedMenuPublish(overlayState.entry, nextEntry)) return"),
        )
    }

    @Test
    fun enterExit_usesDialogStyleGraphicsLayerNotModulateAlphaFade() {
        val menu = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedMenu.kt",
        )
        val animated = menu.let { KotlinAst.functionTail(it, "UnifiedMenuAnimatedPanel") }
        assertFalse(
            "禁止 AnimatedVisibility fadeIn/scaleIn 包住玻璃（ModulateAlpha 会采不到页源）",
            animated.hasCode("AnimatedVisibility(") ||
                animated.hasCode("fadeIn(") ||
                animated.hasCode("fadeOut(") ||
                animated.hasCode("scaleIn(") ||
                animated.hasCode("scaleOut("),
        )
        assertTrue(
            "进出须与弹窗同源：graphicsLayer alpha+scale",
            animated.hasCode("val fade = hostAlpha.value") &&
                animated.hasCode("alpha = fade") &&
                animated.hasCode("scaleX = panelScale"),
        )
        assertTrue(
            "淡入淡出期须是合成层：Auto 走 saveLayer，HDR SurfaceView 挖洞会穿过它把菜单玻璃挖空",
            animated.hasCode(
                "compositingStrategy = if (fade < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto",
            ),
        )
        assertFalse("菜单进出禁止 ModulateAlpha", animated.hasCode("CompositingStrategy.ModulateAlpha"))
        val dialog = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedDialogOverlay.kt",
        )
        assertTrue(
            "弹窗卡片同样禁止 ModulateAlpha",
            SourceGuard.readRaw("ui/unified/UnifiedDialogOverlay.kt").contains("禁止 ModulateAlpha") &&
                dialog.hasCode("alpha = progress"),
        )
    }

    private fun locate(vararg parts: String): String {
        val rel = parts.dropWhile { it != "lightspot" }.drop(1).joinToString("/")
        return SourceGuard.readFamily(rel.ifEmpty { parts.last() })
    }

}
