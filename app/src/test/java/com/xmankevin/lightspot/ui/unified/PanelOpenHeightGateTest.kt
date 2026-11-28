package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelOpenHeightGateTest {

    @Test
    fun readyOnlyAfterTwoEqualFrames_thenHoldsThatHeightUntilShowEnds() {
        val gate = PanelOpenHeightGate()
        gate.arm()
        gate.observe(300)
        assertFalse(gate.ready)
        gate.observe(420)
        assertFalse(gate.ready)
        gate.observe(420)
        assertTrue(gate.ready)

        gate.beginShow()
        assertEquals(420, gate.heldHeightPx)
        gate.observe(560)
        assertEquals("拉起期间异步内容变高不得改锁定高度", 420, gate.heldHeightPx)

        gate.endShow()
        assertEquals(-1, gate.heldHeightPx)
    }

    @Test
    fun pendingContent_blocksOpen_andResolvingRequiresFreshStableHeight() {
        val gate = PanelOpenHeightGate()
        val token = Any()
        gate.arm()
        gate.setPending(token, true)
        gate.observe(300)
        gate.observe(300)
        assertTrue(gate.ready)
        assertTrue("标题未到位前不得拉起", gate.hasPendingContent)

        gate.setPending(token, false)
        assertFalse("待定刚清空时旧高度不算数", gate.ready)
        gate.observe(380)
        gate.observe(380)
        assertTrue(gate.ready && !gate.hasPendingContent)
        gate.beginShow()
        assertEquals(380, gate.heldHeightPx)
    }

    @Test
    fun notObservedBeforeArm_noHoldWithoutMeasuredHeight() {
        val gate = PanelOpenHeightGate()
        gate.observe(300)
        gate.observe(300)
        assertFalse(gate.ready)
        gate.arm()
        gate.beginShow()
        assertEquals(-1, gate.heldHeightPx)
    }

    @Test
    fun gateIsExplicitParamOfPanelShell_notCompositionLocal() {
        val panel = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt").readCode()
        val anim = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedListAnimations.kt").readCode()
        assertTrue(panel.hasCode("openHeightGate = openHeightGate"))
        assertTrue(panel.hasCode("openHeightGate.beginShow()"))
        assertTrue(panel.hasCode("openHeightGate.endShow()"))
        assertFalse("门闩不得经 CompositionLocal 漏进面板内容子树", anim.hasCode("LocalPanelOpenHeightGate"))
    }

    @Test
    fun panelContentSizeMotionSnapsUntilShowCompletes() {
        val panel = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/components/UnifiedPanel.kt").readCode()
        val card = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedCard.kt").readCode()
        val anim = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedListAnimations.kt").readCode()
        assertTrue(panel.hasCode("LocalPanelOpeningSnapsContentSize provides panelOpening"))
        assertTrue("拉起完成才恢复内容过渡", panel.hasCode("panelOpening = false"))
        assertTrue("统一卡片拉起前不做内容形变", card.hasCode("LocalPanelOpeningSnapsContentSize.current"))
        assertTrue("嵌套跟高容器拉起前直接到终值", anim.hasCode("snapForPanelOpen"))
    }
}
