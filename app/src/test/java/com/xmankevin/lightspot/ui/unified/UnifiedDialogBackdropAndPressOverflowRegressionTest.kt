package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.AdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.chrome.OverlayChromeStrokeTier
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedDialogChromeBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedDialogEdgeLightingBandHeight
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedDialogEdgeLightingStrength
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedEdgeLightingStrengthMax
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuChromeBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuEdgeLightingBandHeight
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuEdgeLightingStrength
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuPanelChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedSelectableTagLargeChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.unifiedDialogChromeBorderColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedMenuChromeBorderColor
import com.xmankevin.lightspot.ui.unified.fade.FixedHeightVerticalScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.fade.PressOverflowScrollState
import com.xmankevin.lightspot.ui.unified.fade.VerticalScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.fade.rememberPressOverflowScrollState
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarMenuSampleBackdrop
import com.xmankevin.lightspot.ui.unified.glass.UnifiedGlassSurface
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayChromeOverlays
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayDialogBackdropEffect
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayDialogChromeOverlays
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlaySurface
import com.xmankevin.lightspot.ui.unified.glass.resolveDialogPageBackdropCapture
import com.xmankevin.lightspot.ui.unified.glass.resolveDialogPageBackdropCaptureAtCallSite
import com.xmankevin.lightspot.ui.unified.glass.usesUnifiedOverlayChromeStroke
import com.xmankevin.lightspot.ui.unified.chrome.shellChromeMatchingOrientation
/**
 * 弹窗背板采样 + 固定高度滚动：源码锁，防止再回归。
 *
 * 历史：PressOverflow offset 滚动在弹窗内被 focus/bringIntoView 把内容起点推到弹窗上缘，
 * 而视口仍停在标题下方——「视区对、开头错」。
 * 正确策略：FixedHeight 走 Foundation ScrollState + verticalScroll + clipToBounds；
 * 收起键盘用 pointerInput，禁止 scroll 区 clickable（获焦会触发 bringIntoView）。
 */
class UnifiedDialogBackdropAndPressOverflowRegressionTest {

    @Test
    fun resolveDialogPageBackdropCapture_prefersForegroundThenLocalThenShell() {
        val foreground = mockk<LayerBackdrop>()
        val local = mockk<LayerBackdrop>()
        val shell = mockk<LayerBackdrop>()
        // 竖屏前台 overlay 优先于 Scaffold 底层（上一级 Tab）
        assertSame(
            foreground,
            resolveDialogPageBackdropCapture(
                foregroundPageBackdrop = foreground,
                localPageBackdrop = local,
                shellPageBackdrop = shell,
            ),
        )
        assertSame(
            local,
            resolveDialogPageBackdropCapture(
                foregroundPageBackdrop = null,
                localPageBackdrop = local,
                shellPageBackdrop = shell,
            ),
        )
        assertSame(
            shell,
            resolveDialogPageBackdropCapture(
                foregroundPageBackdrop = null,
                localPageBackdrop = null,
                shellPageBackdrop = shell,
            ),
        )
        // 前台层预挂着但没盖住页面：不得采它，退回当前树
        assertSame(
            local,
            resolveDialogPageBackdropCapture(
                foregroundPageBackdrop = foreground,
                localPageBackdrop = local,
                shellPageBackdrop = shell,
                foregroundCoversPage = false,
            ),
        )
        // 双参：local 优先于 shell（Host 注入的当前页不可被 shell 底层盖住）
        assertSame(local, resolveDialogPageBackdropCapture(shell, local))
        assertSame(local, resolveDialogPageBackdropCapture(null, local))
        assertSame(shell, resolveDialogPageBackdropCapture(shell, null))
    }

