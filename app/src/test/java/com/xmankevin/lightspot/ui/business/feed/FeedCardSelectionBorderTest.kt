package com.xmankevin.lightspot.ui.business.feed

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedCardSelectionBorderTest {

    @Test
    fun borderHoldsUntilRelease_thenFadesWithoutClearingTheLink() {
        assertTrue(feedCardSelectionBorderVisible("a", "a", borderReleased = false))
        assertFalse(feedCardSelectionBorderVisible("a", "a", borderReleased = true))
        assertFalse(feedCardSelectionBorderVisible("b", "a", borderReleased = false))
    }
}
