package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.TopBarFrostedHorizontalEdgeFade
import com.xmankevin.lightspot.ui.unified.chrome.resolveChipEdgeFrostedBackdrop
/**
 * 液态玻璃路径下渐隐不得调用 hazeEffect（走 Backdrop+mask）。
 */
class SolutionCNoHazeEffectInFadeTest {

    @Test
    fun fadeFilesMustNotCallHazeEffect() {
        val fade = SourceGuard.read("ui/unified/fade/HorizontalScrollFade.kt")
        val frosted = SourceGuard.read("ui/unified/chrome/FrostedChrome.kt")
        assertFalse("HorizontalScrollFade 禁止 hazeEffect", fade.hasCode("hazeEffect("))
        assertFalse("FrostedChrome 禁止 hazeEffect(", frosted.hasCode("hazeEffect("))
        assertTrue(
            "横滑渐隐须走 Backdrop 路径",
            fade.hasCode("TopBarFrostedHorizontalEdgeFade") || fade.hasCode("resolveChipEdgeFrostedBackdrop"),
        )
        assertTrue(
            "浮层渐隐须把内容透掉，露出底板，不能另铺一层玻璃",
            fade.hasCode("revealPlateThroughContentEdges") && fade.hasCode("BlendMode.DstIn"),
        )
    }
}
