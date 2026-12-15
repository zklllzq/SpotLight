package com.xmankevin.lightspot.data.image
import android.content.Context
import com.xmankevin.lightspot.data.prefs.ImageCacheDataStore
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph

/**
 * UI-neutral image cache access. [com.xmankevin.lightspot.ui.unified.UnifiedImage] MUST NOT
 * write caches directly; callers persist via this repository for config export parity.
 */
interface ImageCacheRepository {
    fun getSync(url: String): String?
    /** 同步只查是否有缓存文件，不读 Base64（Compose 主线程安全）。 */
    fun existsSync(url: String): Boolean
    suspend fun exists(url: String): Boolean
    /** 原字节流（流式 Base64 解码，不整份进堆）；未命中返回 null。只在 IO 线程调用。 */
    fun openDecodedStreamSync(url: String): InputStream?
    suspend fun get(url: String): String?
    suspend fun getAll(limit: Int = Int.MAX_VALUE): Map<String, String>
    suspend fun listCachedUrls(): Set<String>
    suspend fun set(url: String, base64: String)
    suspend fun setFromBinaryStream(url: String, binaryInput: InputStream)
    suspend fun delete(url: String)
    suspend fun setAll(map: Map<String, String>)
    suspend fun appendBatch(batch: Map<String, String>)
    suspend fun clear()
}

class DataStoreImageCacheRepository(
    private val dataStore: ImageCacheDataStore,
) : ImageCacheRepository {
    override fun getSync(url: String): String? = dataStore.getSync(url)

    override fun existsSync(url: String): Boolean = dataStore.existsSync(url)

    override suspend fun exists(url: String): Boolean = dataStore.exists(url)

    override fun openDecodedStreamSync(url: String): InputStream? = dataStore.openDecodedStreamSync(url)

    override suspend fun get(url: String): String? = dataStore.get(url)

    override suspend fun getAll(limit: Int): Map<String, String> = dataStore.getAll(limit)

    override suspend fun listCachedUrls(): Set<String> = dataStore.listCachedUrls()

    override suspend fun set(url: String, base64: String) {
        dataStore.set(url, base64)
    }

    override suspend fun setFromBinaryStream(url: String, binaryInput: InputStream) {
        dataStore.setFromBinaryStream(url, binaryInput)
    }

    override suspend fun delete(url: String) {
        dataStore.delete(url)
    }

    override suspend fun setAll(map: Map<String, String>) {
        dataStore.setAll(map)
    }

    override suspend fun appendBatch(batch: Map<String, String>) {
        dataStore.appendBatch(batch)
    }

    override suspend fun clear() {
        dataStore.clear()
    }
}

/** UI / AutoCache 在 IO 调度持久化，避免 Composable 或 listener 线程直写 DataStore。 */
fun scheduleImageCachePersist(url: String, base64: String) {
    ArticleContentAutoCacheGraph.require().appScope.launch(Dispatchers.IO) {
        try {
            ArticleContentAutoCacheGraph.require().imageCacheRepository.set(url, base64)
        } catch (_: Exception) {
        }
    }
}

/** Coil 磁盘原字节流式拷贝至 Repository（禁止 JPEG 二次压缩；禁止 preview 键落盘）。 */
fun scheduleImageCachePersistFromCoil(context: Context, url: String, diskCacheKey: String) {
    val keys = com.xmankevin.lightspot.data.image.ImageCachePersistPolicy.coilDiskPersistKeyCandidates(
        url,
        diskCacheKey,
    )
    if (keys.isEmpty()) return
    ArticleContentAutoCacheGraph.require().appScope.launch(Dispatchers.IO) {
        runCatching {
            ArticleContentAutoCacheGraph.require().imageCacheCoordinator.persistFromCoilDisk(
                context.applicationContext,
                url,
                diskCacheKey,
            )
        }.onSuccess { persisted ->
            // v14810 bug5：persist 落盘完成才标 repositoryCached（展示侧禁网以仓库字节为准）
            if (persisted) {
                com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator.notifyRepositoryPersisted(url)
            }
        }
    }
}
