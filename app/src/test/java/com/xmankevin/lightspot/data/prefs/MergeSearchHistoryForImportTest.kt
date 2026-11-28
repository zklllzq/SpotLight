package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class MergeSearchHistoryForImportTest {

    private val now = 1_000_000L

    @Test
    fun `dedupe case insensitive keeps newer timestamp`() {
        val existing = listOf(SearchHistoryEntry("Kotlin", now - 1000))
        val imported = listOf(SearchHistoryEntry("kotlin", now))
        val merged = mergeSearchHistoryForImport(existing, imported, nowMs = now, maxAgeDays = Int.MAX_VALUE)
        assertEquals(1, merged.size)
        assertEquals("kotlin", merged[0].keyword)
        assertEquals(now, merged[0].timestamp)
    }

    @Test
    fun `import only`() {
        val merged = mergeSearchHistoryForImport(
            existing = emptyList(),
            imported = listOf(SearchHistoryEntry("rss", now)),
            nowMs = now,
        )
        assertEquals(listOf("rss"), merged.map { it.keyword })
    }

    @Test
    fun `union local and imported`() {
        val merged = mergeSearchHistoryForImport(
            existing = listOf(SearchHistoryEntry("local", now - 500)),
            imported = listOf(SearchHistoryEntry("imported", now)),
            nowMs = now,
        )
        assertEquals(setOf("local", "imported"), merged.map { it.keyword }.toSet())
    }
}
