package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastFullScreenTouchShieldTest {

    @Test
    fun shouldBlockUnderlyingTouchWhenPodcastFullScreenVisible_blocksTouchesInPortrait() {
        assertTrue(
            shouldBlockUnderlyingTouchWhenPodcastFullScreenVisible(
                isVisible = true,
                isEmbeddedInDoublePane = false,
            ),
        )
    }

    @Test
    fun shouldBlockUnderlyingTouchWhenPodcastFullScreenVisible_allowsTouchesWhenHidden() {
        assertFalse(
            shouldBlockUnderlyingTouchWhenPodcastFullScreenVisible(
                isVisible = false,
                isEmbeddedInDoublePane = false,
            ),
        )
    }

    @Test
    fun shouldBlockUnderlyingTouchWhenPodcastFullScreenVisible_allowsTouchesWhenEmbeddedInDoublePane() {
        assertFalse(
            shouldBlockUnderlyingTouchWhenPodcastFullScreenVisible(
                isVisible = true,
                isEmbeddedInDoublePane = true,
            ),
        )
    }
}
