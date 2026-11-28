package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImageCacheOriginalBytesPolicyTest {

    @Test
    fun writerAndDataStore_copyBinary_noJpegRecompress() {
        val writer = locate("ImageCacheWriter.kt", "data/image/")
        val store = locate("ImageCacheDataStore.kt", "data/prefs/")
        val writerText = writer.readCode()
        val storeText = store.readCode()
        assertTrue(writerText.hasCode("setFromBinaryStream"))
        assertFalse("Coil 落盘不得 JPEG 二次压缩", writerText.hasCode("CompressFormat.JPEG"))
        assertTrue(storeText.hasCode("binaryInput.copyTo"))
        assertFalse(storeText.hasCode("bitmap.compress"))
        assertFalse(storeText.hasCode("CompressFormat.JPEG"))
    }

    @Test
    fun displayBitmapCache_storesLosslessOnly() {
        val cache = locate("ArticleDisplayBitmapCache.kt", "data/image/").readCode()
        assertTrue(cache.hasCode("CompressFormat.WEBP_LOSSLESS"))
        for (lossy in listOf("CompressFormat.JPEG", "CompressFormat.WEBP_LOSSY", "CompressFormat.WEBP,")) {
            assertFalse("正文预览小图不得有损再压：$lossy", cache.hasCode(lossy))
        }
    }

    private fun locate(fileName: String, subdir: String): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$subdir$fileName"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$subdir$fileName"),
            File("../app/src/main/java/com/xmankevin/lightspot/$subdir$fileName"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到 $fileName")
    }
}
