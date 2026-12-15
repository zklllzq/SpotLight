package com.xmankevin.lightspot.data.prefs

import android.util.Log
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.util.hash.sha256Hex
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 正文块缓存文件存储，避免将大 Map 序列化进 DataStore 单键导致 OOM。
 */
internal class ArticleBlockCacheFileStore(
    private val baseDir: File,
    private val json: Json = JsonPreferenceStore.sharedJson,
) {
    companion object {
        private const val TAG = "ArticleBlockCache"
        private const val MAX_BLOCK_JSON_CHARS = 500_000

        /** 供无 blockJson 时回退解析；[ArticleBlockCachePolicy.canReparseFromBackup] 按同一上限判断备份是否被截断。 */
        private const val MAX_RAW_BACKUP_CHARS = FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS
    }

    @Serializable
    private data class StoredArticleBlockCacheEntry(
        val link: String,
        val entry: ArticleBlockCacheEntry,
        val savedAt: Long,
    )

    fun get(link: String): ArticleBlockCacheEntry? {
        val file = fileOf(link)
        if (!file.exists()) return null
        return runCatching {
            val stored = json.decodeFromString(StoredArticleBlockCacheEntry.serializer(), file.readText())
            if (stored.link != link) return null
            readableEntry(stored.entry)
        }.getOrNull()
    }

    fun getAll(): Map<String, ArticleBlockCacheEntry> {
        val dir = ensureDir() ?: return emptyMap()
        val files = dir.listFiles().orEmpty()
        if (files.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, ArticleBlockCacheEntry>(files.size)
        files.forEach { file ->
            val stored = runCatching {
                json.decodeFromString(StoredArticleBlockCacheEntry.serializer(), file.readText())
            }.getOrNull() ?: return@forEach
            out[stored.link] = readableEntry(stored.entry)
        }
        return out
    }

    fun save(link: String, entry: ArticleBlockCacheEntry) {
        val dir = ensureDir() ?: return
        val sanitized = sanitize(entry)
        val payload = StoredArticleBlockCacheEntry(
            link = link,
            entry = sanitized,
            savedAt = System.currentTimeMillis(),
        )
        val file = File(dir, fileName(link))
        runCatching {
            file.writeText(json.encodeToString(StoredArticleBlockCacheEntry.serializer(), payload))
            file.setLastModified(payload.savedAt)
        }
    }

    fun replaceAll(map: Map<String, ArticleBlockCacheEntry>) {
        val dir = ensureDir() ?: return
        dir.listFiles().orEmpty().forEach { runCatching { it.delete() } }
        map.forEach { (link, entry) -> save(link, entry) }
    }

    /**
     * 即时删除指定 link 的正文块文件（供 prune 联动清孤儿）。
     * @return 实际删除的文件数。
     */
    fun deleteForLinks(links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        var deleted = 0
        for (link in links) {
            val f = fileOf(link)
            if (f.exists() && runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
        return deleted
    }

    private fun readableEntry(entry: ArticleBlockCacheEntry): ArticleBlockCacheEntry {
        val blockJson = readableBlockJson(entry.blockJson)
        return if (blockJson == entry.blockJson) entry else entry.copy(blockJson = blockJson)
    }

    /** 旧版本曾把超长正文切到正好 50 万字符，读出来是半截 JSON。 */
    private fun readableBlockJson(blockJson: String): String {
        if (blockJson.isBlank() || blockJson.length > MAX_BLOCK_JSON_CHARS) return ""
        if (blockJson.length < MAX_BLOCK_JSON_CHARS) return blockJson
        val parsed = runCatching { json.parseToJsonElement(blockJson) }.isSuccess
        if (!parsed) Log.w(TAG, "drop truncated blockJson on read length=${blockJson.length}")
        return if (parsed) blockJson else ""
    }

    private fun sanitize(entry: ArticleBlockCacheEntry): ArticleBlockCacheEntry {
        val blockJson = if (entry.blockJson.length <= MAX_BLOCK_JSON_CHARS) {
            entry.blockJson
        } else {
            // 从中间切开的 JSON 读回来会在解析时把进程打崩，超限直接当没有缓存。
            Log.w(TAG, "drop oversized blockJson on save length=${entry.blockJson.length}")
            ""
        }
        val rawBackup = entry.rawContentBackup?.let {
            if (it.length <= MAX_RAW_BACKUP_CHARS) it else it.take(MAX_RAW_BACKUP_CHARS)
        }
        return entry.copy(blockJson = blockJson, rawContentBackup = rawBackup)
    }

    private fun fileOf(link: String): File = File(baseDir, fileName(link))

    private fun fileName(link: String): String = "${sha256Hex(link)}.json"

    private fun ensureDir(): File? {
        if (baseDir.exists()) return baseDir
        return if (baseDir.mkdirs()) baseDir else null
    }
}

