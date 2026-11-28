package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.business.resolveUnifiedImageCacheKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
}
