package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横屏父子级左栏等：松手后首帧 HDR 未就绪时，禁止继续按压扩张再切消散（体感抖动）。
 */
class HdrGlowReleaseDeferRegressionTest {

    private fun source(relative: String): String {
        if (relative.endsWith("UnifiedInteractiveChrome.kt") &&
            !relative.endsWith("UnifiedInteractiveChromePhysics.kt")
        ) {
            return SourceGuard.readUnifiedInteractiveChromeFamily()
        }
        return SourceGuard.read(relative.removePrefix("java/com/xmankevin/lightspot/"))
    }

    @Test
    fun triggerReleaseRipple_doesNotHoldPressBranchWhileDeferringFirstGlow() {
        val physics = source(
            "java/com/xmankevin/lightspot/ui/unified/UnifiedInteractiveChromePhysics.kt",
        )
        val triggerBlock = physics.let { KotlinAst.functionTail(it, "triggerReleaseRipple") }
        assertFalse(
            "松手 defer 首帧光晕时不得 releaseAnimProgress=-1（会继续按压扩张分支）",
            triggerBlock.hasCode("releaseAnimProgress = -1f"),
        )
        assertTrue(physics.hasCode("deferClockUntilFirstGlow"))
        assertTrue(SourceGuard.readRaw("ui/unified/UnifiedInteractiveChromePhysics.kt").contains("禁止 releaseAnimProgress=-1 继续走按压扩张分支"))
    }

    @Test
    fun pressGlow_showPress_notReopenedByAwaitingFirstGlowPresentation() {
        val chrome = source("java/com/xmankevin/lightspot/ui/unified/UnifiedInteractiveChrome.kt")
        assertFalse(
            "松手后 awaitingFirstGlowPresentation 不得重新打开 showPress",
            chrome.contains("state.awaitingFirstGlowPresentation) &&\n        pressReveal"),
        )
        assertTrue(
            chrome.hasCode("val showPress = fingerDown &&"),
        )
    }
}
