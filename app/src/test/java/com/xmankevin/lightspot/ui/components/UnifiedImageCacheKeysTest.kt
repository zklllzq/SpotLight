package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.business.resolveUnifiedImageCacheKeys
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import com.xmankevin.lightspot.data.image.ImageNoRefererRetryPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedImageCacheKeysTest {

    @Test
    fun `快速滚动与正常滚动应使用不同缓存键`() {
        val normal = resolveUnifiedImageCacheKeys(
            model = "https://cdn.example.com/a.jpg",
            memoryCacheKeyOverride = null,
            diskCacheKeyOverride = null,
            isFastScrolling = false,
            retriedWithoutReferer = false
        )
        val fast = resolveUnifiedImageCacheKeys(
            model = "https://cdn.example.com/a.jpg",
            memoryCacheKeyOverride = null,
            diskCacheKeyOverride = null,
            isFastScrolling = true,
            retriedWithoutReferer = false
        )

        assertNotEquals(normal.memoryKey, fast.memoryKey)
        assertNotEquals(normal.diskKey, fast.diskKey)
        assertEquals("img_https://cdn.example.com/a.jpg", normal.memoryKey)
        assertEquals("img_https://cdn.example.com/a.jpg", normal.diskKey)
    }

    @Test
    fun `重试无 referer 应仅追加重试后缀并保留滚动层级后缀`() {
        val fastRetried = resolveUnifiedImageCacheKeys(
            model = "https://cdn.example.com/a.jpg",
            memoryCacheKeyOverride = "cover_1",
            diskCacheKeyOverride = "cover_1",
            isFastScrolling = true,
            retriedWithoutReferer = true
        )

        assertEquals("cover_1_fastscroll_noref", fastRetried.memoryKey)
        assertEquals("cover_1_fastscroll_noref", fastRetried.diskKey)
    }

    @Test
    fun `只有无 referer 缓存时直接走该键`() {
        val present = setOf("cover_1_noref")
        assertTrue(ImageNoRefererRetryPolicy.shouldStartWithoutReferer("cover_1") { it in present })
        assertFalse(ImageNoRefererRetryPolicy.shouldStartWithoutReferer("cover_1") { it == "cover_1" })
        assertFalse(ImageNoRefererRetryPolicy.shouldStartWithoutReferer("cover_1") { false })
        assertFalse(ImageNoRefererRetryPolicy.shouldStartWithoutReferer(null) { true })
    }

    @Test
    fun `加载重试键与封面清理保留键是同一把`() {
        val retried = resolveUnifiedImageCacheKeys(
            model = "https://x/c.jpg",
            memoryCacheKeyOverride = "cover_1",
            diskCacheKeyOverride = "cover_1",
            isFastScrolling = false,
            retriedWithoutReferer = true,
        )
        assertEquals(ImageNoRefererRetryPolicy.retryKey("cover_1"), retried.diskKey)
        val base = ArticleVideoCoverCacheKeys.diskKey("a", "b", "c")
        assertEquals(
            listOf(base, ImageNoRefererRetryPolicy.retryKey(base)),
            ArticleVideoCoverCacheKeys.keysToKeep("a", "b", "c"),
        )
    }
}
