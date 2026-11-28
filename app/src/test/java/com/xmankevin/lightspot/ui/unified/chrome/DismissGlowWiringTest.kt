package com.xmankevin.lightspot.ui.unified.chrome

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关弹窗、收面板时把刚按下那颗按钮的光晕收到更快一档；子页收回只把高动态层沉到父栏下面，不压短消散。
 */
class DismissGlowWiringTest {
    @Test
    fun dialogAndPanelAccelerate_childReturnOnlyCovers() {
        val dialog = SourceGuard.locate("ui/unified/UnifiedDialog.kt").readCode()
        assertTrue(dialog.hasCode("InteractiveChromeGlowNavigationGate.accelerateDismissGlow()"))
        val panel = SourceGuard.locate("ui/components/UnifiedPanel.kt").readCode()
        assertTrue(panel.hasCode("InteractiveChromeGlowNavigationGate.accelerateDismissGlow()"))
        val grow = SourceGuard.locate("ui/unified/FluxPaneMotion.kt").readCode()
        assertTrue(grow.hasCode("InteractiveChromeGlowNavigationGate.coverReturnGlow()"))
        assertFalse(grow.hasCode("accelerateDismissGlow()"))
        val gate = SourceGuard.locate("ui/unified/chrome/InteractiveChromeGlowNavigationGate.kt").readCode()
        assertTrue(gate.hasCode("clearAfterMs = UnifiedInteractiveChromeGlowReleaseMs.toLong() + SafetyTimeoutExtraMs"))
    }
}
