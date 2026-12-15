package com.xmankevin.lightspot.fakes

import com.xmankevin.lightspot.data.image.ImageCacheRepository
import java.io.InputStream

/** 内存图片缓存仓库：记录 clear 次数，可注入失败以驱动清理中断分支。 */
class FakeImageCacheRepository : ImageCacheRepository {
    private val entries = linkedMapOf<String, String>()
    var clearCalls = 0
        private set
    var failOnClear: Throwable? = null

    override fun getSync(url: String): String? = entries[url]

    override fun existsSync(url: String): Boolean = entries.containsKey(url)

    override suspend fun exists(url: String): Boolean = entries.containsKey(url)

    override fun openDecodedStreamSync(url: String): InputStream? =
        entries[url]?.let { java.util.Base64.getMimeDecoder().decode(it).inputStream() }

    override suspend fun get(url: String): String? = entries[url]

    override suspend fun getAll(limit: Int): Map<String, String> = entries.entries.take(limit).associate { it.key to it.value }

    override suspend fun listCachedUrls(): Set<String> = entries.keys.toSet()

    override suspend fun set(url: String, base64: String) {
        entries[url] = base64
    }

    override suspend fun setFromBinaryStream(url: String, binaryInput: InputStream) {
        entries[url] = binaryInput.readBytes().size.toString()
    }

    override suspend fun delete(url: String) {
        entries.remove(url)
    }

    override suspend fun setAll(map: Map<String, String>) {
        entries.clear()
        entries.putAll(map)
    }

    override suspend fun appendBatch(batch: Map<String, String>) {
        entries.putAll(batch)
    }

    override suspend fun clear() {
        clearCalls++
        failOnClear?.let { throw it }
        entries.clear()
    }
}
