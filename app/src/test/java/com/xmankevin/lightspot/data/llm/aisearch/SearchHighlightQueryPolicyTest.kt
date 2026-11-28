package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHighlightQueryPolicyTest {

    @Test
    fun spaceOnly_doesNotPublish() {
        assertEquals("芯片", SearchHighlightQueryPolicy.needleForHighlight(" 芯片 "))
        assertFalse(
            SearchHighlightQueryPolicy.shouldPublishNeedle(
                previous = "芯片",
                typed = "芯片 ",
            ),
        )
        assertFalse(
            SearchHighlightQueryPolicy.shouldPublishNeedle(
                previous = "芯片",
                typed = " 芯片",
            ),
        )
    }

    @Test
    fun nonSpaceNeedleChange_publishesEvenIfHitsUnchanged() {
        assertTrue(
            SearchHighlightQueryPolicy.shouldPublishNeedle(
                previous = "芯",
                typed = "芯片",
            ),
        )
        assertTrue(
            SearchHighlightQueryPolicy.shouldPublishNeedle(
                previous = "华为",
                typed = "华为2",
            ),
        )
    }

    @Test
    fun spaceOnlyComposition_doesNotClearExistingNeedle() {
        assertFalse(
            SearchHighlightQueryPolicy.shouldPublishNeedle(
                previous = "芯片",
                typed = "   ",
            ),
        )
    }

    @Test
    fun emptyField_clearsExistingNeedle_withoutLeavingSearch() {
        assertTrue(
            SearchHighlightQueryPolicy.shouldPublishNeedle(
                previous = "芯片",
                typed = "",
            ),
        )
        assertEquals("", SearchHighlightQueryPolicy.needleForHighlight(""))
        assertFalse(
            SearchHighlightQueryPolicy.shouldPublishNeedle(
                previous = "",
                typed = "",
            ),
        )
    }
}