    @Test
    fun sourceLock_dialogCaptureNeverPrefersTopBarOrMenuSample() {
        val backdrop = locateUnifiedSource("OverlayPageBackdropCapture.kt").readCode()
        val haze = locateUnifiedSource("FrostedChrome.kt").readCode()
        val overlay = locateUnifiedSource("UnifiedDialogOverlay.kt").readCode()
        assertTrue(
            "弹窗/面板页 Backdrop 捕获须集中在 glass/OverlayPageBackdropCapture.kt",
            backdrop.hasCode("internal fun resolveDialogPageBackdropCaptureAtCallSite()"),
        )
        val captureFn = backdrop
            .substringAfter("internal fun resolveDialogPageBackdropCaptureAtCallSite()")
        assertFalse(
            "弹窗 Backdrop 捕获禁止读 MenuSample/TopBar",
            captureFn.hasCode("LocalTopBarMenuSampleBackdrop") ||
                captureFn.hasCode("activeTopBarBackdrop") ||
                captureFn.hasCode("preferTopBar"),
        )
        assertTrue(
            "弹窗 Backdrop 须读前台 Page（竖屏 overlay）",
            captureFn.hasCode("activeForegroundPageContentBackdrop"),
        )
        assertFalse(
            "FrostedChrome 禁止再保留弹窗 Haze 捕获",
            haze.hasCode("fun resolveDialogPageHazeCapture") ||
                haze.hasCode("LocalPageContentHazeState"),
        )
        assertTrue(
            "弹窗背后糊须跟 overlay 压暗同一条 scrim 进度",
            overlay.hasCode("UnifiedOverlayDialogBackdropEffect(scrim.value)"),
        )
        val inject = overlay
            .substringAfter("UnifiedOverlayDialogBackdropEffect(scrim.value)")
            .substringBefore("BoxWithConstraints(")
        assertTrue(
            "Overlay 须清空 TopBar Local，禁止把 page 注入 MenuSample（Menu 模式）",
            inject.hasCode("LocalTopBarBackdrop provides null") &&
                inject.hasCode("LocalTopBarMenuSampleBackdrop provides null"),
        )
        assertFalse(
            "Overlay 禁止再注入 Haze Local",
            inject.hasCode("LocalTopBarHazeState") || inject.hasCode("LocalPageContentHazeState"),
        )
        assertTrue(
            "Overlay 只注入全页 Page Backdrop",
            inject.hasCode("LocalPageContentBackdrop provides entry.pageBackdrop"),
        )
    }

    @Test
    fun sourceLock_portraitOverlaysRegisterForegroundPageHost() {
        val host = locateUnifiedSource("PortraitForegroundPageCaptureHost.kt").readCode()
        assertTrue(
            "须存在 PortraitForegroundPageCaptureHost 并挂 layerBackdrop",
            host.hasCode("fun PortraitForegroundPageCaptureHost") &&
                host.hasCode("layerBackdrop") &&
                host.hasCode("activeForegroundPageContentBackdrop"),
        )
        val article = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ArticleDetailOverlay.kt")
            .takeIf { it.isFile }?.readCode()
            ?: File("../app/src/main/java/com/xmankevin/lightspot/ArticleDetailOverlay.kt").readCode()
        assertTrue(
            "ArticleDetailOverlay 须包 PortraitForegroundPageCaptureHost",
            article.hasCode("PortraitForegroundPageCaptureHost"),
        )
        val main = SourceGuard.readFamily("MainActivity.kt")
        assertTrue(
            "MainActivity 竖屏 L2/子栈/播客全屏须注册前台 Page Host",
            main.hasCode("PortraitForegroundPageCaptureHost") &&
                main.indexOf("PortraitForegroundPageCaptureHost") !=
                main.lastIndexOf("PortraitForegroundPageCaptureHost"),
        )
    }

    @Test
    fun shellChromeMatchingOrientation_rejectsStaleOrientation() {
        val shell = AdaptiveShellChromeState()
        shell.chromeOrientation = android.content.res.Configuration.ORIENTATION_LANDSCAPE
        assertTrue(shell.shellChromeMatchingOrientation(
            android.content.res.Configuration.ORIENTATION_LANDSCAPE,
        ) != null)
        assertTrue(shell.shellChromeMatchingOrientation(
            android.content.res.Configuration.ORIENTATION_PORTRAIT,
        ) == null)
    }

