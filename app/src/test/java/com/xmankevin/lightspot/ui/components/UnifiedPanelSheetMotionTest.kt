package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import androidx.compose.animation.core.TweenSpec
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
class UnifiedPanelSheetMotionTest {

    @Test
    fun sheetMotionSpec_matchesExpandDurationAndIsTween() {
        val spec = UnifiedPanelSheetMotionSpec
        assertTrue(spec is TweenSpec)
        val tween = spec as TweenSpec
        assertEquals(UnifiedPanelExpandAnimationDurationMs.toInt(), tween.durationMillis)
    }

    @Test
    fun unifiedPanel_appliesSymmetricMotionAfterModalBottomSheet() {
        val source = File(
            "src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt",
        ).takeIf { it.isFile }?.readCode()
            ?: File(
                "app/src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt",
            ).readCode()
        assertTrue(source.hasCode("ModalBottomSheet("))
        assertTrue(source.hasCode("sheetState.applyUnifiedPanelSymmetricMotionSpecs()"))
        // 掉帧优化后父级不再每帧重组：须持续覆写，否则遮罩点击 hide 会读到 FastEffects
        assertTrue(
            com.xmankevin.lightspot.test.guard.SourceGuard.readRaw("ui/components/UnifiedPanel.kt")
                .contains("M3 ModalBottomSheet 子树重组时会把 hideMotionSpec"),
        )
        assertTrue(source.hasCode("delay(32)"))
    }

    @Test
    fun contentHeight_sizesTheSheetInTheSameLayout() {
        val source = File(
            "src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt",
        ).takeIf { it.isFile }?.readCode()
            ?: File(
                "app/src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt",
            ).readCode()
        assertTrue(source.hasCode("UnifiedAnimateUnclippedContentHeight("))
        assertTrue(source.hasCode("clipToAnimatedHeight = true"))
    }

    @Test
    fun reshow_skipped_whileExpandAnimationRunning() {
        assertFalse(
            unifiedPanelSheetNeedsReshowWhileHostVisible(
                isVisible = false,
                isAnimationRunning = true,
                targetValue = SheetValue.Expanded,
            ),
        )
    }

    @Test
    fun reshow_skipped_whenTargetAlreadyExpandedEvenIfNotYetVisible() {
        // 动画尚未把 currentValue 推离 Hidden，但目标已是 Expanded
        assertFalse(
            unifiedPanelSheetNeedsReshowWhileHostVisible(
                isVisible = false,
                isAnimationRunning = false,
                targetValue = SheetValue.Expanded,
            ),
        )
    }

    @Test
    fun reshow_whenTrulyResetToHidden() {
        assertTrue(
            unifiedPanelSheetNeedsReshowWhileHostVisible(
                isVisible = false,
                isAnimationRunning = false,
                targetValue = SheetValue.Hidden,
            ),
        )
    }
}
