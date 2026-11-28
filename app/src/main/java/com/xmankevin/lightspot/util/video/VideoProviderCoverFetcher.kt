package com.xmankevin.lightspot.util.video

import com.xmankevin.lightspot.data.json.asIntOrNull
import com.xmankevin.lightspot.data.json.asObjectOrNull
import com.xmankevin.lightspot.data.json.asStringOrNull
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull
import com.xmankevin.lightspot.data.media.ArticleMediaUrlUsability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern

/**
 * 为 [VideoSource] 解析真实封面 URL。
 *
 * 职责：
 * - 针对 YouTube / Vimeo / Bilibili / 腾讯视频各自调用官方/标准接口获取封面，带**http→https 重写**（B 站关键）
 * - 主接口失败回退到通用 `og:image` meta tag 抓取
 * - 结果走内存 LRU（约 128 项），避免 LazyColumn 重组 / 横竖屏切换重复请求
 * - 所有网络 IO 调用均需在 `Dispatchers.IO` 上发起；返回的 URL 直接交给 `UnifiedImage`（Coil3）
 *
 * 非职责：
 * - 不负责图片字节缓存（Coil 自带）
 * - 不负责直链首帧抓取（见调用点的 `MediaMetadataRetriever` 路径）
 */
object VideoProviderCoverFetcher {

    private const val CONNECT_TIMEOUT_MS = 6000
    private const val READ_TIMEOUT_MS = 6000
    private const val MAX_HTML_BYTES = 256 * 1024   // 抓 og:image 最多读 256KB
    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"