    @Test
    fun sourceLock_fixedHeightScroll_usesFoundationScrollStateNotPressOverflowOffset() {
        val src = locateUnifiedSource("HorizontalScrollFade.kt").readCode()
        val fn = src
            .let { KotlinAst.functionTail(it, "FixedHeightVerticalScrollWithFadeEdge") }
        assertTrue(
            "FixedHeight 必须委托 ScrollState 重载的 VerticalScrollWithFadeEdge",
            fn.hasCode("VerticalScrollWithFadeEdge("),
        )
        assertTrue(
            "参数须为 ScrollState（PressOverflow offset 会把内容起点顶到弹窗上缘）",
            fn.hasCode("scrollState: ScrollState") ||
                fn.lines().any { it.hasCode("ScrollState") && !it.hasCode("PressOverflow") },
        )
        assertFalse(
            "FixedHeight 禁止再吃 PressOverflowScrollState",
            fn.hasCode("PressOverflowScrollState"),
        )
        assertFalse(
            "FixedHeight 禁止自行 offset/-scrollState.value（须走 Foundation verticalScroll）",
            fn.hasCode("offset {") || fn.hasCode("-scrollState.value"),
        )
        assertFalse(
            "FixedHeight 禁止 mainAxisOverflow 扩边把开头画到标题/弹窗上缘",
            fn.hasCode("mainAxisOverflow"),
        )
        // ScrollState 重载：默认 clipToBounds；弹窗可 clipHorizontally=false 用 clipRect 仅裁上下
        val foundationScroll = src
            .substringAfter("fun VerticalScrollWithFadeEdge(\n    scrollState: ScrollState,")
            .substringBefore("\n/**\n * 纵滑 + 按压溢出")
        assertTrue(
            "Foundation 纵滑须 verticalScroll；水平裁切可切换 clipToBounds / clipRect",
            foundationScroll.hasCode("verticalScroll(scrollState)") &&
                foundationScroll.hasCode("clipToBounds()") &&
                foundationScroll.hasCode("clipHorizontally") &&
                foundationScroll.hasCode("clipRect("),
        )
        val fixedHeight = src
            .let { KotlinAst.functionTail(it, "FixedHeightVerticalScrollWithFadeEdge") }
        assertTrue(
            "弹窗 FixedHeight 默认 clipHorizontally=false，允许分页穿内容边距",
            fixedHeight.hasCode("clipHorizontally: Boolean = false") ||
                fixedHeight.hasCode("clipHorizontally = false"),
        )
        val dialog = locateUnifiedSource("UnifiedDialog.kt").readCode()
        assertFalse(
            "弹窗禁止 scroll 区 clickable（获焦 bringIntoView 顶内容）",
            dialog.hasCode(".clickable("),
        )
        assertTrue(
            "收起键盘须 Final 未消费抬手，禁止 detectTapGestures 抢输入栏选区",
            dialog.hasCode("unifiedDialogClearFocusOnUnconsumedTap") &&
                dialog.hasCode("PointerEventPass.Final") &&
                !dialog.hasCode("detectTapGestures"),
        )
        val body = dialog
            .substringAfter("private fun UnifiedDialogMeasuredScrollBody(")
            .substringBefore("\n/**\n * 统一对话框组件")
        assertFalse(
            "禁止 MeasuredScrollBody 用 placeRelativeWithLayer",
            body.hasCode("placeRelativeWithLayer"),
        )
        assertTrue(
            "内容区须在标题下方 placeRelative",
            body.hasCode("scrollPlaceable.placeRelative(0, y)"),
        )
        val overlay = locateUnifiedSource("UnifiedDialogOverlay.kt").readCode()
        val cardLayer = overlay
            .substringAfter("unifiedDialogCardWidth(")
            .substringBefore("content = entry.content")
        assertTrue(
            "超高时必须 TopCenter：Center 会把标题顶出卡片，内容开头落在弹窗上缘",
            cardLayer.hasCode("Alignment.TopCenter"),
        )
        assertFalse(
            "禁止 overlay 卡片 contentAlignment=Center（超高时内容开头对齐弹窗上缘）",
            cardLayer.hasCode("contentAlignment = Alignment.Center"),
        )
    }

