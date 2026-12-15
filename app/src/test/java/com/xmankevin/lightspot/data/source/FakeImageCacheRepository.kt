package com.xmankevin.lightspot.data.source

import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

import com.xmankevin.lightspot.data.image.ImageCacheRepository
/** In-memory [ImageCacheRepository] for unit tests. */
class FakeImageCacheRepository : ImageCacheRepository {
    private val entries = ConcurrentHashMap<String, String>()

    override fun getSync(url: String): String? = entries[url]

    override fun existsSync(url: String): Boolean = entries.containsKey(url)

    override suspend fun exists(url: String): Boolean = entries.containsKey(url)

    override fun openDecodedStreamSync(url: String): InputStream? =
        entries[url]?.let { java.util.Base64.getMimeDecoder().decode(it).inputStream() }

    override suspend fun get(url: String): String? = entries[url]

    override suspend fun getAll(limit: Int): Map<String, String> =
        entries.entries.take(limit).associate { it.key to it.value }

    override suspend fun listCachedUrls(): Set<String> = entries.keys.toSet()

    override suspend fun set(url: String, base64: String) {
        entries[url] = base64
    }

    override suspend fun setFromBinaryStream(url: String, binaryInput: InputStream) {
        entries[url] = binaryInput.readBytes().joinToString("") { "%02x".format(it) }
    }

    override suspend fun delete(url: String) {
        entries.remove(url)
    }

    override suspend fun setAll(map: Map<String, String>) {
        entries.putAll(map)
    }

    override suspend fun appendBatch(batch: Map<String, String>) {
        entries.putAll(batch)
    }

    override suspend fun clear() {
        entries.clear()
    }
}
