package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.business.resolveInitialImageModel
import com.xmankevin.lightspot.ui.business.shouldPersistDataUriCache
import com.xmankevin.lightspot.ui.business.shouldPersistRemoteImageOnLoad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedImageDataUriPolicyTest {

    @Test
    fun `关闭 data uri 缓存时应始终使用原始 model`() {
        val resolved = resolveInitialImageModel(
            model = "https://cdn.example.com/a.png",
            validCachedDataUri = "data:image/jpeg;base64,xxxx",
            enableDataUriCache = false
        )

        assertEquals("https://cdn.example.com/a.png", resolved)
    }

    @Test
    fun `开启 data uri 缓存且有有效缓存时应优先使用缓存`() {
        val dataUri = "data:image/png;base64,xxxx"
        val resolved = resolveInitialImageModel(
            model = "https://cdn.example.com/a.png",
            validCachedDataUri = dataUri,
            enableDataUriCache = true
        )

        assertEquals(dataUri, resolved)
    }

    @Test
    fun `仅在开启 data uri 缓存且为网络图时写入缓存`() {
        assertTrue(
            shouldPersistDataUriCache(
                model = "https://cdn.example.com/a.jpg",
                enableDataUriCache = true
            )
        )
        assertFalse(
            shouldPersistDataUriCache(
                model = "https://cdn.example.com/a.jpg",
                enableDataUriCache = false
            )
        )
        assertFalse(
            shouldPersistDataUriCache(
                model = "file:///sdcard/a.jpg",
                enableDataUriCache = true
            )
        )
    }

    @Test
    fun `提供 onImageCached 时网络图即使未开 data uri 缓存也应持久化`() {
        assertTrue(
            shouldPersistRemoteImageOnLoad(
                model = "https://cdn.example.com/a.jpg",
                enableDataUriCache = false,
                hasOnImageCachedCallback = true,
            )
        )
        assertFalse(
            shouldPersistRemoteImageOnLoad(
                model = "https://cdn.example.com/a.jpg",
                enableDataUriCache = false,
                hasOnImageCachedCallback = false,
            )
        )
    }
}