    @Test
    fun sourceLock_dialogMeasuredBody_passesContentOverflows() {
        val dialog = locateUnifiedSource("UnifiedDialog.kt").readCode()
        val body = dialog
            .substringAfter("private fun UnifiedDialogMeasuredScrollBody(")
            .substringBefore("\n/**\n * 统一对话框组件")
        assertTrue(
            "MeasuredScrollBody 须把 contentOverflows 传给 FixedHeightVerticalScrollWithFadeEdge",
            body.hasCode("contentOverflows = contentOverflows") ||
                body.hasCode("contentOverflows ="),
        )
        assertTrue(
            "弹窗纵滑须 clipHorizontally=false，分页才能穿 24dp 内容边距到卡片边缘",
            body.hasCode("clipHorizontally = false"),
        )
        assertTrue(
            "须根据 intrinsic 高度判定 contentOverflows",
            body.hasCode("intrinsicContentPlaceable.height > scrollMaxHeightPx"),
        )
        assertTrue(
            "弹窗内容滚动须 rememberScrollState（禁 PressOverflow offset）",
            dialog.hasCode("rememberScrollState()") &&
                !dialog.hasCode("rememberPressOverflowScrollState()"),
        )
        assertTrue(
            "MeasuredScrollBody 滚动 state 类型须为 ScrollState",
            body.hasCode("scrollState: ScrollState"),
        )
    }

    @Test
    fun sourceLock_dialogChrome_usesButtonLikeStrokeAndStrongerEdgeLight() {
        val glass = locateUnifiedSource("UnifiedGlassSurface.kt").readCode()
        val surfaceFn = glass
            .substringAfter("internal fun UnifiedOverlaySurface(")
            .substringBefore("\n@Composable\nfun UnifiedGlassSurface(")
        assertTrue(
            "弹窗卡片须叠 UnifiedOverlayDialogChromeOverlays（描边 + 内部缘光）",
            surfaceFn.hasCode("UnifiedOverlayDialogChromeOverlays(shape)") &&
                surfaceFn.hasCode("LiquidGlassSolutionCStyle.Dialog"),
        )
        assertTrue(
            "缘光须与顶栏统一按钮同源 overlay，且强度/带宽大于按钮",
            glass.hasCode("UnifiedButtonEdgeLightingOverlay(") &&
                glass.hasCode("UnifiedDialogEdgeLightingStrength") &&
                glass.hasCode("UnifiedDialogEdgeLightingBandHeight") &&
                glass.hasCode("unifiedDialogChromeBorderColor()"),
        )
        val chrome = locateUnifiedSource("FrostedChrome.kt").readCode()
        assertTrue(chrome.hasCode("val UnifiedDialogChromeBorderWidth = 1.dp"))
        assertTrue(chrome.hasCode("internal const val UnifiedDialogEdgeLightingStrength = 1.38f"))
        val edge = locateUnifiedSource("UnifiedButtonEdgeLightingOverlay.kt").readCode()
        assertTrue(
            "缘光强度须允许弹窗超过 1",
            edge.hasCode("UnifiedEdgeLightingStrengthMax"),
        )
        assertFalse(
            "禁止弹窗缘光再被压回 1",
            edge.hasCode("strength.coerceIn(0f, 1f)"),
        )
    }

    @Test
    fun overlayChromeStrokeTiers_menuIsBetweenButtonAndDialog() {
        assertTrue(UnifiedButtonBorderWidth < UnifiedMenuChromeBorderWidth)
        assertTrue(UnifiedMenuChromeBorderWidth < UnifiedDialogChromeBorderWidth)
        assertEquals(0.5.dp, UnifiedButtonBorderWidth)
        assertEquals(0.75.dp, UnifiedMenuChromeBorderWidth)
        assertEquals(1.dp, UnifiedDialogChromeBorderWidth)
        assertTrue(1f < UnifiedMenuEdgeLightingStrength)
        assertTrue(UnifiedMenuEdgeLightingStrength < UnifiedDialogEdgeLightingStrength)
        assertEquals(1.19f, UnifiedMenuEdgeLightingStrength, 0f)
        assertEquals(1.38f, UnifiedDialogEdgeLightingStrength, 0f)
        assertTrue(TopBarHomeSearchRowHeight < UnifiedMenuEdgeLightingBandHeight)
        assertTrue(UnifiedMenuEdgeLightingBandHeight < UnifiedDialogEdgeLightingBandHeight)
        assertEquals(52.dp, UnifiedMenuEdgeLightingBandHeight)
        assertEquals(64.dp, UnifiedDialogEdgeLightingBandHeight)
    }

