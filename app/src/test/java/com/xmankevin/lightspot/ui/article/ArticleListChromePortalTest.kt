package com.xmankevin.lightspot.ui.article

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class ArticleListChromePortalTest {

    @Test
    fun sameCoordinatesObject_followsCoverWhenItScrolls() {
        val store = ArticleListChromeStore()
        val cover = MovingCover()
        val token = Any()
        cover.top = 200f
        assertTrue(store.noteAnchor(token, cover))
        cover.top = 640f
        assertTrue(store.noteAnchor(token, cover))
        assertFalse(store.noteAnchor(token, cover))
    }

    @Test
    fun drawPullsButtonOntoCoverBeforeLayoutCatchesUp() {
        val store = ArticleListChromeStore()
        val host = MovingCover()
        host.top = 0f
        assertTrue(store.noteHost(host))
        val cover = MovingCover()
        cover.top = 200f
        val token = Any()
        assertTrue(store.noteAnchor(token, cover))
        val placed = store.boundsInHost(token)
        assertTrue(placed != null)
        store.markApplied(token, IntOffset(placed!!.left.roundToInt(), placed.top.roundToInt()))
        cover.top = 640f
        assertTrue(store.noteAnchor(token, cover))
        val delta = store.drawDelta(token)
        assertEquals(0, delta.x)
        assertEquals(440, delta.y)
        val caughtUp = store.boundsInHost(token)!!
        store.markApplied(token, IntOffset(caughtUp.left.roundToInt(), caughtUp.top.roundToInt()))
        assertEquals(IntOffset.Zero, store.drawDelta(token))
        assertEquals(IntOffset(0, 440), chromeDrawDelta(IntOffset(0, 640), IntOffset(0, 200)))
    }

    @Test
    fun twoCovers_eachKeepTheirOwnButtonPosition() {
        val store = ArticleListChromeStore()
        val host = MovingCover()
        host.top = 0f
        assertTrue(store.noteHost(host))
        val first = MovingCover()
        val second = MovingCover()
        first.top = 100f
        second.top = 500f
        val a = Any()
        val b = Any()
        store.register(a)
        store.register(b)
        store.register(a)
        assertEquals(2, store.tokens.size)
        assertTrue(store.noteAnchor(a, first))
        assertTrue(store.noteAnchor(b, second))
        assertEquals(100, store.rectInHost(a)!!.top.roundToInt())
        assertEquals(500, store.rectInHost(b)!!.top.roundToInt())
        assertEquals(48, store.rectInHost(a)!!.height.roundToInt())
        assertEquals(48, store.rectInHost(b)!!.height.roundToInt())
    }

    @Test
    fun roundedSamePlace_doesNotCountAsMove() {
        val previous = Rect(10.2f, 40.4f, 58.2f, 88.4f)
        val next = Rect(10.4f, 40.2f, 58.4f, 88.2f)
        assertFalse(chromeBoundsMoved(previous, next))
        assertTrue(chromeBoundsMoved(previous, Rect(10.2f, 80f, 58.2f, 128f)))
    }
}

private class MovingCover : LayoutCoordinates {
    var top: Float = 0f
    override val size: IntSize = IntSize(48, 48)
    override val providedAlignmentLines: Set<AlignmentLine> = emptySet()
    override val parentLayoutCoordinates: LayoutCoordinates? = null
    override val parentCoordinates: LayoutCoordinates? = null
    override val isAttached: Boolean = true

    override fun localBoundingBoxOf(sourceCoordinates: LayoutCoordinates, clipBounds: Boolean): Rect {
        val y = (sourceCoordinates as MovingCover).top
        return Rect(12f, y, 60f, y + 48f)
    }

    override fun get(alignmentLine: AlignmentLine): Int = 0

    override fun windowToLocal(relativeToWindow: Offset): Offset = relativeToWindow

    override fun localToWindow(relativeToLocal: Offset): Offset = relativeToLocal

    override fun localToRoot(relativeToLocal: Offset): Offset = relativeToLocal

    override fun localPositionOf(sourceCoordinates: LayoutCoordinates, relativeToSource: Offset): Offset =
        relativeToSource
}
