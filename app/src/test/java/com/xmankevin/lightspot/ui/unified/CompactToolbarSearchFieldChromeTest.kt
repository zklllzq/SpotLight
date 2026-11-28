package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompactToolbarSearchFieldChromeTest {

    @Test
    fun useFrostedGlassBackground_followsBlurCapabilityOnly() {
        assertTrue(
            CompactToolbarSearchFieldChrome.useFrostedGlassBackground(
                hasHazeState = true,
                blurEnabled = true,
            ),
        )
        assertTrue(
            CompactToolbarSearchFieldChrome.useFrostedGlassBackground(
                hasHazeState = false,
                blurEnabled = true,
            ),
        )
        assertFalse(
            CompactToolbarSearchFieldChrome.useFrostedGlassBackground(
                hasHazeState = true,
                blurEnabled = false,
            ),
        )
    }

    @Test
    fun frostedContainerColor_isTransparentForGlassLayer() {
        assertEquals(Color.Transparent, CompactToolbarSearchFieldChrome.frostedContainerColor)
    }
}
