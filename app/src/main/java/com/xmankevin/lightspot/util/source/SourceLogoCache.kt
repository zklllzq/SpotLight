package com.xmankevin.lightspot.util.source
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * 将 RSS 源 logo 缓存到本地，无封面图时优先使用本地文件，避免重复请求。
 * 固定源按来源名缓存；RSS 订阅按 rssId(url) 缓存，移除/变更订阅时清理对应文件。
 */
object SourceLogoCache {

    private const val SUBDIR = "source_logos"
    private const val RSS_MEMO_PREFIX = "rss:"
    private const val SOURCE_MEMO_PREFIX = "src:"

    /**
     * 每个来源的展示 model（缓存文件路径或远程 URL）。卡片在组合阶段取 logo，每源只在首次查一次磁盘；
     * 之后由后台的 [ensureCached] 按文件实际状态刷新（下载完成 / 文件被系统清掉），删除缓存时同步移除。
     */
    private val logoModels = ConcurrentHashMap<String, String>()

    /**
     * 返回该来源 logo 的展示用 model：若已有本地缓存则返回缓存文件路径，否则返回远程 URL。
     * @param rssUrl 若非 null 表示 RSS 订阅源，缓存按 rssId(rssUrl) 命名；null 表示固定源，按 source 命名。
     */
    fun getLogoModel(context: Context, source: String, rssUrl: String? = null): String? {
        val url = logoUrl(source, rssUrl) ?: return null
        return logoModels.getOrPut(memoKey(source, rssUrl)) {
            val file = logoFile(context, source, rssUrl)
            if (file.exists()) file.absolutePath else url
        }
    }

    /**
     * 在后台将指定来源的 logo 从网络下载到本地缓存；若已有缓存则跳过。
     * @param rssUrl 若非 null 表示 RSS 订阅，使用 rssId 命名并取 favicon URL；否则固定源按 source。
     */
    suspend fun ensureCached(context: Context, source: String, rssUrl: String? = null) = withContext(Dispatchers.IO) {
        val url = logoUrl(source, rssUrl) ?: return@withContext
        val file = logoFile(context, source, rssUrl)
        val key = memoKey(source, rssUrl)
        if (file.exists()) {
            logoModels[key] = file.absolutePath
            return@withContext
        }
        logoModels[key] = url
        try {
            file.parentFile?.mkdirs()
            val conn = URL(url).openConnection() as? HttpURLConnection ?: return@withContext
            conn.requestMethod = "GET"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            logoModels[key] = file.absolutePath
        } catch (_: Exception) {
            // 忽略单次下载失败，下次仍可用 URL 加载
        }
    }

    /**
     * 删除指定 RSS 订阅 URL 对应的 logo 缓存文件（移除/编辑 URL 时调用）。
     */
    fun removeCacheForRssUrl(context: Context, rssUrl: String) {
        val id = rssId(rssUrl)
        logoModels.keys.removeIf { it.startsWith(RSS_MEMO_PREFIX) && rssId(it.removePrefix(RSS_MEMO_PREFIX)) == id }
        val dir = File(context.cacheDir, SUBDIR)
        if (!dir.exists()) return
        val file = File(dir, cacheFileNameForRss(rssUrl))
        if (file.exists()) file.delete()
    }

    /**
     * 清空所有 RSS 订阅对应的 logo 缓存（仅删除 rss_ 前缀文件，保留固定源缓存）。
     */
    fun clearAllRssLogoCache(context: Context) {
        logoModels.keys.removeIf { it.startsWith(RSS_MEMO_PREFIX) }
        val dir = File(context.cacheDir, SUBDIR)
        if (!dir.exists()) return
        dir.listFiles()?.filter { it.name.startsWith("rss_") }?.forEach { it.delete() }
    }

    private fun logoUrl(source: String, rssUrl: String?): String? =
        if (rssUrl != null) getLogoUrlForRss(rssUrl) else SourceLogos.getSourceLogoUrl(source)

    internal fun logoFile(context: Context, source: String, rssUrl: String?): File =
        File(File(context.cacheDir, SUBDIR), if (rssUrl != null) cacheFileNameForRss(rssUrl) else cacheFileName(source))

    private fun memoKey(source: String, rssUrl: String?): String =
        if (rssUrl != null) RSS_MEMO_PREFIX + rssUrl else SOURCE_MEMO_PREFIX + source

    /** 固定源缓存文件名（按来源名，保持兼容）。 */
    private fun cacheFileName(source: String): String {
        val safe = source.replace(Regex("[^\\w\\-.]"), "_").take(80)
        val hash = source.hashCode().let { if (it < 0) "n${-it}" else "p$it" }
        return "logo_${safe}_$hash.cache"
    }

    /** RSS 源稳定标识，用于缓存文件名，避免重命名导致旧缓存泄漏。 */
    private fun rssId(url: String): String {
        val normalized = url.trim().lowercase()
        val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun cacheFileNameForRss(rssUrl: String): String = "rss_${rssId(rssUrl)}.cache"

    /** 从 RSS 订阅 URL 推导 favicon URL（源站 /favicon.ico）。 */
    private fun getLogoUrlForRss(rssFeedUrl: String): String? {
        return try {
            val uri = URI(rssFeedUrl)
            val base = "${uri.scheme ?: "https"}://${uri.host ?: return null}"
            "$base/favicon.ico"
        } catch (_: Exception) {
            null
        }
    }
}
