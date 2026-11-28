package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedDialogMotionTest {

    @Test
    fun coveredParent_matchesPanelAndDialogBehindPage() {
        val policy = com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
        assertEquals("子页盖住父级的缩放须与面板 / 弹窗背后页面同值", UnifiedDialogBehindPageScale, policy.COVER_SCALE, 0f)
        assertEquals("子页盖住父级的遮罩须与面板 / 弹窗遮罩同值", com.xmankevin.lightspot.ui.unified.chrome.UnifiedOverlayBackdropScrimAlpha, policy.COVER_SCRIM, 0f)
        assertEquals("缩放时长须与面板 / 弹窗背后页面同值", UnifiedDialogEnterMotionMs, policy.COVER_SCALE_MS)
        assertEquals(UnifiedDialogBehindPageEasing, FluxEasingEmphasized)
    }

    @Test
    fun coveredParent_dimFadesWithScaleBothWays() {
        val src = com.xmankevin.lightspot.test.guard.SourceGuard.read("ui/unified/FluxCoverMotion.kt")
        val body = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(src, "fluxCovered")
        assertTrue(
            "父级压暗进入、返回都须与缩放同一条 460ms 强调曲线渐变",
            body.hasCode("val spec = tween<Float>(FluxFrameMotionPolicy.COVER_SCALE_MS, easing = FluxEasingEmphasized)") &&
                body.hasCode("launch { scale.animateTo(targetScale, spec) }") &&
                body.hasCode("launch { dim.animateTo(targetDim, spec) }"),
        )
    }

    @Test
    fun enterEasing_overshootsPastOne() {
        val easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
        var peak = 0f
        var t = 0f
        while (t <= 1f) {
            peak = maxOf(peak, easing.transform(t))
            t += 0.02f
        }
        assertTrue("弹簧曲线应超过 1，实际峰值 $peak", peak > 1.02f)
        assertEquals(0f, easing.transform(0f), 0.001f)
        assertEquals(1f, easing.transform(1f), 0.001f)
    }

    @Test
    fun cardScale_keepsFloorAndFollowsMotion() {
        assertEquals(0.85f, dialogCardScale(0f), 0.001f)
        assertEquals(1f, dialogCardScale(1f), 0.001f)
        assertTrue(dialogCardScale(1.2f) > 1f)
    }

    @Test
    fun behindPage_settlesAt097WithoutPassingIt() {
        assertEquals(1f, dialogBehindPageScale(0f), 0.001f)
        assertEquals(0.97f, dialogBehindPageScale(1f), 0.001f)
        assertEquals(0.97f, dialogBehindPageScale(1.4f), 0.001f)
        assertEquals(0.985f, dialogBehindPageScale(0.5f), 0.001f)
    }

    @Test
    fun panelAndDialogScales_stack() {
        assertEquals(0.97f, stackedBehindPageScale(dialogProgress = 1f, panelProgress = 0f), 0.001f)
        assertEquals(0.97f, stackedBehindPageScale(dialogProgress = 0f, panelProgress = 1f), 0.001f)
        assertEquals(0.97f * 0.97f, stackedBehindPageScale(dialogProgress = 1f, panelProgress = 1f), 0.001f)
        assertEquals(1f, stackedBehindPageScale(0f, 0f), 0.001f)
    }

    @Test
    fun translation_isTwentyTwoPercentTowardTriggerThenReturns() {
        val trigger = Offset(100f, 40f)
        val center = Offset(0f, 0f)
        val start = dialogEnterTranslationPx(trigger, center, motion = 0f)
        assertEquals(22f, start.x, 0.001f)
        assertEquals(8.8f, start.y, 0.001f)
        val settled = dialogEnterTranslationPx(trigger, center, motion = 1f)
        assertEquals(0f, settled.x, 0.001f)
        assertEquals(0f, settled.y, 0.001f)
        val overshoot = dialogEnterTranslationPx(trigger, center, motion = 1.5f)
        assertTrue(overshoot.x < 0f)
        assertEquals(Offset.Zero, dialogEnterTranslationPx(null, center, 0f))
    }

    @Test
    fun republish_blocksExitReversal_deadEntry_andClobber() {
        assertTrue(
            dialogRepublishBlocked(
                hasCurrent = true,
                sameOwner = true,
                currentExpanded = false,
                nextExpanded = true,
                exitSettled = false,
            ),
        )
        assertFalse(
            dialogRepublishBlocked(
                hasCurrent = true,
                sameOwner = true,
                currentExpanded = false,
                nextExpanded = true,
                exitSettled = true,
            ),
        )
        assertTrue(
            dialogRepublishBlocked(
                hasCurrent = false,
                sameOwner = true,
                currentExpanded = false,
                nextExpanded = false,
                exitSettled = true,
            ),
        )
        assertTrue(
            dialogRepublishBlocked(
                hasCurrent = true,
                sameOwner = false,
                currentExpanded = true,
                nextExpanded = false,
                exitSettled = false,
            ),
        )
        assertFalse(
            dialogRepublishBlocked(
                hasCurrent = false,
                sameOwner = false,
                currentExpanded = false,
                nextExpanded = true,
                exitSettled = true,
            ),
        )
    }

    @Test
    fun finishDismiss_notifiesOnce_andDoesNotClearANewerDialog() {
        val state = UnifiedDialogOverlayState()
        val first = Any()
        val second = Any()
        state.publish(entry(first, expanded = true))
        state.dismiss(first)
        var firstNotices = 0
        state.finishDismiss(first) { firstNotices += 1 }
        assertEquals(1, firstNotices)
        assertNull(state.entry)
        state.finishDismiss(first) { firstNotices += 1 }
        assertEquals(1, firstNotices)

        state.publish(entry(second, expanded = true))
        state.publish(entry(first, expanded = false))
        assertTrue(state.entry?.owner === second)
        var staleNotices = 0
        state.finishDismiss(first) { staleNotices += 1 }
        assertEquals(0, staleNotices)
        assertTrue(state.entry?.owner === second)
    }
}

private fun entry(owner: Any, expanded: Boolean): UnifiedDialogOverlayEntry {
    val content: @Composable BoxScope.() -> Unit = {}
    return UnifiedDialogOverlayEntry(
        owner = owner,
        pageBackdrop = null,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        usePlatformDefaultWidth = true,
        scrimExpanded = expanded,
        onDismissRequest = {},
        content = content,
    )
}
