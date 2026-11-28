package com.xmankevin.lightspot.data.image

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.prefs.ImageCacheDataStore
import com.xmankevin.lightspot.data.image.DataStoreImageCacheRepository
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.util.cleanup.CoilCacheCleaner
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 验证 7 天 prune 链路对 Repository 是**真删**（磁盘文件消失），不是仅内存标记。
 * 对应 [ImageCachePruner] ← [CoilCacheCleaner.cleanOldImageCache] 的 httpUrlsToKeep 联动。
 */
@RunWith(RobolectricTestRunner::class)
class ImageCachePruneRealDeleteTest {

    private lateinit var context: Context
    private lateinit var dataStore: ImageCacheDataStore
    private lateinit var repository: DataStoreImageCacheRepository
    private lateinit var pruner: ImageCachePruner
    private lateinit var cacheDir: File

    private val coverUrl = "https://cdn.example.com/feed-cover.jpg"
    private val bodyPngUrl = "https://cdn.example.com/body.png"
    private val bodyGifUrl = "https://cdn.example.com/anim.gif"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dataStore = ImageCacheDataStore(context)
        repository = DataStoreImageCacheRepository(dataStore)
        pruner = ImageCachePruner(repository)
        cacheDir = File(context.filesDir, "image_cache")
        runTest {
            repository.clear()
        }
    }

    @Test
    fun pruneExcept_removesRepositoryFilesFromDisk_notFakeDelete() = runTest {
        repository.set(coverUrl, "iVBORw0KGgo=")
        repository.set(bodyPngUrl, "iVBORw0KGgo=")
        repository.setFromBinaryStream(bodyGifUrl, ByteArrayInputStream(MIN_GIF_BYTES))

        assertEquals(3, countCacheFilesOnDisk())
        assertEquals(3, repository.listCachedUrls().size)

        pruner.pruneExcept(context, urlsToKeep = setOf(coverUrl))

        assertTrue(repository.exists(coverUrl))
        assertFalse(repository.exists(bodyPngUrl))
        assertFalse(repository.exists(bodyGifUrl))
        assertNull(repository.get(bodyPngUrl))
        assertNull(repository.get(bodyGifUrl))
        assertNull(dataStore.getCacheFile(bodyPngUrl))
        assertNull(dataStore.getCacheFile(bodyGifUrl))
        assertEquals(1, countCacheFilesOnDisk())
        assertEquals(setOf(coverUrl), repository.listCachedUrls())
    }

    @Test
    fun pruneExcept_coilEvictKeys_includeCoverBodyAndGifVariants() = runTest {
        val dropped = bodyGifUrl
        val keys = buildList {
            add(FeedCoverImageCacheKeys.forHttpCoverUrl(dropped))
            addAll(ArticleImageCacheKeys.coilKeysForHttpImageUrl(dropped))
        }
        assertTrue(keys.contains(ArticleImageCacheKeys.preview(dropped, 1205)))
        CoilCacheCleaner.evictCoilCachesForKeys(context, keys)
    }

    @Test
    fun pruneExcept_keepsFavoriteArticleImagesWhenInKeepSet() = runTest {
        repository.set(coverUrl, "a")
        repository.set(bodyGifUrl, "R0lGO")
        pruner.pruneExcept(context, urlsToKeep = setOf(coverUrl, bodyGifUrl))
        assertEquals(setOf(coverUrl, bodyGifUrl), repository.listCachedUrls())
        assertEquals(2, countCacheFilesOnDisk())
    }

    @Test
    fun delete_viaRepository_removesPhysicalFile() = runTest {
        repository.set(bodyPngUrl, "iVBORw0KGgo=")
        val before = dataStore.getCacheFile(bodyPngUrl)
        assertTrue(before?.isFile == true)

        repository.delete(bodyPngUrl)

        assertNull(dataStore.getCacheFile(bodyPngUrl))
        assertNull(repository.getSync(bodyPngUrl))
        assertEquals(0, countCacheFilesOnDisk())
    }

    private suspend fun countCacheFilesOnDisk(): Int =
        repository.listCachedUrls().size.also {
            val dirCount = cacheDir.listFiles()?.count { it.isFile } ?: 0
            assertEquals("listCachedUrls 与磁盘文件数应一致", it, dirCount)
        }

    companion object {
        // 最小 GIF 魔数 + 少量 payload，用于 stream 落盘路径
        private val MIN_GIF_BYTES = byteArrayOf(
            0x47, 0x49, 0x46, 0x38, 0x39, 0x61, // GIF89a
            0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00,
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
            0x02, 0x02, 0x44, 0x01, 0x00, 0x3B,
        )
    }
}
