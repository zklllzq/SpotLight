package com.xmankevin.lightspot.data.prefs

import android.util.Log
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * 按业务 key 拆成单文件，避免 DataStore 单键超过 64KB。
 *
 * - 写入走 `<hash>.json.tmp` → `renameTo`，崩溃窗口不会留下半截正文。
 * - [syncTo] 只写变化的 key、只删多出的 key；禁止「全删再重写」。
 * - 解析失败的分片移入 `corrupt/` 隔离而不是每次静默跳过；整表迁移的坏 JSON 经 [quarantineRaw] 落盘再删旧键。
 */
internal class KeyedJsonShardStore<T>(
    private val baseDir: File,
    private val json: Json,
    valueSerializer: KSerializer<T>,
) {
    @Serializable
    data class Envelope<T>(val key: String, val value: T)

    private val envelopeSerializer: KSerializer<Envelope<T>> = Envelope.serializer(valueSerializer)

    fun get(key: String): T? {
        val file = fileOf(key)
        if (!file.isFile) return null
        return readEnvelope(file)?.takeIf { it.key == key }?.value
    }

    fun getAll(): Map<String, T> {
        val dir = ensureDir() ?: return emptyMap()
        val out = LinkedHashMap<String, T>()
        shardFiles(dir).forEach { file ->
            val stored = readEnvelope(file) ?: return@forEach
            out[stored.key] = stored.value
        }
        return out
    }

    fun put(key: String, value: T) {
        val dir = ensureDir() ?: return
        writeAtomically(File(dir, fileName(key)), json.encodeToString(envelopeSerializer, Envelope(key, value)))
    }

    fun remove(key: String) {
        runCatching { fileOf(key).delete() }
    }

    /** 增量同步：与现有分片逐 key 比对，只写有变化的、只删多出的。 */
    fun syncTo(map: Map<String, T>) {
        val dir = ensureDir() ?: return
        val existing = LinkedHashMap<String, Pair<File, T>>()
        shardFiles(dir).forEach { file ->
            val stored = readEnvelope(file) ?: return@forEach
            existing[stored.key] = file to stored.value
        }
        for ((key, value) in map) {
            val current = existing[key]?.second
            if (current == null || current != value) put(key, value)
        }
        for ((key, pair) in existing) {
            if (key !in map) runCatching { pair.first.delete() }
        }
    }

    fun clear() {
        val dir = ensureDir() ?: return
        shardFiles(dir).forEach { runCatching { it.delete() } }
        dir.listFiles { f -> f.isFile && f.name.endsWith(TMP_SUFFIX) }.orEmpty().forEach { runCatching { it.delete() } }
    }

    fun isEmpty(): Boolean {
        val dir = ensureDir() ?: return true
        return shardFiles(dir).isEmpty()
    }

    /** 整表 JSON 无法解析时落盘隔离，供事后取证；返回隔离文件或 null。 */
    fun quarantineRaw(label: String, raw: String): File? {
        val dir = corruptDir() ?: return null
        val target = File(dir, "$label-${System.currentTimeMillis()}.json")
        return if (writeAtomically(target, raw)) {
            Log.w(TAG, "quarantined unreadable table label=$label bytes=${raw.length} → ${target.name}")
            target
        } else {
            null
        }
    }

    fun corruptFilesForTest(): List<File> = corruptDir()?.listFiles { f -> f.isFile }.orEmpty().toList()

    private fun readEnvelope(file: File): Envelope<T>? {
        val parsed = runCatching { json.decodeFromString(envelopeSerializer, file.readText()) }.getOrNull()
        if (parsed == null || parsed.key.isBlank()) {
            quarantineShard(file)
            return null
        }
        return parsed
    }

    private fun quarantineShard(file: File) {
        val dir = corruptDir()
        if (dir == null) {
            runCatching { file.delete() }
            return
        }
        val target = File(dir, file.name)
        val moved = runCatching { file.renameTo(target) }.getOrDefault(false)
        if (!moved) runCatching { file.delete() }
        Log.w(TAG, "quarantined unreadable shard ${file.name} moved=$moved")
    }

    private fun writeAtomically(target: File, text: String): Boolean {
        val tmp = File(target.parentFile, target.name + TMP_SUFFIX)
        return runCatching {
            tmp.writeText(text)
            if (!tmp.renameTo(target)) {
                target.delete()
                if (!tmp.renameTo(target)) error("rename failed ${tmp.name}")
            }
            true
        }.onFailure {
            runCatching { tmp.delete() }
            Log.e(TAG, "shard write failed ${target.name}", it)
        }.getOrDefault(false)
    }

    private fun shardFiles(dir: File): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".json") && !f.name.endsWith(TMP_SUFFIX) }
            .orEmpty()
            .sortedBy { it.name }

    private fun fileOf(key: String): File = File(baseDir, fileName(key))

    private fun fileName(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) } + ".json"
    }

    private fun ensureDir(): File? {
        if (baseDir.isDirectory) return baseDir
        return if (baseDir.mkdirs()) baseDir else null
    }

    private fun corruptDir(): File? {
        val dir = File(baseDir, CORRUPT_DIR)
        if (dir.isDirectory) return dir
        return if (dir.mkdirs()) dir else null
    }

    companion object {
        private const val TAG = "KeyedJsonShardStore"
        private const val TMP_SUFFIX = ".tmp"
        const val CORRUPT_DIR = "corrupt"
    }
}
