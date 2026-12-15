package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedTextFieldHandleInteraction
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedFormFieldChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedFormFieldChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedPaneDividerHandleChrome
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedPaneDividerHandleChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeOuterTransform
import com.xmankevin.lightspot.ui.unified.chrome.updateInteractiveChromePanelFingerState
/**
 * 统一输入栏：chrome 不得与 TextField 抢手势，否则无法选区 / 移动光标。
 */
class FormFieldPointerSelectionGuardTest {

    @Test
    fun formFieldChrome_observesFinalPass_withoutOwningGesture() {
        val chrome = locate("UnifiedInteractiveChrome.kt")
        val observer = chrome
            .substringAfter("fun Modifier.unifiedInteractiveChromeFormFieldPointerObserver(")
            .substringBefore("\nfun UnifiedFormFieldChromeHost(")
        assertTrue(observer.hasCode("PointerEventPass.Final"))
        assertFalse(observer.hasCode("awaitEachGesture"))
        assertFalse(observer.hasCode("PointerEventPass.Initial"))
        assertFalse(observer.hasCode("consume("))
        assertTrue(observer.hasCode("scaleState.isPressed"))
        assertTrue(observer.hasCode("updateInteractiveChromePanelFingerState"))
        assertTrue(observer.hasCode("handleInteraction?.dragging"))
        val tuning = chrome
            .substringAfter("val UnifiedFormFieldChromeTuning")
            .substringBefore("\nval UnifiedPaneDividerHandleChromeTuning")
        assertFalse(
            "输入栏背板须保留跟手形变位移，禁止 suppressPressTransform",
            tuning.hasCode("suppressPressTransform = true"),
        )
        assertTrue(tuning.hasCode("pressGlow = true"))
        assertTrue(tuning.hasCode("edgeLighting = true"))
        val host = chrome
            .substringAfter("fun UnifiedFormFieldChromeHost(")
            .substringBefore("\nfun UnifiedPaneDividerHandleChrome(")
        assertTrue(host.hasCode("unifiedInteractiveChromeOuterTransform"))
        assertTrue(
            "字与胶囊须同一 OuterTransform，禁止只给背板形变、文字留在未变换层",
            !host.hasCode("elevateEnabled = false") &&
                host.indexOf("unifiedInteractiveChromeOuterTransform") < host.indexOf("content()"),
        )
        assertTrue(host.hasCode("collectIsFocusedAsState"))
        assertTrue(host.hasCode("UnifiedFormFieldSelectionPolicyHost"))
        assertTrue(host.hasCode("LocalTextSelectionColors provides if (focused)"))
        assertFalse(host.hasCode("LocalUnifiedTextFieldInLayerHandleColor"))
        assertTrue(host.hasCode("LocalUnifiedTextFieldHandleInteraction"))
        assertFalse(
            "聚焦后把手不得再跟形变/光晕显隐切换",
            host.hasCode("derivedStateOf") || host.hasCode("FieldSelectionChromeActive"),
        )
        assertFalse(
            "禁止再谎称窗口失焦：会关掉系统光标",
            host.hasCode("LocalWindowInfo"),
        )
        assertFalse(chrome.hasCode("class UnifiedTextFieldUnfocusedWindowInfo"))
        assertFalse(chrome.hasCode("fun unifiedInteractiveChromeFieldIsTransforming("))
        assertFalse(chrome.hasCode("fun unifiedInteractiveChromeFieldSelectionChromeActive("))
        assertFalse(chrome.hasCode("fun unifiedInteractiveChromeGlowReleasing("))
        assertFalse(chrome.hasCode("LocalUnifiedTextFieldChromeTransforming"))
        assertTrue(SourceGuard.readRaw("ui/unified/chrome/UnifiedInteractiveChrome.kt").contains("颜色跟随光标"))
    }

