package com.xmankevin.lightspot.data.prefs

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ImageCacheDataStoreDeleteTest {

    @Test
    fun delete_removesCachedEntry() {
        val context = RuntimeEnvironment.getApplication()
        val store = ImageCacheDataStore(context)
        val url = "https://example.com/img.png"
        runBlocking {
            store.set(url, "iVBORw0KGgo=")
            store.delete(url)
            assertNull(store.get(url))
        }
    }
}
