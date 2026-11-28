package com.xmankevin.lightspot.data.image

import android.content.Context
import android.util.Base64
import coil3.SingletonImageLoader
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import com.xmankevin.lightspot.data.image.ImageCachePersistPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

/** 统一图片缓存编排：解析 / 写入 / 裁剪。 */
class ImageCacheCoordinator(
    val resolver: ImageCacheResolver,
    private val writer: ImageCacheWriter,
    private val pruner: ImageCachePruner,
) {
    fun resolveNetworkModelSync(url: String): Any? = resolver.resolveNetworkModelSync(url)

    suspend fun resolveNetworkModel(url: String): Any? = resolver.resolveNetworkModel(url)

    suspend fun persistFromCoilDisk(
        context: Context,
        url: String,
        diskCacheKey: String,
    ): Boolean = writer.persistFromCoilDisk(context, url, diskCacheKey)

    suspend fun persistBase64(url: String, base64: String) = writer.persistBase64(url, base64)

    suspend fun pruneRepositoryExcept(context: Context, urlsToKeep: Set<String>) =
        pruner.pruneExcept(context, urlsToKeep)

    /** 正向删除指定 URL 的 Repository 缓存（不驱逐 Coil，上层已处理）。 */
    suspend fun deleteUrls(urls: Set<String>) =
        pruner.deleteUrls(urls)

    /**
     * 在 IO 线程把 Repository 原图写入 Coil disk（列表封面键）。
     * 成功后列表只用 http URL + 同一 diskCacheKey，并须 [CachePolicy.DISABLED] 禁网；
     * **禁止**把 data URI 送进 Compose（主线程 Base64/大图会掉帧，见 mem-005/006）。
     *
     * [sizePx] 保留与调用方对齐的 API；落盘为原字节，由 AsyncImage 按缩略尺寸解码。
     */
    suspend fun warmFeedCoverCoilFromRepository(
        context: Context,
        url: String,
        @Suppress("UNUSED_PARAMETER") sizePx: Int = FeedCoverImageCacheKeys.LIST_DECODE_PX,
    ): Boolean = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("ImageCacheCoordinator.warmFeedCoverCoilFromRepository") {
        if (!ImageCachePersistPolicy.shouldResolveRepositoryForFeedCoverDisplay(url)) {
            return@ioSection false
        }
        val diskKey = FeedCoverImageCacheKeys.forHttpCoverUrl(url)
        val loader = SingletonImageLoader.get(context)
        val disk = loader.diskCache ?: return@ioSection false
        disk.openSnapshot(diskKey)?.use { return@ioSection true }
        FeedCoverCoilWarmSlots.withPermit {
            disk.openSnapshot(diskKey)?.use { return@withPermit true }
            val b64 = resolver.resolveBase64(url) ?: return@withPermit false
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: return@withPermit false
            val editor = disk.openEditor(diskKey) ?: return@withPermit false
            try {
                disk.fileSystem.write(editor.data) { write(bytes) }
                editor.commit()
                true
            } catch (e: CancellationException) {
                runCatching { editor.abort() }
                throw e
            } catch (_: Throwable) {
                runCatching { editor.abort() }
                false
            }
        }
    }

    /**
     * 正文离线：Repository 有原件但 Coil full 磁盘 miss 时，在 IO 写入 Coil disk（禁止 Compose data URI）。
     * 全局限并发，避免多图同时 Base64.decode 打爆 young GC。
     */
    suspend fun warmArticleImageCoilFromRepository(
        context: Context,
        url: String,
    ): Boolean = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("ImageCacheCoordinator.warmArticleImageCoilFromRepository") {
        if (url.isBlank()) return@ioSection false
        val diskKey = ArticleImageCacheKeys.full(url)
        val loader = SingletonImageLoader.get(context)
        val disk = loader.diskCache ?: return@ioSection false
        disk.openSnapshot(diskKey)?.use { return@ioSection true }
        ArticleImageCoilWarmSlots.withPermit {
            disk.openSnapshot(diskKey)?.use { return@withPermit true }
            val b64 = resolver.resolveBase64(url) ?: return@withPermit false
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: return@withPermit false
            val editor = disk.openEditor(diskKey) ?: return@withPermit false
            try {
                disk.fileSystem.write(editor.data) { write(bytes) }
                editor.commit()
                true
            } catch (e: CancellationException) {
                runCatching { editor.abort() }
                throw e
            } catch (_: Throwable) {
                runCatching { editor.abort() }
                false
            }
        }
    }

    private companion object {
        val ArticleImageCoilWarmSlots = Semaphore(permits = 2)
        /** 与正文预热同档限流，避免列表滑动时多封面同时 Base64.decode。 */
        val FeedCoverCoilWarmSlots = Semaphore(permits = 2)
    }
}
