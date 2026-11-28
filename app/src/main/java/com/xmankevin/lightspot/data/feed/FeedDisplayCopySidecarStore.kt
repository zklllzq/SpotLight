package com.xmankevin.lightspot.data.feed

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.util.display.DisplayCopyCache
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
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

    @Serializable
    private data class ListTitleRow(
        val link: String,
        val title: String,
        val original: String? = null,
        val translated: String? = null,
        val desc: String? = null,
    )

    private val fileNameCache = ConcurrentHashMap<String, String>()
    private val entryCache = ConcurrentHashMap<String, StoredEntry>()
    private val displayTable = ConcurrentHashMap<String, ListTitleRow>()
    private val indexHydrated = AtomicBoolean(false)
    private val batchDepth = AtomicInteger(0)
    private val digest = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }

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

    fun deleteForLinks(links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        var deleted = 0
        for (link in links) {
            entryCache.remove(link)
            displayTable.remove(link)
            val f = fileOf(link)
            if (f.exists() && runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
        if (batchDepth.get() == 0) {
            flushListTitleIndex()
        }
        return deleted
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

    fun flushListTitleIndex() {
        val dir = ensureDir() ?: return
        ensureListTitleIndexHydrated()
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
        val finalFile = File(dir, LIST_TITLE_INDEX_NAME)
        val tmp = File(dir, "$LIST_TITLE_INDEX_NAME.tmp.${System.nanoTime()}")
        runCatching {
            val text = json.encodeToString(ListTitleIndexFile.serializer(), payload)
            tmp.writeText(text)
            if (!tmp.renameTo(finalFile)) {
                finalFile.writeText(text)
                runCatching { tmp.delete() }
            }
        }.onFailure { runCatching { tmp.delete() } }
    }

    private fun rememberEntry(entry: StoredEntry) {
        if (entry.formatterVersion != DisplayCopyCache.FORMATTER_VERSION) return
        entryCache[entry.link] = entry
        displayTable[entry.link] = entry.toRow()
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
        val md = digest.get() ?: MessageDigest.getInstance("SHA-256")
        md.reset()
        val hex = md.digest(link.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val name = "$hex.json"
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
    )

    private fun ListTitleRow.toDisplayEntry(): StoredEntry = StoredEntry(
        link = link,
        formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
        savedAt = 0L,
        formattedTitle = title,
        formattedDesc = desc,
        rawTitleFingerprint = "",
        formattedTitleOriginal = original ?: title,
        formattedTitleTranslated = translated,
    )

    companion object {
        const val LIST_TITLE_INDEX_NAME = "_list_titles.json"
    }
}
