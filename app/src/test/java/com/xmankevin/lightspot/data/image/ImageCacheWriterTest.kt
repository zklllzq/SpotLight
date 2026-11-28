package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.data.source.FakeImageCacheRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCacheWriterTest {

    private val repo = FakeImageCacheRepository()
    private val writer = ImageCacheWriter(repo)

    @Test
    fun persistBase64_writesRepository() = runTest {
        writer.persistBase64("https://example.com/a.png", "iVBORw0KGgo=")
        assertEquals("iVBORw0KGgo=", repo.get("https://example.com/a.png"))
    }

    @Test
    fun persistBase64_skipsBlank() = runTest {
        writer.persistBase64("https://example.com/a.png", "  ")
        assertTrue(repo.listCachedUrls().isEmpty())
    }
}
