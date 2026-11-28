package com.xmankevin.lightspot.data.source

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCacheRepositoryTest {

    private val repo = FakeImageCacheRepository()

    @Test
    fun set_and_get_roundTrip() = runTest {
        repo.set("https://example.com/a.jpg", "base64payload")
        assertEquals("base64payload", repo.get("https://example.com/a.jpg"))
        assertEquals("base64payload", repo.getSync("https://example.com/a.jpg"))
    }

    @Test
    fun getAll_respects_limit() = runTest {
        repo.setAll(
            mapOf(
                "https://a" to "1",
                "https://b" to "2",
                "https://c" to "3",
            ),
        )
        assertEquals(2, repo.getAll(limit = 2).size)
    }

    @Test
    fun clear_removes_all_entries() = runTest {
        repo.set("https://x", "y")
        repo.clear()
        assertNull(repo.get("https://x"))
        assertFalse(repo.exists("https://x"))
    }

    @Test
    fun delete_removes_single_entry() = runTest {
        repo.set("https://x", "y")
        repo.delete("https://x")
        assertNull(repo.get("https://x"))
    }

    @Test
    fun listCachedUrls_returns_keys() = runTest {
        repo.set("https://a", "1")
        repo.set("https://b", "2")
        assertEquals(setOf("https://a", "https://b"), repo.listCachedUrls())
    }
}
