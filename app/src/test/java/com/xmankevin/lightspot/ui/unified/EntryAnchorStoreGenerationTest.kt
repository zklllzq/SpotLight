package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.xmankevin.lightspot.core.motion.OffscreenSide
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryAnchorStoreGenerationTest {
    @Test
    fun reportFill_keepsLatestCardColorForReturn() {
        val key = "fill-${System.nanoTime()}"
        EntryAnchorStore.report(key, Rect(10f, 20f, 40f, 80f))
        EntryAnchorStore.reportFill(key, Color(0xFF112233))
        assertEquals(Color(0xFF112233), EntryAnchorStore.fill(key))
        EntryAnchorStore.reportFill(key, Color(0xFF445566))
        assertEquals(Color(0xFF445566), EntryAnchorStore.fill(key))
    }

    @Test
    fun staleReleaseAfterRotationDoesNotDetachTheNewCard() {
        val key = "anchor-gen-${System.nanoTime()}"
        val first = EntryAnchorStore.acquire(key)
        EntryAnchorStore.report(key, Rect(10f, 20f, 40f, 80f))
        val second = EntryAnchorStore.acquire(key)
        EntryAnchorStore.report(key, Rect(12f, 24f, 48f, 90f))
        EntryAnchorStore.release(key, first)
        assertTrue(EntryAnchorStore.isAttached(key))
        assertNull(EntryAnchorStore.exitSide(key))
        EntryAnchorStore.release(key, second)
        assertFalse(EntryAnchorStore.isAttached(key))
    }

    @Test
    fun onScreenCardDoesNotFlyDown() {
        val key = "on-screen-${System.nanoTime()}"
        EntryAnchorStore.reportListViewport(Rect(0f, 0f, 1000f, 2000f))
        EntryAnchorStore.report(key, Rect(40f, 900f, 360f, 1100f))
        EntryAnchorStore.detach(key)
        assertNull(EntryAnchorStore.exitSide(key))
        FluxGrowOriginStore.openedAnchorKey = key
        val target = flightRectForOpenedAnchor(Rect(0f, 0f, 1080f, 2400f), toPortrait = true)
        assertNotNull(target)
        assertEquals(900f, target!!.top, 0.5f)
        FluxGrowOriginStore.openedAnchorKey = null
        EntryAnchorStore.reportListViewport(Rect(0f, 0f, 10000f, 10000f))
    }

    @Test
    fun cardThatLeftThroughTheTopKeepsFlyingUp() {
        val key = "left-top-${System.nanoTime()}"
        EntryAnchorStore.reportListViewport(Rect(0f, 200f, 800f, 1600f))
        EntryAnchorStore.report(key, Rect(40f, 900f, 360f, 1100f))
        EntryAnchorStore.report(key, Rect(40f, -400f, 360f, -80f))
        assertEquals(OffscreenSide.Above, EntryAnchorStore.exitSide(key))
        EntryAnchorStore.detach(key)
        FluxGrowOriginStore.openedAnchorKey = key
        val target = flightRectForOpenedAnchor(Rect(0f, 0f, 1080f, 2400f), toPortrait = true)
        assertNotNull(target)
        assertTrue(target!!.top < 0f)
        FluxGrowOriginStore.openedAnchorKey = null
        EntryAnchorStore.reportListViewport(Rect(0f, 0f, 10000f, 10000f))
    }

    @Test
    fun freshOnScreenRectKeepsItsOwnXWhenListOrderSaysItLeft() {
        val key = "order-fresh-${System.nanoTime()}"
        val rowKey = "order-row-fresh-${System.nanoTime()}"
        val listId = EntryAnchorStore.LIST_PODCAST
        val range: () -> IntRange? = { 4..8 }
        EntryAnchorStore.reportListViewport(listId, Rect(0f, 200f, 800f, 1600f))
        EntryAnchorStore.noteListIndex(key, 0)
        EntryAnchorStore.registerVisibleRange(listId, range)
        EntryAnchorStore.report(rowKey, Rect(400f, 400f, 760f, 600f), listId = listId)
        EntryAnchorStore.report(key, Rect(40f, 900f, 360f, 1100f), listId = listId)
        FluxGrowOriginStore.openedAnchorKey = key
        val target = flightRectForOpenedAnchor(Rect(0f, 0f, 1080f, 2400f), toPortrait = true, key)
        assertNotNull(target)
        assertEquals(40f, target!!.left, 0.5f)
        assertEquals(900f, target.top, 0.5f)
        val visible = Rect(48f, 400f, 1000f, 620f)
        val shifted = Rect(400f, 200f, 1200f, 420f)
        val settled = EntryAnchorStore.preferVisibleAnchorRect(visible, shifted)
        assertEquals(visible, settled)
        val sliver = Rect(48f, 0f, 1000f, 80f)
        val fullCard = Rect(48f, -140f, 1000f, 80f)
        val kept = EntryAnchorStore.preferVisibleAnchorRect(sliver, fullCard)
        assertEquals(fullCard, kept)
        FluxGrowOriginStore.openedAnchorKey = null
        EntryAnchorStore.unregisterVisibleRange(listId, range)
        EntryAnchorStore.forgetListViewport(listId)
        EntryAnchorStore.reportListViewport(Rect(0f, 0f, 10000f, 10000f))
    }

    @Test
    fun landscapeParentCard_returnLandsWhereCardIsDrawn() {
        // 横屏播客父栏实测：整卡推算比画出来的位置右移 245px，宽高相同、没被裁。
        val drawn = Rect(294f, 627f, 1564f, 1201f)
        val projected = Rect(539f, 627f, 1809f, 1201f)
        assertEquals(drawn, EntryAnchorStore.preferVisibleAnchorRect(drawn, projected))
        // 只露出底边一截：纵向用整卡，横向仍是画出来的位置。
        val sliver = Rect(294f, 1331f, 1564f, 1440f)
        val projectedFull = Rect(539f, 1331f, 1809f, 1905f)
        assertEquals(
            Rect(294f, 1331f, 1564f, 1905f),
            EntryAnchorStore.preferVisibleAnchorRect(sliver, projectedFull),
        )
    }

    @Test
    fun unclippedRect_walksCoordinateChain_notCachedLocalToWindow() {
        val source = SourceGuard.locate("ui/unified/EntryAnchorStore.kt").readCode()
        val body = KotlinAst.functionTail(source, "unclippedWindowRect")
        assertTrue(body.hasCode("unclippedBoundsInWindowByCoordinateChain("))
        assertFalse(body.hasCode(".localToWindow("))
    }

    @Test
    fun returnFollowsLiveAnchorThroughSharedRect() {
        val source = SourceGuard.locate("ui/unified/FluxGrowOriginStore.kt").readCode()
        val body = KotlinAst.functionTail(source, "rectInHost")
        assertTrue(body.hasCode("EntryAnchorStore.windowRectForAnchor(c)"))
        assertFalse(body.hasCode("unclippedWindowRect("))
    }

    @Test
    fun exitSideDoesNotFlyAnOnScreenCard() {
        val key = "exit-but-visible-${System.nanoTime()}"
        EntryAnchorStore.reportListViewport(Rect(0f, 0f, 1080f, 2400f))
        EntryAnchorStore.report(key, Rect(40f, 900f, 360f, 1100f))
        EntryAnchorStore.report(key, Rect(40f, 700f, 360f, 900f))
        EntryAnchorStore.detach(key)
        assertNull(EntryAnchorStore.exitSide(key))
        FluxGrowOriginStore.openedAnchorKey = key
        val target = flightRectForOpenedAnchor(Rect(0f, 0f, 1080f, 2400f), toPortrait = true)
        assertNotNull(target)
        assertEquals(700f, target!!.top, 0.5f)
        FluxGrowOriginStore.openedAnchorKey = null
        EntryAnchorStore.reportListViewport(Rect(0f, 0f, 10000f, 10000f))
    }
}
