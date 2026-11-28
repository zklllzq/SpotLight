package com.xmankevin.lightspot.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArticleMediaSidecarStoreTest {

    @Test
    fun save_and_get_entry_by_image_url() {
        val dir = File.createTempFile("media-sidecar", "").apply { delete(); mkdirs() }
        val store = ArticleMediaSidecarStore(dir)
        val link = "https://example.com/article/1"
        val imageUrl = "https://cdn.example.com/photo.jpg"
        store.save(
            link,
            mapOf(
                imageUrl to ArticleMediaSidecarStore.Entry(
                    imageUrl = imageUrl,
                    fetchUrl = "https://cdn.example.com/photo.heic",
                    pairedVideoUrl = "https://cdn.example.com/photo.mov",
                    heicHint = true,
                ),
            ),
        )
        val loaded = store.get(link, imageUrl)
        requireNotNull(loaded)
        assertEquals("https://cdn.example.com/photo.heic", loaded.fetchUrl)
        assertEquals("https://cdn.example.com/photo.mov", loaded.pairedVideoUrl)
        assertTrue(loaded.heicHint)
    }

    @Test
    fun delete_for_links_removes_sidecar() {
        val dir = File.createTempFile("media-sidecar-del", "").apply { delete(); mkdirs() }
        val store = ArticleMediaSidecarStore(dir)
        val link = "https://example.com/article/2"
        store.save(
            link,
            mapOf("https://cdn.example.com/a.jpg" to ArticleMediaSidecarStore.Entry(imageUrl = "https://cdn.example.com/a.jpg")),
        )
        assertEquals(1, store.deleteForLinks(listOf(link)))
        assertNull(store.get(link, "https://cdn.example.com/a.jpg"))
    }
}
