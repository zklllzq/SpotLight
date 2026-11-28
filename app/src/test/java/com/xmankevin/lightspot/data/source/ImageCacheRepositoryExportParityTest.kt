package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.prefs.ConfigExportImport
import com.xmankevin.lightspot.data.prefs.ExportedConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ensures [ImageCacheRepository] covers export/import needs and `image_cache_data` JSON field parity.
 */
class ImageCacheRepositoryExportParityTest {

    private val repo = FakeImageCacheRepository()

    @Test
    fun imageCacheData_roundTripsInConfigJson() {
        val cache = mapOf(
            "https://example.com/a.jpg" to "base64A",
            "https://example.com/b.png" to "base64B",
        )
        val config = ExportedConfig(imageCacheData = cache)
        val json = ConfigExportImport.toJson(config)
        assertTrue(json.contains("\"image_cache_data\""))
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(cache, parsed?.imageCacheData)
    }

    @Test
    fun repositoryOperations_coverExportImportPaths() = runTest {
        repo.setAll(
            mapOf(
                "https://a/img1" to "1",
                "https://b/img2" to "2",
            ),
        )
        assertTrue(repo.exists("https://a/img1"))
        assertEquals("1", repo.get("https://a/img1"))
        assertEquals(2, repo.getAll().size)
        repo.appendBatch(mapOf("https://c/img3" to "3"))
        assertEquals(3, repo.getAll().size)
        repo.clear()
        assertEquals(0, repo.getAll().size)
    }
}
