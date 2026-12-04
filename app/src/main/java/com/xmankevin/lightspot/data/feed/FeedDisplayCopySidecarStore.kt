package com.xmankevin.lightspot.data.feed

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentKeys
import com.xmankevin.lightspot.util.display.DisplayCopyCache
import com.xmankevin.lightspot.util.hash.sha256Hex
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Feed 卡展示层 sidecar：每 link 独立小 JSON，禁止 getAll。
 * 列表热路径走进程内表 + [_list_titles.json] 一次读盘；单条文件仍是指纹/写盘准绳。
 */
class FeedDisplayCopySidecarStore(
    private val baseDir: File,
    private val json: Json = LightSpotJsonEngine.shared,
) {
    @Serializable
    data class StoredEntry(
        val link: String,
        val formatterVersion: Int,
        val savedAt: Long,
        val formattedTitle: String,
        val formattedDesc: String? = null,
        val formattedDate: String? = null,
        val formattedInsight: String? = null,
        val rawTitleFingerprint: String,
        val rawDescFingerprint: String? = null,
        val formattedTitleOriginal: String? = null,
        val formattedTitleTranslated: String? = null,
        val rawTitleOriginalFingerprint: String? = null,
        val rawTitleTranslatedFingerprint: String? = null,
    )

    @Serializable
    private data class ListTitleIndexFile(
        val formatterVersion: Int = 0,
        val items: List<ListTitleRow> = emptyList(),
    )

    /** 指纹随行落盘：索引恢复出的条目可直接比对指纹，不必逐条打开单条文件。旧索引缺这三列时解为 null。 */
    @Serializable
    private data class ListTitleRow(
        val link: String,
        val title: String,
        val original: String? = null,
        val translated: String? = null,
        val desc: String? = null,
        val titleFp: String? = null,
        val descFp: String? = null,
        val translatedFp: String? = null,
    )

    private val fileNameCache = ConcurrentHashMap<String, String>()
    private val entryCache = ConcurrentHashMap<String, StoredEntry>()
    private val displayTable = ConcurrentHashMap<String, ListTitleRow>()
    private val indexHydrated = AtomicBoolean(false)
    private val indexDirty = AtomicBoolean(false)
    private val batchDepth = AtomicInteger(0)
    private val dirtyReasons = ConcurrentHashMap<String, AtomicInteger>()
    private val dirtySamples = ConcurrentHashMap<String, String>()

    fun get(link: String): StoredEntry? {
        entryCache[link]?.let { cached ->
            if (cached.formatterVersion == DisplayCopyCache.FORMATTER_VERSION) return cached
        }
        val stored = readEntryFromDisk(link) ?: return null
        rememberEntry(stored)
        return stored
    }

    /** 已知 link 批量读：先进程内表 / 列表索引，未命中再并行打开单条文件。禁止扫目录。 */
    fun getForLinks(
        links: Collection<String>,
        fillFromDisk: Boolean = true,
    ): Map<String, StoredEntry> {
        if (links.isEmpty()) return emptyMap()
        ensureListTitleIndexHydrated()
        val out = LinkedHashMap<String, StoredEntry>(links.size)
        val missing = ArrayList<String>()
        for (link in links) {
            val cached = entryCache[link]
            if (cached != null && cached.formatterVersion == DisplayCopyCache.FORMATTER_VERSION) {
                out[link] = cached
                continue
            }
            val row = displayTable[link]
            if (row != null) {
                out[link] = row.toDisplayEntry()
                continue
            }
            missing.add(link)
        }
        if (!fillFromDisk || missing.isEmpty()) return out
        val loaded = readEntriesFromDisk(missing)
        for ((link, stored) in loaded) {
            rememberEntry(stored)
            out[link] = stored
        }
        return out
    }

    fun save(entry: StoredEntry) {
        val dir = ensureDir() ?: return
        val payload = entry.copy(
            formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
            savedAt = if (entry.savedAt > 0L) entry.savedAt else System.currentTimeMillis(),
        )
        val file = File(dir, fileName(entry.link))
        runCatching { file.writeText(json.encodeToString(StoredEntry.serializer(), payload)) }
        rememberEntry(payload)
        if (batchDepth.get() == 0) {
            flushListTitleIndex()
        }
    }

    /** 须先读入索引：否则进程内表还空，删不到行，下次读索引时已删资讯的行又回来且再无人清。 */
    fun deleteForLinks(links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        ensureListTitleIndexHydrated()
        var deleted = 0
        for (link in links) {
            entryCache.remove(link)
            if (displayTable.remove(link) != null) markDirty("delete", link)
            val f = fileOf(link)
            if (f.exists() && runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
        if (batchDepth.get() == 0) {
            flushListTitleIndex()
        }
        return deleted
    }

    /** 清空全部展示副本（含索引与残留临时文件）；手动清理数据用。 */
    fun clearAll(): Int = synchronized(indexHydrated) {
        entryCache.clear()
        displayTable.clear()
        var deleted = 0
        baseDir.listFiles()?.forEach { f ->
            if (f.isFile && runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
        indexDirty.set(false)
        indexHydrated.set(true)
        deleted
    }

    data class OrphanPruneResult(val rows: Int, val files: Int)

    /**
     * 删掉 [keepLinks] 之外的索引行与单条文件。会扫一遍目录，只许在后台维护路径调用，禁止进列表热路径。
     * 单条文件只删 [startedAtMs] 之前写的：扫描期间新写入的条目不在调用方算好的保留集里，不能误删。
     */
    fun pruneOrphans(keepLinks: Set<String>, startedAtMs: Long): OrphanPruneResult {
        ensureListTitleIndexHydrated()
        var rows = 0
        for (link in snapshotConcurrentKeys(displayTable)) {
            if (link in keepLinks) continue
            if (displayTable.remove(link) != null) {
                rows++
                markDirty("orphan", link)
            }
        }
        for (link in snapshotConcurrentKeys(entryCache)) {
            if (link !in keepLinks) entryCache.remove(link)
        }
        val keepNames = keepLinks.mapTo(HashSet(keepLinks.size)) { fileName(it) }
        var files = 0
        baseDir.listFiles()?.forEach { f ->
            if (!f.isFile || f.name == LIST_TITLE_INDEX_NAME || f.name in keepNames) return@forEach
            if (!f.name.endsWith(".json") && !f.name.startsWith("$LIST_TITLE_INDEX_NAME.tmp.")) return@forEach
            if (f.lastModified() >= startedAtMs) return@forEach
            if (runCatching { f.delete() }.getOrDefault(false)) files++
        }
        if (batchDepth.get() == 0) {
            flushListTitleIndex()
        }
        return OrphanPruneResult(rows = rows, files = files)
    }

    fun runBatch(block: () -> Unit) {
        batchDepth.incrementAndGet()
        try {
            block()
        } finally {
            if (batchDepth.decrementAndGet() == 0) {
                flushListTitleIndex()
            }
        }
    }

    fun ensureListTitleIndexHydrated() {
        if (indexHydrated.get()) return
        synchronized(indexHydrated) {
            if (indexHydrated.get()) return
            val file = listTitleIndexFile()
            if (file.isFile) {
                val parsed = runCatching {
                    json.decodeFromString(ListTitleIndexFile.serializer(), file.readText())
                }.getOrNull()
                if (parsed != null && parsed.formatterVersion == DisplayCopyCache.FORMATTER_VERSION) {
                    for (row in parsed.items) {
                        if (row.link.isBlank() || row.title.isBlank()) continue
                        displayTable[row.link] = row
                    }
                }
            }
            indexHydrated.set(true)
        }
    }

    /** 只在进程内表相对已落盘索引有变化时重写；整份索引含全部摘要，无变化时重写是纯浪费。 */
    fun flushListTitleIndex() {
        ensureListTitleIndexHydrated()
        if (!indexDirty.getAndSet(false)) return
        val dir = ensureDir() ?: return
        val rows = LinkedHashMap<String, ListTitleRow>()
        for ((link, entry) in entryCache) {
            if (entry.formatterVersion != DisplayCopyCache.FORMATTER_VERSION) continue
            rows[link] = entry.toRow()
        }
        for ((link, row) in displayTable) {
            if (link !in rows) rows[link] = row
        }
        val payload = ListTitleIndexFile(
            formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
            items = rows.values.toList(),
        )
        if (BuildConfig.DEBUG) logIndexRewrite(rows.size)
        val finalFile = File(dir, LIST_TITLE_INDEX_NAME)
        val tmp = File(dir, "$LIST_TITLE_INDEX_NAME.tmp.${System.nanoTime()}")
        runCatching {
            val text = json.encodeToString(ListTitleIndexFile.serializer(), payload)
            tmp.writeText(text)
            if (!tmp.renameTo(finalFile)) {
                finalFile.writeText(text)
                runCatching { tmp.delete() }
            }
        }.onFailure {
            indexDirty.set(true)
            runCatching { tmp.delete() }
        }
    }

    private fun rememberEntry(entry: StoredEntry) {
        if (entry.formatterVersion != DisplayCopyCache.FORMATTER_VERSION) return
        entryCache[entry.link] = entry
        val row = entry.toRow()
        val previous = displayTable.put(entry.link, row)
        if (previous != row) markDirty(previous?.let { changedField(it, row) } ?: "new", entry.link)
    }

    private fun markDirty(reason: String, link: String) {
        indexDirty.set(true)
        if (!BuildConfig.DEBUG) return
        dirtyReasons.getOrPut(reason) { AtomicInteger() }.incrementAndGet()
        dirtySamples.putIfAbsent(reason, link)
    }

    private fun changedField(old: ListTitleRow, new: ListTitleRow): String = when {
        old.title != new.title -> "title"
        old.original != new.original -> "original"
        old.translated != new.translated -> "translated"
        old.desc != new.desc -> "desc"
        old.titleFp != new.titleFp -> "titleFp"
        old.descFp != new.descFp -> "descFp"
        else -> "translatedFp"
    }

    /** 调试包：整份索引重写的原因与来路，查「无变化却重写」用。 */
    private fun logIndexRewrite(rowCount: Int) {
        val reasons = dirtyReasons.entries.joinToString { (k, v) -> "$k=${v.get()}" }
        val samples = dirtySamples.entries.joinToString { (k, v) -> "$k:$v" }
        dirtyReasons.clear()
        dirtySamples.clear()
        val caller = Throwable().stackTrace
            .filter { it.className.startsWith("com.xmankevin.lightspot") && !it.className.contains("FeedDisplayCopySidecarStore") }
            .take(4)
            .joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}" }
        Log.i(TAG, "listTitleIndex rewrite rows=$rowCount reasons=[$reasons] samples=[$samples] caller=$caller")
    }

    private fun readEntriesFromDisk(links: List<String>): Map<String, StoredEntry> {
        if (links.isEmpty()) return emptyMap()
        if (links.size == 1) {
            val link = links[0]
            val stored = readEntryFromDisk(link) ?: return emptyMap()
            return mapOf(link to stored)
        }
        val out = ConcurrentHashMap<String, StoredEntry>()
        links.parallelStream().forEach { link ->
            readEntryFromDisk(link)?.let { out[link] = it }
        }
        return out
    }

    private fun readEntryFromDisk(link: String): StoredEntry? {
        val file = fileOf(link)
        if (!file.exists()) return null
        return runCatching {
            val stored = json.decodeFromString(StoredEntry.serializer(), file.readText())
            if (stored.link != link) return@runCatching null
            if (stored.formatterVersion != DisplayCopyCache.FORMATTER_VERSION) return@runCatching null
            stored
        }.getOrNull()
    }

    private fun fileOf(link: String): File = File(ensureDir() ?: baseDir, fileName(link))

    private fun fileName(link: String): String {
        fileNameCache[link]?.let { return it }
        val name = "${sha256Hex(link)}.json"
        fileNameCache[link] = name
        return name
    }

    private fun listTitleIndexFile(): File = File(ensureDir() ?: baseDir, LIST_TITLE_INDEX_NAME)

    private fun ensureDir(): File? {
        if (baseDir.exists()) return baseDir
        return if (baseDir.mkdirs()) baseDir else null
    }

    private fun StoredEntry.toRow(): ListTitleRow = ListTitleRow(
        link = link,
        title = formattedTitle,
        original = formattedTitleOriginal ?: formattedTitle,
        translated = formattedTitleTranslated,
        desc = formattedDesc,
        titleFp = rawTitleFingerprint.takeIf { it.isNotEmpty() },
        descFp = rawDescFingerprint,
        translatedFp = rawTitleTranslatedFingerprint,
    )

    private fun ListTitleRow.toDisplayEntry(): StoredEntry = StoredEntry(
        link = link,
        formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
        savedAt = 0L,
        formattedTitle = title,
        formattedDesc = desc,
        rawTitleFingerprint = titleFp.orEmpty(),
        rawDescFingerprint = descFp,
        formattedTitleOriginal = original ?: title,
        formattedTitleTranslated = translated,
        rawTitleOriginalFingerprint = titleFp,
        rawTitleTranslatedFingerprint = translatedFp,
    )

    companion object {
        const val LIST_TITLE_INDEX_NAME = "_list_titles.json"
        private const val TAG = "FeedCacheDataStore"
    }
}
