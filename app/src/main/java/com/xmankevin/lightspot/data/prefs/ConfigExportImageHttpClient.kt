package com.xmankevin.lightspot.data.prefs

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/**
 * 配置导出时补抓封面 / 正文图片的 OkHttp 客户端（按站点补 Referer / UA），
 * 以及导出 ZIP 写 entry 时用的 [CloseShieldOutputStream]。
 */
internal val imageHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .connectionPool(ConnectionPool(5, 30, TimeUnit.SECONDS))
    .addInterceptor { chain ->
        val req = chain.request()
        val url = req.url.toString()
        val refererAndUa = when {
            url.contains("ithome.com") -> "https://www.ithome.com/" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
            url.contains("tmtpost.com") -> "https://www.tmtpost.com/" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
            else -> null
        }
        val newReq = refererAndUa?.let { (referer, ua) ->
            req.newBuilder().addHeader("Referer", referer).addHeader("User-Agent", ua).build()
        } ?: req
        chain.proceed(newReq)
    }
    .build()

internal const val DOWNLOAD_CONCURRENCY = 2
internal const val DOWNLOAD_CHANNEL_BUFFER = 8
internal const val COPY_BUFFER_SIZE = 8192

/**
 * 包装 [OutputStream]，[close] 不关闭底层流，供向 [java.util.zip.ZipOutputStream] 当前 entry 写入后再 closeEntry。
 */
internal class CloseShieldOutputStream(private val delegate: OutputStream) : OutputStream() {
    override fun write(b: Int) = delegate.write(b)
    override fun write(b: ByteArray, off: Int, len: Int) = delegate.write(b, off, len)
    override fun flush() = delegate.flush()
    override fun close() { /* ZipOutputStream 负责关闭 */ }
}
