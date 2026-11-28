package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadLaterPrunePolicyTest {

    private val anchor = 1_700_000_000_000L
    private val cutoff = anchor - 7L * 24 * 60 * 60 * 1000

    @Test
    fun partitionByAge_removesEntriesOlderThanCutoff() {
        val old = ReadLaterEntry(
            link = "https://example.com/old",
            title = "Old",
            source = "Src",
            addedAt = anchor,
            pubDate = "2020-01-01T00:00:00",
        )
        val recent = ReadLaterEntry(
            link = "https://example.com/recent",
            title = "Recent",
            source = "Src",
            addedAt = cutoff - 1L,
            pubDate = "2099-06-01T12:00:00",
        )
        val (keep, removed) = ReadLaterPrunePolicy.partitionByAge(
            entries = mapOf(old.link to old, recent.link to recent),
            cutoffMs = cutoff,
            entryAgeMs = ReadLaterPrunePolicy::entryRetentionAgeMs,
        )
        assertEquals(setOf(recent.link), keep.keys)
        assertEquals(setOf(old.link), removed)
    }

    @Test
    fun partitionByAge_removesArchivedEntriesToo() {
        val old = ReadLaterEntry(
            link = "https://example.com/archived",
            title = "Archived",
            source = "Src",
            addedAt = anchor,
            pubDate = "2020-01-01T00:00:00",
            archived = true,
        )
        val (_, removed) = ReadLaterPrunePolicy.partitionByAge(
            entries = mapOf(old.link to old),
            cutoffMs = cutoff,
            entryAgeMs = ReadLaterPrunePolicy::entryRetentionAgeMs,
        )
        assertEquals(setOf(old.link), removed)
    }

    @Test
    fun entryRetentionAgeMs_prefersPubDateOverAddedAt() {
        val entry = ReadLaterEntry(
            link = "https://example.com/x",
            title = "T",
            source = "Src",
            addedAt = anchor,
            pubDate = "2020-01-01T00:00:00",
        )
        val age = ReadLaterPrunePolicy.entryRetentionAgeMs(entry)
        assertTrue(age < cutoff)
        assertTrue(age < entry.addedAt)
    }

    @Test
    fun entryRetentionAgeMs_fallsBackToAddedAtWhenPubDateBlank() {
        val entry = ReadLaterEntry(
            link = "https://example.com/x",
            title = "T",
            source = "Src",
            addedAt = 42L,
            pubDate = "",
        )
        assertEquals(42L, ReadLaterPrunePolicy.entryRetentionAgeMs(entry))
    }

    @Test
    fun filterOrderedLinks_dropsRemoved() {
        val filtered = ReadLaterPrunePolicy.filterOrderedLinks(
            orderedLinks = listOf("a", "b", "c"),
            keepLinks = setOf("a", "c"),
        )
        assertEquals(listOf("a", "c"), filtered)
    }
}
