package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMs
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMsReduced
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMsSearch
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMsSearchReduced
import com.xmankevin.lightspot.ui.unified.resolveListItemPlacementDurationMs
import org.junit.Assert.assertEquals
import org.junit.Test

class UnifiedListAnimationsTest {

    @Test
    fun resolveListItemPlacementDurationMs_usesReducedDurationsDuringProgrammaticScroll() {
        assertEquals(
            ListItemPlacementDurationMsReduced,
            resolveListItemPlacementDurationMs(
                searchMode = false,
                programmaticScrollInProgress = true
            )
        )
        assertEquals(
            ListItemPlacementDurationMsSearchReduced,
            resolveListItemPlacementDurationMs(
                searchMode = true,
                programmaticScrollInProgress = true
            )
        )
    }

    @Test
    fun resolveListItemPlacementDurationMs_keepsDefaultDurationsOtherwise() {
        assertEquals(
            ListItemPlacementDurationMs,
            resolveListItemPlacementDurationMs(
                searchMode = false,
                programmaticScrollInProgress = false
            )
        )
        assertEquals(
            ListItemPlacementDurationMsSearch,
            resolveListItemPlacementDurationMs(
                searchMode = true,
                programmaticScrollInProgress = false
            )
        )
    }
}
