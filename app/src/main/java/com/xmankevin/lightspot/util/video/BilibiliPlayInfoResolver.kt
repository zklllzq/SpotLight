package com.xmankevin.lightspot.util.video

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.json.asArrayOrNull
import com.xmankevin.lightspot.data.json.asIntOrNull
import com.xmankevin.lightspot.data.json.asLongOrNull
import com.xmankevin.lightspot.data.json.asObjectOrNull
import com.xmankevin.lightspot.data.json.asPrimitiveOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * 播放前补齐 B 站 [aid]/[cid]。
 *
 * 仅 bvid 时播放器 UI 能出来，但 WebView 内常拿不到 playurl（时长 00:00）。
 * 官方嵌入码均带 aid+bvid+cid；view 接口需带 Referer 才稳定返回。
 */
object BilibiliPlayInfoResolver {

    private const val CONNECT_TIMEOUT_MS = 6000
    private const val READ_TIMEOUT_MS = 6000
    private const val REFERER = "https://www.bilibili.com/"
    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"

    @Volatile
    internal var fetcher: Fetcher = DefaultFetcher

    internal fun interface Fetcher {
        fun get(url: String): FetchResult
    }

    internal data class FetchResult(val code: Int, val body: String?)

    private object DefaultFetcher : Fetcher {
        override fun get(url: String): FetchResult = runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Referer", REFERER)
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            FetchResult(code, stream?.bufferedReader()?.use { it.readText() })
        }.getOrElse { FetchResult(-1, null) }
    }

    suspend fun enrich(
        source: VideoSource.BilibiliEmbed,
        page: Int = 1
    ): VideoSource.BilibiliEmbed = withContext(Dispatchers.IO) {
        val bvid = BilibiliEmbedHelper.normalizeBvid(source.bvid)
        val hasIds = !source.aid.isNullOrBlank() && !source.cid.isNullOrBlank()
        if (hasIds) {
            return@withContext source.copy(bvid = bvid ?: source.bvid)
        }

        val query = when {
            !bvid.isNullOrBlank() -> "bvid=$bvid"
            !source.aid.isNullOrBlank() -> "aid=${source.aid}"
            else -> return@withContext source.copy(bvid = bvid)
        }
        val res = fetcher.get("https://api.bilibili.com/x/web-interface/view?$query")
        if (res.code !in 200..299 || res.body.isNullOrBlank()) {
            return@withContext source.copy(bvid = bvid ?: source.bvid)
        }

        val parsed = runCatching { parseViewResponse(res.body, page) }.getOrNull()
            ?: return@withContext source.copy(bvid = bvid ?: source.bvid)

        source.copy(
            bvid = bvid ?: parsed.bvid ?: source.bvid,
            aid = parsed.aid ?: source.aid,
            cid = parsed.cid ?: source.cid
        )
    }

    internal data class ParsedIds(val bvid: String?, val aid: String?, val cid: String?)

    internal fun parseViewResponse(body: String, page: Int): ParsedIds? {
        val root = LightSpotJsonEngine.shared.parseToJsonElement(body) as? JsonObject
            ?: throw IllegalStateException("bilibili view: root is not an object")
        val apiCode = root["code"].asIntOrNull() ?: -1
        if (apiCode != 0) return null
        val data = root["data"].asObjectOrNull() ?: return null
        val bvid = jsonElementAsString(data["bvid"])
        val aid = jsonElementAsString(data["aid"])
        val pages = data["pages"].asArrayOrNull()
        val pageIndex = (page - 1).coerceAtLeast(0)
        val cidFromPage = pages?.getOrNull(pageIndex).asObjectOrNull()?.get("cid")
        val cid = jsonElementAsString(cidFromPage) ?: jsonElementAsString(data["cid"])
        return ParsedIds(bvid = bvid, aid = aid, cid = cid)
    }

    private fun jsonElementAsString(elem: JsonElement?): String? {
        val primitive = elem.asPrimitiveOrNull() ?: return null
        return when {
            primitive.isString -> primitive.content.takeIf { it.isNotBlank() }
            else -> primitive.asLongOrNull()?.toString()
        }
    }
}
