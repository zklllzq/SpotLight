package com.xmankevin.lightspot.data.cache

import java.io.File
import java.security.MessageDigest

/**
 * 大 SVG 矢量源外置存储：`filesDir/svg_markup_cache/{linkHash}/{blockIndex}.svg`
 */
class SvgMarkupSidecarStore(
    private val baseDir: File,
) {
    fun sidecarKey(link: String, blockIndex: Int): String {
        val linkHash = sha256Hex(link)
        return "$linkHash#$blockIndex"
    }

    fun write(link: String, blockIndex: Int, markup: String): String {
        val key = sidecarKey(link, blockIndex)
        val file = fileOf(key)
        file.parentFile?.mkdirs()
        file.writeText(markup, Charsets.UTF_8)
        return key
    }

    fun read(key: String): String? {
        val file = fileOf(key)
        if (!file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    /** 导出用：返回 sidecar 磁盘文件，流式 Base64 编码写入 JSON。 */
    fun sidecarFile(key: String): File? {
        val file = fileOf(key)
        return file.takeIf { it.isFile && it.length() > 0 }
    }

    fun readAllForLink(link: String): Map<Int, String> {
        val dir = linkDir(link)
        if (!dir.isDirectory) return emptyMap()
        val out = LinkedHashMap<Int, String>()
        dir.listFiles().orEmpty().forEach { file ->
            val index = file.nameWithoutExtension.toIntOrNull() ?: return@forEach
            read(sidecarKey(link, index))?.let { out[index] = it }
        }
        return out
    }

    fun deleteForLinks(links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        var deleted = 0
        links.forEach { link ->
            val dir = linkDir(link)
            if (dir.exists()) {
                dir.listFiles().orEmpty().forEach { f ->
                    if (runCatching { f.delete() }.getOrDefault(false)) deleted++
                }
                runCatching { dir.delete() }
            }
        }
        return deleted
    }

    fun importEntry(key: String, markupUtf8: String) {
        val file = fileOf(key)
        file.parentFile?.mkdirs()
        file.writeText(markupUtf8, Charsets.UTF_8)
    }

    fun exportAll(keys: Collection<String>): Map<String, String> {
        if (keys.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>(keys.size)
        keys.forEach { key ->
            read(key)?.let { out[key] = it }
        }
        return out
    }

    private fun linkDir(link: String): File = File(baseDir, sha256Hex(link))

    private fun fileOf(key: String): File {
        val hash = key.substringBefore('#')
        val index = key.substringAfter('#', "")
        return File(File(baseDir, hash), "$index.svg")
    }

    private fun sha256Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
