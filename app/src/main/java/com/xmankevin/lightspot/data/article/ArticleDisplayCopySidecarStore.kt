package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.util.display.DisplayCopyCache
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * 文章正文展示层 sidecar：每 link 独立小 JSON，禁止 getAll。
 * 同一文件含原文块与译文块；写一侧须保留另一侧。
 */
class ArticleDisplayCopySidecarStore(
    private val baseDir: File,
    private val json: Json = LightSpotJsonEngine.shared,
) {
    @Serializable
    data class StoredEntry(
        val link: String,
        val formatterVersion: Int,
        val blockJson: String,
        /** raw 正文块 JSON 指纹；旧条目缺失时首启 lazy 重算。 */
        val rawBlocksFingerprint: String? = null,
        val savedAt: Long,
        val translatedBlockJson: String? = null,
        val rawTranslatedBodyFingerprint: String? = null,
    )

    fun get(link: String): StoredEntry? {
        val stored = readUnchecked(link) ?: return null
        if (stored.link != link) return null
        if (stored.formatterVersion != DisplayCopyCache.FORMATTER_VERSION) return null
        return stored
    }

    /** 迁移脏探针：不过滤 formatter，旧 sidecar 也要能判 dirty。 */
    fun peekUnfiltered(link: String): StoredEntry? = readUnchecked(link)

    fun save(link: String, blockJson: String, rawBlocksFingerprint: String) {
        val existing = readUnchecked(link)
        write(
            StoredEntry(
                link = link,
                formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                blockJson = blockJson,
                rawBlocksFingerprint = rawBlocksFingerprint,
                savedAt = System.currentTimeMillis(),
                translatedBlockJson = existing?.translatedBlockJson,
                rawTranslatedBodyFingerprint = existing?.rawTranslatedBodyFingerprint,
            ),
        )
    }

    fun saveTranslated(link: String, translatedBlockJson: String, rawTranslatedBodyFingerprint: String) {
        val existing = readUnchecked(link)
        write(
            StoredEntry(
                link = link,
                formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                blockJson = existing?.blockJson.orEmpty(),
                rawBlocksFingerprint = existing?.rawBlocksFingerprint,
                savedAt = System.currentTimeMillis(),
                translatedBlockJson = translatedBlockJson,
                rawTranslatedBodyFingerprint = rawTranslatedBodyFingerprint,
            ),
        )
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

    private fun readUnchecked(link: String): StoredEntry? {
        val file = fileOf(link)
        if (!file.exists()) return null
        return runCatching { json.decodeFromString(StoredEntry.serializer(), file.readText()) }.getOrNull()
    }

    private fun write(entry: StoredEntry) {
        val dir = ensureDir() ?: return
        val file = File(dir, fileName(entry.link))
        runCatching { file.writeText(json.encodeToString(StoredEntry.serializer(), entry)) }
    }

    private fun fileOf(link: String): File = File(ensureDir() ?: baseDir, fileName(link))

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
