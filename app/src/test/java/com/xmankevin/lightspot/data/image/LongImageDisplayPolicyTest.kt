package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongImageDisplayPolicyTest {

    @Test
    fun blurryCachedLongImage_isNotFinal_andShowsLoading() {
        val pane = 1080
        val frame = LongImageDisplayPolicy.frame(
            decodedWidth = 270,
            decodedHeight = 12000,
            paneWidthPx = pane,
        )
        assertFalse(LongImageDisplayPolicy.acceptsAsFinal(270, 12000, pane))
        assertTrue(frame == LongImageDisplayPolicy.Frame.Loading)
    }

    @Test
    fun sharpLongImage_isFinal() {
        assertTrue(LongImageDisplayPolicy.acceptsAsFinal(1080, 20000, 1080))
        assertTrue(
            LongImageDisplayPolicy.frame(1080, 20000, 1080) == LongImageDisplayPolicy.Frame.Final,
        )
    }

    @Test
    fun ordinaryPhoto_isFinalEvenWhenNarrowerThanPane() {
        assertTrue(LongImageDisplayPolicy.acceptsAsFinal(640, 480, 1080))
    }

    @Test
    fun sourceNarrowerThanPane_isFinalAtItsOwnWidth() {
        assertTrue(LongImageDisplayPolicy.acceptsAsFinal(800, 9000, 1080, sourceWidth = 800))
        assertFalse(LongImageDisplayPolicy.acceptsAsFinal(200, 9000, 1080, sourceWidth = 800))
    }

    @Test
    fun samePixelsAreJudgedWithoutAUrl() {
        val a = LongImageDisplayPolicy.acceptsAsFinal(200, 5000, 1080)
        val b = LongImageDisplayPolicy.acceptsAsFinal(200, 5000, 1080)
        assertFalse(a)
        assertTrue(a == b)
    }
}
