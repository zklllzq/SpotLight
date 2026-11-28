package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.isPressed
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedMenuOpenHaptic
import com.xmankevin.lightspot.ui.unified.chrome.rememberStableInteractionHandlers
import com.xmankevin.lightspot.ui.unified.chrome.unifiedChromeTapConsumesRelease
import com.xmankevin.lightspot.ui.unified.chrome.updateInteractiveChromePanelFingerState
/** 播客播放进度等高频重组下，按压手势不得因 onClick 引用变化重启 pointerInput。 */
class InteractiveChromeTapGestureStabilityRegressionTest {

    private fun chromeSource(): String = SourceGuard.readUnifiedInteractiveChromeFamily()

    @Test
    fun tapGestures_pointerInput_doesNotKeyOnClickLambda() {
        val src = chromeSource()
        val fn = src
            .substringAfter("fun Modifier.unifiedInteractiveChromeTapGestures(")
            .substringAfter("suppressVerticalTranslation: Boolean = false,\n): Modifier {")
            .substringBefore("fun Modifier.unifiedInteractiveChromePanelPointerTracker(")
        assertFalse(fn.hasCode("onClick,"))
        assertFalse(fn.hasCode("onLongClick,"))
        assertTrue(fn.hasCode("state.scaleState.isPressed = false"))
        assertTrue(src.hasCode("rememberStableInteractionHandlers"))
    }

    @Test
    fun tapGestures_longPressFiresWhileFingerDown_andSpringsBack() {
        val src = chromeSource()
        val fn = src
            .substringAfter("fun Modifier.unifiedInteractiveChromeTapGestures(")
            .substringAfter("suppressVerticalTranslation: Boolean = false,\n): Modifier {")
            .substringBefore("fun Modifier.unifiedInteractiveChromePanelPointerTracker(")
        assertTrue(
            "长按须在按住超时后触发，不得仅等抬手",
            fn.hasCode("delay(longPressTimeout)"),
        )
        assertTrue(
            "长按触发时须先清 isPressed 以回弹",
            fn.hasCode("longPressFired = true") && fn.hasCode("state.scaleState.isPressed = false"),
        )
        assertTrue(
            "须提供菜单弹出微震动 API",
            src.hasCode("fun performUnifiedMenuOpenHaptic"),
        )
    }

    @Test
    fun pressGlow_motionTrail_gatedUntilFingerMovesBeyondSlop() {
        val physics = readMain("ui/unified/chrome/UnifiedInteractiveChromePhysics.kt")
        assertTrue(physics.hasCode("glowMotionTrailActive"))
        assertTrue(physics.hasCode("resetGlowMotionTrail()"))
        assertTrue(physics.hasCode("enableGlowMotionTrail()"))
        val src = chromeSource()
        assertTrue(
            "静止点击不得走 spring 拖尾，否则大面板扩散方向会像撞到相邻 TAB",
            src.hasCode("state.glowMotionTrailActive"),
        )
        val panel = src
            .let { KotlinAst.functionTail(it, "unifiedInteractiveChromePanelPointerTracker") }
        assertTrue(panel.hasCode("resetGlowMotionTrail()"))
        assertTrue(panel.hasCode("enableGlowMotionTrail()"))
    }

    @Test
    fun tapGestures_claimedRelease_consumesUp_soAncestorClickableDoesNotFire() {
        assertTrue(unifiedChromeTapConsumesRelease(longPressFired = false, movedPx = 2f, touchSlop = 8f))
        assertTrue(unifiedChromeTapConsumesRelease(longPressFired = true, movedPx = 40f, touchSlop = 8f))
        assertFalse(unifiedChromeTapConsumesRelease(longPressFired = false, movedPx = 40f, touchSlop = 8f))
        val fn = chromeSource()
            .substringAfter("fun Modifier.unifiedInteractiveChromeTapGestures(")
            .substringAfter("suppressVerticalTranslation: Boolean = false,\n): Modifier {")
            .substringBefore("fun Modifier.unifiedInteractiveChromePanelPointerTracker(")
        val releaseBranch = fn.substringBefore("released = true").substringAfterLast("} else {")
        assertTrue(
            "松手认领须在同一次分发内 consume 抬起，否则首页「点空白清焦点」会把点按钮当点空白（输入法闪一下）",
            releaseBranch.hasCode("unifiedChromeTapConsumesRelease(") && releaseBranch.hasCode("change.consume()"),
        )
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)
}
