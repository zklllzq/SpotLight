package com.xmankevin.lightspot.data.prefs

import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.File
import java.io.FileInputStream

/**
 * 1.4.9.10 以前的资讯列表文件 `feed_cache_items_v2.json`，只作 [FeedItemsSqlStore] 的一次性导入源：
 * 主文件读不出时按旧恢复顺序找 `.bak` → 遗留单一 `.tmp` → 各进程 `.tmp`（大的优先）。导入提交后整组删除。
 */
internal class FeedCacheItemsFileStore(
    filesDir: File,
    private val json: Json,
) {
    private val type = JsonPreferenceStore.serializerOf<List<FeedItem>>()

    private val mainFile = File(filesDir, "feed_cache_items_v2.json")
    private val backupFile = File(filesDir, "feed_cache_items_v2.json.bak")
    private val legacySingleTmpFile = File(filesDir, "feed_cache_items_v2.json.tmp")

    private companion object {
        private const val TAG = "FeedCacheDataStore"
    }

    private fun perProcessTmpFiles(): List<File> =
        mainFile.parentFile?.listFiles()?.filter { file ->
            file.isFile &&
                file.name.startsWith("${mainFile.name}.") &&
                file.name.endsWith(".tmp") &&
                file != legacySingleTmpFile
        }.orEmpty()

    /** 主文件 → 备份 → 遗留 tmp，第一个读得出非空列表的为准；都没有返回空列表。 */
    fun readBestLegacyItems(): List<FeedItem> {
        val candidates = buildList {
            add(mainFile)
            add(backupFile)
            add(legacySingleTmpFile)
            addAll(perProcessTmpFiles().sortedByDescending { it.length() })
        }
        for (candidate in candidates) {
            val items = readFeedItemsFromFile(candidate)
            if (items.isNotEmpty()) {
                if (candidate != mainFile) Log.w(TAG, "legacy feed file: main unreadable, using ${candidate.name} count=${items.size}")
                return items
            }
        }
        return emptyList()
    }

    fun deleteAll() {
        (listOf(mainFile, backupFile, legacySingleTmpFile) + perProcessTmpFiles()).forEach { file ->
            if (file.isFile && !file.delete()) Log.w(TAG, "legacy feed file: failed to delete ${file.name}")
        }
    }

    /**
     * 解析失败（文件损坏）当作没有；内存不足上抛：导入因此中止、不写完成标记、不删旧文件，
     * 由 [FeedCacheDataStore.getCachedItems] 的 OOM 分支腾内存后重试。
     */
    @OptIn(ExperimentalSerializationApi::class)
    private fun readFeedItemsFromFile(file: File): List<FeedItem> {
        if (!file.isFile || file.length() <= 2L) return emptyList()
        return try {
            FileInputStream(file).buffered().use { input -> json.decodeFromStream(type, input) }
        } catch (e: Exception) {
            Log.e(TAG, "readFeedItemsFromFile failed: ${file.absolutePath}", e)
            emptyList()
        }
    }
}
