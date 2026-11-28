package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.source.RssConditionalValidators
import kotlinx.serialization.json.Json
import java.io.File

/** 按 RSS URL 记住 ETag / Last-Modified，供下次条件 GET。 */
class RssConditionalGetStore(
    private val baseDir: File,
    private val json: Json = JsonPreferenceStore.sharedJson,
) {
    private val lock = Any()
    private var memory: MutableMap<String, RssConditionalValidators>? = null

    fun get(url: String): RssConditionalValidators? {
        val key = url.trim()
        if (key.isEmpty()) return null
        synchronized(lock) {
            return loadLocked()[key]
        }
    }

    fun put(url: String, validators: RssConditionalValidators) {
        val key = url.trim()
        if (key.isEmpty() || !validators.hasAny()) return
        synchronized(lock) {
            val map = loadLocked()
            map[key] = validators
            persistLocked(map)
        }
    }

    fun remove(url: String) {
        val key = url.trim()
        if (key.isEmpty()) return
        synchronized(lock) {
            val map = loadLocked()
            if (map.remove(key) != null) persistLocked(map)
        }
    }

    private fun loadLocked(): MutableMap<String, RssConditionalValidators> {
        memory?.let { return it }
        val file = file()
        val loaded = if (file.isFile) {
            runCatching {
                json.decodeFromString(mapSerializer, file.readText()).toMutableMap()
            }.getOrElse { mutableMapOf() }
        } else {
            mutableMapOf()
        }
        memory = loaded
        return loaded
    }

    private fun persistLocked(map: MutableMap<String, RssConditionalValidators>) {
        memory = map
        val dir = baseDir
        if (!dir.exists() && !dir.mkdirs()) return
        val target = file()
        val tmp = File(dir, "${FILE_NAME}.tmp")
        runCatching {
            val text = json.encodeToString(mapSerializer, map)
            tmp.writeText(text)
            if (!tmp.renameTo(target)) {
                target.writeText(text)
                tmp.delete()
            }
        }.onFailure { runCatching { tmp.delete() } }
    }

    private fun file(): File = File(baseDir, FILE_NAME)

    companion object {
        const val FILE_NAME = "rss_conditional_get.json"
        private val mapSerializer = JsonPreferenceStore.serializerOf<Map<String, RssConditionalValidators>>()
    }
}
