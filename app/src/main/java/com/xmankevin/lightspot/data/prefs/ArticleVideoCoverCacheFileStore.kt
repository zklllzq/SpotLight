package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.util.concurrent.sortedByLastModifiedSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * 每篇文章一个 JSON（SHA-256(link).json），仅存视频封面元数据；无视频封面时不创建文件。
 */
internal class ArticleVideoCoverCacheFileStore(
    private val baseDir: File,
    private val json: Json = JsonPreferenceStore.sharedJson,
    private val maxEntries: Int = 1600,
) {
    @Serializable
    private data class StoredEntry(
        val link: String,
        val entry: ArticleVideoCoverCacheEntry,
        val savedAt: Long,
    )

    fun get(link: String): ArticleVideoCoverCacheEntry? {
        val file = fileOf(link)
        if (!file.exists()) return null
        return runCatching {
            val stored = json.decodeFromString(StoredEntry.serializer(), file.readText())
            if (stored.link != link) return null
            stored.entry
        }.getOrNull()
    }

    fun save(link: String, entry: ArticleVideoCoverCacheEntry) {
        if (entry.covers.isEmpty()) {
            deleteForLinks(listOf(link))
            return
        }
        val dir = ensureDir() ?: return
        val now = System.currentTimeMillis()
        val payload = StoredEntry(
            link = link,
            entry = entry.copy(link = link, savedAt = now),
            savedAt = now,
        )
        val file = File(dir, fileName(link))
        runCatching {
            file.writeText(json.encodeToString(StoredEntry.serializer(), payload))
            file.setLastModified(now)
        }
        pruneOldFilesIfNeeded(dir)
    }

    fun deleteForLinks(links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        var deleted = 0
        for (link in links) {
            val f = fileOf(link)
            if (f.exists() && runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
        return deleted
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
