package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.util.hash.sha256Hex
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import java.io.File
import java.io.InputStream
import java.io.OutputStream

private val Context.imageCacheDataStoreLegacy: DataStore<Preferences> by preferencesDataStore(name = "image_cache_export")

private val mapType = JsonPreferenceStore.serializerOf<Map<String, String>>()

private const val DIR_NAME = "image_cache"

/**
 * 存储导入的图片缓存（URL -> base64），供展示时优先使用，避免重复拉取。
 *
 * 每条缓存存为独立文件（文件名 = URL 的 SHA-256 hex，内容第一行为原始 URL，第二行起为 base64），
 * 单次 IO 仅涉及一条记录，不再有全量序列化/反序列化，彻底避免大配置导入时 OOM。
 */
class ImageCacheDataStore(private val context: Context) {

    private val cacheDir: File get() = File(context.filesDir, DIR_NAME)

    @Volatile
    private var migrated = false

    private val migrateMutex = Mutex()

    /** 旧 DataStore → 文件迁移只走挂起路径；同步读（[getSync] / [existsSync]）不触发迁移，迁移完成前只见已迁文件。 */
    private suspend fun ensureMigrated() {
        if (migrated) return
        migrateMutex.withLock {
            if (migrated) return
            withContext(Dispatchers.IO) { migrateFromDataStoreIfNeeded() }
            migrated = true
        }
    }

    /**
     * WebView shouldInterceptRequest 等非协程线程调用的同步版 get。
     * 仅在后台线程调用，不可在主线程调用。
     * **禁止**在 Compose 主线程调用：会整文件读 Base64 → young GC 数百 MB / 滑动卡死。
     */
    fun getSync(url: String): String? {
        val file = File(cacheDir, hashKey(url))
        if (!file.exists()) return null
        return try {
            file.bufferedReader().use { reader ->
                val urlLine = reader.readLine() ?: return null
                val b64Len = (file.length() - urlLine.toByteArray().size - 1).toInt().coerceAtLeast(16)
                val sb = StringBuilder(b64Len)
                val buf = CharArray(8192)
                var n: Int
                while (reader.read(buf).also { n = it } != -1) {
                    sb.append(buf, 0, n)
                }
                sb.toString().ifEmpty { null }
            }
        } catch (_: Exception) { null }
    }

    /**
     * 同步只查文件是否存在，**不读** Base64。Compose / 主线程可用（对齐 [exists]）。
     */
    fun existsSync(url: String): Boolean {
        if (url.isBlank()) return false
        return File(cacheDir, hashKey(url)).isFile
    }

    /**
     * 跳过首行 URL，按流 Base64 解码出原字节；不整份读入内存。只在 IO 线程调用。
     */
    fun openDecodedStreamSync(url: String): InputStream? {
        if (url.isBlank()) return null
        val file = File(cacheDir, hashKey(url))
        if (!file.isFile || file.length() <= 0L) return null
        val input = file.inputStream().buffered()
        return try {
            while (true) {
                val b = input.read()
                if (b == -1) {
                    input.close()
                    return null
                }
                if (b == '\n'.code) break
            }
            java.util.Base64.getMimeDecoder().wrap(input)
        } catch (_: Exception) {
            runCatching { input.close() }
            null
        }
    }

    /** 仅检查本地缓存是否存在，不读取数据，用于导出时低开销分类 */
    suspend fun exists(url: String): Boolean = withContext(Dispatchers.IO) {
        ensureMigrated()
        File(cacheDir, hashKey(url)).exists()
    }

    /** 导出用：返回缓存文件（首行 URL + 后续 Base64），避免整段读入内存。 */
    suspend fun getCacheFile(url: String): File? = withContext(Dispatchers.IO) {
        ensureMigrated()
        val file = File(cacheDir, hashKey(url))
        file.takeIf { it.isFile && it.length() > 0 }
    }

    suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        ensureMigrated()
        val file = File(cacheDir, hashKey(url))
        if (!file.exists()) return@withContext null
        try {
            file.bufferedReader().use { reader ->
                val urlLine = reader.readLine() ?: return@withContext null
                val b64Len = (file.length() - urlLine.toByteArray().size - 1).toInt().coerceAtLeast(16)
                val sb = StringBuilder(b64Len)
                val buf = CharArray(8192)
                var n: Int
                while (reader.read(buf).also { n = it } != -1) {
                    sb.append(buf, 0, n)
                }
                sb.toString().ifEmpty { null }
            }
        } catch (_: Exception) { null }
    }

    /**
     * 读取缓存，可通过 [limit] 限制最多读取条数，避免文件数量巨大时全量加载导致 OOM。
     */
    suspend fun getAll(limit: Int = Int.MAX_VALUE): Map<String, String> = withContext(Dispatchers.IO) {
        ensureMigrated()
        val dir = cacheDir
        if (!dir.isDirectory) return@withContext emptyMap()
        val files = dir.listFiles() ?: return@withContext emptyMap()
        val result = mutableMapOf<String, String>()
        for (file in files) {
            if (result.size >= limit) break
            try {
                file.bufferedReader().use { reader ->
                    val url = reader.readLine()
                    if (!url.isNullOrEmpty()) {
                        val b64Len = (file.length() - url.toByteArray().size - 1).toInt().coerceAtLeast(16)
                        val sb = StringBuilder(b64Len)
                        val buf = CharArray(8192)
                        var n: Int
                        while (reader.read(buf).also { n = it } != -1) {
                            sb.append(buf, 0, n)
                        }
                        val b64 = sb.toString()
                        if (b64.isNotEmpty()) result[url] = b64
                    }
                }
            } catch (_: Exception) { }
        }
        result
    }

    /** 删除单条缓存（配置导入过滤非收藏图片 URL 时使用） */
    suspend fun delete(url: String) = withContext(Dispatchers.IO) {
        ensureMigrated()
        File(cacheDir, hashKey(url)).delete()
    }

    /** 仅读各文件首行 URL，供 prune 低开销枚举。 */
    suspend fun listCachedUrls(): Set<String> = withContext(Dispatchers.IO) {
        ensureMigrated()
        val dir = cacheDir
        if (!dir.isDirectory) return@withContext emptySet()
        val files = dir.listFiles() ?: return@withContext emptySet()
        buildSet {
            for (file in files) {
                if (!file.isFile) continue
                try {
                    file.bufferedReader().use { reader ->
                        reader.readLine()?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    /** 写入单条缓存 */
    suspend fun set(url: String, base64: String) = withContext(Dispatchers.IO) {
        ensureMigrated()
        val dir = cacheDir
        if (!dir.exists()) dir.mkdirs()
        File(dir, hashKey(url)).writeText("$url\n$base64")
        if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
            FeedCoverLoadCoordinator.notifyCoverAvailable(url)
        }
    }

    /** 从二进制文件流式 Base64 编码落盘，避免大图整段进堆。 */
    suspend fun setFromBinaryFile(url: String, binaryFile: File) = withContext(Dispatchers.IO) {
        if (!binaryFile.isFile || binaryFile.length() <= 0L) return@withContext
        binaryFile.inputStream().use { setFromBinaryStream(url, it) }
    }

    /** 从二进制输入流流式 Base64 编码落盘。 */
    suspend fun setFromBinaryStream(url: String, binaryInput: InputStream) = withContext(Dispatchers.IO) {
        ensureMigrated()
        val dir = cacheDir
        if (!dir.exists()) dir.mkdirs()
        val outFile = File(dir, hashKey(url))
        outFile.bufferedWriter().use { fileWriter ->
            fileWriter.write(url)
            fileWriter.newLine()
            java.util.Base64.getEncoder().wrap(
                object : OutputStream() {
                    override fun write(b: Int) = fileWriter.write(b)
                    override fun write(b: ByteArray, off: Int, len: Int) {
                        if (len > 0) {
                            fileWriter.write(String(b, off, len, java.nio.charset.StandardCharsets.US_ASCII))
                        }
                    }
                },
            ).use { encodedOut ->
                binaryInput.copyTo(encodedOut, bufferSize = 8192)
            }
        }
        if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
            FeedCoverLoadCoordinator.notifyCoverAvailable(url)
        }
    }

    /** 批量写入，逐条落盘 */
    suspend fun setAll(map: Map<String, String>) = withContext(Dispatchers.IO) {
        ensureMigrated()
        if (map.isEmpty()) return@withContext
        val dir = cacheDir
        if (!dir.exists()) dir.mkdirs()
        map.forEach { (url, b64) ->
            File(dir, hashKey(url)).writeText("$url\n$b64")
        }
    }

    /** 批量追加，逐条落盘；替代旧的 appendBatch，无全量序列化 */
    suspend fun appendBatch(batch: Map<String, String>) {
        setAll(batch)
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        val dir = cacheDir
        if (dir.isDirectory) dir.deleteRecursively()
    }

    // ---- 旧数据迁移（DataStore → 文件） ----

    private suspend fun migrateFromDataStoreIfNeeded() {
        try {
            val prefsFile = File(context.filesDir, "datastore/image_cache_export.preferences_pb")
            if (!prefsFile.exists()) return
            val prefs = context.imageCacheDataStoreLegacy.data.first()
            val legacyKey = stringPreferencesKey("url_to_base64")
            val chunkCountKey = intPreferencesKey("image_cache_chunk_count")
            fun chunkKey(i: Int) = stringPreferencesKey("image_cache_$i")

            val dir = cacheDir
            if (!dir.exists()) dir.mkdirs()

            val count = prefs[chunkCountKey]
            if (count != null && count > 0) {
                for (i in 0 until count) {
                    val raw = prefs[chunkKey(i)] ?: continue
                    val map = try { JsonPreferenceStore.sharedJson.decodeFromString(mapType, raw) } catch (_: Exception) { null } ?: continue
                    map.forEach { (url, b64) -> File(dir, hashKey(url)).writeText("$url\n$b64") }
                }
            } else {
                val raw = prefs[legacyKey] ?: return
                val map = try { JsonPreferenceStore.sharedJson.decodeFromString(mapType, raw) } catch (_: Exception) { null } ?: return
                map.forEach { (url, b64) -> File(dir, hashKey(url)).writeText("$url\n$b64") }
            }

            context.imageCacheDataStoreLegacy.edit { it.clear() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ImageCacheDataStore", "legacy image cache migration failed", e)
        }
    }

    companion object {
        private fun hashKey(url: String): String = sha256Hex(url)
    }
}

/**
 * 懒加载代理：不在启动/导入时预加载全量 Base64 到内存，
 * 而是在 UI 请求时按需从磁盘单条读取，彻底避免 OOM。
 */
object ImageCacheMemory {

    @Volatile
    private var store: ImageCacheDataStore? = null

    /** Application.onCreate 中调用，仅注入引用，零 IO / 零内存开销 */
    fun init(dataStore: ImageCacheDataStore) {
        store = dataStore
    }

    /** 保持接口兼容；懒加载模式下无需操作 */
    fun clearMemoryMirror() { }

    /**
     * WebView shouldInterceptRequest 线程调用的同步版；
     * 返回原始 Base64 字符串，未命中返回 null。不可在主线程调用。
     */
    fun getBase64Sync(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return store?.getSync(url)
    }

    /**
     * 从磁盘缓存按需读取单条 Base64 并返回 data URI；未命中或格式无效返回 null（无效时让 Coil 走网络）。
     * 调用方须在 IO / Default 协程中调用（[UnifiedImage] 通过 LaunchedEffect 异步调用）。
     */
    suspend fun getDataUri(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val b64 = store?.get(url) ?: return null
        if (b64.isBlank()) return null
        return com.xmankevin.lightspot.data.image.ImageCacheMime.dataUriFromBase64(b64)
    }
}
