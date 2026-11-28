package com.xmankevin.lightspot.core.motion

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReturnFlightPlanTest {
    @Test
    fun inView_shrinksToEntry_forBothRotations() {
        val landToPort = planReturnFlight(
            entryIntersectsViewport = true,
            toPortrait = true,
            entrySide = OffscreenSide.Below,
            screenHeightPx = 800f,
            parentPaneHeightPx = 400f,
        )
        assertTrue(landToPort.shrinkToEntry)
        assertNull(landToPort.flyUp)
        assertEquals(0f, landToPort.maxOvershootPx)

        val portToLand = planReturnFlight(
            entryIntersectsViewport = true,
            toPortrait = false,
            entrySide = OffscreenSide.Above,
            screenHeightPx = 800f,
            parentPaneHeightPx = 400f,
        )
        assertTrue(portToLand.shrinkToEntry)
    }

    @Test
    fun landToPortrait_offscreen_fliesTowardSide_withinQuarterScreen() {
        val above = planReturnFlight(false, toPortrait = true, OffscreenSide.Above, 800f, 400f)
        assertFalse(above.shrinkToEntry)
        assertEquals(true, above.flyUp)
        assertEquals(200f, above.maxOvershootPx)

        val below = planReturnFlight(false, toPortrait = true, OffscreenSide.Below, 800f, 400f)
        assertEquals(false, below.flyUp)
        assertEquals(200f, below.maxOvershootPx)
    }

    @Test
    fun portToLandscape_offscreen_fliesTowardParentSide_withinQuarterPane() {
        val below = planReturnFlight(false, toPortrait = false, OffscreenSide.Below, 800f, 400f)
        assertFalse(below.shrinkToEntry)
        assertEquals(false, below.flyUp)
        assertEquals(100f, below.maxOvershootPx)
    }

    @Test
    fun settingsRowAndNestedPage_useTheSameNumbers() {
        val feed = planReturnFlight(false, true, OffscreenSide.Above, 1000f, 200f)
        val settings = planReturnFlight(false, true, OffscreenSide.Above, 1000f, 200f)
        val nested = planReturnFlight(false, true, OffscreenSide.Above, 1000f, 200f)
        assertEquals(feed, settings)
        assertEquals(feed, nested)
    }

    @Test
    fun childPane_sameHeight_entersFromBelow_andTravelMatchesTab() {
        assertTrue(childPaneEntersFromBelow(previousCenterY = 40f, nextCenterY = 80f))
        assertFalse(childPaneEntersFromBelow(previousCenterY = 80f, nextCenterY = 40f))
        assertTrue(childPaneEntersFromBelow(previousCenterY = 50f, nextCenterY = 50f))
        assertEquals(56f, FluxFrameMotionPolicy.COLUMN_TRAVEL_DP)
    }

    @Test
    fun offscreenLandscape_fliesIntoParentPane_notOnlyVertically() {
        val entry = Rect(900f, 300f, 1100f, 400f)
        val viewport = Rect(0f, 0f, 700f, 400f)
        val screen = Rect(0f, 0f, 1400f, 400f)
        val flown = returnFlightRect(
            entry = entry,
            attached = false,
            viewport = viewport,
            toPortrait = false,
            screen = screen,
        )
        assertTrue(flown.right <= viewport.right)
        assertTrue(flown.left < entry.left)
        assertTrue(flown.top >= viewport.bottom || flown.bottom <= viewport.top)
    }

    @Test
    fun detachedCard_usesTheSideRecordedWhenItLeft() {
        val entry = Rect(40f, 300f, 200f, 400f)
        val viewport = Rect(0f, 0f, 700f, 400f)
        val screen = Rect(0f, 0f, 1400f, 400f)
        val flown = returnFlightRect(
            entry,
            attached = false,
            viewport,
            toPortrait = false,
            screen,
            exitSide = OffscreenSide.Above,
        )
        assertTrue(flown.top < viewport.top)
    }

    @Test
    fun cardCenterInsideParent_keepsItsOwnColumn() {
        val entry = Rect(40f, 300f, 760f, 420f)
        val viewport = Rect(0f, 0f, 700f, 400f)
        val screen = Rect(0f, 0f, 1400f, 400f)
        val flown = returnFlightRect(entry, attached = false, viewport, toPortrait = false, screen)
        assertEquals(40f, flown.left)
        assertTrue(flown.top >= viewport.bottom || flown.bottom <= viewport.top)
    }

    @Test
    fun attachedInView_shrinksToTheLiveRect_afterRotation() {
        val entry = Rect(48f, 180f, 220f, 300f)
        val viewport = Rect(0f, 0f, 700f, 800f)
        val screen = Rect(0f, 0f, 1400f, 800f)
        assertEquals(
            entry,
            returnFlightRect(entry, attached = true, viewport, toPortrait = false, screen),
        )
    }
}
