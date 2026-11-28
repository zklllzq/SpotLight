package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MyAiProfileReadingFactTitleTest {

    @Test
    fun prefersSidecarTitleWhenPresent() {
        val title = resolveReadingFactFormattedTitle(
            sidecarTitle = "sidecar-title",
            factTitle = "fact-title",
            feedTitle = "feed-title",
        )
        assertEquals("sidecar-title", title)
    }

    @Test
    fun fallsBackToFactTitleThenFeedTitle() {
        val fromFact = resolveReadingFactFormattedTitle(
            sidecarTitle = null,
            factTitle = "fact-only",
            feedTitle = "feed-only",
        )
        assertTrue(fromFact.contains("fact-only"))

        val fromFeed = resolveReadingFactFormattedTitle(
            sidecarTitle = "   ",
            factTitle = "  ",
            feedTitle = "feed-only",
        )
        assertTrue(fromFeed.contains("feed-only"))
    }

    @Test
    fun blankWhenNoTitleSources() {
        assertEquals(
            "",
            resolveReadingFactFormattedTitle(
                sidecarTitle = null,
                factTitle = "",
                feedTitle = "  ",
            ),
        )
    }
}
