package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.util.concurrent.sortedByLastModifiedSnapshot
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * 文章侧数据（译文/单篇摘要）按 link SHA-256 单文件分片存储，避免整包大 JSON 随累积单调变慢/OOM。
 * 写入采用临时文件 + rename 原子落盘（与 [com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository] 一致）。
 *
 * 读 API 两类：
 * - [getForLinks]：热路径只读当前可见 link，避免遍历全目录。
 * - [getAll]：仅「真需全量」的少数路径（搜索/预向量化）使用。
 *
 * @param generatedAtOf 取条目生成时间，用于 [pruneByAge] 按时间裁剪。
 */
internal class ArticleSideCacheFileStore<T : Any>(
    private val baseDir: File,
    private val entrySerializer: KSerializer<T>,
    private val generatedAtOf: (T) -> Long,
    private val json: Json = JsonPreferenceStore.sharedJson,
    private val maxEntries: Int = 6000,
) {
    @Serializable
    private data class Envelope(
        val link: String,
        val entryJson: String,
        val savedAt: Long,
    )

    /**
     * 进程内读写锁：读（[get]/[getForLinks]/[getAll]）并发，写（[save]/[replaceAll]/[deleteForLinks]/[pruneByAge]）互斥。
     * 覆盖三类并发：后台翻译/摘要写 与 配置导入 [replaceAll]、冷启动 [com.xmankevin.lightspot.util.cleanup.CacheCleaner]
     * 的 [pruneByAge] 与 升级 B2 迁移的 [save]、以及 [get] 与 rename 写交错。写锁可重入（[save] 内部 prune 复用）。
     */
    private val lock = ReentrantReadWriteLock()

    /** [save] 计数：每 [PRUNE_CHECK_INTERVAL] 次才扫一次目录裁剪上限，避免每次 save 都 listFiles 全目录（性能）。 */
    private var saveCountSinceLastPruneCheck = 0

    private fun ensureDir(): File? {
        if (baseDir.exists()) return baseDir
        return if (baseDir.mkdirs()) baseDir else null
    }

    private fun fileName(link: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(link.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "$hex.json"
    }

    private fun fileOf(link: String): File = File(baseDir, fileName(link))

    fun get(link: String): T? = lock.read {
        val f = fileOf(link)
        if (!f.exists()) return@read null
        runCatching {
            val env = decodeEnvelope(f.readText())
            if (env.link != link) return@runCatching null
            decodeEntry(env.entryJson)
        }.getOrNull()
    }

    fun getForLinks(links: Collection<String>): Map<String, T> {
        if (links.isEmpty()) return emptyMap()
        return lock.read {
            val out = LinkedHashMap<String, T>(links.size)
            for (link in links) {
                get(link)?.let { out[link] = it }
            }
            out
        }
    }

    fun getAll(): Map<String, T> = lock.read {
        val dir = ensureDir() ?: return@read emptyMap()
        val files = dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".json") }
        if (files.isEmpty()) return@read emptyMap()
        val out = LinkedHashMap<String, T>(files.size)
        for (f in files) {
            val env = runCatching { decodeEnvelope(f.readText()) }.getOrNull() ?: continue
            val entry = runCatching { decodeEntry(env.entryJson) }.getOrNull() ?: continue
            out[env.link] = entry
        }
        out
    }

    fun save(link: String, entry: T) = lock.write {
        val dir = ensureDir() ?: return@write
        val now = System.currentTimeMillis()
        val env = Envelope(link = link, entryJson = json.encodeToString(entrySerializer, entry), savedAt = now)
        val text = json.encodeToString(Envelope.serializer(), env)
        val finalFile = File(dir, fileName(link))
        val tmp = File(dir, "${finalFile.name}.tmp.${System.nanoTime()}")
        runCatching {
            tmp.writeText(text)
            if (!tmp.renameTo(finalFile)) {
                finalFile.writeText(text)
                runCatching { tmp.delete() }
            }
            finalFile.setLastModified(now)
        }.onFailure { runCatching { tmp.delete() } }
        // 节流：非每次 save 都全目录扫描；攒够 PRUNE_CHECK_INTERVAL 次再查一次上限。
        if (++saveCountSinceLastPruneCheck >= PRUNE_CHECK_INTERVAL) {
            saveCountSinceLastPruneCheck = 0
            pruneOldFilesIfNeeded(dir)
        }
    }

    fun replaceAll(map: Map<String, T>): Int = lock.write {
        val dir = ensureDir() ?: return@write 0
        val existing = dir.listFiles().orEmpty().count { f ->
            f.isFile && f.name.endsWith(".json") && !f.name.contains(".tmp.")
        }
        dir.listFiles().orEmpty().forEach { runCatching { it.delete() } }
        map.forEach { (link, entry) -> save(link, entry) }
        existing
    }

    /** 即时删除指定 link 的分片文件。@return 实际删除数。 */
    fun deleteForLinks(links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        return lock.write {
            var deleted = 0
            for (link in links) {
                val f = fileOf(link)
                if (f.exists() && runCatching { f.delete() }.getOrDefault(false)) deleted++
            }
            deleted
        }
    }

    /**
     * 按时间裁剪：删除「不在 [retainLinks] 且 generatedAt < [cutoffMs]」的条目；外加清理残留临时文件。
     * @return 实际删除数。
     */
    fun pruneByAge(retainLinks: Set<String>, cutoffMs: Long): Int = lock.write {
        val dir = ensureDir() ?: return@write 0
        val all = dir.listFiles().orEmpty()
        if (all.isEmpty()) return@write 0
        val retainNames = retainLinks.mapTo(HashSet(retainLinks.size)) { fileName(it) }
        var deleted = 0
        for (f in all) {
            if (!f.isFile) continue
            if (f.name.contains(".tmp.")) {
                if (f.lastModified() < cutoffMs && runCatching { f.delete() }.getOrDefault(false)) deleted++
                continue
            }
            if (!f.name.endsWith(".json")) continue
            if (f.name in retainNames) continue
            val env = runCatching { decodeEnvelope(f.readText()) }.getOrNull()
            val entry = env?.let { runCatching { decodeEntry(it.entryJson) }.getOrNull() }
            val genAt = entry?.let { generatedAtOf(it) } ?: env?.savedAt ?: 0L
            if (genAt < cutoffMs) {
                if (runCatching { f.delete() }.getOrDefault(false)) deleted++
            }
        }
        deleted
    }

    private fun decodeEnvelope(text: String): Envelope = json.decodeFromString(Envelope.serializer(), text)

    private fun decodeEntry(text: String): T = json.decodeFromString(entrySerializer, text)

    /** 仅由持有写锁的 [save] 调用（[ReentrantReadWriteLock] 写锁可重入）。 */
    private fun pruneOldFilesIfNeeded(dir: File) {
        val files = dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".json") }
        if (files.size <= maxEntries) return
        files.sortedByLastModifiedSnapshot()
            .take(files.size - maxEntries)
            .forEach { runCatching { it.delete() } }
    }

    private companion object {
        /** 每多少次 [save] 触发一次上限裁剪扫描（节流全目录 listFiles）。 */
        private const val PRUNE_CHECK_INTERVAL = 64
    }
}
