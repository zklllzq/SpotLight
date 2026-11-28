package com.xmankevin.lightspot.util.video

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * 钛媒体 diantv.tmtpost.com 视频直链解析。
 *
 * player 页 URL（含 vid）请求返回 HTML，正则抽取真实 `.mp4?token=` 直链；
 * 不缓存 token（易过期），点击播放时实时 enrich。Referer 固定 tmtpost。
 */
object DiantvPlayInfoResolver {

    private const val CONNECT_TIMEOUT_MS = 6000
    private const val READ_TIMEOUT_MS = 6000
    private const val REFERER = "https://www.tmtpost.com/"
    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"

    /** 匹配 diantv.tmtpost.com 下的 .mp4 直链（含 query）。 */
    private val MP4_DIRECT_URL_REGEX =
        Regex("""https?://[^\s"'<>]*?diantv\.tmtpost\.com[^\s"'<>]*?\.mp4[^\s"'<>]*""")

    @Volatile
    internal var fetcher: Fetcher = DefaultFetcher

    internal fun interface Fetcher {
        suspend fun fetch(url: String): FetchResult
    }

    internal data class FetchResult(val status: Int, val body: String?)

    private object DefaultFetcher : Fetcher {
        override suspend fun fetch(url: String): FetchResult = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", UA)
                    setRequestProperty("Referer", REFERER)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml")
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                FetchResult(code, stream?.bufferedReader()?.use { it.readText() })
            }.getOrElse { FetchResult(-1, null) }
        }
    }

    /**
     * 从 player 页 HTML 抽取真实 `.mp4?token=` 直链。
     *
     * 支持 `<video src="...">` 与 JS 变量 `"..."` 两种承载形式；
     * HTML 实体（`&amp;` 等）还原后再返回。无匹配返回 null。
     */
    fun parseDirectUrlFromHtml(html: String): String? {
        val raw = MP4_DIRECT_URL_REGEX.find(html)?.value ?: return null
        return raw
            .replace("&amp;", "&")
            .replace("&#38;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
    }

    /**
     * 实时 enrich [VideoSource.DiantvEmbed] 的 [VideoSource.DiantvEmbed.directUrl]。
     *
     * 已有 directUrl 直接返回；否则请求 playerUrl → 解析 HTML → 写回 directUrl。
     * 请求失败或无 mp4 → directUrl 保持 null（调用方 fallback 外开浏览器）。
     */
    suspend fun enrich(source: VideoSource.DiantvEmbed): VideoSource.DiantvEmbed =
        withContext(Dispatchers.IO) {
            if (!source.directUrl.isNullOrBlank()) return@withContext source
            val res = fetcher.fetch(source.playerUrl)
            if (res.status !in 200..299 || res.body.isNullOrBlank()) {
                return@withContext source.copy(directUrl = null)
            }
            val parsed = parseDirectUrlFromHtml(res.body)
            source.copy(directUrl = parsed)
        }
}
