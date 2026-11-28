package com.xmankevin.lightspot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.shell.ToolbarScrollState
import com.xmankevin.lightspot.ui.shell.reduceToolbarVisibilityOnScroll
class ToolbarScrollBehaviorTest {

    @Test
    fun reduceToolbarVisibilityOnScroll_hidesAfterEnoughUpwardScroll() {
        val state = reduceToolbarVisibilityOnScroll(
            state = ToolbarScrollState(
                visible = true,
                accumulatedDy = -420f
            ),
            dy = -120f,
            thresholdPx = 500f,
            backToTopScrollInProgress = false
        )

        assertFalse(state.visible)
        assertEquals(0f, state.accumulatedDy)
    }

    @Test
    fun reduceToolbarVisibilityOnScroll_showsAfterEnoughDownwardScroll() {
        val state = reduceToolbarVisibilityOnScroll(
            state = ToolbarScrollState(
                visible = false,
                accumulatedDy = 420f
            ),
            dy = 120f,
            thresholdPx = 500f,
            backToTopScrollInProgress = false
        )

        assertTrue(state.visible)
        assertEquals(0f, state.accumulatedDy)
    }

    @Test
    fun reduceToolbarVisibilityOnScroll_ignoresScrollWhileBackToTopRuns() {
        val state = reduceToolbarVisibilityOnScroll(
            state = ToolbarScrollState(
                visible = false,
                accumulatedDy = -420f
            ),
            dy = 600f,
            thresholdPx = 500f,
            backToTopScrollInProgress = true
        )

        assertFalse(state.visible)
        assertEquals(0f, state.accumulatedDy)
    }
}
