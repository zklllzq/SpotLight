package com.xmankevin.lightspot.data.image

import android.content.Context
import androidx.annotation.WorkerThread
import coil3.SingletonImageLoader
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoArticleDetectCache
import okio.buffer
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 正文图「已确认没有增益图」的记录：进程内一份，HDR 开时多图正文不再反复按原图 soft-decode；
 * 普通静图（非实况、非 HEIF）顺带把预览位图落盘，下次进页直接用。
 * 普通静图有两种证明：AVIF 文件头里没有增益图（[ArticleAvifHeaderPolicy.isPlainStill]），
 * 或 soft-decode 没解出增益图且实况检测不是实况/HEIF。
 */
internal object ArticleImageNoGainmapStore {
    private val noGainmap = ConcurrentHashMap.newKeySet<String>()
    private val plainStills = ConcurrentHashMap.newKeySet<String>()
    /** 这张图曾经解出过增益图。之后的转屏、再进页、失败重解都不能把它记成普通静图。 */
    private val confirmedGainmap = ConcurrentHashMap.newKeySet<String>()
    private val headerRead = ConcurrentHashMap.newKeySet<String>()
    private val displayFiles = ConcurrentHashMap<String, File>()

    fun contains(url: String): Boolean = noGainmap.contains(url)

    /**
     * 本进程见过的落盘小图，不读盘：挂图时直接用它，免得先按原图挂上再切。
     * 文件可能已被裁剪或清理，调用方仍须用 [storedDisplayFile] 核对，核对不到就会撤掉这条。
     */
    fun knownDisplayFile(url: String, decodePx: Int): File? =
        if (decodePx > 0) displayFiles[ArticleImageCacheKeys.preview(url, decodePx)] else null

    /** 非实况、非 HEIF、没有增益图：不必再读原件做实况检测。已确认有增益图的永远不是普通静图。 */
    fun isPlainStill(url: String): Boolean =
        !confirmedGainmap.contains(url) && plainStills.contains(url)

    fun confirmGainmap(url: String) {
        if (url.isBlank()) return
        confirmedGainmap.add(url)
        plainStills.remove(url)
        noGainmap.remove(url)
    }

    /** 已有磁盘记录或落盘小图的普通静图。HEIF 不记入。 */
    fun mark(url: String) {
        if (url.isBlank() || ArticleHdrProbeStore.isHeifUrl(url)) return
        if (confirmedGainmap.contains(url)) return
        val kept = com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap(url)
        if (kept != null && HdrImageDetector.hasGainmap(kept) && !kept.isRecycled) {
            confirmGainmap(url)
            return
        }
        noGainmap.add(url)
        plainStills.add(url)
    }

    /**
     * 读 Coil 磁盘缓存里原图的文件头：返回像素尺寸，顺带记下文件头能否证明是普通静图。
     * 原图还没进磁盘缓存时返回 null，解码完成后由 [rememberPlainStillIfKnown] 再读。
     */
    suspend fun sniffInlineHeader(
        context: Context,
        url: String,
        io: CoroutineDispatcher = Dispatchers.IO,
    ): Pair<Int, Int>? = withContext(io) {
        val head = readCoilDiskHead(context, ArticleImageCacheKeys.full(url))
            ?: return@withContext null
        adoptHeader(context, url, head)
        ArticleRasterHeaderPolicy.pixelSize(head) ?: ArticleAvifHeaderPolicy.pixelSize(head)
    }

    /**
     * 进程内、磁盘或文件头已证明无增益图时记成普通静图；[storeDisplay] 为 true 时补落盘预览位图
     * （冷启动后进页也能直接用）。只有会读小图的调用方才传 true，避免写出没人读的文件挤掉有用的。
     */
    suspend fun rememberPlainStillIfKnown(
        context: Context,
        url: String,
        widthPx: Int,
        storeDisplay: Boolean,
        io: CoroutineDispatcher = Dispatchers.IO,
    ) {
        val known = contains(url) || withContext(io) {
            ArticleHdrProbeStore.contains(context, url) || readHeaderOnce(context, url)
        }
        if (!known) return
        rememberPlainStill(context, url, widthPx, storeDisplay, io)
    }

    /** 已落盘的预览位图；磁盘上也记过无增益图才算数。 */
    suspend fun storedDisplayFile(
        context: Context,
        url: String,
        decodePx: Int,
        io: CoroutineDispatcher = Dispatchers.IO,
    ): File? = withContext(io) {
        val file = ArticleDisplayBitmapCache.file(context, url, decodePx)
            ?.takeIf { ArticleHdrProbeStore.contains(context, url) }
        rememberDisplay(url, decodePx, file)
        file
    }

