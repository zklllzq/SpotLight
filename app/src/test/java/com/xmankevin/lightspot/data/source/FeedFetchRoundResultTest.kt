package com.xmankevin.lightspot.data.source

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFetchRoundResultTest {
    @Test
    fun allFailed_whenNoSourceSucceeded() {
        val round = FeedFetchRoundResult(emptyList(), succeededSourceCount = 0, failedSourceCount = 3)
        assertTrue(round.allSourcesFailed)
        assertFalse(round.partialSourcesFailed)
    }

    @Test
    fun partial_whenSomeSourcesSucceeded() {
        val round = FeedFetchRoundResult(emptyList(), succeededSourceCount = 2, failedSourceCount = 1)
        assertFalse(round.allSourcesFailed)
        assertTrue(round.partialSourcesFailed)
    }

    @Test
    fun success_whenNoSourceFailed() {
        val round = FeedFetchRoundResult(emptyList(), succeededSourceCount = 4, failedSourceCount = 0)
        assertFalse(round.allSourcesFailed)
        assertFalse(round.partialSourcesFailed)
    }
}
