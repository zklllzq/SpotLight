package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.data.source.FakeImageCacheRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImageCachePrunerTest {

    private val repo = FakeImageCacheRepository()

    @Test
    fun pruneExcept_deletesUrlsNotInKeepSet() = runTest {
        repo.set("https://keep.example/a.jpg", "a")
        repo.set("https://drop.example/b.jpg", "b")
        val pruner = ImageCachePruner(repo)
        pruner.pruneExcept(
            context = androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            urlsToKeep = setOf("https://keep.example/a.jpg"),
        )
        assertTrue(repo.exists("https://keep.example/a.jpg"))
        assertFalse(repo.exists("https://drop.example/b.jpg"))
    }

    @Test
    fun listCachedUrls_tracksInsertedEntries() = runTest {
        repo.set("https://a", "1")
        repo.set("https://b", "2")
        assertEquals(2, repo.listCachedUrls().size)
    }
}
