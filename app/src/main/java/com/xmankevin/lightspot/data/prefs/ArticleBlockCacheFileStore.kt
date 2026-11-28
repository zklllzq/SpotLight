package com.xmankevin.lightspot.data.prefs

import android.util.Log
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.util.concurrent.sortedByLastModifiedSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * 正文块缓存文件存储，避免将大 Map 序列化进 DataStore 单键导致 OOM。
 */
internal class ArticleBlockCacheFileStore(
    private val baseDir: File,
    private val json: Json = JsonPreferenceStore.sharedJson,
    private val maxEntries: Int = 1600,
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
            stored.entry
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
            out[stored.link] = stored.entry
        }
        return out
    }

    fun save(link: String, entry: ArticleBlockCacheEntry) {
        val dir = ensureDir() ?: return
        val sanitized = sanitize(link, entry)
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
        pruneOldFilesIfNeeded(dir)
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

    private fun sanitize(link: String, entry: ArticleBlockCacheEntry): ArticleBlockCacheEntry {
        val blockJson = if (entry.blockJson.length <= MAX_BLOCK_JSON_CHARS) {
            entry.blockJson
        } else {
            Log.w(TAG, "blockJson truncated link=$link length=${entry.blockJson.length}")
            entry.blockJson.take(MAX_BLOCK_JSON_CHARS)
        }
        val rawBackup = entry.rawContentBackup?.let {
            if (it.length <= MAX_RAW_BACKUP_CHARS) it else it.take(MAX_RAW_BACKUP_CHARS)
        }
        return entry.copy(blockJson = blockJson, rawContentBackup = rawBackup)
    }

    private fun pruneOldFilesIfNeeded(dir: File) {
        val files = dir.listFiles().orEmpty()
        if (files.size <= maxEntries) return
        val toDelete = files.asList()
            .sortedByLastModifiedSnapshot()
            .take(files.size - maxEntries)
        toDelete.forEach { runCatching { it.delete() } }
    }

    private fun fileOf(link: String): File = File(baseDir, fileName(link))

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

