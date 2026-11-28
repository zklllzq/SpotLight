package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.ui.unified.fade.resolveUnifiedPanelScrollViewportHeightPx
import com.xmankevin.lightspot.ui.unified.fade.resolveUnifiedPanelSheetHeightPx
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** BUG#5：短内容面板紧贴高度 + 最小 200dp。 */
class UnifiedPanelHeightTest {

    @Test
    fun scrollViewport_shortContent_usesIntrinsicNotMax() {
        assertEquals(120, resolveUnifiedPanelScrollViewportHeightPx(120, 800))
    }

    @Test
    fun scrollViewport_longContent_capsAtMax() {
        assertEquals(800, resolveUnifiedPanelScrollViewportHeightPx(2_000, 800))
    }

    @Test
    fun scrollViewport_neverNegative() {
        assertEquals(0, resolveUnifiedPanelScrollViewportHeightPx(-10, 800))
    }

    @Test
    fun sheetHeight_shortContent_coercesToMin() {
        assertEquals(200, resolveUnifiedPanelSheetHeightPx(150, minSheetHeightPx = 200, maxSheetHeightPx = 900))
    }

    @Test
    fun sheetHeight_tallContent_coercesToMax() {
        assertEquals(900, resolveUnifiedPanelSheetHeightPx(1_200, minSheetHeightPx = 200, maxSheetHeightPx = 900))
    }

    @Test
    fun sheetHeight_midContent_unchanged() {
        assertEquals(420, resolveUnifiedPanelSheetHeightPx(420, minSheetHeightPx = 200, maxSheetHeightPx = 900))
    }

    @Test
    fun sourceLock_noTextInputPanelNeverTakesFocus_backForwardedToPanel() {
        val panel = SourceGuard.read("ui/components/UnifiedPanel.kt")
        val sheet = SourceGuard.read("ui/components/UnifiedPanelDragSheet.kt")
        val policy = sheet.let { KotlinAst.functionTail(it, "applyUnifiedPanelNoTextInputPolicy") }
        assertTrue(
            "无输入框面板窗口全程不取焦点：收起动画中途换焦点窗口会收走 IME 动画控制权，键盘闪一下",
            policy.hasCode("addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)"),
        )
        assertFalse(
            "不可取焦点时不得叠 FLAG_ALT_FOCUSABLE_IM（两者同设反而可成为输入法目标），也不得中途交还焦点",
            policy.hasCode("FLAG_ALT_FOCUSABLE_IM") || sheet.hasCode("clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)"),
        )
        assertTrue(
            "M3 弹出层整体 imePadding：须屏蔽 IME 高度，否则输入法收起途中拉起会两次拉起",
            policy.hasCode(".setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE)") ||
                sheet.hasCode(".setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE)"),
        )
        assertTrue(
            "面板窗口绑定时无条件套用不取焦点策略（无「含输入框」空分支）",
            panel.hasCode("window.applyUnifiedPanelNoTextInputPolicy()") && !panel.hasCode("containsTextInput"),
        )
        assertTrue(
            "面板窗口不取焦点时返回键落在宿主，须转交面板窗口自己的返回分发",
            panel.hasCode("UnifiedBackHandler(enabled = sheetInComposition)") &&
                panel.hasCode("dispatcher.onBackPressed()") &&
                panel.hasCode("LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher"),
        )
        assertTrue(
            "IME 动画回调须在面板窗口截停，Compose 收不到逐帧 IME 高度",
            sheet.hasCode("WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP)"),
        )
        val visibleEffect = panel.substringAfter("LaunchedEffect(visible) {")
            .substringBefore("LaunchedEffect(dismissRequested)")
        assertFalse(
            "禁止等输入法收完再拉起：会撞上系统取消收起动画，键盘闪一下",
            visibleEffect.hasCode("awaitUnifiedPanelIme") || panel.hasCode("UnifiedPanelImeSettleTimeoutMs"),
        )
    }

    @Test
    fun noFocusGate_armsBeforeSheetShow_andClaimsDialogWindowOnly() {
        assertTrue(unifiedPanelGateClaimsWindowType(android.view.WindowManager.LayoutParams.TYPE_APPLICATION))
        assertFalse(unifiedPanelGateClaimsWindowType(android.view.WindowManager.LayoutParams.TYPE_APPLICATION_PANEL))
        val panel = SourceGuard.read("ui/components/UnifiedPanel.kt")
        val beforeSheet = panel.substringBefore("        ModalBottomSheet(")
        assertTrue(
            "M3 Dialog 先 addView 后组合内容：须在 ModalBottomSheet 之前登记，窗口加入前即不可取焦点（事后补标志会先抢焦点 57ms，键盘闪一下）",
            beforeSheet.hasCode("UnifiedPanelNoFocusWindowGate.arm()") &&
                beforeSheet.substringAfterLast("UnifiedPanelNoFocusWindowGate.arm()").hasCode("disarm(token)"),
        )
        val gate = SourceGuard.read("ui/components/UnifiedPanelNoFocusWindowGate.kt")
        assertTrue(gate.hasCode("params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE"))
    }

    @Test
    fun homeTagPanel_groupsByTopicOnlyWhenClassifyEnabledAndCompleted() {
        assertTrue(
            com.xmankevin.lightspot.ui.screens.homeTopicTagPanelUsesTopics(
                com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED,
                com.xmankevin.lightspot.data.prefs.ModelChoice.CLOUD_ONLY,
            ),
        )
        assertFalse(
            "关掉「AI 分类」后旧分类数据仍在，不得再按主题分组",
            com.xmankevin.lightspot.ui.screens.homeTopicTagPanelUsesTopics(
                com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED,
                com.xmankevin.lightspot.data.prefs.ModelChoice.DISABLED,
            ),
        )
        assertFalse(
            com.xmankevin.lightspot.ui.screens.homeTopicTagPanelUsesTopics(
                "idle",
                com.xmankevin.lightspot.data.prefs.ModelChoice.CLOUD_ONLY,
            ),
        )
    }

    @Test
    fun sourceLock_scrollViewportWrapsSingleVisibleContent() {
        val host = SourceGuard.read("ui/unified/fade/HorizontalScrollFade.kt")
            .let { KotlinAst.functionTail(it, "UnifiedPanelMeasuredScrollFadeHost") }
        assertTrue(
            "视口 = min(可见内容, 上限)：滚动容器自身包住内容",
            host.hasCode(".heightIn(max = scrollableMaxHeight)") && host.hasCode("wrapContentHeight = true"),
        )
        assertFalse(
            "禁止另组隐藏探针：密集标签组合两遍拖慢拉起，且探针分页停在初始页跟不了高",
            host.hasCode("subcompose(\"intrinsic\")") || host.hasCode("SubcomposeLayout("),
        )
    }
}
