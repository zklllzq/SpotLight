package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyTranslationConversionTest {

    @Test
    fun mergePrefersNewerIncoming() {
        val old = TranslationCacheEntry("t0", "b0", 10)
        val incoming = TranslationCacheEntry("t1", "b1", 20)
        val merged = LegacyTranslationConversion.mergePreferNewer(old, incoming)
        assertEquals("t1", merged.translatedTitle)
    }

    @Test
    fun inspectRequiresWorkWhenSourcePresent() {
        val inspection = LegacyTranslationConversion.inspect(roomRowCount = 3, integralEntryCount = 2)
        assertTrue(inspection.requiresWork)
        assertEquals(5, inspection.estimatedUnits)
    }

    @Test
    fun validateBeforeDelete_sourceRetainedUntilCleanup() {
        val source = mutableSetOf("a", "b")
        val target = mutableMapOf<String, TranslationCacheEntry>()
        var sourceDeleted = false
        for (link in source) {
            target[link] = LegacyTranslationConversion.mergePreferNewer(
                target[link],
                TranslationCacheEntry(link, "body", 1),
            )
        }
        assertFalse(sourceDeleted)
        assertTrue(LegacyTranslationConversion.validateTargets(source) { it in target })
        sourceDeleted = true
        source.clear()
        assertTrue(target.keys.containsAll(setOf("a", "b")))
        assertTrue(source.isEmpty())
    }
}

class ArticleBatchCheckpointTest {

    @Test
    fun resumeSkipsCompletedPrefix() {
        val links = (1..10).map { "https://example.com/$it" }
        val first = ArticleBatchCheckpoint.nextLinks(links, lastProcessedLink = null)
        assertEquals(10, first.size)
        val resumed = ArticleBatchCheckpoint.nextLinks(links, lastProcessedLink = "https://example.com/4")
        assertEquals("https://example.com/5", resumed.first())
    }

    @Test
    fun nextLinks_whenCursorMissingFromShrinkingPending_startsAtRemainingHead() {
        val remaining = (81..160).map { "https://example.com/$it" }
        val next = ArticleBatchCheckpoint.nextLinks(
            remaining,
            lastProcessedLink = "https://example.com/80",
        )
        assertEquals("https://example.com/81", next.first())
        assertEquals(80, next.size)
    }

    @Test
    fun shrinkingPending_twoFullBatches_coversAllWithoutDroppingTail() {
        val all = (1..100).map { "https://example.com/$it" }
        val first = ArticleBatchCheckpoint.nextLinks(all, lastProcessedLink = null)
        assertEquals(80, first.size)
        assertEquals("https://example.com/1", first.first())
        assertEquals("https://example.com/80", first.last())
        val remaining = all.drop(first.size)
        val second = ArticleBatchCheckpoint.nextLinks(remaining, lastProcessedLink = first.last())
        assertEquals(20, second.size)
        assertEquals("https://example.com/81", second.first())
        assertEquals("https://example.com/100", second.last())
        assertTrue(ArticleBatchCheckpoint.isComplete(second.size))
    }

    @Test
    fun incompleteBatchIsNotTerminal() {
        assertFalse(ArticleBatchCheckpoint.isComplete(ArticleBatchCheckpoint.BATCH_SIZE))
        assertTrue(ArticleBatchCheckpoint.isComplete(3))
    }

    @Test
    fun nextLinks_sourceKeepsShrinkingPendingCursor() {
        val file = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/core/migration/ArticleBatchCheckpoint.kt"),
            java.io.File("../app/src/main/java/com/xmankevin/lightspot/core/migration/ArticleBatchCheckpoint.kt"),
        ).first { it.isFile }
        val text = file.readCode()
        assertTrue(text.hasCode("lastProcessedLink !in sortedLinks"))
        assertTrue(
            file.readText().contains("pending 会随成功写入缩小") ||
                file.readText().contains("已不在列表里"),
        )
    }
}
