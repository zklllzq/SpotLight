package com.xmankevin.lightspot.data.article.svg

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import com.xmankevin.lightspot.util.network.UrlOriginUtil
/** SVG 光栅化 / 远程 SVG 包装图：拉取外链文本或位图。 */
internal object ArticleSvgImageFetch {
    private const val TAG = "ArticleSvgImageFetch"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun fetchText(url: String, preferredReferer: String? = null): String? {
        if (url.isBlank()) return null
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .apply { applyRefererAndUa(this, url, preferredReferer) }
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body.string()
            }
        }.getOrElse {
            Log.w(TAG, "fetchText failed url=$url", it)
            null
        }
    }

    fun fetchBitmap(url: String, preferredReferer: String? = null): Bitmap? {
        if (url.isBlank()) return null
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .apply { applyRefererAndUa(this, url, preferredReferer) }
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body.byteStream().use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        }.getOrElse {
            Log.w(TAG, "fetchBitmap failed url=$url", it)
            null
        }
    }

    private fun applyRefererAndUa(builder: Request.Builder, url: String, preferredReferer: String?) {
        builder.addHeader(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 LightSpot/1.0",
        )
        if (url.startsWith("http", ignoreCase = true)) {
            val referer = preferredReferer?.takeIf { it.startsWith("http") }
                ?: UrlOriginUtil.urlOrigin(url)
            referer?.let { builder.addHeader("Referer", it) }
        }
    }
}
