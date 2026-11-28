package com.xmankevin.lightspot.data.image

import android.content.Context
import android.util.Log
import androidx.annotation.WorkerThread
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 正文图已经确认没有增益图、也不是实况/HEIF：AVIF 文件头证明，或 HDR 探测加实况检测证明。
 * 只有这份记录在，才允许用小图代替再次解 AVIF，并跳过按原图尺寸的第二次解码。
 * 读写都碰文件，只许在后台线程调；文件行数超过上限的两倍时就地压回最近 [MAX_RECORDS] 条。
 */
internal object ArticleHdrProbeStore {
    private const val Tag = "LightSpot/HdrStill"
    private const val FILE_NAME = "article_hdr_no_gainmap.txt"
    private const val MAX_RECORDS = 4000
    private val urls = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var loaded = false
    private var linesOnDisk = 0

    @WorkerThread
    fun contains(context: Context, url: String): Boolean {
        if (url.isBlank() || isHeifUrl(url)) return false
        ensureLoaded(context)
        return urls.contains(url)
    }

    @WorkerThread
    fun markNoGainmap(context: Context, url: String) {
        if (url.isBlank() || isHeifUrl(url)) return
        ensureLoaded(context)
        if (!urls.add(url)) return
        val file = File(context.cacheDir, FILE_NAME)
        synchronized(this) {
            runCatching { file.appendText(url + "\n") }
                .onSuccess { linesOnDisk++ }
                .onFailure { Log.w(Tag, "no-gainmap record append failed", it) }
            if (linesOnDisk > MAX_RECORDS * 2) compact(file)
        }
    }

    fun isHeifUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith(".heic") || path.endsWith(".heif")
    }

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            compact(File(context.cacheDir, FILE_NAME))
            loaded = true
        }
    }

    /** 读回文件、去重、只留最近 [MAX_RECORDS] 条；行数变少才回写。须在 `synchronized(this)` 内调用。 */
    private fun compact(file: File) {
        if (!file.isFile) {
            linesOnDisk = 0
            return
        }
        val lines = runCatching { file.readLines() }
            .onFailure { Log.w(Tag, "no-gainmap record read failed", it) }
            .getOrNull() ?: return
        val kept = lines.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !isHeifUrl(it) }
            .distinct()
            .toList()
            .takeLast(MAX_RECORDS)
        urls.addAll(kept)
        urls.retainAll(kept.toHashSet())
        linesOnDisk = lines.size
        if (kept.size < lines.size) {
            runCatching { file.writeText(kept.joinToString(separator = "\n", postfix = "\n")) }
                .onSuccess { linesOnDisk = kept.size }
                .onFailure { Log.w(Tag, "no-gainmap record compact failed", it) }
        }
    }
}
