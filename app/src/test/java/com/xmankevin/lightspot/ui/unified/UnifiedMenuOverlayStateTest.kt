package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** BUG#3：一级菜单 dismiss 须重置 submenuSlot，并通知 caller 收起 submenuExpanded。 */
class UnifiedMenuOverlayStateTest {

    @Test
    fun submenuSlotClear_invokesOnDismissWhenExpanded() {
        val slot = UnifiedMenuSubmenuSlot()
        var dismissed = false
        slot.onDismiss = { dismissed = true }
        slot.expanded = true
        slot.clear()
        assertTrue(dismissed)
        assertFalse(slot.expanded)
        assertNull(slot.anchor)
        assertNull(slot.content)
    }

    @Test
    fun submenuSlotClear_skipsOnDismissWhenAlreadyCollapsed() {
        val slot = UnifiedMenuSubmenuSlot()
        var dismissCount = 0
        slot.onDismiss = { dismissCount++ }
        slot.expanded = false
        slot.clear()
        assertTrue(dismissCount == 0)
    }

    @Test
    fun markExpandedFalse_clearsSubmenuSlot() {
        val state = UnifiedMenuOverlayState()
        var dismissed = false
        state.submenuSlot.onDismiss = { dismissed = true }
        state.submenuSlot.expanded = true
        state.publish(
            UnifiedMenuOverlayEntry(
                owner = Any(),
                anchorBoundsInWindow = IntRect(0, 0, 100, 40),
                expanded = true,
                onDismissRequest = {},
                popupOffset = IntOffset.Zero,
                containerColor = Color.White,
                maxHeightDp = 400,
                contentMaxWidthDp = null,
                contentHorizontalPadding = 6.dp,
                bottomMarginDp = 0.dp,
                modifier = Modifier,
                chromeBackdrop = null,
                content = {},
            ),
        )
        state.markExpanded(false)
        assertTrue(dismissed)
        assertFalse(state.submenuSlot.expanded)
        assertFalse(state.entry?.expanded == true)
    }

    @Test
    fun markExpandedFalse_preservesMenuSplitPaneSideUntilClear() {
        val state = UnifiedMenuOverlayState()
        state.publish(
            UnifiedMenuOverlayEntry(
                owner = Any(),
                anchorBoundsInWindow = IntRect(500, 0, 540, 40),
                expanded = true,
                onDismissRequest = {},
                popupOffset = IntOffset.Zero,
                containerColor = Color.White,
                maxHeightDp = 400,
                contentMaxWidthDp = null,
                contentHorizontalPadding = 6.dp,
                bottomMarginDp = 0.dp,
                modifier = Modifier,
                chromeBackdrop = null,
                menuSplitPaneSide = SplitPaneMenuHostSide.Right,
                content = {},
            ),
        )
        state.menuSplitPaneSide = SplitPaneMenuHostSide.Right
        state.markExpanded(false)
        assertEquals(SplitPaneMenuHostSide.Right, state.entry?.menuSplitPaneSide)
        assertEquals(SplitPaneMenuHostSide.Right, state.menuSplitPaneSide)
        state.clearIfExpandedClosed()
        assertNull(state.entry)
        assertNull(state.menuSplitPaneSide)
    }

    @Test
    fun publish_notifiesOtherOwnerDismissCallbacks() {
        val state = UnifiedMenuOverlayState()
        val ownerA = Any()
        val ownerB = Any()
        var dismissedA = false
        state.registerOwnerDismiss(ownerA) { dismissedA = true }
        state.registerOwnerDismiss(ownerB) {}
        state.publish(
            UnifiedMenuOverlayEntry(
                owner = ownerA,
                anchorBoundsInWindow = IntRect(0, 0, 100, 40),
                expanded = true,
                onDismissRequest = {},
                popupOffset = IntOffset.Zero,
                containerColor = Color.White,
                maxHeightDp = 400,
                contentMaxWidthDp = null,
                contentHorizontalPadding = 6.dp,
                bottomMarginDp = 0.dp,
                modifier = Modifier,
                chromeBackdrop = null,
                content = {},
            ),
        )
        state.publish(
            UnifiedMenuOverlayEntry(
                owner = ownerB,
                anchorBoundsInWindow = IntRect(500, 0, 540, 40),
                expanded = true,
                onDismissRequest = {},
                popupOffset = IntOffset.Zero,
                containerColor = Color.White,
                maxHeightDp = 400,
                contentMaxWidthDp = null,
                contentHorizontalPadding = 6.dp,
                bottomMarginDp = 0.dp,
                modifier = Modifier,
                chromeBackdrop = null,
                menuSplitPaneSide = SplitPaneMenuHostSide.Right,
                content = {},
            ),
        )
        assertTrue(dismissedA)
        assertEquals(ownerB, state.entry?.owner)
    }

    @Test
    fun dismissActiveMenuImmediate_clearsEntry() {
        val state = UnifiedMenuOverlayState()
        val owner = Any()
        var dismissed = false
        state.registerOwnerDismiss(owner) { dismissed = true }
        state.publish(
            UnifiedMenuOverlayEntry(
                owner = owner,
                anchorBoundsInWindow = IntRect(0, 0, 100, 40),
                expanded = true,
                onDismissRequest = {},
                popupOffset = IntOffset.Zero,
                containerColor = Color.White,
                maxHeightDp = 400,
                contentMaxWidthDp = null,
                contentHorizontalPadding = 6.dp,
                bottomMarginDp = 0.dp,
                modifier = Modifier,
                chromeBackdrop = null,
                content = {},
            ),
        )
        state.dismissActiveMenu(immediate = true)
        assertTrue(dismissed)
        assertNull(state.entry)
    }