    /** 简易进程内 LRU：key=原始 URL，value=封面 URL（null 代表已尝试但无封面）。 */
    private val cache = object : LinkedHashMap<String, String?>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>?): Boolean =
            size > 128
    }
    private val cacheLock = Any()

    /** 供测试覆写的网络执行器，正式运行走 [defaultExecutor]。 */
    @Volatile
    internal var executor: Executor = DefaultExecutor

    internal fun interface Executor {
        fun fetch(urlStr: String, acceptHtml: Boolean): FetchResult
    }

    internal data class FetchResult(val code: Int, val body: String?)

    private object DefaultExecutor : Executor {
        override fun fetch(urlStr: String, acceptHtml: Boolean): FetchResult {
            return runCatching {
                val url = URL(urlStr)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", UA)
                    if (acceptHtml) setRequestProperty("Accept", "text/html,application/xhtml+xml")
                    else setRequestProperty("Accept", "application/json")
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val bytes = stream?.use { it.readLimited(MAX_HTML_BYTES) }
                FetchResult(code, bytes?.toString(Charsets.UTF_8))
            }.getOrElse { FetchResult(-1, null) }
        }

        private fun java.io.InputStream.readLimited(maxBytes: Int): ByteArray {
            val buf = java.io.ByteArrayOutputStream()
            val tmp = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = read(tmp)
                if (read <= 0) break
                val allow = minOf(read, maxBytes - total)
                if (allow <= 0) break
                buf.write(tmp, 0, allow)
                total += allow
                if (total >= maxBytes) break
            }
            return buf.toByteArray()
        }
    }

    /**
     * 解析封面。优先级：主接口 → og:image fallback → null。
     *
     * @param source 已由 [VideoSourceResolver] 识别的视频源
     * @param posterHint 可选，HTML 标签自带的 `poster=`（若存在优先用，直接返回）
     */
    suspend fun fetchCoverUrl(
        source: VideoSource,
        posterHint: String? = null
    ): String? = withContext(Dispatchers.IO) {
        val hint = posterHint?.trim()
            ?.takeIf { ArticleMediaUrlUsability.isUsableRemotePoster(it) }
            ?.let(::ensureHttps)
        if (hint != null) return@withContext hint

        val cacheKey = cacheKeyOf(source) ?: return@withContext null
        synchronized(cacheLock) { cache[cacheKey] }?.let { return@withContext it }

        val resolved = when (source) {
            is VideoSource.YoutubeEmbed -> youtubeCover(source.videoId)
            is VideoSource.VimeoEmbed -> vimeoCover(source.videoId)
            is VideoSource.BilibiliEmbed -> bilibiliCover(source)
            is VideoSource.TencentVideoEmbed -> tencentVideoCover(source)
            is VideoSource.YoukuEmbed -> ogImageCover(source.originalUrl)
            is VideoSource.IqiyiEmbed -> ogImageCover(source.originalUrl)
            is VideoSource.GenericIframe -> ogImageCover(source.originalUrl)
            is VideoSource.DiantvEmbed -> ogImageCover(source.playerUrl)
            is VideoSource.DirectStream -> null
            is VideoSource.Unsupported -> null
        }

        synchronized(cacheLock) { cache[cacheKey] = resolved }
        resolved
    }

    /** 供 UI 初次渲染瞬间拿到"先用不精确、但不阻塞"的封面；返回 null 表示该 provider 无法离线拼接。 */
    fun immediateGuessCoverUrl(source: VideoSource): String? = when (source) {
        is VideoSource.YoutubeEmbed -> "https://img.youtube.com/vi/${source.videoId}/hqdefault.jpg"
        is VideoSource.TencentVideoEmbed -> source.videoId?.takeIf { it.isNotBlank() }?.let {
            tencentVideoCoverCandidates(it).first()
        }
        else -> null
    }

    // ---- YouTube ----

    private fun youtubeCover(videoId: String): String? {
        // 优先 maxresdefault（1280×720），缺失时回落 hqdefault（必存）
        val max = "https://img.youtube.com/vi/$videoId/maxresdefault.jpg"
        val maxResult = executor.fetch(max, acceptHtml = false)
        if (maxResult.code in 200..299) return max
        return "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
    }

    // ---- Vimeo ----

    private fun vimeoCover(videoId: String): String? {
        val oembed = "https://vimeo.com/api/oembed.json?url=https%3A%2F%2Fvimeo.com%2F$videoId"
        val res = executor.fetch(oembed, acceptHtml = false)
        if (res.code !in 200..299 || res.body == null) return null
        val thumb = runCatching {
            val root = parseJsonObjectOrNull(res.body) ?: return@runCatching null
            root["thumbnail_url"].asStringOrNull()?.takeIf { it.isNotBlank() }
        }.getOrNull()
        return thumb?.let(::ensureHttps)
    }

    // ---- Bilibili ----

    private fun bilibiliCover(src: VideoSource.BilibiliEmbed): String? {
        val query = when {
            !src.bvid.isNullOrBlank() -> "bvid=${src.bvid}"
            !src.aid.isNullOrBlank() -> "aid=${src.aid}"
            else -> return ogImageCover(src.originalUrl)
        }
        val api = "https://api.bilibili.com/x/web-interface/view?$query"
        val res = executor.fetch(api, acceptHtml = false)
        if (res.code in 200..299 && res.body != null) {
            val pic = runCatching {
                val root = parseJsonObjectOrNull(res.body) ?: return@runCatching null
                val apiCode = root["code"].asIntOrNull() ?: -1
                if (apiCode != 0) return@runCatching null
                val data = root["data"].asObjectOrNull()
                data?.get("pic").asStringOrNull()?.takeIf { it.isNotBlank() }
            }.getOrNull()
            if (pic != null) return ensureHttps(pic)
        }
        // 主接口失败或限流 → og:image 兜底
        return ogImageCover(src.originalUrl)
    }

    // ---- Tencent Video ----

    private fun tencentVideoCover(src: VideoSource.TencentVideoEmbed): String? {
        val vid = src.videoId?.takeIf { it.isNotBlank() }
        if (vid != null) {
            tencentVideoCoverCandidates(vid).forEach { candidate ->
                val res = executor.fetch(candidate, acceptHtml = false)
                if (res.code in 200..299) return candidate
            }
        }
        return ogImageCover(src.originalUrl)
    }

    private fun tencentVideoCoverCandidates(videoId: String): List<String> = listOf(
        "https://puui.qpic.cn/vpic_cover/$videoId/${videoId}_hz.jpg/1280",
        "https://puui.qpic.cn/vpic_cover/$videoId/${videoId}.jpg/1280",
        "https://puui.qpic.cn/qqvideo_ori/0/${videoId}_496_280/0",
    )

    // ---- Generic og:image ----

    private val OG_IMAGE_PATTERN = Pattern.compile(
        "(?is)<meta[^>]*property=[\"']og:image[\"'][^>]*content=[\"']([^\"']+)[\"']"
    )
    private val OG_IMAGE_ALT_PATTERN = Pattern.compile(
        "(?is)<meta[^>]*content=[\"']([^\"']+)[\"'][^>]*property=[\"']og:image[\"']"
    )

    private fun ogImageCover(pageUrl: String): String? {
        val url = ensureHttps(pageUrl)
        val res = executor.fetch(url, acceptHtml = true)
        if (res.code !in 200..299 || res.body == null) return null
        OG_IMAGE_PATTERN.matcher(res.body).let { m ->
            if (m.find()) return m.group(1)?.let(::ensureHttps)
        }
        OG_IMAGE_ALT_PATTERN.matcher(res.body).let { m ->
            if (m.find()) return m.group(1)?.let(::ensureHttps)
        }
        return null
    }

    // ---- helpers ----

    /**
     * 把任何 http:// 改写为 https://（app 设置 `usesCleartextTraffic=false`，否则加载失败）。
     * 协议相对 URL（`//foo/x.jpg`）也补上 https:。
     */
    private fun ensureHttps(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) ->
                "https://" + trimmed.removePrefix("http://").removePrefix("HTTP://")
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> trimmed
        }
    }

    private fun cacheKeyOf(source: VideoSource): String? = when (source) {
        is VideoSource.YoutubeEmbed -> "yt:${source.videoId}"
        is VideoSource.VimeoEmbed -> "vm:${source.videoId}"
        is VideoSource.BilibiliEmbed ->
            "bili:${source.bvid ?: ""}|${source.aid ?: ""}|${source.cid ?: ""}"
        is VideoSource.TencentVideoEmbed ->
            "tencent:${source.videoId ?: ""}|${source.coverId ?: ""}"
        is VideoSource.YoukuEmbed ->
            "youku:${source.videoId ?: ""}|${source.originalUrl}"
        is VideoSource.IqiyiEmbed ->
            "iqiyi:${source.videoId ?: ""}|${source.originalUrl}"
        is VideoSource.GenericIframe -> "iframe:${source.originalUrl}"
        is VideoSource.DiantvEmbed -> "diantv:${source.playerUrl}"
        is VideoSource.DirectStream -> null
        is VideoSource.Unsupported -> null
    }

    /** 测试辅助：清空 LRU。 */
    internal fun clearCacheForTest() {
        synchronized(cacheLock) { cache.clear() }
    }
}
