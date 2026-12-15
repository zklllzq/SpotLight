package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import android.app.Application
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ArticleBlockCacheFileStoreTest {

    @Test
    fun `save and get by link`() {
        val dir = createTempDirectory(prefix = "block_cache_test_").toFile()
        try {
            val store = ArticleBlockCacheFileStore(baseDir = dir)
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
    fun `saving many entries keeps every file`() {
        val dir = createTempDirectory(prefix = "block_cache_keep_").toFile()
        try {
            val store = ArticleBlockCacheFileStore(baseDir = dir)
            repeat(12) { idx ->
                store.save(
                    "https://a.com/$idx",
                    ArticleBlockCacheEntry(blockJson = """{"i":$idx}"""),
                )
            }
            val all = store.getAll()
            assertEquals(12, all.size)
            assertTrue(all.containsKey("https://a.com/0"))
            assertTrue(all.containsKey("https://a.com/11"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `oversized block json is stored blank instead of a cut document`() {
        val dir = createTempDirectory(prefix = "block_cache_oversize_").toFile()
        try {
            val store = ArticleBlockCacheFileStore(baseDir = dir)
            val link = "https://a.com/huge"
            store.save(link, ArticleBlockCacheEntry(blockJson = "x".repeat(500_001)))
            assertEquals("", store.get(link)?.blockJson)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `legacy cut at 500000 chars reads as blank`() {
        val dir = createTempDirectory(prefix = "block_cache_cut_").toFile()
        try {
            val store = ArticleBlockCacheFileStore(baseDir = dir)
            val link = "https://a.com/cut"
            store.save(link, ArticleBlockCacheEntry(blockJson = """[{"t":"p"}""".padEnd(500_000, ' ')))
            assertEquals("", store.get(link)?.blockJson)
        } finally {
            dir.deleteRecursively()
        }
    }
}