    @Test
    fun clearOwner_clearsSubmenuSlot() {
        val owner = Any()
        val state = UnifiedMenuOverlayState()
        state.submenuSlot.expanded = true
        state.publish(
            UnifiedMenuOverlayEntry(
                owner = owner,
                anchorBoundsInWindow = IntRect(0, 0, 100, 40),
                expanded = true,
                onDismissRequest = {},
                popupOffset = IntOffset.Zero,
                containerColor = Color.White,
                maxHeightDp = 400,
                contentMaxWidthDp = null,
                contentHorizontalPadding = 6.dp,
                bottomMarginDp = 0.dp,
                modifier = Modifier,
                chromeBackdrop = null,
                content = {},
            ),
        )
        state.clear(owner)
        assertNull(state.entry)
        assertFalse(state.submenuSlot.expanded)
    }

    @Test
    fun publish_skipsRedundantSameSnapshot_evenWithNewLambdas() {
        val state = UnifiedMenuOverlayState()
        val owner = Any()
        state.publish(testMenuEntry(owner = owner, anchor = IntRect(0, 0, 100, 40)))
        val held = state.entry
        state.publish(
            testMenuEntry(owner = owner, anchor = IntRect(0, 0, 100, 40)).copy(
                onDismissRequest = {},
                content = {},
            ),
        )
        assertTrue(held === state.entry)
    }

    @Test
    fun publish_appliesWhenAnchorMoves() {
        val state = UnifiedMenuOverlayState()
        val owner = Any()
        state.publish(testMenuEntry(owner = owner, anchor = IntRect(0, 0, 100, 40)))
        val held = state.entry
        state.publish(testMenuEntry(owner = owner, anchor = IntRect(20, 0, 120, 40)))
        assertFalse(held === state.entry)
        assertEquals(IntRect(20, 0, 120, 40), state.entry?.anchorBoundsInWindow)
    }

    @Test
    fun shouldSkipRedundantPublish_ignoresLambdaIdentity() {
        val owner = Any()
        val current = testMenuEntry(owner = owner, anchor = IntRect(10, 20, 50, 60))
        val next = current.copy(onDismissRequest = {}, content = {})
        assertTrue(shouldSkipRedundantUnifiedMenuPublish(current, next))
        assertFalse(
            shouldSkipRedundantUnifiedMenuPublish(
                current,
                current.copy(anchorBoundsInWindow = IntRect(11, 20, 51, 60)),
            ),
        )
        assertFalse(shouldSkipRedundantUnifiedMenuPublish(null, next))
    }

    /** 根级菜单层读不到页内 HDR 槽，只能靠 entry 带过去；换了页的槽不能当重复发布跳过。 */
    @Test
    fun publish_carriesPageHdrSlotRegistry() {
        val state = UnifiedMenuOverlayState()
        val owner = Any()
        val registry = com.xmankevin.lightspot.ui.unified.hdr.HdrGlassSampleSlotRegistry()
        state.publish(testMenuEntry(owner = owner, anchor = IntRect(0, 0, 100, 40)))
        state.publish(testMenuEntry(owner = owner, anchor = IntRect(0, 0, 100, 40)).copy(hdrSlotRegistry = registry))
        assertTrue(state.entry?.hdrSlotRegistry === registry)
    }

    @Test
    fun shouldResetCallerSubmenuWhenPrimaryCollapsed() {
        assertTrue(shouldResetCallerSubmenuExpanded(primaryExpanded = false, submenuExpanded = true))
        assertFalse(shouldResetCallerSubmenuExpanded(primaryExpanded = true, submenuExpanded = true))
        assertFalse(shouldResetCallerSubmenuExpanded(primaryExpanded = false, submenuExpanded = false))
    }

    @Test
    fun menuMotionHold_followsAnimatorScale() {
        assertEquals(320L, menuMotionHoldMs(320L, 1f))
        assertEquals(1600L, menuMotionHoldMs(320L, 5f))
        assertEquals(0L, menuMotionHoldMs(320L, 0f))
    }

    @Test
    fun shouldPlaySubmenuEnterOnlyWhenExpandedAndNotYetVisible() {
        assertTrue(shouldPlaySubmenuEnterAnimation(submenuExpanded = true, submenuContentVisible = false))
        assertFalse(shouldPlaySubmenuEnterAnimation(submenuExpanded = true, submenuContentVisible = true))
        assertFalse(shouldPlaySubmenuEnterAnimation(submenuExpanded = false, submenuContentVisible = false))
    }

    private fun testMenuEntry(
        owner: Any,
        anchor: IntRect,
    ) = UnifiedMenuOverlayEntry(
        owner = owner,
        anchorBoundsInWindow = anchor,
        expanded = true,
        onDismissRequest = {},
        popupOffset = IntOffset.Zero,
        containerColor = Color.White,
        maxHeightDp = 400,
        contentMaxWidthDp = null,
        contentHorizontalPadding = 6.dp,
        bottomMarginDp = 0.dp,
        modifier = Modifier,
        chromeBackdrop = null,
        content = {},
    )
}