    /**
     * 调用方已确认无增益图。磁盘上没有普通静图记录时，还要实况检测证明不是实况/HEIF 才记录和落盘。
     */
    suspend fun rememberPlainStill(
        context: Context,
        url: String,
        widthPx: Int,
        storeDisplay: Boolean,
        io: CoroutineDispatcher = Dispatchers.IO,
    ) {
        if (ArticleHdrProbeStore.isHeifUrl(url) || widthPx <= 0) return
        val memoryKey = ArticleImageCacheKeys.preview(url, widthPx)
        withContext(io) {
            if (!ArticleHdrProbeStore.contains(context, url)) {
                val detected = LivePhotoArticleDetectCache.peek(url) ?: return@withContext
                if (detected.isLive || detected.isHeifStill) return@withContext
                ArticleHdrProbeStore.markNoGainmap(context, url)
            }
            mark(url)
            if (storeDisplay && ArticleDisplayBitmapCache.storeFromCoilMemory(context, url, widthPx, memoryKey) { displayFiles.values.remove(it) }) {
                rememberDisplay(url, widthPx, ArticleDisplayBitmapCache.file(context, url, widthPx))
            }
        }
    }

    private fun rememberDisplay(url: String, decodePx: Int, file: File?) {
        val key = ArticleImageCacheKeys.preview(url, decodePx)
        if (file != null) displayFiles[key] = file else displayFiles.remove(key)
    }

    @WorkerThread
    private fun readHeaderOnce(context: Context, url: String): Boolean {
        if (headerRead.contains(url)) return false
        val head = readCoilDiskHead(context, ArticleImageCacheKeys.full(url))
            ?: return false
        return adoptHeader(context, url, head)
    }

    /** Coil 磁盘缓存里原图的文件头；不是 ISO 容器的只读开头几个字节。没缓存返回 null。 */
    @WorkerThread
    private fun readCoilDiskHead(context: Context, diskKey: String): ByteArray? {
        if (diskKey.isBlank()) return null
        val disk = SingletonImageLoader.get(context).diskCache ?: return null
        return disk.openSnapshot(diskKey)?.use { snapshot ->
            disk.fileSystem.source(snapshot.data).buffer().use { source ->
                val head = okio.Buffer()
                readInto(source, head, ArticleAvifHeaderPolicy.ISO_SNIFF_BYTES.toLong())
                val prefix = head.snapshot().toByteArray()
                val more = when {
                    ArticleAvifHeaderPolicy.isIsoContainerPrefix(prefix) ->
                        ArticleAvifHeaderPolicy.HEAD_BYTES - head.size
                    ArticleRasterHeaderPolicy.isPng(prefix) || ArticleRasterHeaderPolicy.isJpeg(prefix) ->
                        ArticleRasterHeaderPolicy.HEADER_READ_BYTES - head.size
                    else -> 0L
                }
                if (more > 0L) readInto(source, head, more)
                head.readByteArray()
            }
        }
    }

    /** 原图文件最后两个字节（判断 JPEG 后面有没有接视频）。 */
    @WorkerThread
    private fun readCoilDiskTail(context: Context, diskKey: String): ByteArray? {
        val disk = SingletonImageLoader.get(context).diskCache ?: return null
        return disk.openSnapshot(diskKey)?.use { snapshot ->
            disk.fileSystem.openReadOnly(snapshot.data).use { handle ->
                val size = handle.size()
                if (size < 2) return@use null
                val tail = ByteArray(2)
                if (handle.read(size - 2, tail, 0, 2) == 2) tail else null
            }
        }
    }

    private fun readInto(source: okio.BufferedSource, sink: okio.Buffer, limit: Long) {
        var remaining = limit
        while (remaining > 0L) {
            val read = source.read(sink, remaining)
            if (read == -1L) break
            remaining -= read
        }
    }

    @WorkerThread
    private fun adoptHeader(context: Context, url: String, head: ByteArray): Boolean {
        headerRead.add(url)
        val tail = if (ArticleRasterHeaderPolicy.isJpeg(head)) readCoilDiskTail(context, ArticleImageCacheKeys.full(url)) else null
        if (ArticleRasterHeaderPolicy.isPlainStill(head, tail)) {
            ArticleHdrProbeStore.markNoGainmap(context, url)
            mark(url)
            return true
        }
        if (!ArticleAvifHeaderPolicy.isPlainStill(head)) return false
        ArticleHdrProbeStore.markNoGainmap(context, url)
        mark(url)
        return true
    }
}
