package com.xmankevin.lightspot.data.image

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.annotation.WorkerThread
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.toBitmap
import com.xmankevin.lightspot.util.concurrent.FileStatSnapshot
import com.xmankevin.lightspot.util.concurrent.statSnapshots
import java.io.File
import java.security.MessageDigest

/**
 * 已经解开、且没有增益图的正文预览。
 * 下次打开直接画这张小图，不再为同一张 AVIF 新建系统解码器。
 * 有增益图的不进这里，仍走原来的 HDR 路径。总容量有上限，超出时最久没用的先删。
 * 一律存无损 WebP：解码出的位图已经是原图有损解码的结果，落盘不得再压一次；透明区域照样保留。
 */
internal object ArticleDisplayBitmapCache {
    private const val DIR = "article_display_bitmap"
    /** 无损小图平均约 180KB，一篇长图文就有几百张；上限要装得下几篇，否则下次打开又全部重解。 */
    private const val MAX_BYTES = 256L * 1024 * 1024
    /** 超限后清到这里，留出余量，免得之后每存一张都要再清一轮。 */
    private const val TRIM_TO_BYTES = MAX_BYTES / 10 * 9
    /** 无损 WebP 的压缩力度（不影响画质）：越高越小、越慢；在 IO 线程上取折中。 */
    private const val LOSSLESS_EFFORT = 75
    /** 旧版 `.img`（JPEG）不再命中，按最久没用先删随容量上限清掉。 */
    private const val SUFFIX = ".webp"

    /** 清理和容量记账串行：多个协程同时存图时只有一个在数、在删。 */
    private val trimLock = Any()
    /** 目录总字节数；-1 表示本进程还没数过。只在 [trimLock] 内读写。 */
    private var knownBytes = -1L

    /** 命中时刷新文件时间，清理按它判断最久没用。 */
    @WorkerThread
    fun file(context: Context, url: String, widthPx: Int): File? {
        if (url.isBlank() || widthPx <= 0) return null
        val target = fileFor(context, url, widthPx)
        if (!target.isFile || target.length() <= 0L) return null
        target.setLastModified(System.currentTimeMillis())
        return target
    }

    /** [onTrimmed] 收到超容量被删掉的旧文件，调用方据此撤掉内存里指向它们的记录。 */
    @WorkerThread
    fun storeFromCoilMemory(
        context: Context,
        url: String,
        widthPx: Int,
        memoryKey: String,
        onTrimmed: (File) -> Unit = {},
    ): Boolean {
        if (url.isBlank() || widthPx <= 0 || memoryKey.isBlank()) return false
        if (file(context, url, widthPx) != null) return true
        val cached = SingletonImageLoader.get(context).memoryCache
            ?.get(MemoryCache.Key(memoryKey))
            ?.image
            ?: return false
        val bitmap = runCatching { cached.toBitmap() }.getOrNull() ?: return false
        if (bitmap.isRecycled) return false
        if (HdrImageDetector.hasGainmap(bitmap)) return false
        val height = bitmap.height
        if (bitmap.width <= 0 || height <= 0) return false
        if (height.toFloat() / bitmap.width.toFloat() >= 3f) return false
        val software = softwareCopy(bitmap) ?: return false
        val target = fileFor(context, url, widthPx)
        target.parentFile?.mkdirs()
        val ok = runCatching {
            target.outputStream().use { out ->
                software.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, LOSSLESS_EFFORT, out)
            }
        }.getOrDefault(false) && target.length() > 0L
        if (software !== bitmap && !software.isRecycled) software.recycle()
        if (!ok) {
            target.delete()
            return false
        }
        trim(target.parentFile, target.length(), onTrimmed)
        return true
    }

    private fun fileFor(context: Context, url: String, widthPx: Int): File {
        val key = ArticleImageCacheKeys.preview(url, widthPx)
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }.take(32) + SUFFIX
        return File(File(context.cacheDir, DIR), name)
    }

    private fun softwareCopy(bitmap: Bitmap): Bitmap? {
        val hardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        if (!hardware) return bitmap
        return runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
    }

    private fun trim(dir: File?, addedBytes: Long, onTrimmed: (File) -> Unit) {
        dir ?: return
        synchronized(trimLock) {
            knownBytes = if (knownBytes < 0L) snapshot(dir).sumOf { it.bytes } else knownBytes + addedBytes
            if (knownBytes <= MAX_BYTES) return
            // 别的协程同时命中会刷新文件时间：先定格再排序。
            val entries = snapshot(dir).sortedBy { it.lastModifiedMs }
            var total = entries.sumOf { it.bytes }
            for (entry in entries) {
                if (total <= TRIM_TO_BYTES) break
                if (entry.file.delete()) {
                    total -= entry.bytes
                    onTrimmed(entry.file)
                }
            }
            knownBytes = total
        }
    }

    private fun snapshot(dir: File): List<FileStatSnapshot> =
        dir.listFiles()?.filter { it.isFile }?.statSnapshots().orEmpty()
}
