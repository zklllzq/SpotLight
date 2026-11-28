package com.xmankevin.lightspot.data.image

import android.content.Context
import coil3.SingletonImageLoader
import com.xmankevin.lightspot.data.image.ImageCacheRepository
import com.xmankevin.lightspot.data.image.ImageCachePersistPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer

/** 原字节落盘：Coil 磁盘流式拷贝或 Base64 直写（导入/迁移路径）。 */
class ImageCacheWriter(
    private val repository: ImageCacheRepository,
) {
    suspend fun persistBase64(url: String, base64: String) {
        if (url.isBlank() || base64.isBlank()) return
        repository.set(url, base64)
    }

    suspend fun persistFromCoilDisk(
        context: Context,
        url: String,
        diskCacheKey: String,
    ): Boolean = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext false
        if (repository.exists(url)) return@withContext true
        val keys = ImageCachePersistPolicy.coilDiskPersistKeyCandidates(url, diskCacheKey)
        if (keys.isEmpty()) return@withContext false
        val diskCache = SingletonImageLoader.get(context).diskCache ?: return@withContext false
        for (key in keys) {
            val copied = diskCache.openSnapshot(key)?.use { snapshot ->
                diskCache.fileSystem.source(snapshot.data).buffer().use { source ->
                    repository.setFromBinaryStream(url, source.inputStream())
                }
                true
            } ?: false
            if (copied) return@withContext true
        }
        false
    }
}
