package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * B1 分片存储（译文 entry）：round-trip / getForLinks / pruneByAge。
 */
class ArticleSideCacheFileStoreTest {

    private fun newStore(dir: File) = ArticleSideCacheFileStore(
        baseDir = dir,
        entrySerializer = TranslationCacheEntry.serializer(),
        generatedAtOf = { it.generatedAt },
        json = LightSpotJsonEngine.shared,
    )

    private fun tempDir(): File = Files.createTempDirectory("sidecache").toFile()

    @Test
    fun `round trip get and getForLinks subset`() {
        val store = newStore(tempDir())
        store.save("a", TranslationCacheEntry("TA", "BA", 1L))
        store.save("b", TranslationCacheEntry("TB", "BB", 2L))
        store.save("c", TranslationCacheEntry("TC", "BC", 3L))

        assertEquals("TA", store.get("a")?.translatedTitle)
        assertNull(store.get("missing"))

        val subset = store.getForLinks(listOf("a", "c", "missing"))
        assertEquals(setOf("a", "c"), subset.keys)
        assertEquals("TC", subset["c"]?.translatedTitle)
    }

    @Test
    fun `getAll returns every entry`() {
        val store = newStore(tempDir())
        store.save("a", TranslationCacheEntry("TA", "BA", 1L))
        store.save("b", TranslationCacheEntry("TB", "BB", 2L))
        assertEquals(setOf("a", "b"), store.getAll().keys)
    }

    @Test
    fun `deleteForLinks removes only requested`() {
        val store = newStore(tempDir())
        store.save("a", TranslationCacheEntry("TA", "BA", 1L))
        store.save("b", TranslationCacheEntry("TB", "BB", 2L))
        val deleted = store.deleteForLinks(listOf("a"))
        assertEquals(1, deleted)
        assertNull(store.get("a"))
        assertEquals("TB", store.get("b")?.translatedTitle)
    }

    @Test
    fun `pruneByAge keeps retained and fresh, drops old non-retained`() {
        val store = newStore(tempDir())
        val now = System.currentTimeMillis()
        store.save("fav", TranslationCacheEntry("FAV", "BFAV", now - 100_000_000L))
        store.save("fresh", TranslationCacheEntry("FRESH", "BFRESH", now))
        store.save("stale", TranslationCacheEntry("STALE", "BSTALE", now - 100_000_000L))

        val cutoff = now - 10_000L
        val removed = store.pruneByAge(retainLinks = setOf("fav"), cutoffMs = cutoff)

        assertEquals(1, removed)
        assertTrue(store.get("fav") != null)
        assertTrue(store.get("fresh") != null)
        assertNull(store.get("stale"))
    }
}
