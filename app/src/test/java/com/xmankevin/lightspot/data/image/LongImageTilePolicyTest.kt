package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LongImageTilePolicyTest {
    @Test
    fun sampleKeepsWidthNearPane() {
        val sample = LongImageTilePolicy.inSampleSize(4320, 80000, 1080)
        val decoded = 4320 / sample
        assertTrue(decoded >= (1080 * LongImageDisplayPolicy.SharpWidthRatio).toInt())
    }

    @Test
    fun narrowSourceStaysAtFullWidth() {
        assertEquals(1, LongImageTilePolicy.inSampleSize(800, 20000, 1080))
    }

    @Test
    fun tilesCoverHeightWithoutGaps() {
        val tiles = LongImageTilePolicy.sourceTiles(1080, 5000, sample = 1)
        assertEquals(0, tiles.first().top)
        assertEquals(5000, tiles.last().bottom)
        for (index in 0 until tiles.lastIndex) {
            assertEquals(tiles[index].bottom, tiles[index + 1].top)
        }
    }
}
