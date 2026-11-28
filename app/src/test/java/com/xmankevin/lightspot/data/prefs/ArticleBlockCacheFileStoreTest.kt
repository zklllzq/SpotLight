package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.path.createTempDirectory

class ArticleBlockCacheFileStoreTest {

    @Test
    fun `save and get by link`() {
        val dir = createTempDirectory(prefix = "block_cache_test_").toFile()
        try {
            val store = ArticleBlockCacheFileStore(baseDir = dir, maxEntries = 10)
            val entry = ArticleBlockCacheEntry(blockJson = """{"blocks":[{"t":"p","c":"hello"}]}""")
            store.save("https://a.com/1", entry)
            val loaded = store.get("https://a.com/1")
            assertNotNull(loaded)
            assertEquals(entry.blockJson, loaded?.blockJson)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `prune oldest when reach max entries`() {
        val dir = createTempDirectory(prefix = "block_cache_prune_").toFile()
        try {
            val store = ArticleBlockCacheFileStore(baseDir = dir, maxEntries = 5)
            repeat(12) { idx ->
                store.save(
                    "https://a.com/$idx",
                    ArticleBlockCacheEntry(blockJson = """{"i":$idx}"""),
                )
            }
            val all = store.getAll()
            assertTrue(all.size <= 5)
            assertTrue(all.containsKey("https://a.com/11"))
        } finally {
            dir.deleteRecursively()
        }
    }
}