    @Test
    fun sourceLock_panelChrome_usesDialogStrokeAndDropsOwnBorder() {
        val panel = locateAppSource("ui/components/UnifiedPanel.kt").readCode()
        assertTrue(
            "统一面板须叠弹窗档描边 + 缘光",
            panel.hasCode("UnifiedOverlayDialogChromeOverlays(sheetShape)"),
        )
        assertTrue(
            "ModalBottomSheet 须 AABB clip（asSdfVisibleClipShape），禁止用真圆角 Outline 硬裁描边",
            panel.hasCode("sheetShape.asSdfVisibleClipShape()") &&
                panel.hasCode("shape = sheetClipShape"),
        )
        assertFalse(
            "禁止面板再画 outlineVariant 自有描边",
            panel.hasCode("outlineVariant.copy(alpha = 0.7f)"),
        )
        assertFalse(
            "禁止面板 sheet 再走 Material border(1.dp)",
            panel.hasCode(".border(1.dp, panelBorderColor"),
        )
        val glass = locateUnifiedSource("UnifiedGlassSurface.kt").readCode()
        assertTrue(
            "Panel 玻璃层须走统一描边档（不再 clip+outlineVariant）",
            glass.hasCode("usesUnifiedOverlayChromeStroke()"),
        )
    }

    @Test
    fun sourceLock_menuChrome_usesMidTierStrokeAndEdgeLight() {
        val menu = locateUnifiedSource("UnifiedMenu.kt").readCode()
        assertTrue(
            "菜单背板须叠菜单档描边 + 缘光",
            menu.hasCode("UnifiedOverlayChromeOverlays(MenuShape, OverlayChromeStrokeTier.Menu)"),
        )
        assertFalse(
            "禁止菜单再画 outlineVariant 自有描边",
            menu.hasCode("outlineVariant.copy(alpha = 0.7f)"),
        )
        val chrome = locateUnifiedSource("FrostedChrome.kt").readCode()
        assertTrue(chrome.hasCode("fun unifiedMenuChromeBorderColor()"))
        assertTrue(chrome.hasCode("Color.White.copy(alpha = 0.28f)"))
        assertTrue(chrome.hasCode("scheme.onSurface.copy(alpha = 0.14f)"))
        val interactive = SourceGuard.readUnifiedInteractiveChromeFamily()
        val menuTuning = interactive
            .substringAfter("val UnifiedMenuPanelChromeTuning = UnifiedInteractiveChromeTuning(")
            .substringBefore("val UnifiedSelectableTagLargeChromeTuning")
        assertTrue(
            "菜单 InteractiveChrome 不得再画静止缘光（避免与 overlay 双叠）",
            menuTuning.hasCode("edgeLighting = false"),
        )
    }

    @Test
    fun sourceLock_dialogUsesActivityOverlay_withBackdropCapture() {
        val dialog = locateUnifiedSource("UnifiedDialog.kt").readCode()
        val overlay = locateUnifiedSource("UnifiedDialogOverlay.kt").readCode()
        assertTrue(
            "必须存在 Activity 同窗 UnifiedDialogOverlayLayer（方案 C LayerBackdrop 跨窗会采错）",
            overlay.hasCode("fun UnifiedDialogOverlayLayer"),
        )
        assertTrue(
            "UnifiedDialog 必须走 UnifiedDialogHost（优先 overlay）",
            dialog.hasCode("UnifiedDialogHost("),
        )
        assertTrue(
            "背板捕获须走 resolveDialogPageBackdropCaptureAtCallSite（横竖同一全页链）",
            dialog.hasCode("resolveDialogPageBackdropCaptureAtCallSite("),
        )
        assertFalse(
            "禁止再走 resolveDialogPageHazeCapture",
            dialog.hasCode("resolveDialogPageHazeCapture("),
        )
        assertTrue(
            "默认宽须 unifiedDialogCardWidth，禁止 0.9f 拉满",
            overlay.hasCode("unifiedDialogCardWidth") && !overlay.hasCode("fillMaxWidth(0.9f)"),
        )
    }

