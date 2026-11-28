package com.xmankevin.lightspot.data.image

import android.content.Context
import com.xmankevin.lightspot.data.image.ImageCacheRepository
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.util.cleanup.CoilCacheCleaner
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 7 天 prune：Repository 单 URL 单文件 + 联动 Coil 键驱逐。 */
class ImageCachePruner(
    private val repository: ImageCacheRepository,
) {
    suspend fun pruneExcept(
        context: Context,
        urlsToKeep: Set<String>,
    ) = withContext(Dispatchers.IO) {
        val normalizedKeep = urlsToKeep.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val cached = repository.listCachedUrls()
        val toDelete = cached.filter { it.trim() !in normalizedKeep }
        if (toDelete.isEmpty()) return@withContext
        val coilKeys = toDelete.flatMap { url -> coilKeysForHttpUrl(url) }
        CoilCacheCleaner.evictCoilCachesForKeys(context, coilKeys)
        toDelete.forEach { repository.delete(it) }
    }

    /** 正向删除指定 URL 的 Repository 缓存（不驱逐 Coil，上层 [CoilCacheCleaner.cleanOldImageCache] 已处理）。 */
    suspend fun deleteUrls(urls: Set<String>) = withContext(Dispatchers.IO) {
        val normalized = urls.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (normalized.isEmpty()) return@withContext
        normalized.forEach { repository.delete(it) }
    }

    private fun coilKeysForHttpUrl(url: String): List<String> {
        val u = url.trim()
        if (!u.startsWith("http://", ignoreCase = true) && !u.startsWith("https://", ignoreCase = true)) {
            return emptyList()
        }
        return buildList {
            add(FeedCoverImageCacheKeys.forHttpCoverUrl(u))
            addAll(ArticleImageCacheKeys.coilKeysForHttpImageUrl(u))
        }
    }
}
