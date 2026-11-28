package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedFilterOverlaySemanticsTest {

    @Test
    fun missingDateLabels_readAsEmpty_keepExistingSources() {
        val peek = homeFeedFilterFromStoredSets(
            selectedSources = setOf("src-a"),
            selectedDateLabels = null,
        )
        assertEquals(setOf("src-a"), peek.selectedSources)
        assertTrue(peek.selectedDateLabels.isEmpty())
    }

    @Test
    fun missingSourcesAndDates_bothEmpty() {
        val peek = homeFeedFilterFromStoredSets(selectedSources = null, selectedDateLabels = null)
        assertTrue(peek.selectedSources.isEmpty())
        assertTrue(peek.selectedDateLabels.isEmpty())
    }

}
