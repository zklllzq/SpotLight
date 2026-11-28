package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArticleVideoCoverCacheFileStoreTest {

    private val json = LightSpotJsonEngine.shared

    @Test
    fun saveAndGet_roundTrip() {
        val dir = File.createTempFile("video_cover_cache", "").apply { delete(); mkdirs() }
        val store = ArticleVideoCoverCacheFileStore(dir, json)
        val link = "https://example.com/article"
        val entry = ArticleVideoCoverCacheEntry(
            link = link,
            covers = listOf(
                VideoCoverCachedItem(
                    blockKey = "block_VideoBlock_1_0",
                    videoUrl = "https://www.bilibili.com/video/BV1xx",
                    coverUrl = "https://i0.hdslb.com/poster.jpg",
                ),
            ),
        )

        store.save(link, entry)
        val loaded = store.get(link)

        assertEquals(link, loaded?.link)
        assertEquals(1, loaded?.covers?.size)
        assertEquals("block_VideoBlock_1_0", loaded?.covers?.first()?.blockKey)
    }

    @Test
    fun save_withEmptyCovers_deletesFile() {
        val dir = File.createTempFile("video_cover_cache", "").apply { delete(); mkdirs() }
        val store = ArticleVideoCoverCacheFileStore(dir, json)
        val link = "https://example.com/empty"

        store.save(
            link,
            ArticleVideoCoverCacheEntry(
                link = link,
                covers = listOf(
                    VideoCoverCachedItem("k", "v", "c"),
                ),
            ),
        )
        assertTrue(store.get(link) != null)

        store.save(link, ArticleVideoCoverCacheEntry(link = link, covers = emptyList()))
        assertNull(store.get(link))
    }

    @Test
    fun deleteForLinks_removesOnlyTarget() {
        val dir = File.createTempFile("video_cover_cache", "").apply { delete(); mkdirs() }
        val store = ArticleVideoCoverCacheFileStore(dir, json)
        val linkA = "https://example.com/a"
        val linkB = "https://example.com/b"
        val item = VideoCoverCachedItem("k", "v", "c")

        store.save(linkA, ArticleVideoCoverCacheEntry(linkA, listOf(item)))
        store.save(linkB, ArticleVideoCoverCacheEntry(linkB, listOf(item)))

        val deleted = store.deleteForLinks(listOf(linkA))

        assertEquals(1, deleted)
        assertNull(store.get(linkA))
        assertTrue(store.get(linkB) != null)
    }
}
