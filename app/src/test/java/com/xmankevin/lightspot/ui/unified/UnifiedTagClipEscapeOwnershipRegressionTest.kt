package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.unifiedTagOwnsClipEscapeVisual
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTagShouldPublishClipEscape
/**
 * 可选中 UnifiedTag：光晕 settle 未完点下一个 → 上一个必闪。
 * 根因：ClipEscape 单槽 + 凡 elevated 就 hideVisual；后手抢走 active 后上一个树内透明且逃逸层不画自己。
 */
class UnifiedTagClipEscapeOwnershipRegressionTest {

    private val self = Any()
    private val other = Any()

    @Test
    fun settleStolenByNextPress_mustNotKeepHideVisual() {
        // 上一个仍 elevated/settle，active 已是后手
        assertFalse(
            unifiedTagOwnsClipEscapeVisual(activeEscapeId = other, selfEscapeId = self),
        )
        assertFalse(
            "settle 中禁止抢走后手",
            unifiedTagShouldPublishClipEscape(
                elevated = true,
                isFingerDown = false,
                activeEscapeId = other,
                selfEscapeId = self,
            ),
        )
    }

    @Test
    fun fingerDown_claimsEscapeEvenIfOtherActive() {
        assertTrue(
            unifiedTagShouldPublishClipEscape(
                elevated = true,
                isFingerDown = true,
                activeEscapeId = other,
                selfEscapeId = self,
            ),
        )
    }

    @Test
    fun settleWhileOwning_keepsPublishAndHideVisual() {
        assertTrue(unifiedTagOwnsClipEscapeVisual(activeEscapeId = self, selfEscapeId = self))
        assertTrue(
            unifiedTagShouldPublishClipEscape(
                elevated = true,
                isFingerDown = false,
                activeEscapeId = self,
                selfEscapeId = self,
            ),
        )
    }

    @Test
    fun sourceLock_tagUsesOwnershipHelpersNotBlindHideOnElevated() {
        val tag = locate("UnifiedTag.kt").readCode()
        assertTrue(tag.hasCode("unifiedTagOwnsClipEscapeVisual"))
        assertTrue(tag.hasCode("unifiedTagShouldPublishClipEscape"))
        assertTrue(tag.hasCode("hideVisual = hideForClipEscape"))
        assertFalse(
            "禁止凡 elevated&&host 就 hideVisual（光晕未完点下一个必闪）",
            tag.hasCode("hideVisual = useClipEscape"),
        )
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        assertTrue(chrome.hasCode("fun unifiedTagOwnsClipEscapeVisual"))
        assertTrue(chrome.hasCode("fun unifiedTagShouldPublishClipEscape"))
    }

    private fun locate(fileName: String): File =
        SourceGuard.locate(
            if (fileName.contains("/")) fileName else if (fileName == "MainActivity.kt") fileName else "ui/unified/$fileName",
        )

}
