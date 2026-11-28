package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.data.source.FakeImageCacheRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCacheResolverTest {

    private val repo = FakeImageCacheRepository()
    private val resolver = ImageCacheResolver(repo)

    @Test
    fun resolveDataUriSync_returnsPngMimeForPngPrefix() {
        repo.setSync("https://example.com/a.png", "iVBORw0KGgo=")
        val uri = resolver.resolveDataUriSync("https://example.com/a.png")
        assertTrue(uri!!.startsWith("data:image/png;base64,"))
    }

    @Test
    fun resolveNetworkModelSync_fallsBackToUrlWhenMissing() {
        assertEquals("https://example.com/miss.jpg", resolver.resolveNetworkModelSync("https://example.com/miss.jpg"))
    }

    @Test
    fun resolveNetworkModelSync_prefersRepositoryDataUri() = runTest {
        repo.set("https://example.com/a.jpg", "/9j/abc")
        assertTrue(
            resolver.resolveNetworkModelSync("https://example.com/a.jpg").toString()
                .startsWith("data:image/jpeg;base64,"),
        )
    }

    @Test
    fun resolveDataUriSync_returnsNullForBlankBase64() = runTest {
        repo.set("https://example.com/blank", "   ")
        assertNull(resolver.resolveDataUriSync("https://example.com/blank"))
    }

    private fun FakeImageCacheRepository.setSync(url: String, base64: String) {
        kotlinx.coroutines.runBlocking { set(url, base64) }
    }
}