    @Test
    fun unifiedTextField_fillsEditableSlot_andDoesNotAutoRequestPermissions() {
        val field = locate("UnifiedTextField.kt")
        assertTrue(field.hasCode("fun UnifiedTextFieldEditableSlot("))
        assertTrue(field.hasCode("fun rememberSyncedTextFieldValue("))
        assertTrue(field.hasCode("if (latestExternal.value != text && echoed != text)"))
        assertTrue(field.hasCode("minWidth = width"))
        assertTrue(field.hasCode("maxHeight = if (singleLine)"))
        assertTrue(field.hasCode("Constraints.Infinity"))
        assertTrue(field.hasCode("fun UnifiedTextFieldInput("))
        assertTrue(field.hasCode("unifiedTextFieldHandleColorFromCursorBrush(cursorBrush)"))
        assertTrue(field.hasCode("UnifiedTextFieldInLayerHandles("))
        assertTrue(field.hasCode("Modifier.matchParentSize()"))
        assertTrue(field.hasCode("onTextLayout"))
        assertFalse(field.hasCode("LocalUnifiedTextFieldChromeTransforming"))
        assertFalse(field.hasCode("cursorBlinkOn"))
        assertFalse(field.hasCode("LocalWindowInfo"))
        assertFalse(field.hasCode("RequestMultiplePermissions"))
        val summary = locateFromApp("ui/business/SummaryCard.kt")
        assertTrue(
            "摘要关键词栏必须走统一输入内核，禁止自写 BasicTextField",
            summary.hasCode("UnifiedTextFieldInput("),
        )
        assertFalse(summary.hasCode("BasicTextField("))
        assertFalse(summary.hasCode("UnifiedTextFieldInLayerHandles("))
        val handles = locate("UnifiedTextFieldInLayerHandles.kt")
        assertTrue(handles.hasCode("fun UnifiedTextFieldInLayerHandles("))
        assertTrue(handles.hasCode("detectDragGestures"))
        assertTrue(handles.hasCode("PointerEventPass.Initial"))
        assertTrue(handles.hasCode("Stroke("))
        assertTrue(handles.hasCode("UnifiedTextFieldInLayerHandleVisualSize = 20.dp"))
        assertTrue(handles.hasCode("UnifiedTextFieldInLayerHandleStroke = 2.5.dp"))
        assertTrue(handles.hasCode("UnifiedTextFieldInLayerHandleTouchTarget = 48.dp"))
        assertTrue(handles.hasCode("UnifiedTextFieldInLayerHandleGapBelowCaret = 3.dp"))
        assertTrue(handles.hasCode("textOriginY + cursorBottomY + gapBelowCaretPx"))
        assertTrue(handles.hasCode("fun unifiedTextFieldDrawnCursorCenterX("))
        assertTrue(handles.hasCode("contentAlignment = Alignment.TopCenter"))
        assertTrue(handles.hasCode("fun unifiedTextFieldInLayerHandleTextOriginY("))
        assertTrue(handles.hasCode("fun unifiedTextFieldHandleColorFromCursorBrush("))
        assertFalse(handles.hasCode("LocalUnifiedTextFieldInLayerHandleColor"))
        assertFalse(handles.hasCode("Popup("))
    }

    @Test
    fun unifiedTextField_handleDragHapticAndSolidCenterFill() {
        val handles = locate("UnifiedTextFieldInLayerHandles.kt")
        assertTrue(
            "拖动把手跨字符边界须给系统文本选择器同源线性马达弱振动",
            handles.hasCode("haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)"),
        )
        assertTrue(
            "振动须以字符偏移变化为门（非逐像素）",
            handles.hasCode("if (next != current.start)"),
        )
        assertTrue(
            "选区右把手同样按偏移变化给振动",
            handles.hasCode("if (next != current.end)"),
        )
        assertTrue(
            "圆环中心须实心填充（亮/暗主题自适应 surface），与外层蓝色环组成两层",
            handles.hasCode("MaterialTheme.colorScheme.surface"),
        )
        assertTrue(
            "中心填充须画到描边内缘（fillRadius = strokeRadius - strokePx / 2f）",
            handles.hasCode("val fillRadius = strokeRadius - strokePx / 2f"),
        )
        val disk = KotlinAst.functionTail(handles, "TextFieldHandleDisk")
        assertTrue(
            "中心填充层必须存在且先于外层环绘制",
            disk.hasCode(
                "drawCircle(color = fill, radius = fillRadius, center = center, blendMode = BlendMode.Src) } " +
                    "drawCircle(color = color, radius = strokeRadius, center = center, style = Stroke(width = strokePx))",
            ),
        )
        assertTrue(
            "层内与内联两处把手都画同一颗圆环，中心填充传入主题 surface",
            handles.hasCode("TextFieldHandleDisk(color = color, fill = centerFillColor, strokePx = strokePx)") &&
                handles.hasCode("TextFieldHandleDisk(color = slot.color, fill = slot.fill, strokePx = strokePx)"),
        )
    }

    @Test
    fun mainSource_basicTextFieldOnlyInsideUnifiedTextFieldInput() {
        val root = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot")
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.name != "UnifiedTextField.kt" }
            .filter { it.readCode().hasCode("BasicTextField(") }
            .map { it.relativeTo(root).path }
            .toList()
        assertTrue(
            "业务/弹窗/面板禁止自写 BasicTextField，须走 UnifiedFormField / UnifiedSearchField / UnifiedTextFieldInput：${hits.joinToString()}",
            hits.isEmpty(),
        )
    }

    @Test
    fun homeSearchField_doesNotStealPressWithDetectTapGestures() {
        val home = locateFromApp("ui/screens/HomeScreen.kt")
        assertFalse(
            "顶栏搜索不得再用 detectTapGestures 吃掉选区/光标",
            home.hasCode("detectTapGestures"),
        )
        val dialog = locateFromApp("ui/unified/UnifiedDialog.kt")
        assertTrue(dialog.hasCode("unifiedDialogClearFocusOnUnconsumedTap"))
        assertFalse(dialog.hasCode("detectTapGestures"))
        val rss = locateFromApp("ui/screens/RssSettingsScreen.kt")
        val addDialog = rss.substringAfter("title = \"添加 RSS 订阅\"").substringBefore("title = \"编辑 RSS 订阅\"")
        assertFalse(
            "RSS 弹窗不得在 modifier 上 awaitFirstDown 后无条件清焦点",
            addDialog.hasCode("awaitFirstDown"),
        )
    }

    private fun locate(name: String): String =
        SourceGuard.readFamily(
            if (name.contains("/")) name else "ui/unified/$name",
        )


    private fun locateFromApp(relative: String): String = SourceGuard.readFamily(relative)
}
