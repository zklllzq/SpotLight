package com.xmankevin.lightspot.data.prefs

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ImageCacheDataStoreDecodedStreamTest {

    @Test
    fun openDecodedStream_returnsOriginalBytesAfterBinaryPersist() {
        val store = ImageCacheDataStore(RuntimeEnvironment.getApplication())
        val url = "https://img.example.com/large.jpg"
        val original = ByteArray(300_000) { (it * 31 + 7).toByte() }
        runBlocking { store.setFromBinaryStream(url, original.inputStream()) }

        val decoded = store.openDecodedStreamSync(url)?.use { it.readBytes() }

        assertArrayEquals(original, decoded)
    }

    @Test
    fun openDecodedStream_toleratesLineWrappedBase64() {
        val store = ImageCacheDataStore(RuntimeEnvironment.getApplication())
        val url = "https://img.example.com/imported.png"
        val original = ByteArray(5_000) { (it % 251).toByte() }
        val wrapped = java.util.Base64.getMimeEncoder().encodeToString(original)
        runBlocking { store.set(url, wrapped) }

        val decoded = store.openDecodedStreamSync(url)?.use { it.readBytes() }

        assertArrayEquals(original, decoded)
    }

    @Test
    fun openDecodedStream_missReturnsNull() {
        val store = ImageCacheDataStore(RuntimeEnvironment.getApplication())
        assertNull(store.openDecodedStreamSync("https://img.example.com/none.jpg"))
    }
}
