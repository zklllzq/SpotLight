package com.xmankevin.lightspot.data.cache

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.security.MessageDigest

/**
 * SVG 光栅位图磁盘缓存：`filesDir/svg_raster_cache/{cacheKey}.png`
 */
class SvgRasterCache(
    private val baseDir: File,
) {
    init {
        if (!baseDir.exists()) baseDir.mkdirs()
    }

    fun cacheKey(link: String, blockIndex: Int, targetWidthPx: Int): String =
        "${sha256Hex(link)}#${blockIndex}#w$targetWidthPx"

    fun read(key: String): Bitmap? {
        val file = fileOf(key)
        if (!file.isFile) return null
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath)?.takeIf { !it.isRecycled }
        }.getOrNull()
    }

    /** 导出用：返回光栅 PNG 磁盘文件，流式 Base64 编码写入 JSON。 */
    fun cacheFile(key: String): File? {
        val file = fileOf(key)
        return file.takeIf { it.isFile && it.length() > 0 }
    }

    fun write(key: String, bitmap: Bitmap) {
        val file = fileOf(key)
        file.parentFile?.mkdirs()
        runCatching {
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }

    fun deleteForLinks(links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        val prefixes = links.map { sha256Hex(it) + "#" }.toSet()
        val files = baseDir.listFiles().orEmpty()
        var deleted = 0
        files.forEach { file ->
            val name = file.name
            if (prefixes.any { name.startsWith(it) } && runCatching { file.delete() }.getOrDefault(false)) {
                deleted++
            }
        }
        return deleted
    }

    fun importEntry(key: String, pngBytes: ByteArray) {
        val file = fileOf(key)
        file.parentFile?.mkdirs()
        file.writeBytes(pngBytes)
    }

    fun exportAll(keys: Collection<String>): Map<String, ByteArray> {
        if (keys.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, ByteArray>(keys.size)
        keys.forEach { key ->
            val file = fileOf(key)
            if (file.isFile) {
                runCatching { out[key] = file.readBytes() }
            }
        }
        return out
    }

    fun collectKeysForLink(link: String): List<String> {
        val prefix = sha256Hex(link) + "#"
        return baseDir.listFiles().orEmpty()
            .map { it.nameWithoutExtension }
            .filter { it.startsWith(prefix.removeSuffix("#")) || it.startsWith(sha256Hex(link)) }
            .map { it } // filenames are keys with .png stripped - actually fileOf uses full key as filename
    }

    private fun fileOf(key: String): File {
        val safe = sha256Hex(key)
        return File(baseDir, "$safe.png")
    }

    private fun sha256Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
