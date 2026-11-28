package com.xmankevin.lightspot.data.media

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 正文图片元数据 sidecar（P1）：按 (articleLink, imageUrl) 存 fetchUrl / pairedVideoUrl / HEIC 提示。
 * 不写入 [ArticleBlock] JSON，不 bump ARTICLE_BLOCK_CACHE_VERSION。
 */
class ArticleMediaSidecarStore(
    private val baseDir: File,
    private val json: Json = LightSpotJsonEngine.shared,
) {
    @Serializable
    data class Entry(
        val imageUrl: String,
        /** Coil / 原字节直拉优先 URL；与 [imageUrl] 相同时省略持久化。 */
        val fetchUrl: String? = null,
        val pairedVideoUrl: String? = null,
        val heicHint: Boolean = false,
    )

    @Serializable
    private data class StoredArticle(
        val link: String,
        val entries: Map<String, Entry>,
        val savedAt: Long,
    )

    private val linkCache = ConcurrentHashMap<String, Map<String, Entry>>()

    fun get(link: String, imageUrl: String): Entry? {
        val map = linkCache[link] ?: loadEntries(link) ?: return null
        return map[imageUrl]
    }

    fun entriesForLink(link: String): Map<String, Entry> =
        linkCache[link] ?: loadEntries(link).orEmpty()

    fun save(link: String, entries: Map<String, Entry>) {
        if (entries.isEmpty()) {
            deleteForLinks(listOf(link))
            return
        }
        val payload = StoredArticle(
            link = link,
            entries = entries,
            savedAt = System.currentTimeMillis(),
        )
        val dir = ensureDir() ?: return
        val file = File(dir, fileName(link))
        runCatching {
            file.writeText(json.encodeToString(StoredArticle.serializer(), payload))
            linkCache[link] = entries
        }
    }

    fun deleteForLinks(links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        var deleted = 0
        links.forEach { link ->
            linkCache.remove(link)
            val file = File(ensureDir() ?: baseDir, fileName(link))
            if (file.exists() && runCatching { file.delete() }.getOrDefault(false)) deleted++
        }
        return deleted
    }

    private fun loadEntries(link: String): Map<String, Entry>? {
        val file = File(ensureDir() ?: return null, fileName(link))
        if (!file.exists()) return null
        return runCatching {
            val stored = json.decodeFromString(StoredArticle.serializer(), file.readText())
            if (stored.link != link) return null
            linkCache[link] = stored.entries
            stored.entries
        }.getOrNull()
    }

    private fun fileName(link: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(link.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "$hex.json"
    }

    private fun ensureDir(): File? {
        if (baseDir.exists()) return baseDir
        return if (baseDir.mkdirs()) baseDir else null
    }
}