    @Test
    fun sourceLock_dialogAbovePanelWindow_isImeTarget_andFieldPaintsAboveChrome() {
        val overlay = locateUnifiedSource("UnifiedDialogOverlay.kt").readCode()
        val above = overlay.substringAfter("fun UnifiedDialogAbovePanelWindow(")
        assertTrue(
            "面板上的弹窗窗口必须能成为输入法目标",
            above.hasCode("applyUnifiedDialogAbovePanelTextInput()"),
        )
        assertFalse(
            "面板上的弹窗窗口不能 requestFocus，否则会抢走键盘收起动画",
            above.hasCode("composeView.requestFocus()"),
        )
        assertTrue(
            "返回键进这扇焦点窗口后，仍要能收键盘或关弹窗",
            above.hasCode("LocalOnBackPressedDispatcherOwner provides dialog") &&
                overlay.hasCode("fun DialogAbovePanelBackHandler("),
        )
        assertTrue(
            "键盘弹出后卡片要让出输入法高度",
            above.hasCode("Modifier.imePadding()") || overlay.hasCode("imePadding()"),
        )
        val effects = locateUnifiedSource("UnifiedDialogWindowEffects.kt").readCode()
        val textInput = KotlinAst.functionTail(effects, "applyUnifiedDialogAbovePanelTextInput")
        assertTrue(textInput.hasCode("clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)"))
        assertTrue(textInput.hasCode("clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)"))
        assertFalse(textInput.hasCode("addFlags("))
        assertTrue(textInput.hasCode("SOFT_INPUT_ADJUST_NOTHING"))
        assertFalse(textInput.hasCode("SOFT_INPUT_ADJUST_RESIZE"))
        val imeHideOnWindow = KotlinAst.functionTail(effects, "hideImeAnimatedOnOwnWindow")
        assertTrue(
            "取消发生在面板组合里，必须先用弹窗登记的窗口，不能先落到 Activity",
            imeHideOnWindow.hasCode("activeDialogImeWindow") &&
                imeHideOnWindow.indexOf("activeDialogImeWindow") < imeHideOnWindow.indexOf("findHostActivityWindow()"),
        )
        assertFalse(
            "禁止反射系统隐藏字段找窗口",
            effects.hasCode("getDeclaredField(\"mWindow\")"),
        )
        assertTrue(
            "必须走 InputMethodManager.hideSoftInputFromWindow；insetsController.hide(ime) 在这台设备上会被当成已经收起而作废",
            imeHideOnWindow.hasCode("hideSoftInputFromWindow(token, 0)"),
        )
        assertFalse(
            "禁止 insetsController.hide(ime)：ADJUST_NOTHING 窗口会被 PHASE_CLIENT_ALREADY_HIDDEN 取消",
            imeHideOnWindow.hasCode("insetsController?.hide(") ||
                imeHideOnWindow.hasCode("WindowInsetsCompat.Type.ime()"),
        )
        assertFalse(
            "禁止把弹窗标成不接收触摸：点击会漏到面板，面板会被关掉或点了没反应",
            overlay.hasCode("FLAG_NOT_TOUCHABLE") ||
                overlay.hasCode("releaseDialogImeWindowTouches()") ||
                overlay.hasCode("delay(holdMs)"),
        )
        assertTrue(
            "面板上的弹窗窗口要登记给收键盘用，销毁时注销",
            above.hasCode("registerDialogImeWindow(window)") &&
                above.hasCode("unregisterDialogImeWindow(window)"),
        )
        assertFalse(
            "禁止 setTag：generateViewId 不是应用资源 id，打开弹窗会直接闪退",
            effects.hasCode("setTag(") || effects.hasCode("generateViewId("),
        )
        val dialog = locateUnifiedSource("UnifiedDialog.kt").readCode()
        val imeHide = KotlinAst.functionTail(dialog, "hideDialogImeThenClearFocus")
        assertTrue(
            "收键盘必须在清焦点之前",
            dialog.hasCode("hideImeAnimatedOnOwnWindow()") &&
                imeHide.indexOf("hideImeAnimatedOnOwnWindow()") < imeHide.indexOf("focusManager.clearFocus()"),
        )
        val closeDialog = dialog
            .substringAfter("val closeDialog: () -> Unit = {")
            .substringBefore("overlayState?.let")
        assertFalse(
            "取消不能先清焦点",
            closeDialog.hasCode("clearFocus()"),
        )
        assertFalse(
            "取消不能等键盘收完再关弹窗",
            dialog.hasCode("awaitDialogImeHiddenThen"),
        )
        val scrollBody = KotlinAst.functionTail(dialog, "UnifiedDialogMeasuredScrollBody")
        assertTrue(
            "输入栏溢层留在滚动内容里，上滑后由标题和渐隐盖住",
            scrollBody.hasCode("DialogFieldOverflowHost") &&
                scrollBody.hasCode("placeRelative(0, y, 1f)"),
        )
        val fieldOverflow = locateUnifiedSource("chrome/DialogFieldOverflowHost.kt").readCode()
        assertTrue(fieldOverflow.hasCode("zIndex(UnifiedInteractiveChromeElevatedZIndex)"))
        assertTrue(
            "整颗输入栏跟着占位锚点走，禁止再单独平移光晕",
            fieldOverflow.hasCode("portaled()") && fieldOverflow.hasCode(".offset { sink.fieldPosition }"),
        )
        assertFalse(
            "光标圆环必须留在输入栏里，禁止再按另一套坐标重画",
            fieldOverflow.hasCode("UnifiedTextFieldInLayerHandles("),
        )
        val form = locateUnifiedSource("chrome/UnifiedInteractiveChromeForm.kt").readCode()
        val host = KotlinAst.functionTail(form, "UnifiedFormFieldChromeHost")
        assertTrue(host.hasCode("LocalDialogFieldOverflowStore"))
        assertTrue(host.hasCode("movableContentOf"))
        val input = locateUnifiedSource("UnifiedTextField.kt").readCode()
        assertTrue(
            "光标圆环跟光标画在同一颗输入栏里",
            input.hasCode("visible = focused,"),
        )
        val panel = SourceGuard.locate(
            "ui/business/panel/HeapIndexPanelContent.kt",
        ).readCode()
        assertTrue(
            "议题目录更名要带上合并来源或更换来源的组名",
            panel.hasCode("renameDialogInitialTitle(") &&
                panel.hasCode("mergeSourceHeapId = mergeSourceHeapId") &&
                panel.hasCode("moveSourceHeapId = moveSourceHeapId"),
        )
    }

    @Test
    fun sourceLock_overlayCardAlphaDoesNotUseModulateAlpha() {
        val overlay = locateUnifiedSource("UnifiedDialogOverlay.kt").readCode()
        val cardLayer = overlay
            .substringAfter("// 退场中仍绘制卡片")
            .substringBefore("UnifiedMenuOverlayLayer(")
        assertFalse(
            "卡片禁止 ModulateAlpha：方案 B Haze 背板会采空（菜单/面板无此层故正常）",
            cardLayer.hasCode("CompositingStrategy.ModulateAlpha") ||
                overlay.hasCode("import androidx.compose.ui.graphics.CompositingStrategy"),
        )
        assertTrue(
            "进退场仍用 graphicsLayer alpha/scale",
            cardLayer.hasCode("alpha = progress") &&
                cardLayer.hasCode("scaleX = cardScale"),
        )
    }

    private fun locateUnifiedSource(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")

    private fun locateAppSource(relativeFromLightspot: String): File =
        SourceGuard.locate(relativeFromLightspot)
}
