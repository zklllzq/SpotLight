package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.data.image.ImageCacheRepository
/** Repository-first 解析：network 请求前优先返回 data URI。 */
class ImageCacheResolver(
    private val repository: ImageCacheRepository,
) {
    fun resolveBase64Sync(url: String): String? = repository.getSync(url)

    suspend fun resolveBase64(url: String): String? = repository.get(url)

    fun resolveDataUriSync(url: String): String? =
        resolveBase64Sync(url)?.let { ImageCacheMime.dataUriFromBase64(it) }

    suspend fun resolveDataUri(url: String): String? =
        resolveBase64(url)?.let { ImageCacheMime.dataUriFromBase64(it) }

    /** 命中 Repository 时返回 data URI，否则返回原始 http(s) URL。 */
    fun resolveNetworkModelSync(url: String): Any? {
        if (url.isBlank()) return null
        return resolveDataUriSync(url) ?: url
    }

    suspend fun resolveNetworkModel(url: String): Any? {
        if (url.isBlank()) return null
        return resolveDataUri(url) ?: url
    }
}
