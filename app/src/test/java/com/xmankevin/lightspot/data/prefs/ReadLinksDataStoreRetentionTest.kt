package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadLinksDataStoreRetentionTest {

    @Test
    fun filterRetainedReadEntries_keepsFavoritesAndRecentWithinSevenDays() {
        val now = 1_700_000_000_000L
        val favorite = "https://example.com/fav"
        val recent = "https://example.com/recent"
        val stale = "https://example.com/stale"
        val entries = mapOf(
            favorite to now - 20L * 24 * 60 * 60 * 1000,
            recent to now - 2L * 24 * 60 * 60 * 1000,
            stale to now - 8L * 24 * 60 * 60 * 1000,
        )
        val result = ReadLinksDataStore.filterRetainedReadEntries(
            entries = entries,
            favoriteLinks = setOf(favorite),
            now = now,
        )
        assertEquals(setOf(favorite, recent), result.keys)
        assertTrue(stale !in result)
    }

    @Test
    fun filterRecentReadEntriesForInsight_onlyWithinThreeDaysWithoutFavoriteException() {
        val now = 1_700_000_000_000L
        val favorite = "https://example.com/fav"
        val recent = "https://example.com/recent"
        val stale = "https://example.com/stale"
        val entries = mapOf(
            favorite to now - 10L * 24 * 60 * 60 * 1000,
            recent to now - 2L * 24 * 60 * 60 * 1000,
            stale to now - 4L * 24 * 60 * 60 * 1000,
        )
        val result = ReadLinksDataStore.filterRecentReadEntriesForInsight(entries, now)
        assertEquals(setOf(recent), result.keys)
    }
}
