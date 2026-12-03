package com.xmankevin.lightspot.data.media

import android.content.Context
import android.util.Base64
import android.util.Log
import coil3.SingletonImageLoader
import com.xmankevin.lightspot.data.article.ARTICLE_BROWSER_USER_AGENT
import com.xmankevin.lightspot.data.network.IMAGE_REQUEST_ACCEPT
import com.xmankevin.lightspot.data.network.WafTokenCookieStore
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.image.ArticleImageDiskFillGate
import com.xmankevin.lightspot.data.image.LongImageRegionEngine
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okio.buffer
import java.util.concurrent.TimeUnit

/**
 * 实况检测必须吃「下载原文件」，禁止再走 Bitmap/JPEG 重压。
 *
 * 顺序：Coil full 磁盘（displayUrl）→ fetchUrl 磁盘 → Repository 原字节
 * → fetchUrl 直拉 OkHttp（与 display 不同时）→ displayUrl 直拉 OkHttp。
 */
object LivePhotoOriginalBytes {
    private const val TAG = "LivePhotoOriginalBytes"

    data class LoadRequest(
        val displayUrl: String,
        val fetchUrl: String? = null,
        val preferredReferer: String? = null,
    )

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun load(context: Context, url: String): ByteArray? =
        load(context, LoadRequest(displayUrl = url))

    suspend fun load(context: Context, request: LoadRequest): ByteArray? = withContext(Dispatchers.IO) {
        val displayUrl = request.displayUrl.trim()
        if (displayUrl.isBlank()) return@withContext null

        loadFromLocal(context, displayUrl)?.let { return@withContext it }

        val distinctFetch = request.fetchUrl
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals(displayUrl, ignoreCase = true) }

        distinctFetch?.let { fetchUrl ->
            loadFromLocal(context, fetchUrl)?.let { return@withContext it }
            fetchDirectHttp(fetchUrl, request.preferredReferer)?.let { return@withContext it }
        }

        if (displayUrl.startsWith("http://", ignoreCase = true) ||
            displayUrl.startsWith("https://", ignoreCase = true)
        ) {
            fetchDirectHttp(displayUrl, request.preferredReferer)?.let { return@withContext it }
        }

        null
    }

    fun peekLocal(context: Context, url: String): ByteArray? = loadFromLocal(context, url)

    /** 只要宽高时只读文件头；磁盘没有才整份取（取到会写回磁盘，下次就只读头）。 */
    fun peekLocalBounds(context: Context, url: String): LongImageRegionEngine.Bounds? {
        if (url.isBlank()) return null
        if (!url.startsWith("file:///android_asset/")) {
            val disk = SingletonImageLoader.get(context).diskCache
            disk?.openSnapshot(ArticleImageCacheKeys.full(url))?.use { snap ->
                runCatching {
                    disk.fileSystem.source(snap.data).buffer().inputStream().use(LongImageRegionEngine::bounds)
                }.getOrNull()?.let { return it }
            }
        }
        return loadFromLocal(context, url)?.let(LongImageRegionEngine::bounds)
    }

    private fun loadFromLocal(context: Context, url: String): ByteArray? {
        if (url.isBlank()) return null
        if (url.startsWith("file:///android_asset/")) {
            val path = url.removePrefix("file:///android_asset/")
            return runCatching {
                context.assets.open(path).use { it.readBytes() }
            }.getOrNull()
        }
        val disk = SingletonImageLoader.get(context).diskCache
        val key = ArticleImageCacheKeys.full(url)
        val readDisk: () -> ByteArray? = {
            disk?.openSnapshot(key)?.use { snap ->
                runCatching {
                    disk.fileSystem.source(snap.data).buffer().use { source -> source.readByteArray() }
                }.getOrNull()
            }
        }
        return ArticleImageDiskFillGate.readOrFill(key, readDisk) {
            com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph.require()
                .imageCacheRepository.getSync(url)
                ?.let(::decodeBase64)
                ?.also { bytes -> if (disk != null) ArticleImageDiskFillGate.write(disk, key, bytes) }
        }
    }

    internal fun fetchDirectHttp(url: String, preferredReferer: String?): ByteArray? {
        if (url.isBlank()) return null
        return runCatching {
            val request = buildHttpRequest(url, preferredReferer)
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "fetchDirectHttp failed code=${response.code} url=$url")
                    return null
                }
                response.body.bytes()
            }
        }.getOrElse {
            Log.w(TAG, "fetchDirectHttp error url=$url", it)
            null
        }
    }

    internal fun buildHttpRequest(url: String, preferredReferer: String?): okhttp3.Request {
        val builder = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", ARTICLE_BROWSER_USER_AGENT)
            .header("Accept", IMAGE_REQUEST_ACCEPT)
        if (url.startsWith("http", ignoreCase = true)) {
            val referer = preferredReferer?.takeIf { it.startsWith("http", ignoreCase = true) }
                ?: UrlOriginUtil.urlOrigin(url)
            referer?.let { builder.header("Referer", it) }
            WafTokenCookieStore.cookieHeaderFor(url)?.let { builder.header("Cookie", it) }
        }
        return builder.build()
    }

    private fun decodeBase64(b64: String): ByteArray? =
        runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
}
